/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SchemaVersionException;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Coordinates single-flight two-way Google Drive JSON synchronization and shared spaces. */
public final class DriveSyncEngine {

  private final LocalRepository repository;
  private final DriveHttpClient driveClient;
  private final Clock clock;
  private final DriveIoSupport io;
  private final SharedProjectSync sharedProjectSync;
  private final PersonalSyncSupport personalSync;
  private final Object syncMonitor = new Object();
  private boolean syncRunning;
  private boolean syncPending;
  private Throwable lastRunFailure;

  /** Creates a sync engine using the system default clock. */
  public DriveSyncEngine(LocalRepository repository, DriveHttpClient driveClient) {
    this(repository, driveClient, Clock.systemDefaultZone());
  }

  /** Creates a sync engine with an injectable {@link Clock} for deterministic testing. */
  public DriveSyncEngine(LocalRepository repository, DriveHttpClient driveClient, Clock clock) {
    this.repository = Objects.requireNonNull(repository, "repository must not be null");
    this.driveClient = Objects.requireNonNull(driveClient, "driveClient must not be null");
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
    this.io = new DriveIoSupport(repository, driveClient);
    this.sharedProjectSync = new SharedProjectSync(repository, driveClient, io);
    this.personalSync = new PersonalSyncSupport(repository, io, clock);
  }

  /** Executes two-way synchronization with single-flight coalescing (max one follow-up). */
  public SyncResult syncNow() throws AuthException, SyncException, SchemaVersionException {
    synchronized (syncMonitor) {
      if (syncRunning) {
        syncPending = true;
        waitUntilIdle();
        SyncState state = io.loadSyncState();
        return new SyncResult(state.syncEnabled(), state.lastSyncAt(), 0, 0, true);
      }
      syncRunning = true;
      lastRunFailure = null;
    }
    try {
      return runSyncLoop();
    } catch (Throwable ex) {
      synchronized (syncMonitor) {
        lastRunFailure = ex;
      }
      throw ex;
    } finally {
      synchronized (syncMonitor) {
        syncRunning = false;
        syncPending = false;
        syncMonitor.notifyAll();
      }
    }
  }

  private SyncResult runSyncLoop() throws AuthException, SyncException, SchemaVersionException {
    boolean didRetry = false;
    boolean conversionFollowUpUsed = false;
    while (true) {
      PassResult pass = executeSinglePass(didRetry, conversionFollowUpUsed);
      conversionFollowUpUsed |= pass.queuedConversionFollowUp();
      synchronized (syncMonitor) {
        if (!syncPending) {
          return pass.result();
        }
        syncPending = false;
        didRetry = true;
      }
    }
  }

  /** Shares an existing project via a dedicated Google Drive folder and syncs immediately. */
  public ShareProjectResult shareProject(String projectId, String collaboratorEmail)
      throws AuthException, SyncException, SchemaVersionException {
    if (!io.loadSyncState().syncEnabled()) {
      throw new SyncException("Connect Google Drive in Settings before sharing a project");
    }
    ShareProjectResult prepared =
        sharedProjectSync.prepareShare(projectId, collaboratorEmail, clock.instant());
    syncNow();
    return prepared;
  }

  /**
   * Best-effort notification to collaborators when the owner leaves a shared project so they
   * convert their local copies to private projects on next sync.
   */
  public boolean notifyOwnerLeavingSharedProject(String projectId) {
    try {
      acquireSyncSlotForLeave();
    } catch (IOException ex) {
      return false;
    }
    try {
      return notifyOwnerLeavingUnlocked(projectId);
    } finally {
      releaseSyncSlot();
    }
  }

  /**
   * Coordinates remote owner-leave notification and local leave/unshare atomically under {@code
   * syncMonitor}.
   */
  public boolean leaveOrUnshareSharedProject(
      String projectId,
      boolean keepPrivateCopy,
      com.gavel.checklist.core.service.ChecklistService service)
      throws IOException {
    acquireSyncSlotForLeave();
    try {
      boolean notified = notifyOwnerLeavingUnlocked(projectId);
      if (keepPrivateCopy) {
        service.unshareSharedProjectToPrivate(projectId);
      } else {
        service.leaveSharedProject(projectId);
      }
      return notified;
    } finally {
      releaseSyncSlot();
    }
  }

  private void acquireSyncSlotForLeave() throws IOException {
    synchronized (syncMonitor) {
      while (syncRunning) {
        try {
          syncMonitor.wait();
        } catch (InterruptedException ex) {
          Thread.currentThread().interrupt();
          throw new IOException("Interrupted while leaving shared project", ex);
        }
      }
      syncRunning = true;
    }
  }

  private void releaseSyncSlot() {
    synchronized (syncMonitor) {
      syncRunning = false;
      syncMonitor.notifyAll();
    }
  }

