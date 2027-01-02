/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.sync;

import android.content.Context;
import android.os.Handler;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SchemaVersionException;
import com.gavel.checklist.core.sync.AuthException;
import com.gavel.checklist.core.sync.SyncException;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/** WorkManager scheduling, midnight calculation, and error-banner helpers for Android sync. */
final class AndroidSyncSupport {

  private static final Logger LOGGER = Logger.getLogger(AndroidSyncSupport.class.getName());
  private static final String PERIODIC_WORK_NAME = "checklist-drive-sync";
  private static final String IMMEDIATE_WORK_NAME = "checklist-drive-sync-now";
  private static final long WORK_INTERVAL_MINUTES = 15L;
  private static final long MIDNIGHT_BUFFER_MS = 1_500L;
  private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");

  private AndroidSyncSupport() {}

  static void dispatchStatus(
      java.util.Collection<SyncStatusListener> listeners,
      SyncStatusListener.SyncBannerState state,
      String message) {
    for (SyncStatusListener listener : listeners) {
      listener.onSyncStatusChanged(state, message);
    }
  }

  static void dispatchDataUpdated(java.util.Collection<SyncStatusListener> listeners) {
    for (SyncStatusListener listener : listeners) {
      listener.onDataUpdated();
    }
  }

  record SharedTaskHost(
      com.gavel.checklist.core.service.ChecklistService service,
      Object engineLock,
      Handler mainHandler,
      java.util.function.BooleanSupplier isSyncEnabled,
      java.util.function.BiConsumer<SyncStatusListener.SyncBannerState, String> publishStatus,
      Runnable notifyDataUpdated,
      java.util.function.Consumer<Exception> onFailure,
      Runnable finishSlot) {}

  static <T> void executeSharedTask(
      SharedTaskHost host,
      java.util.concurrent.Callable<T> action,
      String errorPrefix,
      java.util.function.Consumer<T> onSuccess,
      java.util.function.Consumer<String> onError) {
    try {
      T result;
      synchronized (host.engineLock()) {
        result = action.call();
      }
      host.service().generateDueRecurringTasks();
      boolean enabled = host.isSyncEnabled().getAsBoolean();
      host.publishStatus()
          .accept(
              enabled
                  ? SyncStatusListener.SyncBannerState.SYNCED
                  : SyncStatusListener.SyncBannerState.LOCAL_ONLY,
              enabled ? formatSyncedLabel(Instant.now()) : "Local-only");
      host.notifyDataUpdated().run();
      if (onSuccess != null) {
        host.mainHandler().post(() -> onSuccess.accept(result));
      }
    } catch (Exception ex) {
      LOGGER.log(Level.WARNING, errorPrefix, ex);
      host.onFailure().accept(ex);
      if (onError != null) {
        String msg = ex.getMessage() == null ? errorPrefix : ex.getMessage();
        host.mainHandler().post(() -> onError.accept(msg));
      }
    } finally {
      host.finishSlot().run();
    }
  }

  record LeaveSharedRequest(
      com.gavel.checklist.core.service.ChecklistService service,
      com.gavel.checklist.core.sync.DriveSyncEngine syncEngine,
      Object engineLock,
      boolean syncEnabled,
      String projectId,
      boolean keepPrivateCopy,
      Runnable onSlotDone) {}

  static void runLeaveShared(
      LeaveSharedRequest req,
      Handler mainHandler,
      Runnable onDataUpdated,
      java.util.function.Consumer<Boolean> onSuccess,
      java.util.function.Consumer<String> onError) {
    try {
      boolean ownerNotified;
      synchronized (req.engineLock()) {
        ownerNotified =
            req.syncEngine()
                .leaveOrUnshareSharedProject(req.projectId(), req.keepPrivateCopy(), req.service());
      }
      onDataUpdated.run();
      if (onSuccess != null) {
        mainHandler.post(() -> onSuccess.accept(ownerNotified));
      }
    } catch (Exception ex) {
      if (onError != null) {
        String msg = ex.getMessage() == null ? "Leave failed" : ex.getMessage();
        mainHandler.post(() -> onError.accept(msg));
      }
    } finally {
      req.onSlotDone().run();
    }
  }

  static void handleLeaveSuccess(
      boolean keepPrivateCopy,
      boolean ownerNotified,
      Runnable scheduleDebouncedSync,
      java.util.function.Consumer<Boolean> onSuccess) {
    if (keepPrivateCopy) {
      scheduleDebouncedSync.run();
    }
    if (onSuccess != null) {
      onSuccess.accept(ownerNotified);
    }
  }

  static Constraints networkConstraints() {
    return new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
  }

