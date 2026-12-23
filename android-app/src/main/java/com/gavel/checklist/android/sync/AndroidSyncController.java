/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.sync;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import com.gavel.checklist.android.sync.SyncStatusListener.SyncBannerState;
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
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Coordinates background Drive sync, edit debouncing, periodic ticks, and midnight rollover. */
public final class AndroidSyncController {

  private static final Logger LOGGER = Logger.getLogger(AndroidSyncController.class.getName());
  private static final String PERIODIC_WORK_NAME = "checklist-drive-sync";
  private static final String IMMEDIATE_WORK_NAME = "checklist-drive-sync-now";
  private static final long DEBOUNCE_DELAY_MS = 6_000L;
  private static final long PERIODIC_FOREGROUND_MS = 300_000L;
  private static final long WORK_INTERVAL_MINUTES = 15L;
  private static final long MIDNIGHT_BUFFER_MS = 1_500L;
  private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

  private final Context appContext;
  private final LocalRepository repository;
  private final ChecklistService service;
  private final AndroidOAuthTokenProvider tokenProvider;
  private final DriveSyncEngine syncEngine;
  private final Handler mainHandler = new Handler(Looper.getMainLooper());
  private final ExecutorService executor = Executors.newSingleThreadExecutor();
  private SyncStatusListener listener;
  private volatile boolean foregrounded;
  private volatile boolean pendingDebouncedSync;
  private volatile SyncBannerState currentState = SyncBannerState.LOCAL_ONLY;
  private volatile String currentMessage = "Local-only";

  private final Runnable debouncedSyncTask = this::triggerSyncNow;
  private final Runnable periodicForegroundTask =
      new Runnable() {
        @Override
        public void run() {
          if (foregrounded) {
            triggerSyncIfEnabled();
            mainHandler.postDelayed(this, PERIODIC_FOREGROUND_MS);
          }
        }
      };
  private final Runnable midnightRolloverTask = this::handleMidnightTick;

  public AndroidSyncController(
      Context context,
      LocalRepository repository,
      ChecklistService service,
      AndroidOAuthTokenProvider tokenProvider) {
    this.appContext = context.getApplicationContext();
    this.repository = Objects.requireNonNull(repository, "repository must not be null");
    this.service = Objects.requireNonNull(service, "service must not be null");
    this.tokenProvider = Objects.requireNonNull(tokenProvider, "tokenProvider must not be null");
    this.syncEngine = new DriveSyncEngine(repository, new DriveHttpClient(tokenProvider));
  }

  public void setListener(SyncStatusListener listener) {
    this.listener = listener;
    if (listener != null) {
      listener.onSyncStatusChanged(currentState, currentMessage);
    }
  }

  public void onForegroundStart() {
    foregrounded = true;
    scheduleNextMidnightTick();
    mainHandler.removeCallbacks(periodicForegroundTask);
    mainHandler.postDelayed(periodicForegroundTask, PERIODIC_FOREGROUND_MS);
    if (isSyncEnabled()) {
      ensurePeriodicWorkScheduled();
      triggerSyncNow();
    } else {
      publishStatus(SyncBannerState.LOCAL_ONLY, "Local-only");
    }
  }

  public void onForegroundStop() {
    foregrounded = false;
    mainHandler.removeCallbacks(periodicForegroundTask);
    mainHandler.removeCallbacks(midnightRolloverTask);
    if (pendingDebouncedSync && isSyncEnabled()) {
      pendingDebouncedSync = false;
      mainHandler.removeCallbacks(debouncedSyncTask);
      enqueueImmediateOneTimeSync();
    }
  }

  public boolean isSyncEnabled() {
    try {
      return repository.loadSyncState().syncEnabled();
    } catch (IOException ex) {
      return false;
    }
  }

  public SyncState currentSyncState() throws IOException {
    return repository.loadSyncState();
  }

  public void scheduleDebouncedSync() {
    if (isSyncEnabled()) {
      pendingDebouncedSync = true;
      mainHandler.removeCallbacks(debouncedSyncTask);
      mainHandler.postDelayed(debouncedSyncTask, DEBOUNCE_DELAY_MS);
    }
  }

