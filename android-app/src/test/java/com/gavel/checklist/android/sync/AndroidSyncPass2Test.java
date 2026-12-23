/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.sync;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.accounts.Account;
import android.content.Context;
import android.os.Looper;
import androidx.work.ListenableWorker;
import com.gavel.checklist.android.app.AndroidPreferences;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.android.sync.AndroidOAuthTokenProvider.AccountSnapshot;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.sync.AuthException;
import com.gavel.checklist.core.sync.DriveHttpClient;
import com.gavel.checklist.core.sync.DriveSyncEngine;
import com.google.android.gms.auth.GoogleAuthUtil;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

/** Pass-2 Robolectric tests for BUG-AND-12, BUG-AND-13, BUG-AND-18, and DriveSyncWorker. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class AndroidSyncPass2Test {

  private static final long WAIT_MS = 5_000L;
  private static final int HTTP_OK = 200;
  private static final int HTTP_ERROR = 500;
  private static final Instant T0 = Instant.parse("2026-12-23T12:00:00Z");
  private static final MediaType JSON = MediaType.get("application/json");
  private static final HttpUrl DRIVE_BASE =
      Objects.requireNonNull(HttpUrl.parse("https://drive.test/"));

  @Test
  public void oauthIsConfigured_usesInjectedAccountLookupAndHandlesDisconnectAndBlankToken() {
    Context ctx = RuntimeEnvironment.getApplication();
    AndroidPreferences prefs = new AndroidPreferences(ctx);
    AndroidOAuthTokenProvider noScope =
        new AndroidOAuthTokenProvider(
            ctx,
            prefs,
            () ->
                new AccountSnapshot(
                    new Account("a@b.com", GoogleAuthUtil.GOOGLE_ACCOUNT_TYPE), "a@b.com", false),
            (acc, scope) -> "tok",
            tok -> {});
    assertFalse(noScope.isConfigured());

    AndroidOAuthTokenProvider blankToken =
        new AndroidOAuthTokenProvider(
            ctx,
            prefs,
            () ->
                new AccountSnapshot(
                    new Account("a@b.com", GoogleAuthUtil.GOOGLE_ACCOUNT_TYPE), "a@b.com", true),
            (acc, scope) -> " ",
            tok -> {});
    assertTrue(blankToken.isConfigured());
    assertThrows(AuthException.class, blankToken::getAccessToken);
    blankToken.disconnect(() -> {});
    Shadows.shadowOf(Looper.getMainLooper()).idle();
  }

  @Test
  public void sharedActionFollowUpAndWorkerSync_neverDeadlockSyncInFlight() throws Exception {
    Context ctx = RuntimeEnvironment.getApplication();
    CountDownLatch shareHttpEntered = new CountDownLatch(1);
    CountDownLatch allowShareHttp = new CountDownLatch(1);
    AtomicInteger listCalls = new AtomicInteger();
    OkHttpClient mockHttp =
        new OkHttpClient.Builder()
            .addInterceptor(
                chain -> {
                  Request req = chain.request();
                  String path = req.url().encodedPath();
                  if ("POST".equals(req.method()) && "/drive/v3/files".equals(path)) {
                    if (shareHttpEntered.getCount() > 0) {
                      shareHttpEntered.countDown();
                      try {
                        allowShareHttp.await(WAIT_MS, TimeUnit.MILLISECONDS);
                      } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                      }
                    }
                    return jsonResponse(req, "{\"id\":\"folder-shared\",\"name\":\"Checklist\"}");
                  }
                  if ("GET".equals(req.method()) && "/drive/v3/files".equals(path)) {
                    listCalls.incrementAndGet();
                    return jsonResponse(
                        req, "{\"files\":[{\"id\":\"root-1\",\"name\":\"GavelChecklistData\"}]}");
                  }
                  if (path.contains("/permissions")) {
                    return jsonResponse(req, "{\"id\":\"perm-1\"}");
                  }
                  return jsonResponse(
                      req,
                      "{\"id\":\"file-1\",\"name\":\"ok\",\"headRevisionId\":\"r1\",\"md5Checksum\":\"r1\"}");
                })
            .build();

    Path tempDir = Files.createTempDirectory("checklist-and-pass2-sync-");
    LocalRepository repo = new LocalRepository(tempDir);
    repo.saveSyncState(new SyncState(true, null, null));
    ChecklistService svc = new ChecklistService(repo, Clock.fixed(T0, ZoneOffset.UTC));
    svc.initialize();
    Project proj = svc.createProject("Collab");

    AndroidPreferences prefs = new AndroidPreferences(ctx);
    AndroidOAuthTokenProvider provider =
        new AndroidOAuthTokenProvider(
            ctx, prefs, () -> new AccountSnapshot(null, "u@example.com"), (a, s) -> "tok", t -> {});
    DriveHttpClient client = new DriveHttpClient(mockHttp, provider, DRIVE_BASE);
    DriveSyncEngine engine = new DriveSyncEngine(repo, client, Clock.fixed(T0, ZoneOffset.UTC));
    AndroidSyncController controller = new AndroidSyncController(ctx, repo, svc, provider, engine);

    CountDownLatch shareDone = new CountDownLatch(1);
    controller.shareProject(
        proj.id(), "", res -> shareDone.countDown(), err -> shareDone.countDown());
    assertTrue(shareHttpEntered.await(WAIT_MS, TimeUnit.MILLISECONDS));
    controller.triggerSyncNow();
    allowShareHttp.countDown();
    assertTrue(awaitLatchWithIdle(shareDone));

    long deadline = System.currentTimeMillis() + WAIT_MS;
    while ((controller.isSyncInFlight() || listCalls.get() == 0)
        && System.currentTimeMillis() < deadline) {
      Shadows.shadowOf(Looper.getMainLooper()).idle();
      Thread.sleep(15L);
    }
    assertFalse("syncInFlight must clear cleanly", controller.isSyncInFlight());
    assertTrue("Follow-up sync must have executed", listCalls.get() >= 1);
    assertNotNull(controller.consumePendingShareJoinOutcome());
  }

  @Test
  public void driveSyncWorker_returnsSuccessWhenLocalOnly_andRetryOnServerError() throws Exception {
    Context ctx = RuntimeEnvironment.getApplication();
    ChecklistApp app = (ChecklistApp) ctx.getApplicationContext();
    app.syncController().disableDriveSync();
    Shadows.shadowOf(Looper.getMainLooper()).idle();

    assertEquals(ListenableWorker.Result.success(), DriveSyncWorker.execute(null));
    assertEquals(ListenableWorker.Result.success(), DriveSyncWorker.execute(app));

    OkHttpClient errHttp =
        new OkHttpClient.Builder()
            .addInterceptor(
                chain ->
                    new Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(HTTP_ERROR)
                        .message("Server Error")
                        .body(ResponseBody.create("", null))
                        .build())
            .build();
    Path tempDir = Files.createTempDirectory("checklist-and-worker-");
    LocalRepository repo = new LocalRepository(tempDir);
    repo.saveSyncState(new SyncState(true, null, null));
    ChecklistService svc = new ChecklistService(repo, Clock.fixed(T0, ZoneOffset.UTC));
    svc.initialize();
    AndroidPreferences prefs = new AndroidPreferences(ctx);
    AndroidOAuthTokenProvider provider =
        new AndroidOAuthTokenProvider(
            ctx, prefs, () -> new AccountSnapshot(null, "w@example.com"), (a, s) -> "tok", t -> {});
    DriveSyncEngine engine =
        new DriveSyncEngine(repo, new DriveHttpClient(errHttp, provider, DRIVE_BASE));
    AndroidSyncController controller = new AndroidSyncController(ctx, repo, svc, provider, engine);
    assertFalse(controller.runBlockingSyncForWorker());
    assertFalse(controller.isSyncInFlight());
  }

  @Test
  public void shareCompletionAfterRotation_notifiesNewListenerLiveAndUsesSavedEmailFallback()
      throws Exception {
    Context ctx = RuntimeEnvironment.getApplication();
    CountDownLatch entered = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    OkHttpClient http =
        new OkHttpClient.Builder()
            .addInterceptor(
                chain -> {
                  Request req = chain.request();
                  if ("POST".equals(req.method())
                      && "/drive/v3/files".equals(req.url().encodedPath())) {
                    entered.countDown();
                    try {
                      release.await(WAIT_MS, TimeUnit.MILLISECONDS);
                    } catch (InterruptedException ignored) {
                      Thread.currentThread().interrupt();
                    }
                    return jsonResponse(req, "{\"id\":\"folder-s\",\"name\":\"Checklist\"}");
                  }
                  if ("GET".equals(req.method())
                      && "/drive/v3/files".equals(req.url().encodedPath())) {
                    return jsonResponse(
                        req, "{\"files\":[{\"id\":\"root-1\",\"name\":\"GavelChecklistData\"}]}");
                  }
                  return jsonResponse(
                      req,
                      "{\"id\":\"f1\",\"name\":\"ok\",\"headRevisionId\":\"r1\",\"md5Checksum\":\"r1\"}");
                })
            .build();

    Path tempDir = Files.createTempDirectory("checklist-and-pass3-live-");
    LocalRepository repo = new LocalRepository(tempDir);
    repo.saveSyncState(new SyncState(true, null, null));
    ChecklistService svc = new ChecklistService(repo, Clock.fixed(T0, ZoneOffset.UTC));
    svc.initialize();
    Project team = svc.createProject("TeamLive");

    AndroidPreferences prefs = new AndroidPreferences(ctx);
    prefs.setConnectedEmail("fallback@example.com");
    AndroidOAuthTokenProvider provider =
        new AndroidOAuthTokenProvider(
            ctx,
            prefs,
            () -> null,
            (acc, scope) -> {
              assertEquals("fallback@example.com", acc.name);
              return "tok";
            },
            tok -> {});
    assertEquals("tok", provider.getAccessToken());

    DriveSyncEngine engine =
        new DriveSyncEngine(repo, new DriveHttpClient(http, provider, DRIVE_BASE));
    AndroidSyncController controller = new AndroidSyncController(ctx, repo, svc, provider, engine);
    AtomicInteger liveNotifications = new AtomicInteger();

    controller.shareProject(team.id(), "", res -> {}, err -> {});
    assertTrue(entered.await(WAIT_MS, TimeUnit.MILLISECONDS));
    controller.setListener(
        new SyncStatusListener() {
          @Override
          public void onSyncStatusChanged(SyncBannerState state, String message) {}

          @Override
          public void onDataUpdated() {}

          @Override
          public void onShareJoinOutcomeReady() {
            liveNotifications.incrementAndGet();
          }
        });
    release.countDown();
    long deadline = System.currentTimeMillis() + WAIT_MS;
    while (liveNotifications.get() == 0 && System.currentTimeMillis() < deadline) {
      Shadows.shadowOf(Looper.getMainLooper()).idle();
      Thread.sleep(15L);
    }
    assertEquals(1, liveNotifications.get());
    assertNotNull(controller.consumePendingShareJoinOutcome());
  }

  private static boolean awaitLatchWithIdle(CountDownLatch latch) throws InterruptedException {
    long deadline = System.currentTimeMillis() + WAIT_MS;
    while (latch.getCount() > 0 && System.currentTimeMillis() < deadline) {
      Shadows.shadowOf(Looper.getMainLooper()).idle();
      Thread.sleep(15L);
    }
    return latch.getCount() == 0;
  }

  private static Response jsonResponse(Request req, String body) {
    return new Response.Builder()
        .request(req)
        .protocol(Protocol.HTTP_1_1)
        .code(HTTP_OK)
        .message("OK")
        .body(ResponseBody.create(body, JSON))
        .build();
  }
}
