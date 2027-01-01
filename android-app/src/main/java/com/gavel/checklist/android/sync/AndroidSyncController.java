/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.sync;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.gavel.checklist.android.sync.SyncStatusListener.SyncBannerState;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.sync.DriveHttpClient;
import com.gavel.checklist.core.sync.DriveSyncEngine;
import com.gavel.checklist.core.sync.ShareProjectResult;
import com.gavel.checklist.core.sync.SyncResult;
import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Coordinates background Drive sync, edit debouncing, periodic ticks, and midnight rollover. */
public final class AndroidSyncController {

  private static final Logger LOGGER = Logger.getLogger(AndroidSyncController.class.getName());
  private static final long DEBOUNCE_DELAY_MS = 6_000L;
  private static final long PERIODIC_FOREGROUND_MS = 300_000L;

  private final Context appContext;
  private final LocalRepository repository;
  private final ChecklistService service;
  private final AndroidOAuthTokenProvider tokenProvider;
  private final DriveSyncEngine syncEngine;
  private final Handler mainHandler = new Handler(Looper.getMainLooper());
  private final ExecutorService executor = Executors.newSingleThreadExecutor();
  private final Object engineLock = new Object();
  private final SyncSlotTracker slotTracker = new SyncSlotTracker();
  private SyncStatusListener listener;
  private SyncStatusListener secondaryListener;
  private volatile boolean foregrounded;
  private volatile boolean pendingDebouncedSync;
  private volatile boolean pendingSecondaryEdits;
  private final java.util.concurrent.atomic.AtomicInteger activeScreenCount =
      new java.util.concurrent.atomic.AtomicInteger();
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

  public void setSecondaryListener(SyncStatusListener secondary) {
    this.secondaryListener = secondary;
  }

  public void markSecondaryEdit() {
    this.pendingSecondaryEdits = true;
  }

  public void onActivityStart(boolean isMainActivity, boolean syncIfColdStart) {
    boolean wasBg = activeScreenCount.getAndIncrement() == 0;
    if (wasBg) {
      onForegroundStart(isMainActivity && syncIfColdStart);
    } else if (isMainActivity && pendingSecondaryEdits) {
      pendingSecondaryEdits = false;
      triggerSyncIfEnabled();
    }
  }

  public void onActivityStop() {
    int remaining = activeScreenCount.updateAndGet(v -> Math.max(0, v - 1));
    if (remaining == 0) {
      onForegroundStop();
    }
  }

  public void onForegroundStart() {
    onForegroundStart(true);
  }

  public void onForegroundStart(boolean syncIfEnabled) {
    foregrounded = true;
    AndroidSyncSupport.scheduleNextMidnightTick(mainHandler, midnightRolloverTask);
    mainHandler.removeCallbacks(periodicForegroundTask);
    mainHandler.postDelayed(periodicForegroundTask, PERIODIC_FOREGROUND_MS);
    if (!isSyncEnabled()) {
      publishStatus(SyncBannerState.LOCAL_ONLY, "Local-only");
      executor.execute(this::refreshLocalRecurringSafely);
      return;
    }
    AndroidSyncSupport.ensurePeriodicWorkScheduled(appContext);
    if (syncIfEnabled) {
      triggerSyncNow();
    } else {
      publishStatus(currentState, currentMessage);
    }
  }

