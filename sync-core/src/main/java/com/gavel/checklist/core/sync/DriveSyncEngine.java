/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.service.RecurrenceEngine;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SchemaVersionException;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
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
  private final Object syncMonitor = new Object();
  private boolean syncRunning;
  private boolean syncPending;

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
    }
    try {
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
    } finally {
      synchronized (syncMonitor) {
        syncRunning = false;
        syncPending = false;
        syncMonitor.notifyAll();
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

  private void waitUntilIdle() throws SyncException {
    while (syncRunning) {
      try {
        syncMonitor.wait();
      } catch (InterruptedException ex) {
        Thread.currentThread().interrupt();
        throw new SyncException("Interrupted while waiting for active sync", ex);
      }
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
    Set<String> sharedProjectIds = activeSharedProjectIds(projectSync.items());
    SyncMerger.DedupResult<Category> categorySync = syncCategories(folderId, remoteFiles, now);
    SyncCollections.SyncScope scope =
        new SyncCollections.SyncScope(
            projectSync.idRemap(), categorySync.idRemap(), sharedProjectIds, now);
    int filesSynced = 2 + syncPersonalEntities(folderId, remoteFiles, scope);

    Map<String, Instant> sharedTimes = new HashMap<>(syncState.sharedLastSyncAt());
    filesSynced += syncAllSharedProjects(projectSync.items(), sharedTimes, now);
    int generated = runRecurrenceAndUpload(folderId, remoteFiles, sharedProjectIds, now);
    if (generated > 0 && !sharedProjectIds.isEmpty()) {
      filesSynced += syncAllSharedProjects(io.loadProjects(), sharedTimes, now);
    }
    Instant finishedAt = clock.instant();
    io.saveSyncState(new SyncState(true, folderId, finishedAt, sharedTimes));
    return new SyncResult(true, finishedAt, filesSynced, generated, coalescedRetry);
  }

  private int syncPersonalEntities(
      String folderId,
      Map<String, DriveHttpClient.RemoteFile> remoteFiles,
      SyncCollections.SyncScope scope)
      throws AuthException, SyncException, SchemaVersionException {
    int count = 0;
    for (SyncCollections.EntitySyncSpec<?> spec : SyncCollections.entitySpecs(repository, scope)) {
      count += syncCollection(folderId, remoteFiles, spec, scope.now());
    }
    for (int year : io.collectAllLogYears(remoteFiles)) {
      count +=
          syncCollection(
              folderId,
              remoteFiles,
              SyncCollections.completedLogSpec(repository, year, scope),
              scope.now());
    }
    return count;
  }

  private int syncAllSharedProjects(
      List<Project> projects, Map<String, Instant> sharedTimes, Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    int count = 0;
    for (Project project : projects) {
      if (!project.deleted() && project.isShared()) {
        count += sharedProjectSync.syncSharedProject(project, now);
        sharedTimes.put(project.sharedFolderId(), clock.instant());
      }
    }
    return count;
  }

  private static Set<String> activeSharedProjectIds(List<Project> projects) {
    Set<String> ids = new HashSet<>();
    for (Project project : projects) {
      if (!project.deleted() && project.isShared()) {
        ids.add(project.id());
      }
    }
    return ids;
  }

  private SyncMerger.DedupResult<Project> syncProjects(
      String folderId, Map<String, DriveHttpClient.RemoteFile> remoteFiles, Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    List<Project> remote =
        io.downloadList(remoteFiles, ChecklistConstants.PROJECTS_FILE, Project.class);
    List<Project> merged =
        SyncMerger.mergeById(
            io.loadProjects(), remote, Project::id, Project::updatedAt, Project::deleted);
    SyncMerger.DedupResult<Project> deduped = SyncMerger.deduplicateProjects(merged, now);
    io.saveProjects(deduped.items(), now);
    io.uploadJsonWithRetry(
        new SyncCollections.UploadSpec<>(
            folderId,
            remoteFiles,
            ChecklistConstants.PROJECTS_FILE,
            Project.class,
            deduped.items(),
            latestRemote -> reconcileProjectsOnConflict(deduped.items(), latestRemote, now)));
    return deduped;
  }

  private List<Project> reconcileProjectsOnConflict(
      List<Project> base, List<Project> latestRemote, Instant now) throws SyncException {
    SyncMerger.DedupResult<Project> reDeduped =
        SyncMerger.deduplicateProjects(
            SyncMerger.mergeById(
                base, latestRemote, Project::id, Project::updatedAt, Project::deleted),
            now);
    io.saveProjects(reDeduped.items(), now);
    return reDeduped.items();
  }

  private SyncMerger.DedupResult<Category> syncCategories(
      String folderId, Map<String, DriveHttpClient.RemoteFile> remoteFiles, Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    List<Category> remote =
        io.downloadList(remoteFiles, ChecklistConstants.CATEGORIES_FILE, Category.class);
    List<Category> merged =
        SyncMerger.mergeById(
            io.loadCategories(), remote, Category::id, Category::updatedAt, Category::deleted);
    SyncMerger.DedupResult<Category> deduped = SyncMerger.deduplicateCategories(merged, now);
    io.saveCategories(deduped.items(), now);
    io.uploadJsonWithRetry(
        new SyncCollections.UploadSpec<>(
            folderId,
            remoteFiles,
            ChecklistConstants.CATEGORIES_FILE,
            Category.class,
            deduped.items(),
            latestRemote -> reconcileCategoriesOnConflict(deduped.items(), latestRemote, now)));
    return deduped;
  }

  private List<Category> reconcileCategoriesOnConflict(
      List<Category> base, List<Category> latestRemote, Instant now) throws SyncException {
    SyncMerger.DedupResult<Category> reDeduped =
        SyncMerger.deduplicateCategories(
            SyncMerger.mergeById(
                base, latestRemote, Category::id, Category::updatedAt, Category::deleted),
            now);
    io.saveCategories(reDeduped.items(), now);
    return reDeduped.items();
  }

  private int runRecurrenceAndUpload(
      String folderId,
      Map<String, DriveHttpClient.RemoteFile> remoteFiles,
      Set<String> sharedProjectIds,
      Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    try {
      RecurrenceEngine.GenerationResult result =
          RecurrenceEngine.generateDueTasks(
              repository.loadRecurringTasks(), repository.loadTasks(), LocalDate.now(clock), now);
      if (!result.changed()) {
        return 0;
      }
      repository.saveTasks(result.tasks(), now);
      repository.saveRecurringTasks(result.recurringTasks(), now);
      uploadPrivateRecurrence(folderId, remoteFiles, sharedProjectIds, result);
      return result.generatedCount();
    } catch (IOException ex) {
      throw new SyncException("Failed to persist post-sync recurring tasks", ex);
    }
  }

  private void uploadPrivateRecurrence(
      String folderId,
      Map<String, DriveHttpClient.RemoteFile> remoteFiles,
      Set<String> sharedProjectIds,
      RecurrenceEngine.GenerationResult result)
      throws AuthException, SyncException, SchemaVersionException {
    List<Task> privTasks =
        result.tasks().stream().filter(t -> !sharedProjectIds.contains(t.projectId())).toList();
    List<RecurringTask> privRecurring =
        result.recurringTasks().stream()
            .filter(rt -> !sharedProjectIds.contains(rt.projectId()))
            .toList();
    io.uploadJsonWithRetry(
        new SyncCollections.UploadSpec<>(
            folderId,
            remoteFiles,
            ChecklistConstants.TASKS_FILE,
            Task.class,
            privTasks,
            latest ->
                SyncMerger.mergeById(privTasks, latest, Task::id, Task::updatedAt, Task::deleted)));
    io.uploadJsonWithRetry(
        new SyncCollections.UploadSpec<>(
            folderId,
            remoteFiles,
            ChecklistConstants.RECURRING_TASKS_FILE,
            RecurringTask.class,
            privRecurring,
            latest ->
                SyncMerger.mergeById(
                    privRecurring,
                    latest,
                    RecurringTask::id,
                    RecurringTask::updatedAt,
                    RecurringTask::deleted)));
  }

  private <T> int syncCollection(
      String folderId,
      Map<String, DriveHttpClient.RemoteFile> remoteFiles,
      SyncCollections.EntitySyncSpec<T> spec,
      Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    List<T> remote =
        io.downloadList(remoteFiles, spec.filename(), spec.itemClass()).stream()
            .filter(item -> !spec.sharedFn().test(item))
            .map(spec.remapper())
            .toList();
    List<T> local = io.loadItems(spec.loader(), spec.filename());
    List<T> localShared = local.stream().filter(spec.sharedFn()).map(spec.remapper()).toList();
    List<T> localPrivate =
        local.stream().filter(item -> !spec.sharedFn().test(item)).map(spec.remapper()).toList();
    List<T> mergedPrivate = mergePrivateSlice(localPrivate, remote, spec, now);
    saveLocalCombined(spec, mergedPrivate, localShared);
    io.uploadJsonWithRetry(
        buildPrivateUploadSpec(
            new PrivateTarget(folderId, remoteFiles, now), spec, mergedPrivate, localShared));
    return 1;
  }

  private record PrivateTarget(
      String folderId, Map<String, DriveHttpClient.RemoteFile> remoteFiles, Instant now) {}

  private <T> SyncCollections.UploadSpec<T> buildPrivateUploadSpec(
      PrivateTarget target,
      SyncCollections.EntitySyncSpec<T> spec,
      List<T> mergedPrivate,
      List<T> localShared) {
    return new SyncCollections.UploadSpec<>(
        target.folderId(),
        target.remoteFiles(),
        spec.filename(),
        spec.itemClass(),
        mergedPrivate,
        latestRemote -> {
          List<T> filtered =
              latestRemote.stream()
                  .filter(item -> !spec.sharedFn().test(item))
                  .map(spec.remapper())
                  .toList();
          List<T> reMerged = mergePrivateSlice(mergedPrivate, filtered, spec, target.now());
          saveLocalCombined(spec, reMerged, localShared);
          return reMerged;
        });
  }

  private <T> List<T> mergePrivateSlice(
      List<T> localPrivate, List<T> remote, SyncCollections.EntitySyncSpec<T> spec, Instant now) {
    return LocalRepository.prune(
        SyncMerger.mergeById(
            localPrivate, remote, spec.idFn(), spec.updatedAtFn(), spec.deletedFn()),
        item -> spec.deletedFn().test(item),
        spec.updatedAtFn(),
        now);
  }

  private <T> void saveLocalCombined(
      SyncCollections.EntitySyncSpec<T> spec, List<T> privateItems, List<T> sharedItems)
      throws SyncException {
    List<T> combined = new ArrayList<>(privateItems.size() + sharedItems.size());
    combined.addAll(privateItems);
    combined.addAll(sharedItems);
    io.saveItems(spec.saver(), combined, spec.filename());
  }
}
