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
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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

  record SyncTarget(String folderId, Map<String, String> remoteFiles, String filename) {}

  record EntitySyncSpec<T>(
      String filename,
      Class<T> itemClass,
      IoSupplier<List<T>> loader,
      IoConsumer<List<T>> saver,
      Function<T, String> idFn,
      Function<T, Instant> updatedAtFn,
      Predicate<T> deletedFn,
      Function<T, T> remapper) {}

  static List<EntitySyncSpec<?>> entitySpecs(
      LocalRepository repository,
      Map<String, String> projRemap,
      Map<String, String> catRemap,
      Instant now) {
    return List.of(
        new EntitySyncSpec<>(
            ChecklistConstants.TASKS_FILE,
            Task.class,
            repository::loadTasks,
            items -> repository.saveTasks(items, now),
            Task::id,
            Task::updatedAt,
            Task::deleted,
            item -> SyncMerger.remapTask(item, projRemap, catRemap, now)),
        new EntitySyncSpec<>(
            ChecklistConstants.RECURRING_TASKS_FILE,
            RecurringTask.class,
            repository::loadRecurringTasks,
            items -> repository.saveRecurringTasks(items, now),
            RecurringTask::id,
            RecurringTask::updatedAt,
            RecurringTask::deleted,
            item -> SyncMerger.remapRecurringTask(item, projRemap, catRemap, now)),
        new EntitySyncSpec<>(
            ChecklistConstants.TEMPLATES_FILE,
            TaskTemplate.class,
            repository::loadTemplates,
            items -> repository.saveTemplates(items, now),
            TaskTemplate::id,
            TaskTemplate::updatedAt,
            TaskTemplate::deleted,
            item -> SyncMerger.remapTemplate(item, projRemap, catRemap, now)),
        new EntitySyncSpec<>(
            ChecklistConstants.NOTES_FILE,
            Note.class,
            repository::loadNotes,
            items -> repository.saveNotes(items, now),
            Note::id,
            Note::updatedAt,
            Note::deleted,
            item -> SyncMerger.remapNote(item, projRemap, catRemap, now)));
  }

  static EntitySyncSpec<CompletedLogEntry> completedLogSpec(
      LocalRepository repository,
      int year,
      Map<String, String> projRemap,
      Map<String, String> catRemap,
      Instant now) {
    return new EntitySyncSpec<>(
        LocalRepository.completedLogFilename(year),
        CompletedLogEntry.class,
        () -> repository.loadCompletedLog(year),
        items -> repository.saveCompletedLog(year, items, now),
        CompletedLogEntry::id,
        CompletedLogEntry::updatedAt,
        CompletedLogEntry::deleted,
        item -> SyncMerger.remapLogEntry(item, projRemap, catRemap, now));
  }
}