  static void ensurePeriodicWorkScheduled(Context appContext) {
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

  static void enqueueImmediateOneTimeSync(Context appContext) {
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

  static void cancelScheduledWork(Context appContext) {
    try {
      WorkManager manager = WorkManager.getInstance(appContext);
      manager.cancelUniqueWork(PERIODIC_WORK_NAME);
      manager.cancelUniqueWork(IMMEDIATE_WORK_NAME);
    } catch (IllegalStateException ex) {
      LOGGER.log(Level.FINE, "WorkManager unavailable in test context", ex);
    }
  }

  static void publishSyncSuccess(
      com.gavel.checklist.core.sync.SyncResult result,
      boolean syncEnabled,
      java.util.function.BiConsumer<SyncStatusListener.SyncBannerState, String> publish) {
    if (!syncEnabled || !result.syncEnabled()) {
      publish.accept(SyncStatusListener.SyncBannerState.LOCAL_ONLY, "Local-only");
    } else {
      publish.accept(
          SyncStatusListener.SyncBannerState.SYNCED, formatSyncedLabel(result.syncedAt()));
    }
  }

  static FailureBanner publishFailureBanner(
      Exception ex,
      String fallback,
      boolean syncEnabled,
      java.util.function.BiConsumer<SyncStatusListener.SyncBannerState, String> publish) {
    FailureBanner banner = classifyFailure(ex, fallback);
    publish.accept(
        syncEnabled ? banner.state() : SyncStatusListener.SyncBannerState.LOCAL_ONLY,
        syncEnabled ? banner.message() : "Local-only");
    return banner;
  }

  static void scheduleNextMidnightTick(Handler mainHandler, Runnable midnightTask) {
    mainHandler.removeCallbacks(midnightTask);
    LocalDateTime now = LocalDateTime.now();
    LocalDateTime nextMidnight = now.toLocalDate().plusDays(1).atTime(LocalTime.MIDNIGHT);
    long delayMs =
        Math.max(
            MIDNIGHT_BUFFER_MS, ChronoUnit.MILLIS.between(now, nextMidnight) + MIDNIGHT_BUFFER_MS);
    mainHandler.postDelayed(midnightTask, delayMs);
  }

  static void refreshLocalRecurringSafely(
      com.gavel.checklist.core.service.ChecklistService service, Runnable notifyDataUpdated) {
    try {
      service.generateDueRecurringTasks();
      notifyDataUpdated.run();
    } catch (IOException ex) {
      LOGGER.log(Level.WARNING, "Recurring task refresh failed", ex);
    }
  }

  static void runMidnightTick(
      com.gavel.checklist.core.service.ChecklistService service,
      Runnable notifyDataUpdated,
      Runnable onForegroundSync,
      Handler mainHandler,
      Runnable midnightTask) {
    refreshLocalRecurringSafely(service, notifyDataUpdated);
    if (onForegroundSync != null) {
      onForegroundSync.run();
      mainHandler.post(() -> scheduleNextMidnightTick(mainHandler, midnightTask));
    }
  }

  static void cancelAndDisableSync(
      Context appContext,
      com.gavel.checklist.core.storage.LocalRepository repository,
      AndroidOAuthTokenProvider tokenProvider,
      java.util.function.BooleanSupplier isSyncEnabled,
      java.util.function.BiConsumer<SyncStatusListener.SyncBannerState, String> publishStatus) {
    saveSyncEnabled(repository, false);
    cancelScheduledWork(appContext);
    publishStatus.accept(SyncStatusListener.SyncBannerState.LOCAL_ONLY, "Local-only");
    tokenProvider.disconnect(
        () -> {
          if (!isSyncEnabled.getAsBoolean()) {
            publishStatus.accept(SyncStatusListener.SyncBannerState.LOCAL_ONLY, "Local-only");
          }
        });
  }

  static String formatSyncedLabel(Instant syncedAt) {
    if (syncedAt == null) {
      return "Synced";
    }
    return "Synced at " + TIME_FORMAT.format(syncedAt.atZone(ZoneId.systemDefault()));
  }

  record FailureBanner(
      SyncStatusListener.SyncBannerState state, String message, boolean workerOk) {}

  static FailureBanner classifyFailure(Exception ex, String fallbackMessage) {
    if (ex instanceof AuthException) {
      return new FailureBanner(
          SyncStatusListener.SyncBannerState.AUTH_REQUIRED,
          "Auth Required — reconnect in Settings",
          true);
    }
    if (ex instanceof SchemaVersionException) {
      return new FailureBanner(
          SyncStatusListener.SyncBannerState.SCHEMA_UPGRADE_REQUIRED, "Update app required", true);
    }
    if (ex instanceof SyncException || ex instanceof IOException) {
      return new FailureBanner(SyncStatusListener.SyncBannerState.OFFLINE, fallbackMessage, false);
    }
    return new FailureBanner(SyncStatusListener.SyncBannerState.OFFLINE, fallbackMessage, false);
  }

  static boolean saveSyncEnabled(LocalRepository repository, boolean enabled) {
    try {
      SyncState existing = repository.loadSyncState();
      repository.saveSyncState(
          new SyncState(
              enabled,
              existing.driveFolderId(),
              existing.lastSyncAt(),
              existing.sharedLastSyncAt()));
      return true;
    } catch (IOException ex) {
      LOGGER.log(Level.WARNING, "Failed to update sync state", ex);
      return false;
    }
  }
}
