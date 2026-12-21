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
import com.gavel.checklist.core.storage.JsonStore;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SchemaVersionException;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Coordinates single-flight two-way Google Drive JSON synchronization and recurrence catch-up. */
public final class DriveSyncEngine {

  private final LocalRepository repository;
  private final DriveHttpClient driveClient;
  private final Clock clock;
  private final JsonStore jsonStore = new JsonStore();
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
  }

  /** Executes two-way synchronization with single-flight coalescing (max one follow-up). */
  public SyncResult syncNow() throws AuthException, SyncException, SchemaVersionException {
    synchronized (syncMonitor) {
      if (syncRunning) {
        syncPending = true;
        waitUntilIdle();
        SyncState state = loadSyncStateOrThrow();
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
    SyncState syncState = loadSyncStateOrThrow();
    if (!syncState.syncEnabled()) {
      return new SyncResult(false, syncState.lastSyncAt(), 0, 0, coalescedRetry);
    }
    Instant now = clock.instant();
    ensureLocalInitialized(now);
    String folderId =
        driveClient.findOrCreateFolder(
            ChecklistConstants.DRIVE_FOLDER_NAME, syncState.driveFolderId());
    Map<String, String> remoteFiles = new HashMap<>(driveClient.listFiles(folderId));
    int filesSynced = 0;

    SyncMerger.DedupResult<Project> projectSync = syncProjects(folderId, remoteFiles, now);
    filesSynced++;
    SyncMerger.DedupResult<Category> categorySync = syncCategories(folderId, remoteFiles, now);
    filesSynced++;

    for (SyncCollections.EntitySyncSpec<?> spec :
        SyncCollections.entitySpecs(
            repository, projectSync.idRemap(), categorySync.idRemap(), now)) {
      filesSynced += syncCollection(folderId, remoteFiles, spec, now);
    }
    filesSynced +=
        syncCompletedLogs(
            folderId, remoteFiles, projectSync.idRemap(), categorySync.idRemap(), now);

    int generated = runRecurrenceAndUpload(folderId, remoteFiles, now);
    Instant finishedAt = clock.instant();
    saveSyncStateOrThrow(new SyncState(true, folderId, finishedAt));
    return new SyncResult(true, finishedAt, filesSynced, generated, coalescedRetry);
  }

  private SyncMerger.DedupResult<Project> syncProjects(
      String folderId, Map<String, String> remoteFiles, Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    List<Project> remote =
        downloadList(remoteFiles, ChecklistConstants.PROJECTS_FILE, Project.class);
    List<Project> merged =
        SyncMerger.mergeById(
            readLocalProjects(), remote, Project::id, Project::updatedAt, Project::deleted);
    SyncMerger.DedupResult<Project> deduped = SyncMerger.deduplicateProjects(merged, now);
    SyncCollections.SyncTarget target =
        new SyncCollections.SyncTarget(folderId, remoteFiles, ChecklistConstants.PROJECTS_FILE);
    writeLocalAndUpload(
        target, deduped.items(), Project.class, items -> repository.saveProjects(items, now));
    return deduped;
  }

  private SyncMerger.DedupResult<Category> syncCategories(
      String folderId, Map<String, String> remoteFiles, Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    List<Category> remote =
        downloadList(remoteFiles, ChecklistConstants.CATEGORIES_FILE, Category.class);
    List<Category> merged =
        SyncMerger.mergeById(
            readLocalCategories(), remote, Category::id, Category::updatedAt, Category::deleted);
    SyncMerger.DedupResult<Category> deduped = SyncMerger.deduplicateCategories(merged, now);
    SyncCollections.SyncTarget target =
        new SyncCollections.SyncTarget(folderId, remoteFiles, ChecklistConstants.CATEGORIES_FILE);
    writeLocalAndUpload(
        target, deduped.items(), Category.class, items -> repository.saveCategories(items, now));
    return deduped;
  }

  private int syncCompletedLogs(
      String folderId,
      Map<String, String> remoteFiles,
      Map<String, String> projRemap,
      Map<String, String> catRemap,
      Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    int count = 0;
    for (int year : collectAllLogYears(remoteFiles)) {
      SyncCollections.EntitySyncSpec<?> spec =
          SyncCollections.completedLogSpec(repository, year, projRemap, catRemap, now);
      count += syncCollection(folderId, remoteFiles, spec, now);
    }
    return count;
  }

  private int runRecurrenceAndUpload(String folderId, Map<String, String> remoteFiles, Instant now)
      throws AuthException, SyncException {
    try {
      RecurrenceEngine.GenerationResult result =
          RecurrenceEngine.generateDueTasks(
              repository.loadRecurringTasks(), repository.loadTasks(), LocalDate.now(clock), now);
      if (!result.changed()) {
        return 0;
      }
      repository.saveTasks(result.tasks(), now);
      repository.saveRecurringTasks(result.recurringTasks(), now);
      uploadJson(
          new SyncCollections.SyncTarget(folderId, remoteFiles, ChecklistConstants.TASKS_FILE),
          jsonStore.toListJson(result.tasks(), Task.class));
      uploadJson(
          new SyncCollections.SyncTarget(
              folderId, remoteFiles, ChecklistConstants.RECURRING_TASKS_FILE),
          jsonStore.toListJson(result.recurringTasks(), RecurringTask.class));
      return result.generatedCount();
    } catch (IOException ex) {
      throw new SyncException("Failed to persist post-sync recurring tasks", ex);
    }
  }

  private <T> int syncCollection(
      String folderId,
      Map<String, String> remoteFiles,
      SyncCollections.EntitySyncSpec<T> spec,
      Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    List<T> remote = downloadList(remoteFiles, spec.filename(), spec.itemClass());
    List<T> local = loadLocalSpec(spec);
    List<T> remappedLocal = local.stream().map(spec.remapper()).toList();
    List<T> remappedRemote = remote.stream().map(spec.remapper()).toList();
    List<T> merged =
        SyncMerger.mergeById(
            remappedLocal, remappedRemote, spec.idFn(), spec.updatedAtFn(), spec.deletedFn());
    List<T> pruned =
        LocalRepository.prune(merged, item -> spec.deletedFn().test(item), spec.updatedAtFn(), now);
    SyncCollections.SyncTarget target =
        new SyncCollections.SyncTarget(folderId, remoteFiles, spec.filename());
    writeLocalAndUpload(target, pruned, spec.itemClass(), spec.saver());
    return 1;
  }

  private <T> List<T> loadLocalSpec(SyncCollections.EntitySyncSpec<T> spec)
      throws SyncException, SchemaVersionException {
    try {
      return spec.loader().load();
    } catch (SchemaVersionException ex) {
      throw ex;
    } catch (IOException ex) {
      throw new SyncException("Failed to load local file " + spec.filename(), ex);
    }
  }

  private <T> List<T> downloadList(
      Map<String, String> remoteFiles, String filename, Class<T> itemClass)
      throws AuthException, SyncException, SchemaVersionException {
    String fileId = remoteFiles.get(filename);
    if (fileId == null) {
      return List.of();
    }
    String raw = driveClient.downloadFileContent(fileId);
    try {
      return jsonStore.parseListJson(raw, itemClass);
    } catch (SchemaVersionException ex) {
      throw ex;
    } catch (IOException ex) {
      throw new SyncException("Failed to parse remote file " + filename, ex);
    }
  }

  private <T> void writeLocalAndUpload(
      SyncCollections.SyncTarget target,
      List<T> items,
      Class<T> itemClass,
      SyncCollections.IoConsumer<List<T>> saver)
      throws AuthException, SyncException {
    try {
      saver.accept(items);
    } catch (IOException ex) {
      throw new SyncException("Failed to save local file " + target.filename(), ex);
    }
    uploadJson(target, jsonStore.toListJson(items, itemClass));
  }

  private void uploadJson(SyncCollections.SyncTarget target, String json)
      throws AuthException, SyncException {
    String fileId = target.remoteFiles().get(target.filename());
    if (fileId == null) {
      String createdId = driveClient.createJsonFile(target.folderId(), target.filename(), json);
      target.remoteFiles().put(target.filename(), createdId);
    } else {
      driveClient.updateJsonFile(fileId, json);
    }
  }

  private Set<Integer> collectAllLogYears(Map<String, String> remoteFiles) throws SyncException {
    Set<Integer> years = new HashSet<>();
    try {
      years.addAll(repository.listCompletedLogYears());
    } catch (IOException ex) {
      throw new SyncException("Failed to scan local completed log years", ex);
    }
    for (String name : remoteFiles.keySet()) {
      Integer year = LocalRepository.parseCompletedLogYear(name);
      if (year != null) {
        years.add(year);
      }
    }
    return years;
  }

  private SyncState loadSyncStateOrThrow() throws SyncException {
    try {
      return repository.loadSyncState();
    } catch (IOException ex) {
      throw new SyncException("Failed to load local sync state", ex);
    }
  }

  private void saveSyncStateOrThrow(SyncState state) throws SyncException {
    try {
      repository.saveSyncState(state);
    } catch (IOException ex) {
      throw new SyncException("Failed to save local sync state", ex);
    }
  }

  private void ensureLocalInitialized(Instant now) throws SyncException {
    try {
      repository.ensureInitialized(now);
    } catch (IOException ex) {
      throw new SyncException("Failed to initialize local repository", ex);
    }
  }

  private List<Project> readLocalProjects() throws SyncException, SchemaVersionException {
    try {
      return repository.loadProjects();
    } catch (SchemaVersionException ex) {
      throw ex;
    } catch (IOException ex) {
      throw new SyncException("Failed to load local projects", ex);
    }
  }

  private List<Category> readLocalCategories() throws SyncException, SchemaVersionException {
    try {
      return repository.loadCategories();
    } catch (SchemaVersionException ex) {
      throw ex;
    } catch (IOException ex) {
      throw new SyncException("Failed to load local categories", ex);
    }
  }
}