  public void triggerSyncIfEnabled() {
    if (isSyncEnabled()) {
      triggerSyncNow();
    }
  }

  public void triggerSyncNow() {
    pendingDebouncedSync = false;
    mainHandler.removeCallbacks(debouncedSyncTask);
    if (!isSyncEnabled()) {
      publishStatus(SyncBannerState.LOCAL_ONLY, "Local-only");
      return;
    }
    publishStatus(SyncBannerState.SYNCING, "Syncing...");
    executor.execute(
        () -> {
          try {
            SyncResult result = syncEngine.syncNow();
            service.generateDueRecurringTasks();
            publishStatus(SyncBannerState.SYNCED, formatSyncedLabel(result.syncedAt()));
            notifyDataUpdated();
          } catch (AuthException ex) {
            LOGGER.log(Level.WARNING, "Drive authentication required", ex);
            publishStatus(SyncBannerState.AUTH_REQUIRED, "Auth Required — reconnect in Settings");
          } catch (SchemaVersionException ex) {
            LOGGER.log(Level.SEVERE, "Remote schema version mismatch", ex);
            publishStatus(SyncBannerState.SCHEMA_UPGRADE_REQUIRED, "Update app required");
          } catch (SyncException | IOException ex) {
            LOGGER.log(Level.WARNING, "Sync failed; keeping local changes", ex);
            publishStatus(SyncBannerState.OFFLINE, "Offline — saved locally");
          }
        });
  }

  public boolean enableDriveSync() {
    try {
      SyncState existing = repository.loadSyncState();
      repository.saveSyncState(
          new SyncState(true, existing.driveFolderId(), existing.lastSyncAt()));
      ensurePeriodicWorkScheduled();
      triggerSyncNow();
      return true;
    } catch (IOException ex) {
      LOGGER.log(Level.WARNING, "Failed to persist enabled sync state", ex);
      return false;
    }
  }

  public void disableDriveSync() {
    pendingDebouncedSync = false;
    mainHandler.removeCallbacks(debouncedSyncTask);
    try {
      SyncState existing = repository.loadSyncState();
      repository.saveSyncState(
          new SyncState(
              false, existing.driveFolderId(), existing.lastSyncAt(), existing.sharedLastSyncAt()));
    } catch (IOException ex) {
      LOGGER.log(Level.WARNING, "Failed to disable sync state cleanly", ex);
    }
    cancelScheduledWork();
    tokenProvider.disconnect(() -> publishStatus(SyncBannerState.LOCAL_ONLY, "Local-only"));
  }

  public void shareProject(
      String projectId,
      String collaboratorEmail,
      java.util.function.Consumer<ShareProjectResult> onSuccess,
      java.util.function.Consumer<String> onError) {
    publishStatus(SyncBannerState.SYNCING, "Sharing project...");
    runSharedAction(
        () -> syncEngine.shareProject(projectId, collaboratorEmail),
        "Failed to share project",
        onSuccess,
        onError);
  }

  public void joinSharedProject(
      String folderLinkOrId,
      java.util.function.Consumer<Project> onSuccess,
      java.util.function.Consumer<String> onError) {
    publishStatus(SyncBannerState.SYNCING, "Joining shared project...");
    runSharedAction(
        () -> syncEngine.joinSharedProject(folderLinkOrId),
        "Failed to join shared project",
        onSuccess,
        onError);
  }

  private <T> void runSharedAction(
      java.util.concurrent.Callable<T> action,
      String errorPrefix,
      java.util.function.Consumer<T> onSuccess,
      java.util.function.Consumer<String> onError) {
    executor.execute(
        () -> {
          try {
            T result = action.call();
            service.generateDueRecurringTasks();
            publishStatus(SyncBannerState.SYNCED, formatSyncedLabel(Instant.now()));
            notifyDataUpdated();
            if (onSuccess != null) {
              mainHandler.post(() -> onSuccess.accept(result));
            }
          } catch (Exception ex) {
            LOGGER.log(Level.WARNING, errorPrefix, ex);
            publishStatus(SyncBannerState.OFFLINE, "Sync error — see dialog");
            if (onError != null) {
              String msg = ex.getMessage() == null ? errorPrefix : ex.getMessage();
              mainHandler.post(() -> onError.accept(msg));
            }
          }
        });
  }