  private boolean notifyOwnerLeavingUnlocked(String projectId) {
    try {
      if (!io.loadSyncState().syncEnabled()) {
        return true;
      }
      return SharedProjectRecovery.notifyOwnerLeaving(
          repository, driveClient, io, projectId, clock.instant());
    } catch (AuthException | SyncException | SchemaVersionException ignored) {
      // Best-effort remote notification; local leave must still succeed if offline.
      return false;
    }
  }

  /** Joins a shared project from a Google Drive folder link or ID and syncs immediately. */
  public Project joinSharedProject(String folderLinkOrId)
      throws AuthException, SyncException, SchemaVersionException {
    if (!io.loadSyncState().syncEnabled()) {
      throw new SyncException("Connect Google Drive in Settings before joining a shared project");
    }
    Project joined = sharedProjectSync.prepareJoin(folderLinkOrId, clock.instant());
    syncNow();
    return joined;
  }

  private void waitUntilIdle() throws AuthException, SyncException, SchemaVersionException {
    while (syncRunning) {
      try {
        syncMonitor.wait();
      } catch (InterruptedException ex) {
        Thread.currentThread().interrupt();
        throw new SyncException("Interrupted while waiting for active sync", ex);
      }
    }
    CatalogSyncSupport.rethrowIfFailed(lastRunFailure);
  }

  private record PassResult(SyncResult result, boolean queuedConversionFollowUp) {}

  private PassResult executeSinglePass(boolean coalescedRetry, boolean conversionFollowUpUsed)
      throws AuthException, SyncException, SchemaVersionException {
    SyncState syncState = io.loadSyncState();
    if (!syncState.syncEnabled()) {
      return new PassResult(
          new SyncResult(false, syncState.lastSyncAt(), 0, 0, coalescedRetry), false);
    }
    Instant now = clock.instant();
    io.ensureInitialized(now);
    String folderId =
        driveClient.findOrCreateFolder(
            ChecklistConstants.DRIVE_FOLDER_NAME, syncState.driveFolderId());
    Map<String, DriveHttpClient.RemoteFile> remoteFiles =
        new HashMap<>(driveClient.listFileEntries(folderId));

    SyncMerger.DedupResult<Project> projectSync =
        CatalogSyncSupport.syncProjects(repository, io, folderId, remoteFiles, now);
    SharedProjectRecovery.cleanupDeletedSharedProjects(repository, io, projectSync.items(), now);
    Set<String> sharedProjectIds =
        SharedProjectRecovery.sharedProjectIds(projectSync.items(), false);
    SyncMerger.DedupResult<Category> categorySync =
        CatalogSyncSupport.syncCategories(repository, io, folderId, remoteFiles, now);
    SyncCollections.SyncScope scope =
        new SyncCollections.SyncScope(
            projectSync.idRemap(), categorySync.idRemap(), sharedProjectIds, now);
    PersonalBatchOutcome personalOutcome = syncPersonalEntities(folderId, remoteFiles, scope);
    return finishSinglePass(
        new PassContext(
            folderId,
            remoteFiles,
            syncState,
            projectSync,
            sharedProjectIds,
            personalOutcome,
            now,
            coalescedRetry,
            conversionFollowUpUsed));
  }

  private record PassContext(
      String folderId,
      Map<String, DriveHttpClient.RemoteFile> remoteFiles,
      SyncState syncState,
      SyncMerger.DedupResult<Project> projectSync,
      Set<String> sharedProjectIds,
      PersonalBatchOutcome personalOutcome,
      Instant now,
      boolean coalescedRetry,
      boolean conversionFollowUpUsed) {}

  private PassResult finishSinglePass(PassContext ctx)
      throws AuthException, SyncException, SchemaVersionException {
    int filesSynced = 2 + ctx.personalOutcome().filesSynced();
    Map<String, Instant> sharedTimes = new HashMap<>(ctx.syncState().sharedLastSyncAt());
    SharedBatchOutcome sharedOutcome =
        syncAllSharedProjects(ctx.projectSync().items(), sharedTimes, ctx.now());
    boolean queuedConversionFollowUp =
        markSyncPendingIfConverted(sharedOutcome, ctx.conversionFollowUpUsed());
    PersonalSyncSupport.RecurrenceSyncOutcome recOutcome =
        queuedConversionFollowUp
            ? new PersonalSyncSupport.RecurrenceSyncOutcome(0, false, false)
            : personalSync.runRecurrenceAndUpload(
                ctx.folderId(),
                ctx.remoteFiles(),
                ctx.sharedProjectIds(),
                ctx.personalOutcome().incompatibleFiles(),
                ctx.now());
    sharedOutcome = syncPostRecurrenceShared(recOutcome, sharedTimes, sharedOutcome, ctx.now());
    filesSynced += sharedOutcome.filesSynced();
    Instant finishedAt = clock.instant();
    Instant nextPersonalSyncAt =
        ctx.personalOutcome().firstFailure() == null ? finishedAt : ctx.syncState().lastSyncAt();
    boolean stillEnabled =
        persistFinishedSyncState(ctx.folderId(), nextPersonalSyncAt, sharedTimes);
    CatalogSyncSupport.rethrowIfFailed(ctx.personalOutcome().firstFailure());
    CatalogSyncSupport.rethrowIfFailed(sharedOutcome.firstFailure());
    return new PassResult(
        new SyncResult(
            stillEnabled,
            finishedAt,
            filesSynced,
            recOutcome.generatedCount(),
            ctx.coalescedRetry()),
        queuedConversionFollowUp);
  }

