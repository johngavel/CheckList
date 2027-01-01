/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.sync;

import com.gavel.checklist.core.sync.SyncResult;
import com.gavel.checklist.desktop.sync.DesktopSyncSupport.BackgroundTask;
import com.gavel.checklist.desktop.sync.DesktopSyncSupport.BannerStatus;
import com.gavel.checklist.desktop.sync.DesktopSyncSupport.SyncGateway;
import com.gavel.checklist.desktop.sync.DesktopSyncSupport.TaskCallbacks;
import com.gavel.checklist.desktop.ui.DateFormats;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.ExecutionException;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.SwingWorker;

/** Background {@link SwingWorker} implementations driven by {@link DesktopSyncController}. */
final class DesktopSyncWorkers {

  private static final Logger LOGGER = Logger.getLogger(DesktopSyncWorkers.class.getName());

  private DesktopSyncWorkers() {}

  interface WorkerHost {
    SyncGateway gateway();

    boolean isShuttingDown();

    boolean isEpochActive(long workerEpoch, boolean requireEnabled);

    void onWorkerDone(SwingWorker<?, ?> worker, boolean isSyncWorker);

    void finishSyncSuccess(SyncResult result);

    void finishSyncFailure(BannerStatus banner);

    void continueFollowUpIfPending();

    void notifyStatus(SyncStatusListener.SyncBannerState state, String message);

    void notifyDataUpdated();
  }

  static SwingWorker<SyncResult, Void> syncWorker(WorkerHost host, long startedEpoch) {
    return new SwingWorker<>() {
      @Override
      protected SyncResult doInBackground() throws Exception {
        return host.gateway().syncNow();
      }

      @Override
      protected void done() {
        completeSyncWorker(host, this, startedEpoch);
      }
    };
  }

  static <T> SwingWorker<T, Void> backgroundWorker(
      WorkerHost host, BackgroundTask<T> task, TaskCallbacks<T> callbacks, long startedEpoch) {
    return new SwingWorker<>() {
      @Override
      protected T doInBackground() throws Exception {
        return task.action().call();
      }

      @Override
      protected void done() {
        completeBackgroundWorker(host, this, task, callbacks, startedEpoch);
      }
    };
  }

  private static void completeSyncWorker(
      WorkerHost host, SwingWorker<SyncResult, Void> worker, long startedEpoch) {
    host.onWorkerDone(worker, true);
    if (host.isShuttingDown() || worker.isCancelled()) {
      return;
    }
    try {
      if (!host.isEpochActive(startedEpoch, true)) {
        return;
      }
      host.finishSyncSuccess(worker.get());
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
    } catch (ExecutionException ex) {
      LOGGER.log(Level.WARNING, "Background sync failed", ex.getCause());
      host.finishSyncFailure(
          DesktopSyncSupport.classifyFailure(
              ex.getCause(),
              SyncStatusListener.SyncBannerState.OFFLINE,
              "Offline — saved locally"));
    } finally {
      host.continueFollowUpIfPending();
    }
  }

  private static <T> void completeBackgroundWorker(
      WorkerHost host,
      SwingWorker<T, Void> worker,
      BackgroundTask<T> task,
      TaskCallbacks<T> callbacks,
      long startedEpoch) {
    host.onWorkerDone(worker, false);
    if (host.isShuttingDown() || worker.isCancelled() || !host.isEpochActive(startedEpoch, false)) {
      return;
    }
    try {
      handleBackgroundSuccess(host, worker.get(), callbacks);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
    } catch (ExecutionException ex) {
      handleBackgroundFailure(host, task, callbacks, ex.getCause());
    }
  }

  private static <T> void handleBackgroundSuccess(
      WorkerHost host, T result, TaskCallbacks<T> callbacks) {
    if (callbacks.notifySynced()) {
      String timeText = DateFormats.formatLocalTime(Instant.now(), ZoneId.systemDefault());
      host.notifyStatus(SyncStatusListener.SyncBannerState.SYNCED, "Synced at " + timeText);
      host.notifyDataUpdated();
    }
    if (callbacks.onSuccess() != null) {
      callbacks.onSuccess().accept(result);
    }
  }

  private static <T> void handleBackgroundFailure(
      WorkerHost host, BackgroundTask<T> task, TaskCallbacks<T> callbacks, Throwable rawCause) {
    Throwable cause = rawCause == null ? new IllegalStateException(task.errorPrefix()) : rawCause;
    LOGGER.log(Level.WARNING, task.errorPrefix(), cause);
    BannerStatus banner =
        DesktopSyncSupport.classifyFailure(cause, task.fallbackState(), task.fallbackMessage());
    host.notifyStatus(banner.state(), banner.message());
    if (callbacks.onError() != null) {
      callbacks.onError().accept(cause.getMessage());
    }
  }
}
