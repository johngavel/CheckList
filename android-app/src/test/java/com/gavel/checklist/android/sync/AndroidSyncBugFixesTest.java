/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.sync;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.Looper;
import com.gavel.checklist.android.app.AndroidPreferences;
import com.gavel.checklist.android.sync.AndroidOAuthTokenProvider.AccountSnapshot;
import com.gavel.checklist.android.sync.SyncStatusListener.SyncBannerState;
import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.sync.AuthException;
import com.gavel.checklist.core.sync.DriveHttpClient;
import com.gavel.checklist.core.sync.DriveSyncEngine;
import com.gavel.checklist.core.sync.SyncException;
import com.google.android.gms.auth.GoogleAuthException;
import com.google.android.gms.auth.GoogleAuthUtil;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

/** Robolectric unit tests for Android OAuth token classification, 401 invalidation, and sync. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class AndroidSyncBugFixesTest {

  private static final long WAIT_MS = 5_000L;
  private static final int HTTP_UNAUTHORIZED = 401;

  @Test
  public void oauthTokenProvider_classifiesNoAccountIoAndAuthExceptions() {
    Context ctx = RuntimeEnvironment.getApplication();
    AndroidPreferences prefs = new AndroidPreferences(ctx);

    AndroidOAuthTokenProvider noAccount =
        new AndroidOAuthTokenProvider(
            ctx, prefs, () -> new AccountSnapshot(null, null), (acc, scope) -> "tok", tok -> {});
    assertThrows(AuthException.class, noAccount::getAccessToken);

    AndroidOAuthTokenProvider transientFail =
        new AndroidOAuthTokenProvider(
            ctx,
            prefs,
            () -> new AccountSnapshot(null, "alice@example.com"),
            (acc, scope) -> {
              assertEquals("alice@example.com", acc.name);
              assertEquals(GoogleAuthUtil.GOOGLE_ACCOUNT_TYPE, acc.type);
              assertEquals("oauth2:" + ChecklistConstants.DRIVE_SCOPE, scope);
              throw new IOException("socket timeout");
            },
            tok -> {});
    assertThrows(SyncException.class, transientFail::getAccessToken);

    AndroidOAuthTokenProvider authFail =
        new AndroidOAuthTokenProvider(
            ctx,
            prefs,
            () -> new AccountSnapshot(null, "alice@example.com"),
            (acc, scope) -> {
              throw new GoogleAuthException("revoked");
            },
            tok -> {});
    assertThrows(AuthException.class, authFail::getAccessToken);
  }

  @Test
  public void oauthTokenProvider_clearsStaleTokenOnHttpUnauthorized() {
    Context ctx = RuntimeEnvironment.getApplication();
    AndroidPreferences prefs = new AndroidPreferences(ctx);
    AtomicReference<String> cleared = new AtomicReference<>();
    AndroidOAuthTokenProvider fortyOne =
        new AndroidOAuthTokenProvider(
            ctx,
            prefs,
            () -> new AccountSnapshot(null, "alice@example.com"),
            (acc, scope) -> "stale-tok",
            cleared::set);
    OkHttpClient mockHttp =
        new OkHttpClient.Builder()
            .addInterceptor(
                chain ->
                    new Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(HTTP_UNAUTHORIZED)
                        .message("Unauthorized")
                        .body(ResponseBody.create("", null))
                        .build())
            .build();
    DriveHttpClient client =
        new DriveHttpClient(
            mockHttp, fortyOne, Objects.requireNonNull(HttpUrl.parse("https://drive.test/")));
    assertThrows(
        AuthException.class,
        () -> client.findOrCreateFolder(ChecklistConstants.DRIVE_FOLDER_NAME, null));
    assertEquals("stale-tok", cleared.get());
  }

  @Test
  public void syncController_workerRetriesTransientIo_andDisableBannerSurvivesInFlightError()
      throws Exception {
    AndroidSyncController controller =
        createIoFailingController(RuntimeEnvironment.getApplication());
    assertFalse(controller.runBlockingSyncForWorker());
    Shadows.shadowOf(Looper.getMainLooper()).idle();

    List<SyncBannerState> states = new ArrayList<>();
    controller.setListener(
        new SyncStatusListener() {
          @Override
          public void onSyncStatusChanged(SyncBannerState state, String message) {
            states.add(state);
          }

          @Override
          public void onDataUpdated() {}
        });
    states.clear();
    controller.onForegroundStart(false);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    assertFalse(states.contains(SyncBannerState.SYNCING));

    controller.disableDriveSync();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    assertEquals(SyncBannerState.LOCAL_ONLY, states.get(states.size() - 1));
  }

  private static AndroidSyncController createIoFailingController(Context ctx) throws Exception {
    Path tempDir = Files.createTempDirectory("checklist-and-sync-");
    LocalRepository repo = new LocalRepository(tempDir);
    ChecklistService svc = new ChecklistService(repo);
    svc.initialize();
    repo.saveSyncState(new SyncState(true, null, null));

    AndroidPreferences prefs = new AndroidPreferences(ctx);
    AndroidOAuthTokenProvider ioFailingProvider =
        new AndroidOAuthTokenProvider(
            ctx,
            prefs,
            () -> new AccountSnapshot(null, "bob@example.com"),
            (acc, scope) -> {
              throw new IOException("offline");
            },
            tok -> {});
    DriveHttpClient client =
        new DriveHttpClient(
            new OkHttpClient(),
            ioFailingProvider,
            Objects.requireNonNull(HttpUrl.parse("https://drive.test/")));
    DriveSyncEngine engine = new DriveSyncEngine(repo, client);
    return new AndroidSyncController(ctx, repo, svc, ioFailingProvider, engine);
  }

  @Test
  public void shareProjectError_classifiesAuthStateOnUiBanner() throws Exception {
    Context ctx = RuntimeEnvironment.getApplication();
    Path tempDir = Files.createTempDirectory("checklist-and-share-err-");
    LocalRepository repo = new LocalRepository(tempDir);
    ChecklistService svc = new ChecklistService(repo);
    svc.initialize();
    repo.saveSyncState(new SyncState(true, null, null));

    AndroidPreferences prefs = new AndroidPreferences(ctx);
    AndroidOAuthTokenProvider authFailProvider =
        new AndroidOAuthTokenProvider(
            ctx,
            prefs,
            () -> new AccountSnapshot(null, "carol@example.com"),
            (acc, scope) -> {
              throw new GoogleAuthException("expired");
            },
            tok -> {});
    AndroidSyncController controller = new AndroidSyncController(ctx, repo, svc, authFailProvider);
    List<SyncBannerState> states = new ArrayList<>();
    controller.setListener(
        new SyncStatusListener() {
          @Override
          public void onSyncStatusChanged(SyncBannerState state, String message) {
            states.add(state);
          }

          @Override
          public void onDataUpdated() {}
        });
    CountDownLatch latch = new CountDownLatch(1);
    controller.shareProject(
        svc.createProject("Team").id(), "", res -> {}, err -> latch.countDown());
    long deadline = System.currentTimeMillis() + WAIT_MS;
    while (latch.getCount() > 0 && System.currentTimeMillis() < deadline) {
      Shadows.shadowOf(Looper.getMainLooper()).idle();
      Thread.sleep(15L);
    }
    assertEquals(0, latch.getCount());
    assertTrue(states.contains(SyncBannerState.AUTH_REQUIRED));
  }
}
