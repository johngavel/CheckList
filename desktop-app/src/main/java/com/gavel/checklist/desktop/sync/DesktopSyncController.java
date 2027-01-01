/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.sync;

import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.sync.ShareProjectResult;
import com.gavel.checklist.core.sync.SyncResult;
import com.gavel.checklist.desktop.sync.DesktopSyncSupport.BackgroundTask;
import com.gavel.checklist.desktop.sync.DesktopSyncSupport.BannerStatus;
import com.gavel.checklist.desktop.sync.DesktopSyncSupport.SyncGateway;
import com.gavel.checklist.desktop.sync.DesktopSyncSupport.TaskCallbacks;
import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.SwingWorker;
import javax.swing.Timer;

/** Coordinates background Drive sync workers, debouncing, periodic checks, and midnight ticks. */
public final class DesktopSyncController {

  private static final Logger LOGGER = Logger.getLogger(DesktopSyncController.class.getName());
  private static final int DEBOUNCE_DELAY_MS = 6_000;
  private static final int PERIODIC_INTERVAL_MS = 300_000;
  private static final int MIDNIGHT_SAFETY_BUFFER_MS = 1_500;
  private static final long SHUTDOWN_WAIT_MS = 2_500L;

  private final LocalRepository repository;
  private final ChecklistService service;
  private final SyncGateway gateway;
  private final List<SyncStatusListener> statusListeners = new CopyOnWriteArrayList<>();
  private final Set<SwingWorker<?, ?>> activeWorkers = ConcurrentHashMap.newKeySet();
  private final Timer debounceTimer;
  private final Timer periodicTimer;
  private final DesktopSyncWorkers.WorkerHost workerHost = new ControllerWorkerHost();
  private final AtomicLong syncEpoch = new AtomicLong();
  private volatile Timer midnightTimer;
  private volatile SwingWorker<?, ?> activeSyncWorker;
  private volatile boolean syncInFlight;
  private volatile boolean followUpSyncPending;
  private volatile boolean shuttingDown;
  private volatile Boolean cachedSyncEnabled;
  private volatile SyncStatusListener.SyncBannerState lastBannerState =
      SyncStatusListener.SyncBannerState.LOCAL_ONLY;

  public DesktopSyncController(
      LocalRepository repository,
      ChecklistService service,
      DesktopOAuthTokenProvider tokenProvider,
      SyncStatusListener listener) {
    this(
        repository,
        service,
        DesktopSyncSupport.createDefaultGateway(repository, tokenProvider),
        listener);
  }

  DesktopSyncController(
      LocalRepository repository,
      ChecklistService service,
      SyncGateway gateway,
      SyncStatusListener listener) {
    this.repository = Objects.requireNonNull(repository, "repository must not be null");
    this.service = Objects.requireNonNull(service, "service must not be null");
    this.gateway = Objects.requireNonNull(gateway, "gateway must not be null");
    this.statusListeners.add(Objects.requireNonNull(listener, "listener must not be null"));
    this.debounceTimer = new Timer(DEBOUNCE_DELAY_MS, ignored -> triggerSyncNow());
    this.debounceTimer.setRepeats(false);
    this.periodicTimer = new Timer(PERIODIC_INTERVAL_MS, ignored -> triggerSyncIfEnabled());
    this.periodicTimer.setRepeats(true);
  }

  /** Registers an auxiliary observer receiving sync state and data-refresh notifications. */
  public void addStatusListener(SyncStatusListener extraListener) {
    if (extraListener != null && !statusListeners.contains(extraListener)) {
      statusListeners.add(extraListener);
    }
  }

  /** Removes a previously registered auxiliary observer. */
  public void removeStatusListener(SyncStatusListener extraListener) {
    statusListeners.remove(extraListener);
  }

  /** Starts periodic/midnight timers and triggers initial launch sync if enabled. */
  public void start() {
    periodicTimer.start();
    scheduleNextMidnightTimer();
    try {
      SyncState state = repository.loadSyncState();
      cachedSyncEnabled = state.syncEnabled();
      if (state.syncEnabled()) {
        triggerSyncNow();
      } else {
        notifyStatus(SyncStatusListener.SyncBannerState.LOCAL_ONLY, "Local-only");
      }
    } catch (IOException ex) {
      LOGGER.log(Level.WARNING, "Failed to read initial sync state", ex);
      notifyStatus(SyncStatusListener.SyncBannerState.LOCAL_ONLY, "Local-only");
    }
  }

  /** Returns {@code true} if sync is enabled but requires Drive OAuth re-authentication. */
  public boolean needsReauthentication() {
    return isSyncEnabled()
        && (!gateway.hasStoredCredential()
            || lastBannerState == SyncStatusListener.SyncBannerState.AUTH_REQUIRED);
  }

