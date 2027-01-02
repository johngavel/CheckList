/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.sync;

import com.gavel.checklist.core.model.Project;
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
import java.lang.reflect.InvocationTargetException;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;

/** Package-private worker specs, failure classification, shutdown helpers, and sync gateway. */
final class DesktopSyncSupport {

  private static final Logger LOGGER = Logger.getLogger(DesktopSyncSupport.class.getName());
  private static final long CANCEL_GRACE_MS = 300L;

  private DesktopSyncSupport() {}

  record BannerStatus(SyncStatusListener.SyncBannerState state, String message) {}

  record BackgroundTask<T>(
      Callable<T> action,
      String errorPrefix,
      SyncStatusListener.SyncBannerState fallbackState,
      String fallbackMessage) {}

  record TaskCallbacks<T>(boolean notifySynced, Consumer<T> onSuccess, Consumer<String> onError) {}

  /**
   * Abstraction over Drive OAuth + sync execution for unit testing {@link DesktopSyncController}.
   */
  interface SyncGateway {
    boolean isOAuthConfigured();

    default boolean hasStoredCredential() {
      return true;
    }

    void connectInteractive() throws AuthException;

    void cancelInteractive();

    void disconnect() throws IOException;

    SyncResult syncNow() throws AuthException, SyncException, SchemaVersionException;

    ShareProjectResult shareProject(String projectId, String collaboratorEmail)
        throws AuthException, SyncException, SchemaVersionException;

    Project joinSharedProject(String folderLinkOrId)
        throws AuthException, SyncException, SchemaVersionException;

    default void notifyOwnerLeavingSharedProject(String projectId) {}

    default boolean leaveOrUnshareSharedProject(
        String projectId, boolean keepPrivateCopy, ChecklistService service) throws IOException {
      if (keepPrivateCopy) {
        service.unshareSharedProjectToPrivate(projectId);
      } else {
        service.leaveSharedProject(projectId);
      }
      return true;
    }
  }

  static void persistSyncEnabled(LocalRepository repository, boolean enabled) throws IOException {
    com.gavel.checklist.core.model.SyncState cur = repository.loadSyncState();
    repository.saveSyncState(
        new com.gavel.checklist.core.model.SyncState(
            enabled, cur.driveFolderId(), cur.lastSyncAt(), cur.sharedLastSyncAt()));
  }

  static String formatSyncedBanner(SyncResult result) {
    java.time.Instant at = result.syncedAt() == null ? java.time.Instant.now() : result.syncedAt();
    return "Synced at "
        + com.gavel.checklist.desktop.ui.DateFormats.formatLocalTime(
            at, java.time.ZoneId.systemDefault());
  }

  static void runMidnightRollover(
      ChecklistService service, List<SyncStatusListener> listeners, boolean shuttingDown) {
    if (shuttingDown) {
      return;
    }
    try {
      service.generateDueRecurringTasks();
    } catch (IOException ex) {
      LOGGER.log(Level.WARNING, "Midnight recurring task evaluation failed", ex);
    }
    if (!shuttingDown) {
      dispatchDataUpdated(listeners);
    }
  }

  static SyncGateway createDefaultGateway(
      LocalRepository repository, DesktopOAuthTokenProvider tokenProvider) {
    Objects.requireNonNull(repository, "repository must not be null");
    Objects.requireNonNull(tokenProvider, "tokenProvider must not be null");
    DriveSyncEngine engine = new DriveSyncEngine(repository, new DriveHttpClient(tokenProvider));
    return new DefaultSyncGateway(tokenProvider, engine);
  }

  private static final class DefaultSyncGateway implements SyncGateway {
    private final DesktopOAuthTokenProvider tokenProvider;
    private final DriveSyncEngine engine;

    private DefaultSyncGateway(DesktopOAuthTokenProvider tokenProvider, DriveSyncEngine engine) {
      this.tokenProvider = tokenProvider;
      this.engine = engine;
    }

    @Override
    public boolean isOAuthConfigured() {
      return tokenProvider.isConfigured();
    }

    @Override
    public boolean hasStoredCredential() {
      return tokenProvider.hasStoredCredential();
    }

    @Override
    public void connectInteractive() throws AuthException {
      tokenProvider.connectInteractive();
    }

    @Override
    public void cancelInteractive() {
      tokenProvider.cancelInteractive();
    }

    @Override
    public void disconnect() throws IOException {
      tokenProvider.disconnect();
    }

    @Override
    public SyncResult syncNow() throws AuthException, SyncException, SchemaVersionException {
      return engine.syncNow();
    }

    @Override
    public ShareProjectResult shareProject(String projectId, String collaboratorEmail)
        throws AuthException, SyncException, SchemaVersionException {
      return engine.shareProject(projectId, collaboratorEmail);
    }

    @Override
    public Project joinSharedProject(String folderLinkOrId)
        throws AuthException, SyncException, SchemaVersionException {
      return engine.joinSharedProject(folderLinkOrId);
    }

    @Override
    public void notifyOwnerLeavingSharedProject(String projectId) {
      engine.notifyOwnerLeavingSharedProject(projectId);
    }

    @Override
    public boolean leaveOrUnshareSharedProject(
        String projectId, boolean keepPrivateCopy, ChecklistService service) throws IOException {
      return engine.leaveOrUnshareSharedProject(projectId, keepPrivateCopy, service);
    }
  }

