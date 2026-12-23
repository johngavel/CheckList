/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.sync;

import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SchemaVersionException;
import com.gavel.checklist.core.sync.AuthException;
import com.gavel.checklist.core.sync.DriveHttpClient;
import com.gavel.checklist.core.sync.DriveSyncEngine;
import com.gavel.checklist.core.sync.ShareProjectResult;
import com.gavel.checklist.core.sync.SyncException;
import com.gavel.checklist.core.sync.SyncResult;
import com.gavel.checklist.desktop.ui.DateFormats;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;

/**
 * Coordinates background Drive sync workers, edit debouncing, periodic checks, and midnight ticks.
 */
public final class DesktopSyncController {

  private static final Logger LOGGER = Logger.getLogger(DesktopSyncController.class.getName());
  private static final int DEBOUNCE_DELAY_MS = 6_000;
  private static final int PERIODIC_INTERVAL_MS = 300_000;
  private static final int MIDNIGHT_SAFETY_BUFFER_MS = 1_500;
  private static final long SHUTDOWN_WAIT_MS = 2_500L;

  private final LocalRepository repository;
  private final ChecklistService service;
  private final DesktopOAuthTokenProvider tokenProvider;
  private final DriveSyncEngine syncEngine;
  private final SyncStatusListener listener;
  private final Timer debounceTimer;
  private final Timer periodicTimer;
  private Timer midnightTimer;
  private volatile boolean syncInFlight;
  private volatile SyncWorker activeSyncWorker;

  public DesktopSyncController(
      LocalRepository repository,
      ChecklistService service,
      DesktopOAuthTokenProvider tokenProvider,
      SyncStatusListener listener) {
    this.repository = Objects.requireNonNull(repository, "repository must not be null");
    this.service = Objects.requireNonNull(service, "service must not be null");
    this.tokenProvider = Objects.requireNonNull(tokenProvider, "tokenProvider must not be null");
    this.listener = Objects.requireNonNull(listener, "listener must not be null");
    this.syncEngine = new DriveSyncEngine(repository, new DriveHttpClient(tokenProvider));
    this.debounceTimer = new Timer(DEBOUNCE_DELAY_MS, ignored -> triggerSyncNow());
    this.debounceTimer.setRepeats(false);
    this.periodicTimer = new Timer(PERIODIC_INTERVAL_MS, ignored -> triggerSyncIfEnabled());
    this.periodicTimer.setRepeats(true);
  }