  /** Best-effort owner-leave notification followed by local shared project removal. */
  public void leaveSharedProject(String projectId) throws IOException {
    if (isSyncEnabled()) {
      gateway.notifyOwnerLeavingSharedProject(projectId);
    }
    service.leaveSharedProject(projectId);
  }

  /** Returns {@code true} if OAuth client credentials exist. */
  public boolean isOAuthConfigured() {
    return gateway.isOAuthConfigured();
  }

  /** Returns {@code true} if Google Drive sync is currently enabled. */
  public boolean isSyncEnabled() {
    Boolean cached = cachedSyncEnabled;
    if (cached != null) {
      return cached;
    }
    try {
      boolean enabled = repository.loadSyncState().syncEnabled();
      cachedSyncEnabled = enabled;
      return enabled;
    } catch (IOException ex) {
      return false;
    }
  }

  /** Returns the current persisted {@link SyncState}. */
  public SyncState currentSyncState() throws IOException {
    SyncState state = repository.loadSyncState();
    cachedSyncEnabled = state.syncEnabled();
    return state;
  }

  /** Schedules a 6-second debounced sync if Drive sync is enabled. */
  public void scheduleDebouncedSync() {
    if (!shuttingDown && isSyncEnabled()) {
      debounceTimer.restart();
    }
  }

  /** Triggers an asynchronous background sync if Drive sync is enabled. */
  public void triggerSyncIfEnabled() {
    if (!shuttingDown && isSyncEnabled()) {
      triggerSyncNow();
    }
  }

  /** Runs a manual or triggered Drive sync off the Swing EDT with single-flight coalescing. */
  public void triggerSyncNow() {
    debounceTimer.stop();
    if (shuttingDown) {
      return;
    }
    if (!isSyncEnabled()) {
      notifyStatus(SyncStatusListener.SyncBannerState.LOCAL_ONLY, "Local-only");
      return;
    }
    if (syncInFlight) {
      followUpSyncPending = true;
      return;
    }
    long startedEpoch = syncEpoch.get();
    syncInFlight = true;
    followUpSyncPending = false;
    notifyStatus(SyncStatusListener.SyncBannerState.SYNCING, "Syncing...");
    SwingWorker<SyncResult, Void> worker = DesktopSyncWorkers.syncWorker(workerHost, startedEpoch);
    activeSyncWorker = worker;
    activeWorkers.add(worker);
    worker.execute();
  }

  /** Connects Google Drive via loopback OAuth on a background worker and runs initial sync. */
  public void connectDrive(Runnable onComplete, Consumer<String> onError) {
    long startedEpoch = syncEpoch.get();
    runBackground(
        "Connecting Google Drive...",
        startedEpoch,
        new BackgroundTask<>(
            () -> performConnect(startedEpoch),
            "Google Drive connect failed",
            SyncStatusListener.SyncBannerState.LOCAL_ONLY,
            "Local-only"),
        new TaskCallbacks<>(
            false,
            ignored -> {
              if (onComplete != null) {
                onComplete.run();
              }
              triggerSyncNow();
            },
            onError));
  }

  private Void performConnect(long startedEpoch) throws Exception {
    gateway.connectInteractive();
    if (!shuttingDown && syncEpoch.get() == startedEpoch) {
      DesktopSyncSupport.persistSyncEnabled(repository, true);
      cachedSyncEnabled = true;
    }
    return null;
  }

  public void cancelPendingConnect() {
    gateway.cancelInteractive();
  }

  /** Shares {@code projectId} via Google Drive in the background and syncs immediately. */
  public void shareProject(
      String projectId,
      String collaboratorEmail,
      Consumer<ShareProjectResult> onSuccess,
      Consumer<String> onError) {
    runBackground(
        "Sharing project...",
        syncEpoch.get(),
        new BackgroundTask<>(
            () -> gateway.shareProject(projectId, collaboratorEmail),
            "Failed to share project",
            SyncStatusListener.SyncBannerState.OFFLINE,
            "Sync error — see dialog"),
        new TaskCallbacks<>(true, onSuccess, onError));
  }

  /** Joins a shared Google Drive project in the background and syncs immediately. */
  public void joinSharedProject(
      String folderLinkOrId, Consumer<Project> onSuccess, Consumer<String> onError) {
    runBackground(
        "Joining shared project...",
        syncEpoch.get(),
        new BackgroundTask<>(
            () -> gateway.joinSharedProject(folderLinkOrId),
            "Failed to join shared project",
            SyncStatusListener.SyncBannerState.OFFLINE,
            "Sync error — see dialog"),
        new TaskCallbacks<>(true, onSuccess, onError));
  }

