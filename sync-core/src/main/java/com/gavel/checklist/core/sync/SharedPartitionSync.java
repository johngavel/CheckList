/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.CompletedLogEntry;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SchemaVersionException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/** Partitioned collection sync for a single shared Project Google Drive folder. */
final class SharedPartitionSync {

  private final LocalRepository repository;
  private final DriveIoSupport io;

  SharedPartitionSync(LocalRepository repository, DriveIoSupport io) {
    this.repository = repository;
    this.io = io;
  }

  record SharedTarget(
      String folderId,
      Map<String, DriveHttpClient.RemoteFile> remoteFiles,
      String projectId,
      Map<String, String> catRemap,
      Instant now) {}

  int syncAll(SharedTarget target) throws AuthException, SyncException, SchemaVersionException {
    int count = 0;
    count += syncPartition(tasksSpec(target), target);
    count += syncPartition(recurringSpec(target), target);
    count += syncPartition(templatesSpec(target), target);
    count += syncPartition(notesSpec(target), target);
    for (int year : io.collectAllLogYears(target.remoteFiles())) {
      count += syncPartition(logSpec(target, year), target);
    }
    return count;
  }

  private PartitionSpec<Task> tasksSpec(SharedTarget target) {
    return new PartitionSpec<>(
        ChecklistConstants.TASKS_FILE,
        Task.class,
        repository::loadTasks,
        items -> repository.saveTasks(items, target.now()),
        Task::id,
        Task::updatedAt,
        Task::deleted,
        t -> target.projectId().equals(t.projectId()),
        t -> SyncMerger.remapTask(t, Map.of(), target.catRemap(), target.now()));
  }

  private PartitionSpec<RecurringTask> recurringSpec(SharedTarget target) {
    return new PartitionSpec<>(
        ChecklistConstants.RECURRING_TASKS_FILE,
        RecurringTask.class,
        repository::loadRecurringTasks,
        items -> repository.saveRecurringTasks(items, target.now()),
        RecurringTask::id,
        RecurringTask::updatedAt,
        RecurringTask::deleted,
        rt -> target.projectId().equals(rt.projectId()),
        rt -> SyncMerger.remapRecurringTask(rt, Map.of(), target.catRemap(), target.now()));
  }

  private PartitionSpec<TaskTemplate> templatesSpec(SharedTarget target) {
    return new PartitionSpec<>(
        ChecklistConstants.TEMPLATES_FILE,
        TaskTemplate.class,
        repository::loadTemplates,
        items -> repository.saveTemplates(items, target.now()),
        TaskTemplate::id,
        TaskTemplate::updatedAt,
        TaskTemplate::deleted,
        tpl -> tpl.items().stream().anyMatch(i -> target.projectId().equals(i.projectId())),
        tpl -> SyncMerger.remapTemplate(tpl, Map.of(), target.catRemap(), target.now()));
  }

  private PartitionSpec<Note> notesSpec(SharedTarget target) {
    return new PartitionSpec<>(
        ChecklistConstants.NOTES_FILE,
        Note.class,
        repository::loadNotes,
        items -> repository.saveNotes(items, target.now()),
        Note::id,
        Note::updatedAt,
        Note::deleted,
        n -> target.projectId().equals(n.projectId()),
        n -> SyncMerger.remapNote(n, Map.of(), target.catRemap(), target.now()));
  }

  private PartitionSpec<CompletedLogEntry> logSpec(SharedTarget target, int year) {
    return new PartitionSpec<>(
        LocalRepository.completedLogFilename(year),
        CompletedLogEntry.class,
        () -> repository.loadCompletedLog(year),
        items -> repository.saveCompletedLog(year, items, target.now()),
        CompletedLogEntry::id,
        CompletedLogEntry::updatedAt,
        CompletedLogEntry::deleted,
        e -> target.projectId().equals(e.projectId()),
        e -> SyncMerger.remapLogEntry(e, Map.of(), target.catRemap(), target.now()));
  }

  private record PartitionSpec<T>(
      String filename,
      Class<T> itemClass,
      SyncCollections.IoSupplier<List<T>> loader,
      SyncCollections.IoConsumer<List<T>> saver,
      Function<T, String> idFn,
      Function<T, Instant> updatedAtFn,
      Predicate<T> deletedFn,
      Predicate<T> belongsToProject,
      Function<T, T> remapper) {}

  private <T> int syncPartition(PartitionSpec<T> spec, SharedTarget target)
      throws AuthException, SyncException, SchemaVersionException {
    List<T> allLocal = io.loadItems(spec.loader(), spec.filename());
    List<T> otherItems =
        allLocal.stream().filter(item -> !spec.belongsToProject().test(item)).toList();
    List<T> localSlice = allLocal.stream().filter(spec.belongsToProject()).toList();
    List<T> remoteSlice =
        io.downloadList(target.remoteFiles(), spec.filename(), spec.itemClass()).stream()
            .filter(spec.belongsToProject())
            .map(spec.remapper())
            .toList();
    List<T> merged = mergeSlice(localSlice, remoteSlice, spec, target.now());
    if (merged.isEmpty() && !target.remoteFiles().containsKey(spec.filename())) {
      return 0;
    }
    saveCombined(spec, otherItems, merged);
    io.uploadJsonWithRetry(buildUploadSpec(spec, target, otherItems, merged));
    return 1;
  }

  private <T> List<T> mergeSlice(
      List<T> localSlice, List<T> remoteSlice, PartitionSpec<T> spec, Instant now) {
    return LocalRepository.prune(
        SyncMerger.mergeById(
            localSlice, remoteSlice, spec.idFn(), spec.updatedAtFn(), spec.deletedFn()),
        item -> spec.deletedFn().test(item),
        spec.updatedAtFn(),
        now);
  }

  private <T> void saveCombined(PartitionSpec<T> spec, List<T> otherItems, List<T> mergedSlice)
      throws SyncException {
    List<T> combined = new ArrayList<>(otherItems.size() + mergedSlice.size());
    combined.addAll(otherItems);
    combined.addAll(mergedSlice);
    io.saveItems(spec.saver(), combined, spec.filename());
  }

  private <T> SyncCollections.UploadSpec<T> buildUploadSpec(
      PartitionSpec<T> spec, SharedTarget target, List<T> otherItems, List<T> mergedSlice) {
    return new SyncCollections.UploadSpec<>(
        target.folderId(),
        target.remoteFiles(),
        spec.filename(),
        spec.itemClass(),
        mergedSlice,
        latestRemote -> {
          List<T> filteredRemote =
              latestRemote.stream().filter(spec.belongsToProject()).map(spec.remapper()).toList();
          List<T> reMerged = mergeSlice(mergedSlice, filteredRemote, spec, target.now());
          saveCombined(spec, otherItems, reMerged);
          return reMerged;
        });
  }
}