  public void onForegroundStop() {
    foregrounded = false;
    mainHandler.removeCallbacks(periodicForegroundTask);
    mainHandler.removeCallbacks(midnightRolloverTask);
    if (pendingDebouncedSync && isSyncEnabled()) {
      pendingDebouncedSync = false;
      mainHandler.removeCallbacks(debouncedSyncTask);
      AndroidSyncSupport.enqueueImmediateOneTimeSync(appContext);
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
    if (!slotTracker.tryBeginForeground()) {
      return;
    }
    publishStatus(SyncBannerState.SYNCING, "Syncing...");
    executor.execute(this::runCoalescedSyncLoop);
  }

  private void runCoalescedSyncLoop() {
    try {
      do {
        executeSingleSync("Offline — saved locally");
      } while (slotTracker.shouldContinueCoalescedLoop(isSyncEnabled()));
    } finally {
      slotTracker.finishForeground();
    }
  }

  private boolean executeSingleSync(String offlineMessage) {
    try {
      SyncResult result;
      synchronized (engineLock) {
        result = syncEngine.syncNow();
      }
      service.generateDueRecurringTasks();
      AndroidSyncSupport.publishSyncSuccess(result, isSyncEnabled(), this::publishStatus);
      notifyDataUpdated();
      return true;
    } catch (Exception ex) {
      LOGGER.log(Level.WARNING, offlineMessage, ex);
      refreshLocalRecurringSafely();
      AndroidSyncSupport.FailureBanner banner =
          AndroidSyncSupport.publishFailureBanner(
              ex, offlineMessage, isSyncEnabled(), this::publishStatus);
      return banner.workerOk();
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
    return slotTracker.isSyncInFlight();
  }

  public boolean isShareOrJoinInFlight() {
    return slotTracker.isShareOrJoinInFlight();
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
    if (!AndroidSyncSupport.saveSyncEnabled(repository, true)) {
      return false;
    }
    AndroidSyncSupport.ensurePeriodicWorkScheduled(appContext);
    triggerSyncNow();
    return true;
  }

  public void disableDriveSync() {
    pendingDebouncedSync = false;
    mainHandler.removeCallbacks(debouncedSyncTask);
    slotTracker.clearFollowUp();
    AndroidSyncSupport.saveSyncEnabled(repository, false);
    AndroidSyncSupport.cancelScheduledWork(appContext);
    publishStatus(SyncBannerState.LOCAL_ONLY, "Local-only");
    tokenProvider.disconnect(
        () -> {
          if (!isSyncEnabled()) {
            publishStatus(SyncBannerState.LOCAL_ONLY, "Local-only");
          }
        });
  }

  public void leaveSharedProject(String projectId, Runnable onSuccess, Consumer<String> onError) {
    var req =
        new AndroidSyncSupport.LeaveSharedRequest(
            service, syncEngine, engineLock, isSyncEnabled(), projectId);
    executor.execute(
        () ->
            AndroidSyncSupport.runLeaveShared(
                req, mainHandler, this::notifyDataUpdated, onSuccess, onError));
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
        res -> completeShareJoin(new AsyncShareJoinOutcome(true, res, null, null), onSuccess, res),
        err -> completeShareJoin(new AsyncShareJoinOutcome(true, null, null, err), onError, err));
  }

  public void joinSharedProject(
      String folderLinkOrId, Consumer<Project> onSuccess, Consumer<String> onError) {
    publishStatus(SyncBannerState.SYNCING, "Joining shared project...");
    runSharedAction(
        () -> syncEngine.joinSharedProject(folderLinkOrId),
        "Failed to join shared project",
        proj ->
            completeShareJoin(new AsyncShareJoinOutcome(false, null, proj, null), onSuccess, proj),
        err -> completeShareJoin(new AsyncShareJoinOutcome(false, null, null, err), onError, err));
  }

  private <T> void completeShareJoin(AsyncShareJoinOutcome outcome, Consumer<T> callback, T value) {
    pendingShareJoinOutcome = outcome;
    if (callback != null) {
      callback.accept(value);
    }
    if (pendingShareJoinOutcome != null && listener != null) {
      listener.onShareJoinOutcomeReady();
    }
  }

  private <T> void runSharedAction(
      Callable<T> action, String errorPrefix, Consumer<T> onSuccess, Consumer<String> onError) {
    slotTracker.beginSharedAction();
    executor.execute(() -> executeSharedTask(action, errorPrefix, onSuccess, onError));
  }

  private <T> void executeSharedTask(
      Callable<T> action, String errorPrefix, Consumer<T> onSuccess, Consumer<String> onError) {
    var host =
        new AndroidSyncSupport.SharedTaskHost(
            service,
            engineLock,
            mainHandler,
            this::isSyncEnabled,
            this::publishStatus,
            this::notifyDataUpdated,
            ex ->
                AndroidSyncSupport.publishFailureBanner(
                    ex, "Sync error — see dialog", isSyncEnabled(), this::publishStatus),
            this::finishSharedSlot);
    AndroidSyncSupport.executeSharedTask(host, action, errorPrefix, onSuccess, onError);
  }

  private void finishSharedSlot() {
    if (slotTracker.finishSharedAction(isSyncEnabled())) {
      mainHandler.post(this::triggerSyncNow);
    }
  }

  boolean runBlockingSyncForWorker() {
    if (!isSyncEnabled() || !slotTracker.tryBeginWorker()) {
      return true;
    }
    publishStatus(SyncBannerState.SYNCING, "Syncing...");
    try {
      return executeSingleSync("Offline — saved locally");
    } finally {
      if (slotTracker.finishWorker(isSyncEnabled())) {
        mainHandler.post(this::triggerSyncNow);
      }
    }
  }

  private void handleMidnightTick() {
    executor.execute(
        () -> {
          refreshLocalRecurringSafely();
          if (foregrounded) {
            triggerSyncIfEnabled();
            mainHandler.post(
                () ->
                    AndroidSyncSupport.scheduleNextMidnightTick(mainHandler, midnightRolloverTask));
          }
        });
  }

  private void publishStatus(SyncBannerState state, String message) {
    currentState = state;
    currentMessage = message;
    mainHandler.post(
        () -> AndroidSyncSupport.dispatchStatus(listener, secondaryListener, state, message));
  }

  private void notifyDataUpdated() {
    mainHandler.post(() -> AndroidSyncSupport.dispatchDataUpdated(listener, secondaryListener));
  }
}