  private <T> void runBackground(
      String status, long startedEpoch, BackgroundTask<T> task, TaskCallbacks<T> callbacks) {
    if (shuttingDown) {
      return;
    }
    notifyStatus(SyncStatusListener.SyncBannerState.SYNCING, status);
    SwingWorker<T, Void> worker =
        DesktopSyncWorkers.backgroundWorker(workerHost, task, callbacks, startedEpoch);
    activeWorkers.add(worker);
    worker.execute();
  }

  /** Disconnects Drive sync locally and clears cached OAuth tokens. */
  public void disconnectDrive() throws IOException {
    syncEpoch.incrementAndGet();
    debounceTimer.stop();
    followUpSyncPending = false;
    gateway.cancelInteractive();
    gateway.disconnect();
    DesktopSyncSupport.persistSyncEnabled(repository, false);
    cachedSyncEnabled = false;
    notifyStatus(SyncStatusListener.SyncBannerState.LOCAL_ONLY, "Local-only");
  }

  /** Stops background timers, cancels pending OAuth, and waits up to 2.5s for exit flush. */
  public void shutdown() {
    shuttingDown = true;
    syncEpoch.incrementAndGet();
    boolean hadPendingWork =
        DesktopSyncSupport.stopTimersAndCapturePending(
            followUpSyncPending, debounceTimer, periodicTimer, midnightTimer);
    followUpSyncPending = false;
    gateway.cancelInteractive();
    long deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(SHUTDOWN_WAIT_MS);
    boolean workersIdle = DesktopSyncSupport.awaitActiveWorkers(activeWorkers, deadlineNanos);
    syncInFlight = !workersIdle;
    if (hadPendingWork && workersIdle && isSyncEnabled()) {
      DesktopSyncSupport.flushBoundedSyncOnExit(gateway, deadlineNanos);
    }
  }

  private void scheduleNextMidnightTimer() {
    if (shuttingDown) {
      return;
    }
    if (midnightTimer != null) {
      midnightTimer.stop();
    }
    int delayMs = DesktopSyncSupport.millisUntilNextMidnight(MIDNIGHT_SAFETY_BUFFER_MS);
    midnightTimer = new Timer(delayMs, ignored -> handleMidnightRollover());
    midnightTimer.setRepeats(false);
    midnightTimer.start();
  }

  private void handleMidnightRollover() {
    DesktopSyncSupport.runMidnightRollover(service, statusListeners, shuttingDown);
    if (!shuttingDown) {
      triggerSyncIfEnabled();
      scheduleNextMidnightTimer();
    }
  }

  void triggerMidnightRolloverForTest() {
    handleMidnightRollover();
  }

  private void notifyStatus(SyncStatusListener.SyncBannerState state, String message) {
    lastBannerState = state;
    if (!shuttingDown) {
      DesktopSyncSupport.dispatchStatus(statusListeners, state, message);
    }
  }

  private final class ControllerWorkerHost implements DesktopSyncWorkers.WorkerHost {
    @Override
    public SyncGateway gateway() {
      return gateway;
    }

    @Override
    public boolean isShuttingDown() {
      return shuttingDown;
    }

    @Override
    public boolean isEpochActive(long workerEpoch, boolean requireEnabled) {
      return syncEpoch.get() == workerEpoch && (!requireEnabled || isSyncEnabled());
    }

    @Override
    public void onWorkerDone(SwingWorker<?, ?> worker, boolean isSyncWorker) {
      activeWorkers.remove(worker);
      if (isSyncWorker && worker == activeSyncWorker) {
        activeSyncWorker = null;
        syncInFlight = false;
      }
    }

    @Override
    public void finishSyncSuccess(SyncResult result) {
      cachedSyncEnabled = result.syncEnabled();
      if (!result.syncEnabled()) {
        notifyStatus(SyncStatusListener.SyncBannerState.LOCAL_ONLY, "Local-only");
        return;
      }
      notifyStatus(
          SyncStatusListener.SyncBannerState.SYNCED, DesktopSyncSupport.formatSyncedBanner(result));
      notifyDataUpdated();
    }

    @Override
    public void finishSyncFailure(BannerStatus banner) {
      if (isSyncEnabled()) {
        notifyStatus(banner.state(), banner.message());
      }
    }

    @Override
    public void continueFollowUpIfPending() {
      if (!shuttingDown && followUpSyncPending && isSyncEnabled()) {
        followUpSyncPending = false;
        triggerSyncNow();
      }
    }

    @Override
    public void notifyStatus(SyncStatusListener.SyncBannerState state, String message) {
      DesktopSyncController.this.notifyStatus(state, message);
    }

    @Override
    public void notifyDataUpdated() {
      if (!shuttingDown) {
        DesktopSyncSupport.dispatchDataUpdated(statusListeners);
      }
    }
  }
}