  boolean runBlockingSyncForWorker() {
    if (!isSyncEnabled()) {
      return true;
    }
    try {
      syncEngine.syncNow();
      service.generateDueRecurringTasks();
      return true;
    } catch (AuthException | SchemaVersionException ex) {
      LOGGER.log(Level.WARNING, "Background worker sync halted", ex);
      return true;
    } catch (SyncException | IOException ex) {
      LOGGER.log(Level.WARNING, "Background worker sync failed; will retry", ex);
      return false;
    }
  }

  private void ensurePeriodicWorkScheduled() {
    try {
      PeriodicWorkRequest request =
          new PeriodicWorkRequest.Builder(
                  DriveSyncWorker.class, WORK_INTERVAL_MINUTES, TimeUnit.MINUTES)
              .setConstraints(networkConstraints())
              .build();
      WorkManager.getInstance(appContext)
          .enqueueUniquePeriodicWork(PERIODIC_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request);
    } catch (IllegalStateException ex) {
      LOGGER.log(Level.FINE, "WorkManager unavailable in test context", ex);
    }
  }

  private void enqueueImmediateOneTimeSync() {
    try {
      OneTimeWorkRequest request =
          new OneTimeWorkRequest.Builder(DriveSyncWorker.class)
              .setConstraints(networkConstraints())
              .build();
      WorkManager.getInstance(appContext)
          .enqueueUniqueWork(IMMEDIATE_WORK_NAME, ExistingWorkPolicy.REPLACE, request);
    } catch (IllegalStateException ex) {
      LOGGER.log(Level.FINE, "WorkManager unavailable in test context", ex);
    }
  }

  private static Constraints networkConstraints() {
    return new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
  }

  private void cancelScheduledWork() {
    try {
      WorkManager manager = WorkManager.getInstance(appContext);
      manager.cancelUniqueWork(PERIODIC_WORK_NAME);
      manager.cancelUniqueWork(IMMEDIATE_WORK_NAME);
    } catch (IllegalStateException ex) {
      LOGGER.log(Level.FINE, "WorkManager unavailable in test context", ex);
    }
  }

  private void scheduleNextMidnightTick() {
    mainHandler.removeCallbacks(midnightRolloverTask);
    LocalDateTime now = LocalDateTime.now();
    LocalDateTime nextMidnight = now.toLocalDate().plusDays(1).atTime(LocalTime.MIDNIGHT);
    long delayMs =
        Math.max(
            MIDNIGHT_BUFFER_MS, ChronoUnit.MILLIS.between(now, nextMidnight) + MIDNIGHT_BUFFER_MS);
    mainHandler.postDelayed(midnightRolloverTask, delayMs);
  }

  private void handleMidnightTick() {
    executor.execute(
        () -> {
          try {
            service.generateDueRecurringTasks();
          } catch (IOException ex) {
            LOGGER.log(Level.WARNING, "Midnight recurring task generation failed", ex);
          }
          notifyDataUpdated();
          if (foregrounded) {
            triggerSyncIfEnabled();
            mainHandler.post(this::scheduleNextMidnightTick);
          }
        });
  }

  private void publishStatus(SyncBannerState state, String message) {
    currentState = state;
    currentMessage = message;
    mainHandler.post(
        () -> {
          if (listener != null) {
            listener.onSyncStatusChanged(state, message);
          }
        });
  }

  private void notifyDataUpdated() {
    mainHandler.post(
        () -> {
          if (listener != null) {
            listener.onDataUpdated();
          }
        });
  }

  private static String formatSyncedLabel(Instant syncedAt) {
    if (syncedAt == null) {
      return "Synced";
    }
    return "Synced at " + TIME_FORMAT.format(syncedAt.atZone(ZoneId.systemDefault()));
  }
}