  private boolean markSyncPendingIfConverted(
      SharedBatchOutcome sharedOutcome, boolean conversionFollowUpUsed) {
    if (sharedOutcome.convertedToPrivate() && !conversionFollowUpUsed) {
      synchronized (syncMonitor) {
        syncPending = true;
      }
      return true;
    }
    return false;
  }

  private SharedBatchOutcome syncPostRecurrenceShared(
      PersonalSyncSupport.RecurrenceSyncOutcome recOutcome,
      Map<String, Instant> sharedTimes,
      SharedBatchOutcome sharedOutcome,
      Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    if (!recOutcome.sharedChanged()) {
      return sharedOutcome;
    }
    SharedBatchOutcome postRec = syncAllSharedProjects(io.loadProjects(), sharedTimes, now);
    Throwable failure =
        sharedOutcome.firstFailure() != null
            ? sharedOutcome.firstFailure()
            : postRec.firstFailure();
    return new SharedBatchOutcome(
        sharedOutcome.filesSynced() + postRec.filesSynced(),
        failure,
        sharedOutcome.convertedToPrivate() || postRec.convertedToPrivate());
  }

  private boolean persistFinishedSyncState(
      String folderId, Instant finishedAt, Map<String, Instant> sharedTimes)
      throws SyncException, SchemaVersionException {
    return io.runLocked(
        () -> {
          SyncState current = repository.loadSyncState();
          if (!current.syncEnabled()) {
            return false;
          }
          Set<String> activeFolders =
              SharedProjectRecovery.sharedProjectIds(repository.loadProjects(), true);
          Map<String, Instant> retainedShared = new HashMap<>();
          for (Map.Entry<String, Instant> entry : sharedTimes.entrySet()) {
            if (activeFolders.contains(entry.getKey())) {
              retainedShared.put(entry.getKey(), entry.getValue());
            }
          }
          repository.saveSyncState(new SyncState(true, folderId, finishedAt, retainedShared));
          return true;
        });
  }

  private PersonalBatchOutcome syncPersonalEntities(
      String folderId,
      Map<String, DriveHttpClient.RemoteFile> remoteFiles,
      SyncCollections.SyncScope scope)
      throws AuthException, SyncException {
    List<SyncCollections.EntitySyncSpec<?>> specs =
        new java.util.ArrayList<>(SyncCollections.entitySpecs(repository, scope));
    for (int year : io.collectAllLogYears(remoteFiles)) {
      specs.add(SyncCollections.completedLogSpec(repository, year, scope));
    }
    int count = 0;
    Throwable schemaFailure = null;
    Set<String> incompatibleFiles = new HashSet<>();
    for (SyncCollections.EntitySyncSpec<?> spec : specs) {
      try {
        count += personalSync.syncCollection(folderId, remoteFiles, spec, scope.now());
      } catch (SchemaVersionException ex) {
        incompatibleFiles.add(spec.filename());
        schemaFailure = schemaFailure == null ? ex : schemaFailure;
      }
    }
    return new PersonalBatchOutcome(count, schemaFailure, Set.copyOf(incompatibleFiles));
  }

  private record PersonalBatchOutcome(
      int filesSynced, Throwable firstFailure, Set<String> incompatibleFiles) {}

  private record SharedBatchOutcome(
      int filesSynced, Throwable firstFailure, boolean convertedToPrivate) {}

  private SharedBatchOutcome syncAllSharedProjects(
      List<Project> projects, Map<String, Instant> sharedTimes, Instant now) throws AuthException {
    int count = 0;
    Throwable firstFailure = null;
    boolean converted = false;
    for (Project project : projects) {
      if (!project.deleted() && project.isShared()) {
        try {
          SharedProjectSync.SyncOutcome outcome = sharedProjectSync.syncSharedProject(project, now);
          count += outcome.filesSynced();
          converted |= outcome.convertedToPrivate();
          if (!outcome.convertedToPrivate()) {
            sharedTimes.put(project.sharedFolderId(), clock.instant());
          }
        } catch (SyncException | SchemaVersionException ex) {
          if (firstFailure == null) {
            firstFailure = ex;
          }
        }
      }
    }
    return new SharedBatchOutcome(count, firstFailure, converted);
  }
}
