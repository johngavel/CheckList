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
import com.gavel.checklist.desktop.sync.SyncStatusListener.SyncBannerState;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Pass-3 concurrency regression tests for BUG-DESK-20. */
class DesktopSyncPass3Test {

  private static final long WAIT_MS = 5_000L;
  private static final Instant T0 = Instant.parse("2026-12-23T12:00:00Z");

  @TempDir Path tempDir;

  @Test
  void connectAndShareDuringDisconnect_ignoreStaleWorkerCompletionAndStayLocalOnly()
      throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve("bgEpoch"));
    ChecklistService svc = new ChecklistService(repo);
    svc.initialize();
    CountDownLatch entered = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    List<SyncBannerState> states = new CopyOnWriteArrayList<>();
    AtomicBoolean connectCallbackRan = new AtomicBoolean(false);

    DesktopSyncSupport.SyncGateway gateway = blockingGateway(entered, release);
    DesktopSyncController controller =
        new DesktopSyncController(repo, svc, gateway, recordingListener(states));

    controller.connectDrive(() -> connectCallbackRan.set(true), err -> {});
    assertTrue(entered.await(WAIT_MS, TimeUnit.MILLISECONDS));
    controller.disconnectDrive();
    release.countDown();
    SwingUtilities.invokeAndWait(() -> {});

    assertFalse(controller.isSyncEnabled());
    assertFalse(repo.loadSyncState().syncEnabled());
    assertFalse(connectCallbackRan.get());
    assertEquals(SyncBannerState.LOCAL_ONLY, states.get(states.size() - 1));
    controller.shutdown();
  }

  @Test
  void shareProjectDuringDisconnect_doesNotOverwriteLocalOnlyBanner() throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve("shareEpoch"));
    repo.saveSyncState(new SyncState(true, null, null));
    ChecklistService svc = new ChecklistService(repo);
    svc.initialize();
    CountDownLatch entered = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    List<SyncBannerState> states = new CopyOnWriteArrayList<>();
    AtomicBoolean shareCallbackRan = new AtomicBoolean(false);

    DesktopSyncController controller =
        new DesktopSyncController(
            repo, svc, blockingGateway(entered, release), recordingListener(states));
    controller.shareProject("p1", "", res -> shareCallbackRan.set(true), err -> {});
    assertTrue(entered.await(WAIT_MS, TimeUnit.MILLISECONDS));
    controller.disconnectDrive();
    release.countDown();
    SwingUtilities.invokeAndWait(() -> {});

    assertFalse(controller.isSyncEnabled());
    assertFalse(shareCallbackRan.get());
    assertEquals(SyncBannerState.LOCAL_ONLY, states.get(states.size() - 1));
    controller.shutdown();
  }

  private static SyncStatusListener recordingListener(List<SyncBannerState> states) {
    return new SyncStatusListener() {
      @Override
      public void onSyncStatusChanged(SyncBannerState state, String message) {
        states.add(state);
      }

      @Override
      public void onDataUpdated() {}
    };
  }

  private static DesktopSyncSupport.SyncGateway blockingGateway(
      CountDownLatch entered, CountDownLatch release) {
    return new DesktopSyncSupport.SyncGateway() {
      @Override
      public boolean isOAuthConfigured() {
        return true;
      }

      @Override
      public void connectInteractive() {
        entered.countDown();
        awaitQuietly(release);
      }

      @Override
      public void cancelInteractive() {}

      @Override
      public void disconnect() {}

      @Override
      public SyncResult syncNow() {
        return new SyncResult(true, T0, 1, 0, false);
      }

      @Override
      public ShareProjectResult shareProject(String projectId, String collaboratorEmail) {
        entered.countDown();
        awaitQuietly(release);
        return new ShareProjectResult(
            new Project(projectId, "Team", "folder-1", T0, false), "folder-1", "url");
      }

      @Override
      public Project joinSharedProject(String folderLinkOrId) {
        return new Project("j1", "Joined", folderLinkOrId, T0, false);
      }
    };
  }

  private static void awaitQuietly(CountDownLatch latch) {
    try {
      latch.await(WAIT_MS, TimeUnit.MILLISECONDS);
    } catch (InterruptedException ignored) {
      Thread.currentThread().interrupt();
    }
  }
}
