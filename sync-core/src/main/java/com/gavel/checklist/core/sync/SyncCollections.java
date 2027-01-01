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
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;

/** Sync collection descriptors shared by {@link DriveSyncEngine}. */
final class SyncCollections {

  private SyncCollections() {}

  @FunctionalInterface
  interface IoSupplier<T> {
    T load() throws IOException;
  }

  @FunctionalInterface
  interface IoConsumer<T> {
    void accept(T value) throws IOException;
  }

  @FunctionalInterface
  interface ConflictReconciler<T> {
    List<T> reconcile(List<T> latestRemote) throws SyncException;
  }

  record SyncScope(
      Map<String, String> projRemap,
      Map<String, String> catRemap,
      Set<String> sharedProjectIds,
      Instant now) {}

  record UploadSpec<T>(
      String folderId,
      Map<String, DriveHttpClient.RemoteFile> remoteFiles,
      String filename,
      Class<T> itemClass,
      List<T> items,
      ConflictReconciler<T> onConflict) {}

  record EntitySyncSpec<T>(
      String filename,
      Class<T> itemClass,
      IoSupplier<List<T>> loader,
      IoConsumer<List<T>> saver,
      Function<T, String> idFn,
      Function<T, Instant> updatedAtFn,
      Predicate<T> deletedFn,
      Predicate<T> sharedFn,
      Function<T, T> remapper,
      BiFunction<T, Instant, T> tombstoneFn) {}

  static List<EntitySyncSpec<?>> entitySpecs(LocalRepository repository, SyncScope scope) {
    return List.of(
        taskSpec(repository, scope),
        recurringSpec(repository, scope),
        templateSpec(repository, scope),
        noteSpec(repository, scope));
  }

  private static EntitySyncSpec<Task> taskSpec(LocalRepository repository, SyncScope scope) {
    return new EntitySyncSpec<>(
        ChecklistConstants.TASKS_FILE,
        Task.class,
        repository::loadTasks,
        items -> repository.saveTasks(items, scope.now()),
        Task::id,
        Task::updatedAt,
        Task::deleted,
        item -> scope.sharedProjectIds().contains(item.projectId()),
        item -> SyncMerger.remapTask(item, scope.projRemap(), scope.catRemap(), scope.now()),
        (t, ts) ->
            new Task(t.id(), t.title(), t.projectId(), t.categoryId(), t.dueDate(), ts, true));
  }

  private static EntitySyncSpec<RecurringTask> recurringSpec(
      LocalRepository repository, SyncScope scope) {
    return new EntitySyncSpec<>(
        ChecklistConstants.RECURRING_TASKS_FILE,
        RecurringTask.class,
        repository::loadRecurringTasks,
        items -> repository.saveRecurringTasks(items, scope.now()),
        RecurringTask::id,
        RecurringTask::updatedAt,
        RecurringTask::deleted,
        item -> scope.sharedProjectIds().contains(item.projectId()),
        item ->
            SyncMerger.remapRecurringTask(item, scope.projRemap(), scope.catRemap(), scope.now()),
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

  private static EntitySyncSpec<TaskTemplate> templateSpec(
      LocalRepository repository, SyncScope scope) {
    return new EntitySyncSpec<>(
        ChecklistConstants.TEMPLATES_FILE,
        TaskTemplate.class,
        repository::loadTemplates,
        items -> repository.saveTemplates(items, scope.now()),
        TaskTemplate::id,
        TaskTemplate::updatedAt,
        TaskTemplate::deleted,
        item -> SyncCollections.isSingleSharedTemplate(item, scope.sharedProjectIds()),
        item -> SyncMerger.remapTemplate(item, scope.projRemap(), scope.catRemap(), scope.now()),
        (tpl, ts) -> new TaskTemplate(tpl.id(), tpl.name(), tpl.items(), ts, true));
  }

  private static EntitySyncSpec<Note> noteSpec(LocalRepository repository, SyncScope scope) {
    return new EntitySyncSpec<>(
        ChecklistConstants.NOTES_FILE,
        Note.class,
        repository::loadNotes,
        items -> repository.saveNotes(items, scope.now()),
        Note::id,
        Note::updatedAt,
        Note::deleted,
        item -> item.projectId() != null && scope.sharedProjectIds().contains(item.projectId()),
        item -> SyncMerger.remapNote(item, scope.projRemap(), scope.catRemap(), scope.now()),
        (n, ts) -> new Note(n.id(), n.content(), n.projectId(), n.categoryId(), ts, true));
  }

  static EntitySyncSpec<CompletedLogEntry> completedLogSpec(
      LocalRepository repository, int year, SyncScope scope) {
    return new EntitySyncSpec<>(
        LocalRepository.completedLogFilename(year),
        CompletedLogEntry.class,
        () -> repository.loadCompletedLog(year),
        items -> repository.saveCompletedLog(year, items, scope.now()),
        CompletedLogEntry::id,
        CompletedLogEntry::updatedAt,
        CompletedLogEntry::deleted,
        item -> scope.sharedProjectIds().contains(item.projectId()),
        item -> SyncMerger.remapLogEntry(item, scope.projRemap(), scope.catRemap(), scope.now()),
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

  static boolean isSingleSharedTemplate(TaskTemplate tpl, Set<String> sharedIds) {
    if (tpl.items().isEmpty()) {
      return false;
    }
    String firstProj = tpl.items().get(0).projectId();
    return sharedIds.contains(firstProj)
        && tpl.items().stream().allMatch(i -> firstProj.equals(i.projectId()));
  }
}
