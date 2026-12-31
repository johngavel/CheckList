/*
 * Copyright (c) 2026 John J. Gavel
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
  private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

  private AndroidSyncSupport() {}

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

  static void scheduleNextMidnightTick(Handler mainHandler, Runnable midnightTask) {
    mainHandler.removeCallbacks(midnightTask);
    LocalDateTime now = LocalDateTime.now();
    LocalDateTime nextMidnight = now.toLocalDate().plusDays(1).atTime(LocalTime.MIDNIGHT);
    long delayMs =
        Math.max(
            MIDNIGHT_BUFFER_MS, ChronoUnit.MILLIS.between(now, nextMidnight) + MIDNIGHT_BUFFER_MS);
    mainHandler.postDelayed(midnightTask, delayMs);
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