  /** Starts periodic/midnight timers and triggers initial launch sync if enabled. */
  public void start() {
    periodicTimer.start();
    scheduleNextMidnightTimer();
    try {
      SyncState state = repository.loadSyncState();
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

  /** Returns {@code true} if OAuth client credentials exist. */
  public boolean isOAuthConfigured() {
    return tokenProvider.isConfigured();
  }

  /** Returns {@code true} if Google Drive sync is currently enabled. */
  public boolean isSyncEnabled() {
    try {
      return repository.loadSyncState().syncEnabled();
    } catch (IOException ex) {
      return false;
    }
  }

  /** Returns the current persisted {@link SyncState}. */
  public SyncState currentSyncState() throws IOException {
    return repository.loadSyncState();
  }

  /** Schedules a 6-second debounced sync if Drive sync is enabled. */
  public void scheduleDebouncedSync() {
    if (isSyncEnabled()) {
      debounceTimer.restart();
    }
  }

  /** Triggers an asynchronous background sync if Drive sync is enabled. */
  public void triggerSyncIfEnabled() {
    if (isSyncEnabled()) {
      triggerSyncNow();
    }
  }

  /** Runs a manual or triggered Drive sync off the Swing EDT. */
  public void triggerSyncNow() {
    if (!isSyncEnabled()) {
      notifyStatus(SyncStatusListener.SyncBannerState.LOCAL_ONLY, "Local-only");
      return;
    }
    if (syncInFlight) {
      return;
    }
    syncInFlight = true;
    notifyStatus(SyncStatusListener.SyncBannerState.SYNCING, "Syncing...");
    SyncWorker worker = new SyncWorker();
    activeSyncWorker = worker;
    worker.execute();
  }

  /** Connects Google Drive via loopback OAuth on a background worker and runs initial sync. */
  public void connectDrive(Runnable onComplete, java.util.function.Consumer<String> onError) {
    notifyStatus(SyncStatusListener.SyncBannerState.SYNCING, "Connecting Google Drive...");
    new ConnectWorker(onComplete, onError).execute();
  }

  /** Shares {@code projectId} via Google Drive in the background and syncs immediately. */
  public void shareProject(
      String projectId,
      String collaboratorEmail,
      java.util.function.Consumer<ShareProjectResult> onSuccess,
      java.util.function.Consumer<String> onError) {
    notifyStatus(SyncStatusListener.SyncBannerState.SYNCING, "Sharing project...");
    new BackgroundTaskWorker<>(
            () -> syncEngine.shareProject(projectId, collaboratorEmail),
            "Failed to share project",
            onSuccess,
            onError)
        .execute();
  }

  /** Joins a shared Google Drive project in the background and syncs immediately. */
  public void joinSharedProject(
      String folderLinkOrId,
      java.util.function.Consumer<Project> onSuccess,
      java.util.function.Consumer<String> onError) {
    notifyStatus(SyncStatusListener.SyncBannerState.SYNCING, "Joining shared project...");
    new BackgroundTaskWorker<>(
            () -> syncEngine.joinSharedProject(folderLinkOrId),
            "Failed to join shared project",
            onSuccess,
            onError)
        .execute();
  }

  /** Disconnects Drive sync locally and clears cached OAuth tokens. */
  public void disconnectDrive() throws IOException {
    debounceTimer.stop();
    tokenProvider.disconnect();
    SyncState existing = repository.loadSyncState();
    repository.saveSyncState(
        new SyncState(
            false, existing.driveFolderId(), existing.lastSyncAt(), existing.sharedLastSyncAt()));
    notifyStatus(SyncStatusListener.SyncBannerState.LOCAL_ONLY, "Local-only");
  }

  /** Stops background timers and flushes any pending or in-flight sync before exit. */
  public void shutdown() {
    boolean hadPendingDebounce = debounceTimer.isRunning();
    debounceTimer.stop();
    periodicTimer.stop();
    if (midnightTimer != null) {
      midnightTimer.stop();
    }
    awaitInFlightWorker();
    if (hadPendingDebounce && isSyncEnabled() && !syncInFlight) {
      try {
        syncEngine.syncNow();
      } catch (AuthException | SyncException | SchemaVersionException ex) {
        LOGGER.log(Level.INFO, "Shutdown sync did not complete; local changes saved", ex);
      }
    }
  }

  private void awaitInFlightWorker() {
    SyncWorker worker = activeSyncWorker;
    if (worker == null || worker.isDone()) {
      return;
    }
    try {
      worker.get(SHUTDOWN_WAIT_MS, TimeUnit.MILLISECONDS);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
    } catch (ExecutionException | TimeoutException ex) {
      LOGGER.log(Level.INFO, "In-flight sync did not complete before exit", ex);
    }
  }

  private void scheduleNextMidnightTimer() {
    if (midnightTimer != null) {
      midnightTimer.stop();
    }
    LocalDateTime now = LocalDateTime.now();
    LocalDateTime nextMidnight = now.toLocalDate().plusDays(1).atTime(LocalTime.MIDNIGHT);
    long delayMs = ChronoUnit.MILLIS.between(now, nextMidnight) + MIDNIGHT_SAFETY_BUFFER_MS;
    int clampedDelay =
        (int) Math.min(Integer.MAX_VALUE, Math.max(MIDNIGHT_SAFETY_BUFFER_MS, delayMs));
    midnightTimer = new Timer(clampedDelay, ignored -> handleMidnightRollover());
    midnightTimer.setRepeats(false);
    midnightTimer.start();
  }

  private void handleMidnightRollover() {
    try {
      service.generateDueRecurringTasks();
    } catch (IOException ex) {
      LOGGER.log(Level.WARNING, "Midnight recurring task evaluation failed", ex);
    }
    listener.onDataUpdated();
    triggerSyncIfEnabled();
    scheduleNextMidnightTimer();
  }

  private void notifyStatus(SyncStatusListener.SyncBannerState state, String message) {
    Runnable update = () -> listener.onSyncStatusChanged(state, message);
    if (SwingUtilities.isEventDispatchThread()) {
      update.run();
    } else {
      SwingUtilities.invokeLater(update);
    }
  }

  private final class SyncWorker extends SwingWorker<SyncResult, Void> {

    @Override
    protected SyncResult doInBackground() throws Exception {
      return syncEngine.syncNow();
    }

    @Override
    protected void done() {
      syncInFlight = false;
      activeSyncWorker = null;
      try {
        SyncResult result = get();
        if (!result.syncEnabled()) {
          notifyStatus(SyncStatusListener.SyncBannerState.LOCAL_ONLY, "Local-only");
          return;
        }
        Instant at = result.syncedAt() == null ? Instant.now() : result.syncedAt();
        String timeText = DateFormats.formatLocalTime(at, ZoneId.systemDefault());
        notifyStatus(SyncStatusListener.SyncBannerState.SYNCED, "Synced at " + timeText);
        listener.onDataUpdated();
      } catch (InterruptedException ex) {
        Thread.currentThread().interrupt();
      } catch (ExecutionException ex) {
        handleSyncFailure(ex.getCause());
      }
    }

    private void handleSyncFailure(Throwable cause) {
      LOGGER.log(Level.WARNING, "Background sync failed", cause);
      if (cause instanceof AuthException) {
        notifyStatus(
            SyncStatusListener.SyncBannerState.AUTH_REQUIRED, "Sign-in expired — check Settings");
      } else if (cause instanceof SchemaVersionException) {
        notifyStatus(
            SyncStatusListener.SyncBannerState.SCHEMA_UPGRADE_REQUIRED,
            "Update app required for remote schema");
      } else {
        notifyStatus(SyncStatusListener.SyncBannerState.OFFLINE, "Offline — saved locally");
      }
    }
  }

  private final class ConnectWorker extends SwingWorker<Void, Void> {

    private final Runnable onComplete;
    private final java.util.function.Consumer<String> onError;

    ConnectWorker(Runnable onComplete, java.util.function.Consumer<String> onError) {
      this.onComplete = onComplete;
      this.onError = onError;
    }

    @Override
    protected Void doInBackground() throws Exception {
      tokenProvider.connectInteractive();
      SyncState current = repository.loadSyncState();
      repository.saveSyncState(
          new SyncState(
              true, current.driveFolderId(), current.lastSyncAt(), current.sharedLastSyncAt()));
      return null;
    }

    @Override
    protected void done() {
      try {
        get();
        if (onComplete != null) {
          onComplete.run();
        }
        triggerSyncNow();
      } catch (InterruptedException ex) {
        Thread.currentThread().interrupt();
      } catch (ExecutionException ex) {
        Throwable cause = ex.getCause() == null ? ex : ex.getCause();
        LOGGER.log(Level.WARNING, "Google Drive connect failed", cause);
        notifyStatus(SyncStatusListener.SyncBannerState.LOCAL_ONLY, "Local-only");
        if (onError != null) {
          onError.accept(cause.getMessage());
        }
      }
    }
  }

  private final class BackgroundTaskWorker<T> extends SwingWorker<T, Void> {

    private final java.util.concurrent.Callable<T> task;
    private final String errorPrefix;
    private final java.util.function.Consumer<T> onSuccess;
    private final java.util.function.Consumer<String> onError;

    BackgroundTaskWorker(
        java.util.concurrent.Callable<T> task,
        String errorPrefix,
        java.util.function.Consumer<T> onSuccess,
        java.util.function.Consumer<String> onError) {
      this.task = task;
      this.errorPrefix = errorPrefix;
      this.onSuccess = onSuccess;
      this.onError = onError;
    }

    @Override
    protected T doInBackground() throws Exception {
      return task.call();
    }

    @Override
    protected void done() {
      try {
        T result = get();
        String timeText = DateFormats.formatLocalTime(Instant.now(), ZoneId.systemDefault());
        notifyStatus(SyncStatusListener.SyncBannerState.SYNCED, "Synced at " + timeText);
        listener.onDataUpdated();
        if (onSuccess != null) {
          onSuccess.accept(result);
        }
      } catch (InterruptedException ex) {
        Thread.currentThread().interrupt();
      } catch (ExecutionException ex) {
        Throwable cause = ex.getCause() == null ? ex : ex.getCause();
        LOGGER.log(Level.WARNING, errorPrefix, cause);
        notifyStatus(SyncStatusListener.SyncBannerState.OFFLINE, "Sync error — see dialog");
        if (onError != null) {
          onError.accept(cause.getMessage());
        }
      }
    }
  }
}
