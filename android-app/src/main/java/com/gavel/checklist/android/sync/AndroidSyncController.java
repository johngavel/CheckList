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
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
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
  private final Object syncStateLock = new Object();
  private final Object engineLock = new Object();
  private SyncStatusListener listener;
  private volatile boolean foregrounded;
  private volatile boolean pendingDebouncedSync;
  private boolean foregroundSyncInFlight;
  private boolean workerSyncInFlight;
  private int sharedActionsInFlight;
  private boolean followUpSyncPending;
  private volatile AsyncShareJoinOutcome pendingShareJoinOutcome;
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
    this(
        context,
        repository,
        service,
        tokenProvider,
        new DriveSyncEngine(repository, new DriveHttpClient(tokenProvider)));
  }

  AndroidSyncController(
      Context context,
      LocalRepository repository,
      ChecklistService service,
      AndroidOAuthTokenProvider tokenProvider,
      DriveSyncEngine syncEngine) {
    this.appContext = context.getApplicationContext();
    this.repository = Objects.requireNonNull(repository, "repository must not be null");
    this.service = Objects.requireNonNull(service, "service must not be null");
    this.tokenProvider = Objects.requireNonNull(tokenProvider, "tokenProvider must not be null");
    this.syncEngine = Objects.requireNonNull(syncEngine, "syncEngine must not be null");
  }

  public void setListener(SyncStatusListener listener) {
    this.listener = listener;
    if (listener != null) {
      listener.onSyncStatusChanged(currentState, currentMessage);
    }
  }

  public void onForegroundStart() {
    onForegroundStart(true);
  }

  public void onForegroundStart(boolean syncIfEnabled) {
    foregrounded = true;
    scheduleNextMidnightTick();
    mainHandler.removeCallbacks(periodicForegroundTask);
    mainHandler.postDelayed(periodicForegroundTask, PERIODIC_FOREGROUND_MS);
    if (isSyncEnabled()) {
      ensurePeriodicWorkScheduled();
      if (syncIfEnabled) {
        triggerSyncNow();
      } else {
        publishStatus(currentState, currentMessage);
      }
    } else {
      publishStatus(SyncBannerState.LOCAL_ONLY, "Local-only");
      executor.execute(this::refreshLocalRecurringSafely);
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
    synchronized (syncStateLock) {
      if (foregroundSyncInFlight || workerSyncInFlight || sharedActionsInFlight > 0) {
        followUpSyncPending = true;
        return;
      }
      foregroundSyncInFlight = true;
      followUpSyncPending = false;
    }
    publishStatus(SyncBannerState.SYNCING, "Syncing...");
    executor.execute(this::runCoalescedSyncLoop);
  }

  private void runCoalescedSyncLoop() {
    try {
      while (true) {
        executeSingleForegroundSync();
        synchronized (syncStateLock) {
          if (!followUpSyncPending || !isSyncEnabled()) {
            followUpSyncPending = false;
            return;
          }
          followUpSyncPending = false;
        }
      }
    } finally {
      finishSyncSlot();
    }
  }

  private void executeSingleForegroundSync() {
    try {
      SyncResult result;
      synchronized (engineLock) {
        result = syncEngine.syncNow();
      }
      service.generateDueRecurringTasks();
      if (!isSyncEnabled() || !result.syncEnabled()) {
        publishStatus(SyncBannerState.LOCAL_ONLY, "Local-only");
      } else {
        publishStatus(SyncBannerState.SYNCED, formatSyncedLabel(result.syncedAt()));
      }
      notifyDataUpdated();
    } catch (AuthException ex) {
      handleSyncException(
          ex, SyncBannerState.AUTH_REQUIRED, "Auth Required — reconnect in Settings");
    } catch (SchemaVersionException ex) {
      handleSyncException(ex, SyncBannerState.SCHEMA_UPGRADE_REQUIRED, "Update app required");
    } catch (SyncException | IOException ex) {
      handleSyncException(ex, SyncBannerState.OFFLINE, "Offline — saved locally");
    }
  }

  private void handleSyncException(Exception ex, SyncBannerState state, String message) {
    LOGGER.log(Level.WARNING, message, ex);
    refreshLocalRecurringSafely();
    if (!isSyncEnabled()) {
      publishStatus(SyncBannerState.LOCAL_ONLY, "Local-only");
    } else {
      publishStatus(state, message);
    }
  }

  private void finishSyncSlot() {
    synchronized (syncStateLock) {
      foregroundSyncInFlight = false;
      if (sharedActionsInFlight == 0) {
        followUpSyncPending = false;
      }
    }
  }

  private void refreshLocalRecurringSafely() {
    try {
      service.generateDueRecurringTasks();
      notifyDataUpdated();
    } catch (IOException ex) {
      LOGGER.log(Level.WARNING, "Recurring task refresh failed", ex);
    }
  }

  public boolean isSyncInFlight() {
    synchronized (syncStateLock) {
      return foregroundSyncInFlight || workerSyncInFlight || sharedActionsInFlight > 0;
    }
  }

  public boolean isShareOrJoinInFlight() {
    synchronized (syncStateLock) {
      return sharedActionsInFlight > 0;
    }
  }

  public AsyncShareJoinOutcome consumePendingShareJoinOutcome() {
    AsyncShareJoinOutcome out = pendingShareJoinOutcome;
    pendingShareJoinOutcome = null;
    return out;
  }

  public void clearPendingShareJoinOutcome() {
    pendingShareJoinOutcome = null;
  }

  public record AsyncShareJoinOutcome(
      boolean isShare,
      ShareProjectResult shareResult,
      Project joinedProject,
      String errorMessage) {}

  public boolean enableDriveSync() {
    try {
      SyncState existing = repository.loadSyncState();
      repository.saveSyncState(
          new SyncState(
              true, existing.driveFolderId(), existing.lastSyncAt(), existing.sharedLastSyncAt()));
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
    synchronized (syncStateLock) {
      followUpSyncPending = false;
    }
    try {
      SyncState existing = repository.loadSyncState();
      repository.saveSyncState(
          new SyncState(
              false, existing.driveFolderId(), existing.lastSyncAt(), existing.sharedLastSyncAt()));
    } catch (IOException ex) {
      LOGGER.log(Level.WARNING, "Failed to disable sync state cleanly", ex);
    }
    cancelScheduledWork();
    publishStatus(SyncBannerState.LOCAL_ONLY, "Local-only");
    tokenProvider.disconnect(
        () -> {
          if (!isSyncEnabled()) {
            publishStatus(SyncBannerState.LOCAL_ONLY, "Local-only");
          }
        });
  }

  public void shareProject(
      String projectId,
      String collaboratorEmail,
      Consumer<ShareProjectResult> onSuccess,
      Consumer<String> onError) {
    publishStatus(SyncBannerState.SYNCING, "Sharing project...");
    runSharedAction(
        () -> syncEngine.shareProject(projectId, collaboratorEmail),
        "Failed to share project",
        true,
        res -> {
          pendingShareJoinOutcome = new AsyncShareJoinOutcome(true, res, null, null);
          if (onSuccess != null) {
            onSuccess.accept(res);
          }
          notifyUnconsumedShareJoinOutcome();
        },
        err -> {
          pendingShareJoinOutcome = new AsyncShareJoinOutcome(true, null, null, err);
          if (onError != null) {
            onError.accept(err);
          }
          notifyUnconsumedShareJoinOutcome();
        });
  }

  public void joinSharedProject(
      String folderLinkOrId, Consumer<Project> onSuccess, Consumer<String> onError) {
    publishStatus(SyncBannerState.SYNCING, "Joining shared project...");
    runSharedAction(
        () -> syncEngine.joinSharedProject(folderLinkOrId),
        "Failed to join shared project",
        false,
        proj -> {
          pendingShareJoinOutcome = new AsyncShareJoinOutcome(false, null, proj, null);
          if (onSuccess != null) {
            onSuccess.accept(proj);
          }
          notifyUnconsumedShareJoinOutcome();
        },
        err -> {
          pendingShareJoinOutcome = new AsyncShareJoinOutcome(false, null, null, err);
          if (onError != null) {
            onError.accept(err);
          }
          notifyUnconsumedShareJoinOutcome();
        });
  }

  private void notifyUnconsumedShareJoinOutcome() {
    if (pendingShareJoinOutcome != null) {
      SyncStatusListener target = listener;
      if (target != null) {
        target.onShareJoinOutcomeReady();
      }
    }
  }

  private <T> void runSharedAction(
      Callable<T> action,
      String errorPrefix,
      boolean isShare,
      Consumer<T> onSuccess,
      Consumer<String> onError) {
    synchronized (syncStateLock) {
      sharedActionsInFlight++;
    }
    executor.execute(
        () -> {
          try {
            T result;
            synchronized (engineLock) {
              result = action.call();
            }
            service.generateDueRecurringTasks();
            publishStatus(
                isSyncEnabled() ? SyncBannerState.SYNCED : SyncBannerState.LOCAL_ONLY,
                isSyncEnabled() ? formatSyncedLabel(Instant.now()) : "Local-only");
            notifyDataUpdated();
            if (onSuccess != null) {
              mainHandler.post(() -> onSuccess.accept(result));
            }
          } catch (Exception ex) {
            handleSharedFailure(ex, errorPrefix, onError);
          } finally {
            boolean runFollowUp;
            synchronized (syncStateLock) {
              sharedActionsInFlight = Math.max(0, sharedActionsInFlight - 1);
              runFollowUp =
                  !foregroundSyncInFlight
                      && !workerSyncInFlight
                      && sharedActionsInFlight == 0
                      && followUpSyncPending
                      && isSyncEnabled();
              if (runFollowUp) {
                followUpSyncPending = false;
              }
            }
            if (runFollowUp) {
              mainHandler.post(this::triggerSyncNow);
            }
          }
        });
  }

  private void handleSharedFailure(Exception ex, String errorPrefix, Consumer<String> onError) {
    LOGGER.log(Level.WARNING, errorPrefix, ex);
    if (!isSyncEnabled()) {
      publishStatus(SyncBannerState.LOCAL_ONLY, "Local-only");
    } else if (ex instanceof AuthException) {
      publishStatus(SyncBannerState.AUTH_REQUIRED, "Auth Required — reconnect in Settings");
    } else if (ex instanceof SchemaVersionException) {
      publishStatus(SyncBannerState.SCHEMA_UPGRADE_REQUIRED, "Update app required");
    } else {
      publishStatus(SyncBannerState.OFFLINE, "Sync error — see dialog");
    }
    if (onError != null) {
      String msg = ex.getMessage() == null ? errorPrefix : ex.getMessage();
      mainHandler.post(() -> onError.accept(msg));
    }
  }

  boolean runBlockingSyncForWorker() {
    if (!isSyncEnabled()) {
      return true;
    }
    synchronized (syncStateLock) {
      if (foregroundSyncInFlight || sharedActionsInFlight > 0) {
        followUpSyncPending = true;
        return true;
      }
      workerSyncInFlight = true;
    }
    publishStatus(SyncBannerState.SYNCING, "Syncing...");
    try {
      SyncResult result;
      synchronized (engineLock) {
        result = syncEngine.syncNow();
      }
      service.generateDueRecurringTasks();
      if (!isSyncEnabled() || !result.syncEnabled()) {
        publishStatus(SyncBannerState.LOCAL_ONLY, "Local-only");
      } else {
        publishStatus(SyncBannerState.SYNCED, formatSyncedLabel(result.syncedAt()));
      }
      notifyDataUpdated();
      return true;
    } catch (AuthException ex) {
      handleSyncException(
          ex, SyncBannerState.AUTH_REQUIRED, "Auth Required — reconnect in Settings");
      return true;
    } catch (SchemaVersionException ex) {
      handleSyncException(ex, SyncBannerState.SCHEMA_UPGRADE_REQUIRED, "Update app required");
      return true;
    } catch (SyncException | IOException ex) {
      handleSyncException(ex, SyncBannerState.OFFLINE, "Offline — saved locally");
      return false;
    } finally {
      boolean runFollowUp;
      synchronized (syncStateLock) {
        workerSyncInFlight = false;
        runFollowUp =
            !foregroundSyncInFlight
                && sharedActionsInFlight == 0
                && followUpSyncPending
                && isSyncEnabled();
        if (runFollowUp) {
          followUpSyncPending = false;
        }
      }
      if (runFollowUp) {
        mainHandler.post(this::triggerSyncNow);
      }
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
