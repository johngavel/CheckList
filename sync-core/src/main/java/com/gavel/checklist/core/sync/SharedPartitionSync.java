/*
 * Copyright (c) 2026-2027 John J. Gavel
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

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
      SharedCategorySync.CategoryRemaps catRemaps,
      Instant now) {}

  int syncAll(SharedTarget target) throws AuthException, SyncException, SchemaVersionException {
    int count = 0;
    SchemaVersionException schemaFailure = null;
    for (PartitionSpec<?> spec :
        List.of(
            tasksSpec(target), recurringSpec(target), templatesSpec(target), notesSpec(target))) {
      try {
        count += syncPartition(spec, target);
      } catch (SchemaVersionException ex) {
        if (schemaFailure == null) {
          schemaFailure = ex;
        }
      }
    }
    for (int year : io.collectAllLogYears(target.remoteFiles())) {
      try {
        count += syncPartition(logSpec(target, year), target);
      } catch (SchemaVersionException ex) {
        if (schemaFailure == null) {
          schemaFailure = ex;
        }
      }
    }
    if (schemaFailure != null) {
      throw schemaFailure;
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
        new Remappers<>(
            t -> SyncMerger.remapTask(t, Map.of(), target.catRemaps().downloadRemap(), null),
            t -> SyncMerger.remapTask(t, Map.of(), target.catRemaps().uploadRemap(), null)),
        (t, ts) ->
            new Task(t.id(), t.title(), t.projectId(), t.categoryId(), t.dueDate(), ts, true));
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
        new Remappers<>(
            rt ->
                SyncMerger.remapRecurringTask(
                    rt, Map.of(), target.catRemaps().downloadRemap(), null),
            rt ->
                SyncMerger.remapRecurringTask(
                    rt, Map.of(), target.catRemaps().uploadRemap(), null)),
        (rt, ts) ->
            new RecurringTask(
                rt.id(),
                rt.title(),
                rt.projectId(),
                rt.categoryId(),
                rt.startDate(),
                rt.frequency(),
                rt.customIntervalDays(),
                rt.nextRunDate(),
                ts,
                true));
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
        tpl -> SyncCollections.isSingleSharedTemplate(tpl, Set.of(target.projectId())),
        new Remappers<>(
            tpl ->
                SyncMerger.remapTemplate(tpl, Map.of(), target.catRemaps().downloadRemap(), null),
            tpl -> SyncMerger.remapTemplate(tpl, Map.of(), target.catRemaps().uploadRemap(), null)),
        (tpl, ts) -> new TaskTemplate(tpl.id(), tpl.name(), tpl.items(), ts, true));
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
        new Remappers<>(
            n -> SyncMerger.remapNote(n, Map.of(), target.catRemaps().downloadRemap(), null),
            n -> SyncMerger.remapNote(n, Map.of(), target.catRemaps().uploadRemap(), null)),
        (n, ts) -> new Note(n.id(), n.content(), n.projectId(), n.categoryId(), ts, true));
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
        new Remappers<>(
            e -> SyncMerger.remapLogEntry(e, Map.of(), target.catRemaps().downloadRemap(), null),
            e -> SyncMerger.remapLogEntry(e, Map.of(), target.catRemaps().uploadRemap(), null)),
        (e, ts) ->
            new CompletedLogEntry(
                e.id(),
                e.taskId(),
                e.taskTitle(),
                e.projectId(),
                e.projectName(),
                e.categoryId(),
                e.categoryName(),
                e.completedAt(),
                ts,
                true));
  }

  private record Remappers<T>(UnaryOperator<T> download, UnaryOperator<T> upload) {}

  private record PartitionSpec<T>(
      String filename,
      Class<T> itemClass,
      SyncCollections.IoSupplier<List<T>> loader,
      SyncCollections.IoConsumer<List<T>> saver,
      Function<T, String> idFn,
      Function<T, Instant> updatedAtFn,
      Predicate<T> deletedFn,
      Predicate<T> belongsToProject,
      Remappers<T> remappers,
      BiFunction<T, Instant, T> remoteTombstoner) {}

  private record PartitionOutcome<T>(
      List<T> merged, List<T> effectiveRemote, List<T> uploadItems, boolean movedOutFromRemote) {}

  private <T> int syncPartition(PartitionSpec<T> spec, SharedTarget target)
      throws AuthException, SyncException, SchemaVersionException {
    List<T> rawRemote =
        io.downloadList(target.remoteFiles(), spec.filename(), spec.itemClass()).stream()
            .filter(spec.belongsToProject())
            .toList();
    List<T> remoteSlice = rawRemote.stream().map(spec.remappers().download()).toList();
    AtomicReference<PartitionOutcome<T>> outcomeRef =
        new AtomicReference<>(
            io.runLocked(() -> mergeAndSavePartition(spec, remoteSlice, target.now())));
    PartitionOutcome<T> initial = outcomeRef.get();
    boolean remoteMissing = !target.remoteFiles().containsKey(spec.filename());
    if (initial.uploadItems().isEmpty() && remoteMissing) {
      return 0;
    }
    if (remoteMissing || !initial.uploadItems().equals(rawRemote) || initial.movedOutFromRemote()) {
      io.uploadJsonWithRetry(buildUploadSpec(spec, target, outcomeRef));
    }
    return 1;
  }

  private <T> PartitionOutcome<T> mergeAndSavePartition(
      PartitionSpec<T> spec, List<T> remoteSlice, Instant now) throws java.io.IOException {
    List<T> allLocal = spec.loader().load();
    Map<String, T> otherById = new HashMap<>();
    List<T> localSlice = new ArrayList<>();
    for (T item : allLocal) {
      if (spec.belongsToProject().test(item)) {
        localSlice.add(item);
      } else {
        otherById.put(spec.idFn().apply(item), item);
      }
    }
    List<T> effectiveRemote = new ArrayList<>(remoteSlice.size());
    List<T> movedTombstones = new ArrayList<>();
    filterCrossPartitionMoves(spec, remoteSlice, otherById, effectiveRemote, movedTombstones);
    List<T> merged = mergeSlice(localSlice, effectiveRemote, spec, now);
    if (!merged.equals(localSlice) || otherById.size() + localSlice.size() != allLocal.size()) {
      List<T> combined = new ArrayList<>(otherById.size() + merged.size());
      combined.addAll(otherById.values());
      combined.addAll(merged);
      spec.saver().accept(combined);
    }
    List<T> rawUploadItems =
        movedTombstones.isEmpty() ? merged : mergeSlice(merged, movedTombstones, spec, now);
    List<T> uploadItems = rawUploadItems.stream().map(spec.remappers().upload()).toList();
    return new PartitionOutcome<>(merged, effectiveRemote, uploadItems, !movedTombstones.isEmpty());
  }

  private <T> void filterCrossPartitionMoves(
      PartitionSpec<T> spec,
      List<T> remoteSlice,
      Map<String, T> otherById,
      List<T> effectiveRemote,
      List<T> movedTombstones) {
    for (T item : remoteSlice) {
      String id = spec.idFn().apply(item);
      T otherCopy = otherById.get(id);
      if (otherCopy == null) {
        effectiveRemote.add(item);
        continue;
      }
      Instant remoteAt = spec.updatedAtFn().apply(item);
      Instant otherAt = spec.updatedAtFn().apply(otherCopy);
      if (remoteAt.isAfter(otherAt)) {
        otherById.remove(id);
        effectiveRemote.add(item);
      } else if (!spec.deletedFn().test(item)) {
        movedTombstones.add(spec.remoteTombstoner().apply(item, otherAt));
      }
    }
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

  private <T> SyncCollections.UploadSpec<T> buildUploadSpec(
      PartitionSpec<T> spec, SharedTarget target, AtomicReference<PartitionOutcome<T>> outcomeRef) {
    return new SyncCollections.UploadSpec<>(
        target.folderId(),
        target.remoteFiles(),
        spec.filename(),
        spec.itemClass(),
        outcomeRef.get().uploadItems(),
        latestRemote -> {
          List<T> filteredRemote =
              latestRemote.stream()
                  .filter(spec.belongsToProject())
                  .map(spec.remappers().download())
                  .toList();
          try {
            PartitionOutcome<T> next =
                io.runLocked(() -> mergeAndSavePartition(spec, filteredRemote, target.now()));
            outcomeRef.set(next);
            return next.uploadItems();
          } catch (SchemaVersionException ex) {
            throw new SyncException("Incompatible local schema version", ex);
          }
        });
  }
}
