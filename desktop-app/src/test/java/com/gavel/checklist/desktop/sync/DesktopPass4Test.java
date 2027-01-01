/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.sync.ShareProjectResult;
import com.gavel.checklist.core.sync.SyncResult;
import com.gavel.checklist.desktop.app.AppPaths;
import com.gavel.checklist.desktop.app.DiagnosticLogManager;
import com.gavel.checklist.desktop.sync.SyncStatusListener.SyncBannerState;
import com.google.api.client.http.HttpHeaders;
import com.google.api.client.http.HttpResponseException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Pass-4 regression tests covering BUG-DESK-24, BUG-DESK-25, and BUG-DESK-27. */
class DesktopPass4Test {

  private static final long WAIT_MS = 5_000L;
  private static final int HTTP_UNAUTHORIZED = 401;
  private static final int HTTP_INTERNAL_ERROR = 500;
  private static final Instant T0 = Instant.parse("2026-12-23T12:00:00Z");

  @TempDir Path tempDir;

  @Test
  void oauthErrorClassifier_treatsNetworkErrorsAsTransientAndAuthErrorsAsRejection() {
    assertFalse(DesktopOAuthTokenProvider.isAuthRejection(new UnknownHostException("offline")));
    assertFalse(DesktopOAuthTokenProvider.isAuthRejection(new SocketTimeoutException("timeout")));
    HttpResponseException unauthorized =
        new HttpResponseException.Builder(HTTP_UNAUTHORIZED, "Unauthorized", new HttpHeaders())
            .build();
    HttpResponseException serverErr =
        new HttpResponseException.Builder(HTTP_INTERNAL_ERROR, "Server Error", new HttpHeaders())
            .build();
    assertTrue(DesktopOAuthTokenProvider.isAuthRejection(unauthorized));
    assertFalse(DesktopOAuthTokenProvider.isAuthRejection(serverErr));
  }

  @Test
  void reconnectWhileOldSyncInFlight_runsFollowUpSyncAfterStaleWorkerCompletes() throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve("reconnectSync"));
    repo.saveSyncState(new SyncState(true, null, null));
    ChecklistService svc = new ChecklistService(repo);
    svc.initialize();
    CountDownLatch firstStarted = new CountDownLatch(1);
    CountDownLatch releaseFirst = new CountDownLatch(1);
    CountDownLatch secondFinished = new CountDownLatch(1);
    AtomicInteger syncCalls = new AtomicInteger();

    DesktopSyncSupport.SyncGateway gateway =
        twoPassGateway(firstStarted, releaseFirst, secondFinished, syncCalls);
    DesktopSyncController controller =
        new DesktopSyncController(repo, svc, gateway, noopListener());

    controller.triggerSyncNow();
    assertTrue(firstStarted.await(WAIT_MS, TimeUnit.MILLISECONDS));
    controller.disconnectDrive();
    CountDownLatch connectDone = new CountDownLatch(1);
    controller.connectDrive(connectDone::countDown, err -> {});
    assertTrue(connectDone.await(WAIT_MS, TimeUnit.MILLISECONDS));
    releaseFirst.countDown();
    SwingUtilities.invokeAndWait(() -> {});
    assertTrue(secondFinished.await(WAIT_MS, TimeUnit.MILLISECONDS));
    assertEquals(2, syncCalls.get());
    controller.shutdown();
  }

  @Test
  void diagnosticLogManager_resolvesRotatedZeroFileBeforeBasePath() throws Exception {
    Path dataDir = tempDir.resolve("logs");
    Path logsDir = AppPaths.logsDir(dataDir);
    Files.createDirectories(logsDir);
    Path rotated = logsDir.resolve("checklist.log.0");
    Files.writeString(rotated, "entry\n", StandardCharsets.UTF_8);
    assertEquals(rotated, DiagnosticLogManager.resolveActiveLogFile(dataDir));
  }

  private static SyncStatusListener noopListener() {
    return new SyncStatusListener() {
      @Override
      public void onSyncStatusChanged(SyncBannerState state, String message) {}

      @Override
      public void onDataUpdated() {}
    };
  }

  private static DesktopSyncSupport.SyncGateway twoPassGateway(
      CountDownLatch firstStarted,
      CountDownLatch releaseFirst,
      CountDownLatch secondFinished,
      AtomicInteger syncCalls) {
    return new DesktopSyncSupport.SyncGateway() {
      @Override
      public boolean isOAuthConfigured() {
        return true;
      }

      @Override
      public void connectInteractive() {}

      @Override
      public void cancelInteractive() {}

      @Override
      public void disconnect() {}

      @Override
      public SyncResult syncNow() {
        int call = syncCalls.incrementAndGet();
        if (call == 1) {
          firstStarted.countDown();
          try {
            releaseFirst.await(WAIT_MS, TimeUnit.MILLISECONDS);
          } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
          }
        } else {
          secondFinished.countDown();
        }
        return new SyncResult(true, T0, 1, 0, false);
      }

      @Override
      public ShareProjectResult shareProject(String projectId, String collaboratorEmail) {
        return new ShareProjectResult(new Project(projectId, "Team", "f1", T0, false), "f1", "url");
      }

      @Override
      public Project joinSharedProject(String folderLinkOrId) {
        return new Project("j1", "Joined", folderLinkOrId, T0, false);
      }
    };
  }
}
