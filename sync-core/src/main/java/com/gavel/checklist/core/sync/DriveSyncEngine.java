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
import java.util.concurrent.atomic.AtomicReference;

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
    while (true) {
      SyncResult latest = executeSinglePass(didRetry);
      synchronized (syncMonitor) {
        if (!syncPending) {
          return latest;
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
  public void notifyOwnerLeavingSharedProject(String projectId) {
    try {
      if (!io.loadSyncState().syncEnabled()) {
        return;
      }
      sharedProjectSync.notifyOwnerLeaving(projectId, clock.instant());
    } catch (AuthException | SyncException | SchemaVersionException ignored) {
      // Best-effort remote notification; local leave must still succeed if offline.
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
    rethrowIfFailed(lastRunFailure);
  }

  private static void rethrowIfFailed(Throwable failure)
      throws AuthException, SyncException, SchemaVersionException {
    if (failure instanceof AuthException authEx) {
      throw authEx;
    } else if (failure instanceof SchemaVersionException schemaEx) {
      throw schemaEx;
    } else if (failure instanceof SyncException syncEx) {
      throw syncEx;
    } else if (failure != null) {
      throw new SyncException("Active sync failed", failure);
    }
  }

  private SyncResult executeSinglePass(boolean coalescedRetry)
      throws AuthException, SyncException, SchemaVersionException {
    SyncState syncState = io.loadSyncState();
    if (!syncState.syncEnabled()) {
      return new SyncResult(false, syncState.lastSyncAt(), 0, 0, coalescedRetry);
    }
    Instant now = clock.instant();
    io.ensureInitialized(now);
    String folderId =
        driveClient.findOrCreateFolder(
            ChecklistConstants.DRIVE_FOLDER_NAME, syncState.driveFolderId());
    Map<String, DriveHttpClient.RemoteFile> remoteFiles =
        new HashMap<>(driveClient.listFileEntries(folderId));

    SyncMerger.DedupResult<Project> projectSync = syncProjects(folderId, remoteFiles, now);
    SharedProjectRecovery.cleanupDeletedSharedProjects(repository, io, projectSync.items(), now);
    Set<String> sharedProjectIds =
        SharedProjectRecovery.sharedProjectIds(projectSync.items(), false);
    SyncMerger.DedupResult<Category> categorySync = syncCategories(folderId, remoteFiles, now);
    SyncCollections.SyncScope scope =
        new SyncCollections.SyncScope(
            projectSync.idRemap(), categorySync.idRemap(), sharedProjectIds, now);
    PersonalBatchOutcome personalOutcome = syncPersonalEntities(folderId, remoteFiles, scope);
    int filesSynced = 2 + personalOutcome.filesSynced();

    Map<String, Instant> sharedTimes = new HashMap<>(syncState.sharedLastSyncAt());
    SharedBatchOutcome sharedOutcome = syncAllSharedProjects(projectSync.items(), sharedTimes, now);
    PersonalSyncSupport.RecurrenceSyncOutcome recOutcome =
        personalSync.runRecurrenceAndUpload(
            folderId, remoteFiles, sharedProjectIds, personalOutcome.incompatibleFiles(), now);
    sharedOutcome = syncPostRecurrenceShared(recOutcome, sharedTimes, sharedOutcome, now);
    markSyncPendingIfConverted(sharedOutcome, coalescedRetry);
    filesSynced += sharedOutcome.filesSynced();
    Instant finishedAt = clock.instant();
    Instant nextPersonalSyncAt =
        personalOutcome.firstFailure() == null ? finishedAt : syncState.lastSyncAt();
    boolean stillEnabled = persistFinishedSyncState(folderId, nextPersonalSyncAt, sharedTimes);
    rethrowIfFailed(personalOutcome.firstFailure());
    rethrowIfFailed(sharedOutcome.firstFailure());
    return new SyncResult(
        stillEnabled, finishedAt, filesSynced, recOutcome.generatedCount(), coalescedRetry);
  }

  private void markSyncPendingIfConverted(
      SharedBatchOutcome sharedOutcome, boolean coalescedRetry) {
    if (sharedOutcome.convertedToPrivate() && !coalescedRetry) {
      synchronized (syncMonitor) {
        syncPending = true;
      }
    }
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

  private SyncMerger.DedupResult<Project> syncProjects(
      String folderId, Map<String, DriveHttpClient.RemoteFile> remoteFiles, Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    List<Project> remote =
        io.downloadList(remoteFiles, ChecklistConstants.PROJECTS_FILE, Project.class);
    AtomicReference<SyncMerger.DedupResult<Project>> ref =
        new AtomicReference<>(
            io.runLocked(() -> mergeAndSaveProjects(repository.loadProjects(), remote, now)));
    io.uploadJsonWithRetry(
        new SyncCollections.UploadSpec<>(
            folderId,
            remoteFiles,
            ChecklistConstants.PROJECTS_FILE,
            Project.class,
            ref.get().items(),
            r -> reconcileProjectsOnConflict(ref, r, now)));
    return ref.get();
  }

  private SyncMerger.DedupResult<Project> mergeAndSaveProjects(
      List<Project> local, List<Project> remote, Instant now) throws IOException {
    List<Project> merged =
        SyncMerger.mergeById(local, remote, Project::id, Project::updatedAt, Project::deleted);
    SyncMerger.DedupResult<Project> deduped = SyncMerger.deduplicateProjects(merged, now);
    repository.saveProjects(deduped.items(), now);
    return deduped;
  }

  private List<Project> reconcileProjectsOnConflict(
      AtomicReference<SyncMerger.DedupResult<Project>> ref, List<Project> remote, Instant now)
      throws SyncException {
    try {
      SyncMerger.DedupResult<Project> next =
          io.runLocked(() -> mergeAndSaveProjects(repository.loadProjects(), remote, now));
      ref.set(next);
      return next.items();
    } catch (SchemaVersionException ex) {
      throw new SyncException("Incompatible local schema version", ex);
    }
  }

  private SyncMerger.DedupResult<Category> syncCategories(
      String folderId, Map<String, DriveHttpClient.RemoteFile> remoteFiles, Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    List<Category> remote =
        io.downloadList(remoteFiles, ChecklistConstants.CATEGORIES_FILE, Category.class);
    AtomicReference<SyncMerger.DedupResult<Category>> ref =
        new AtomicReference<>(
            io.runLocked(() -> mergeAndSaveCategories(repository.loadCategories(), remote, now)));
    io.uploadJsonWithRetry(
        new SyncCollections.UploadSpec<>(
            folderId,
            remoteFiles,
            ChecklistConstants.CATEGORIES_FILE,
            Category.class,
            ref.get().items(),
            r -> reconcileCategoriesOnConflict(ref, r, now)));
    return ref.get();
  }

  private SyncMerger.DedupResult<Category> mergeAndSaveCategories(
      List<Category> local, List<Category> remote, Instant now) throws IOException {
    List<Category> merged =
        SyncMerger.mergeById(local, remote, Category::id, Category::updatedAt, Category::deleted);
    SyncMerger.DedupResult<Category> deduped = SyncMerger.deduplicateCategories(merged, now);
    repository.saveCategories(deduped.items(), now);
    return deduped;
  }

  private List<Category> reconcileCategoriesOnConflict(
      AtomicReference<SyncMerger.DedupResult<Category>> ref, List<Category> remote, Instant now)
      throws SyncException {
    try {
      SyncMerger.DedupResult<Category> next =
          io.runLocked(() -> mergeAndSaveCategories(repository.loadCategories(), remote, now));
      ref.set(next);
      return next.items();
    } catch (SchemaVersionException ex) {
      throw new SyncException("Incompatible local schema version", ex);
    }
  }
}
