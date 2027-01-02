/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.RecurringTaskInput;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SchemaVersionException;
import com.gavel.checklist.core.storage.SeedData;
import com.gavel.checklist.core.sync.AuthException;
import com.gavel.checklist.core.sync.ShareProjectResult;
import com.gavel.checklist.core.sync.SyncException;
import com.gavel.checklist.core.sync.SyncResult;
import com.gavel.checklist.desktop.sync.SyncStatusListener.SyncBannerState;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Headless unit tests for {@link DesktopSyncController} state transitions, coalescing, and
 * shutdown.
 */
class DesktopSyncControllerTest {

  private static final long WAIT_MS = 5_000L;
  private static final long EXIT_FLUSH_WAIT_MS = 150L;
  private static final Instant T0 = Instant.parse("2026-12-23T12:00:00Z");

  private static final int UNSUPPORTED_SCHEMA = 99;
  private static final int SUPPORTED_SCHEMA = 2;

  @TempDir Path tempDir;

  @Test
  void connectDrive_errorSetsLocalOnly_andSuccessAvoidsPrematureSyncedFlash() throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve("connect"));
    ChecklistService svc = new ChecklistService(repo);
    svc.initialize();
    FakeGateway gateway = new FakeGateway();
    RecordingListener listener = new RecordingListener();
    DesktopSyncController controller = new DesktopSyncController(repo, svc, gateway, listener);

    gateway.connectError = new AuthException("User cancelled");
    CountDownLatch errLatch = new CountDownLatch(1);
    controller.connectDrive(() -> {}, err -> errLatch.countDown());
    assertTrue(errLatch.await(WAIT_MS, TimeUnit.MILLISECONDS));
    flushEdt();
    assertFalse(controller.isSyncEnabled());
    assertEquals(SyncBannerState.LOCAL_ONLY, listener.states.get(listener.states.size() - 1));

    listener.states.clear();
    gateway.connectError = null;
    CountDownLatch okLatch = new CountDownLatch(1);
    CountDownLatch syncLatch = new CountDownLatch(1);
    gateway.afterSync = syncLatch::countDown;
    controller.connectDrive(okLatch::countDown, err -> {});
    assertTrue(okLatch.await(WAIT_MS, TimeUnit.MILLISECONDS));
    assertTrue(syncLatch.await(WAIT_MS, TimeUnit.MILLISECONDS));
    waitUntil(() -> listener.states.contains(SyncBannerState.SYNCED));
    flushEdt();
    assertTrue(controller.isSyncEnabled());
    assertEquals(
        List.of(SyncBannerState.SYNCING, SyncBannerState.SYNCING, SyncBannerState.SYNCED),
        listener.states);
    controller.shutdown();
  }

  @Test
  void shareAndJoin_classifyAuthAndSchemaErrorsDistinctFromOffline() throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve("share"));
    ChecklistService svc = new ChecklistService(repo);
    svc.initialize();
    FakeGateway gateway = new FakeGateway();
    RecordingListener listener = new RecordingListener();
    DesktopSyncController controller = new DesktopSyncController(repo, svc, gateway, listener);

    gateway.shareError = new AuthException("expired");
    CountDownLatch shareLatch = new CountDownLatch(1);
    AtomicReference<String> shareMsg = new AtomicReference<>();
    controller.shareProject("p1", "", res -> {}, msg -> countMsg(msg, shareMsg, shareLatch));
    assertTrue(shareLatch.await(WAIT_MS, TimeUnit.MILLISECONDS));
    flushEdt();
    assertEquals("expired", shareMsg.get());
    assertEquals(SyncBannerState.AUTH_REQUIRED, listener.states.get(listener.states.size() - 1));

    gateway.joinError = new SchemaVersionException(UNSUPPORTED_SCHEMA, SUPPORTED_SCHEMA);
    CountDownLatch joinLatch = new CountDownLatch(1);
    controller.joinSharedProject("folder-x", res -> {}, msg -> joinLatch.countDown());
    assertTrue(joinLatch.await(WAIT_MS, TimeUnit.MILLISECONDS));
    flushEdt();
    assertEquals(
        SyncBannerState.SCHEMA_UPGRADE_REQUIRED, listener.states.get(listener.states.size() - 1));
    controller.shutdown();
  }

  @Test
  void triggerSyncNow_coalescesConcurrentRuns_cachesEnabled_andNotifiesExtraListener()
      throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve("coalesce"));
    ChecklistService svc = new ChecklistService(repo);
    svc.initialize();
    repo.saveSyncState(new SyncState(true, "folder-1", null));

    FakeGateway gateway = new FakeGateway();
    gateway.syncBlocker = new CountDownLatch(1);
    RecordingListener primary = new RecordingListener();
    RecordingListener extra = new RecordingListener();
    DesktopSyncController controller = new DesktopSyncController(repo, svc, gateway, primary);
    controller.addStatusListener(extra);
    controller.start();
    assertTrue(controller.isSyncEnabled());

    controller.triggerSyncNow();
    gateway.syncBlocker.countDown();
    waitUntil(() -> gateway.syncCalls.get() >= 2);
    flushEdt();
    assertEquals(2, gateway.syncCalls.get());
    assertTrue(extra.states.contains(SyncBannerState.SYNCED));
    controller.removeStatusListener(extra);
    int extraCount = extra.states.size();
    controller.disconnectDrive();
    flushEdt();
    assertEquals(extraCount, extra.states.size());
    assertFalse(controller.isSyncEnabled());
    controller.shutdown();
  }

  @Test
  void shutdown_cancelsInteractiveConnectAndClearsTimersCleanly() throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve("shutdown"));
    ChecklistService svc = new ChecklistService(repo);
    svc.initialize();
    FakeGateway gateway = new FakeGateway();
    gateway.connectBlocker = new CountDownLatch(1);
    RecordingListener listener = new RecordingListener();
    DesktopSyncController controller = new DesktopSyncController(repo, svc, gateway, listener);

    controller.connectDrive(() -> {}, err -> {});
    controller.cancelPendingConnect();
    assertTrue(gateway.cancelCalled.get());
    gateway.connectBlocker.countDown();
    controller.shutdown();
  }

  @Test
  void midnightRollover_generatesDueTasksNotifiesListenersAndTriggersSyncIfEnabled()
      throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve("midnight"));
    ChecklistService svc = new ChecklistService(repo);
    svc.initialize();
    svc.createRecurringTask(
        new RecurringTaskInput(
            "Midnight Daily",
            SeedData.GENERAL_PROJECT_ID,
            SeedData.HIGH_PRIORITY_ID,
            java.time.LocalDate.now(),
            RecurrenceFrequency.DAILY,
            null));
    repo.saveSyncState(new SyncState(true, "folder-1", null));

    FakeGateway gateway = new FakeGateway();
    RecordingListener listener = new RecordingListener();
    CountDownLatch syncLatch = new CountDownLatch(1);
    gateway.afterSync = syncLatch::countDown;
    DesktopSyncController controller = new DesktopSyncController(repo, svc, gateway, listener);

    controller.triggerMidnightRolloverForTest();
    assertTrue(syncLatch.await(WAIT_MS, TimeUnit.MILLISECONDS));
    flushEdt();
    assertEquals(1, svc.listTasks().size());
    assertTrue(listener.dataUpdates.get() >= 1);
    controller.shutdown();
  }

  @Test
  void connectDrive_whenAlreadyEnabledAndConnectFails_preservesAuthRequired() throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve("reconnect-fail"));
    repo.saveSyncState(new SyncState(true, "folder-1", null));
    ChecklistService svc = new ChecklistService(repo);
    svc.initialize();
    FakeGateway gateway = new FakeGateway();
    gateway.connectError = new AuthException("Sign-in cancelled");
    RecordingListener listener = new RecordingListener();
    DesktopSyncController controller = new DesktopSyncController(repo, svc, gateway, listener);

    CountDownLatch errLatch = new CountDownLatch(1);
    controller.connectDrive(() -> {}, err -> errLatch.countDown());
    assertTrue(errLatch.await(WAIT_MS, TimeUnit.MILLISECONDS));
    flushEdt();
    assertTrue(controller.needsReauthentication());
    assertEquals(SyncBannerState.AUTH_REQUIRED, listener.states.get(listener.states.size() - 1));
    controller.shutdown();
  }

  private static void countMsg(String msg, AtomicReference<String> ref, CountDownLatch latch) {
    ref.set(msg);
    latch.countDown();
  }

  private static void flushEdt() throws Exception {
    SwingUtilities.invokeAndWait(() -> {});
  }

  private static void waitUntil(java.util.function.BooleanSupplier condition)
      throws InterruptedException {
    long deadline = System.currentTimeMillis() + WAIT_MS;
    while (!condition.getAsBoolean() && System.currentTimeMillis() < deadline) {
      Thread.sleep(15L);
    }
    assertTrue(condition.getAsBoolean(), "Condition did not complete before timeout");
  }

  @Test
  void disconnectDriveDuringInFlightSync_ignoresStaleWorkerResultAndKeepsLocalOnly()
      throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve("disconnectRace"));
    repo.saveSyncState(new SyncState(true, null, null));
    ChecklistService svc = new ChecklistService(repo);
    svc.initialize();
    FakeGateway gateway = new FakeGateway();
    CountDownLatch syncStarted = new CountDownLatch(1);
    CountDownLatch releaseSync = new CountDownLatch(1);
    gateway.syncBlocker = releaseSync;
    gateway.onSyncEnter = syncStarted::countDown;
    RecordingListener listener = new RecordingListener();
    DesktopSyncController controller = new DesktopSyncController(repo, svc, gateway, listener);

    controller.triggerSyncNow();
    assertTrue(syncStarted.await(WAIT_MS, TimeUnit.MILLISECONDS));
    controller.disconnectDrive();
    releaseSync.countDown();
    flushEdt();

    assertFalse(controller.isSyncEnabled());
    assertFalse(repo.loadSyncState().syncEnabled());
    assertEquals(SyncBannerState.LOCAL_ONLY, listener.states.get(listener.states.size() - 1));
    controller.shutdown();
  }

  @Test
  void shutdownOffEdtAndExitFlushTimeout_completeSafelyWithoutHanging() throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve("shutdownRace"));
    repo.saveSyncState(new SyncState(true, null, null));
    ChecklistService svc = new ChecklistService(repo);
    svc.initialize();
    FakeGateway gateway = new FakeGateway();
    gateway.syncBlocker = new CountDownLatch(1);
    RecordingListener listener = new RecordingListener();
    DesktopSyncController controller = new DesktopSyncController(repo, svc, gateway, listener);

    controller.scheduleDebouncedSync();
    controller.shutdown();
    assertFalse(SwingUtilities.isEventDispatchThread());

    long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(EXIT_FLUSH_WAIT_MS);
    DesktopSyncSupport.flushBoundedSyncOnExit(gateway, deadline);
    assertTrue(gateway.cancelCalled.get());
    gateway.syncBlocker.countDown();
  }

  private static final class RecordingListener implements SyncStatusListener {
    final List<SyncBannerState> states = new CopyOnWriteArrayList<>();
    final AtomicInteger dataUpdates = new AtomicInteger();

    @Override
    public void onSyncStatusChanged(SyncBannerState state, String message) {
      states.add(state);
    }

    @Override
    public void onDataUpdated() {
      dataUpdates.incrementAndGet();
    }
  }

  private static final class FakeGateway implements DesktopSyncSupport.SyncGateway {
    final AtomicInteger syncCalls = new AtomicInteger();
    final AtomicBoolean cancelCalled = new AtomicBoolean();
    volatile AuthException connectError;
    volatile AuthException shareError;
    volatile SchemaVersionException joinError;
    volatile CountDownLatch syncBlocker;
    volatile CountDownLatch connectBlocker;
    volatile Runnable onSyncEnter;
    volatile Runnable afterSync;

    @Override
    public boolean isOAuthConfigured() {
      return true;
    }

    @Override
    public void connectInteractive() throws AuthException {
      awaitLatch(connectBlocker);
      if (connectError != null) {
        throw connectError;
      }
    }

    @Override
    public void cancelInteractive() {
      cancelCalled.set(true);
    }

    @Override
    public void disconnect() throws IOException {}

    @Override
    public SyncResult syncNow() throws AuthException, SyncException, SchemaVersionException {
      if (onSyncEnter != null) {
        onSyncEnter.run();
      }
      awaitLatch(syncBlocker);
      int count = syncCalls.incrementAndGet();
      if (afterSync != null) {
        afterSync.run();
      }
      return new SyncResult(true, T0, count, 0, count > 1);
    }

    @Override
    public ShareProjectResult shareProject(String projectId, String collaboratorEmail)
        throws AuthException, SyncException, SchemaVersionException {
      if (shareError != null) {
        throw shareError;
      }
      return new ShareProjectResult(
          new Project(projectId, "Team", "folder-s", T0, false), "folder-s", "url");
    }

    @Override
    public Project joinSharedProject(String folderLinkOrId)
        throws AuthException, SyncException, SchemaVersionException {
      if (joinError != null) {
        throw joinError;
      }
      return new Project("joined-1", "Joined", folderLinkOrId, T0, false);
    }

    private static void awaitLatch(CountDownLatch latch) {
      if (latch != null) {
        try {
          latch.await(WAIT_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException ex) {
          Thread.currentThread().interrupt();
        }
      }
    }
  }
}