  static BannerStatus classifyFailure(
      Throwable cause, SyncStatusListener.SyncBannerState fallbackState, String fallbackMessage) {
    if (fallbackState == SyncStatusListener.SyncBannerState.LOCAL_ONLY) {
      return new BannerStatus(fallbackState, fallbackMessage);
    }
    if (cause instanceof AuthException) {
      return new BannerStatus(
          SyncStatusListener.SyncBannerState.AUTH_REQUIRED, "Sign-in expired — check Settings");
    }
    if (cause instanceof SchemaVersionException) {
      return new BannerStatus(
          SyncStatusListener.SyncBannerState.SCHEMA_UPGRADE_REQUIRED,
          "Update app required for remote schema");
    }
    return new BannerStatus(fallbackState, fallbackMessage);
  }

  static long remainingMillis(long deadlineNanos) {
    return Math.max(0L, TimeUnit.NANOSECONDS.toMillis(deadlineNanos - System.nanoTime()));
  }

  static int millisUntilNextMidnight(int safetyBufferMs) {
    LocalDateTime now = LocalDateTime.now();
    LocalDateTime nextMidnight = now.toLocalDate().plusDays(1).atTime(LocalTime.MIDNIGHT);
    long delayMs = ChronoUnit.MILLIS.between(now, nextMidnight) + safetyBufferMs;
    return (int) Math.min(Integer.MAX_VALUE, Math.max(safetyBufferMs, delayMs));
  }

  static void dispatchStatus(
      List<SyncStatusListener> listeners, SyncStatusListener.SyncBannerState state, String msg) {
    runOnEdt(
        () -> {
          for (SyncStatusListener target : listeners) {
            target.onSyncStatusChanged(state, msg);
          }
        });
  }

  static void dispatchDataUpdated(List<SyncStatusListener> listeners) {
    runOnEdt(
        () -> {
          for (SyncStatusListener target : listeners) {
            target.onDataUpdated();
          }
        });
  }

  private static void runOnEdt(Runnable action) {
    if (SwingUtilities.isEventDispatchThread()) {
      action.run();
    } else {
      SwingUtilities.invokeLater(action);
    }
  }

  static boolean awaitActiveWorkers(Set<SwingWorker<?, ?>> activeWorkers, long deadlineNanos) {
    boolean allIdle = true;
    for (SwingWorker<?, ?> worker : List.copyOf(activeWorkers)) {
      if (!awaitSingleWorker(worker, deadlineNanos)) {
        allIdle = false;
      }
    }
    return allIdle;
  }

  private static boolean awaitSingleWorker(SwingWorker<?, ?> worker, long deadlineNanos) {
    if (worker.isDone()) {
      return true;
    }
    long remaining = remainingMillis(deadlineNanos);
    try {
      if (remaining == 0L) {
        worker.cancel(true);
        return false;
      }
      worker.get(remaining, TimeUnit.MILLISECONDS);
      return true;
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      worker.cancel(true);
      return false;
    } catch (ExecutionException ex) {
      LOGGER.log(Level.INFO, "In-flight worker ended with error before exit", ex);
      return true;
    } catch (TimeoutException ex) {
      LOGGER.log(Level.INFO, "In-flight worker timed out before exit; cancelling", ex);
      worker.cancel(true);
      return false;
    }
  }

  static boolean stopTimersAndCapturePending(
      boolean followUpPending, Timer debounce, Timer periodic, Timer midnight) {
    AtomicBoolean pending = new AtomicBoolean(followUpPending);
    Runnable stopAll =
        () -> {
          if (debounce.isRunning()) {
            pending.set(true);
          }
          debounce.stop();
          periodic.stop();
          if (midnight != null) {
            midnight.stop();
          }
        };
    if (SwingUtilities.isEventDispatchThread()) {
      stopAll.run();
    } else {
      try {
        SwingUtilities.invokeAndWait(stopAll);
      } catch (InterruptedException ex) {
        Thread.currentThread().interrupt();
      } catch (InvocationTargetException ex) {
        LOGGER.log(Level.WARNING, "Failed to stop Swing timers during shutdown", ex);
      }
    }
    return pending.get();
  }

  static void flushBoundedSyncOnExit(SyncGateway gateway, long deadlineNanos) {
    long remaining = remainingMillis(deadlineNanos);
    if (remaining <= 0L) {
      return;
    }
    ExecutorService executor =
        Executors.newSingleThreadExecutor(
            runnable -> {
              Thread thread = new Thread(runnable, "checklist-exit-sync");
              thread.setDaemon(true);
              return thread;
            });
    Future<?> future =
        executor.submit(
            () -> {
              try {
                gateway.syncNow();
              } catch (AuthException | SyncException | SchemaVersionException ex) {
                LOGGER.log(Level.INFO, "Shutdown sync did not complete; local changes saved", ex);
              }
            });
    try {
      future.get(remaining, TimeUnit.MILLISECONDS);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      future.cancel(true);
    } catch (ExecutionException | TimeoutException ex) {
      future.cancel(true);
      LOGGER.log(Level.INFO, "Shutdown sync timed out; local changes saved", ex);
    } finally {
      executor.shutdownNow();
      try {
        executor.awaitTermination(CANCEL_GRACE_MS, TimeUnit.MILLISECONDS);
      } catch (InterruptedException ex) {
        Thread.currentThread().interrupt();
      }
    }
  }
}
