/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.RecurringTask;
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
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.Predicate;

/** Personal-space Drive collection merge/upload and post-sync recurrence helpers. */
final class PersonalSyncSupport {

  record RecurrenceSyncOutcome(int generatedCount, boolean privChanged, boolean sharedChanged) {}

  private final LocalRepository repository;
  private final DriveIoSupport io;
  private final Clock clock;

  PersonalSyncSupport(LocalRepository repository, DriveIoSupport io, Clock clock) {
    this.repository = repository;
    this.io = io;
    this.clock = clock;
  }

  <T> int syncCollection(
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
    AtomicReference<PrivateSyncOutcome<T>> outcomeRef =
        new AtomicReference<>(io.runLocked(() -> mergeAndSavePrivate(spec, remote, now)));
    boolean uploaded =
        io.uploadJsonWithRetry(
            buildPrivateUploadSpec(
                new PrivateTarget(folderId, remoteFiles, now), spec, outcomeRef));
    return uploaded ? 1 : 0;
  }

  RecurrenceSyncOutcome runRecurrenceAndUpload(
      String folderId,
      Map<String, DriveHttpClient.RemoteFile> remoteFiles,
      Set<String> sharedProjectIds,
      Set<String> incompatibleFiles,
      Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    RecurrenceSyncOutcome outcome = computeAndSaveRecurrence(sharedProjectIds, now);
    if (!outcome.privChanged()) {
      return outcome;
    }
    List<Task> tasksSnapshot = io.runLocked(repository::loadTasks);
    List<RecurringTask> recSnapshot = io.runLocked(repository::loadRecurringTasks);
    uploadPrivateRecurrence(
        new RecurrenceUploadTarget(
            folderId,
            remoteFiles,
            sharedProjectIds,
            incompatibleFiles,
            tasksSnapshot,
            recSnapshot,
            now));
    return outcome;
  }

  private record RecurrenceUploadTarget(
      String folderId,
      Map<String, DriveHttpClient.RemoteFile> remoteFiles,
      Set<String> sharedProjectIds,
      Set<String> incompatibleFiles,
      List<Task> tasksSnapshot,
      List<RecurringTask> recSnapshot,
      Instant now) {}

  private RecurrenceSyncOutcome computeAndSaveRecurrence(Set<String> sharedProjectIds, Instant now)
      throws SyncException, SchemaVersionException {
    return io.runLocked(
        () -> {
          List<RecurringTask> beforeRec = repository.loadRecurringTasks();
          List<Task> beforeTasks = repository.loadTasks();
          RecurrenceEngine.GenerationResult gen =
              RecurrenceEngine.generateDueTasks(beforeRec, beforeTasks, LocalDate.now(clock), now);
          if (!gen.changed()) {
            return new RecurrenceSyncOutcome(0, false, false);
          }
          repository.saveTasks(gen.tasks(), now);
          repository.saveRecurringTasks(gen.recurringTasks(), now);
          boolean privChanged =
              hasSliceChanged(
                      beforeRec,
                      gen.recurringTasks(),
                      rt -> !sharedProjectIds.contains(rt.projectId()))
                  || hasSliceChanged(
                      beforeTasks, gen.tasks(), t -> !sharedProjectIds.contains(t.projectId()));
          boolean sharedChanged =
              hasSliceChanged(
                      beforeRec,
                      gen.recurringTasks(),
                      rt -> sharedProjectIds.contains(rt.projectId()))
                  || hasSliceChanged(
                      beforeTasks, gen.tasks(), t -> sharedProjectIds.contains(t.projectId()));
          return new RecurrenceSyncOutcome(gen.generatedCount(), privChanged, sharedChanged);
        });
  }

  private static <T> boolean hasSliceChanged(List<T> before, List<T> after, Predicate<T> selector) {
    return !before.stream()
        .filter(selector)
        .toList()
        .equals(after.stream().filter(selector).toList());
  }

  private void uploadPrivateRecurrence(RecurrenceUploadTarget target)
      throws AuthException, SyncException, SchemaVersionException {
    Set<String> sharedIds = target.sharedProjectIds();
    if (!target.incompatibleFiles().contains(ChecklistConstants.TASKS_FILE)) {
      List<Task> privTasks =
          target.tasksSnapshot().stream().filter(t -> !sharedIds.contains(t.projectId())).toList();
      uploadPrivTasks(target, privTasks, sharedIds);
    }
    if (!target.incompatibleFiles().contains(ChecklistConstants.RECURRING_TASKS_FILE)) {
      List<RecurringTask> privRecurring =
          target.recSnapshot().stream().filter(rt -> !sharedIds.contains(rt.projectId())).toList();
      uploadPrivRecurring(target, privRecurring, sharedIds);
    }
  }

  private void uploadPrivTasks(
      RecurrenceUploadTarget target, List<Task> privTasks, Set<String> sharedIds)
      throws AuthException, SyncException, SchemaVersionException {
    SyncCollections.IoSupplier<List<Task>> loadTasks = repository::loadTasks;
    SyncCollections.IoConsumer<List<Task>> saveTasks =
        items -> repository.saveTasks(items, target.now());
    io.uploadJsonWithRetry(
        new SyncCollections.UploadSpec<>(
            target.folderId(),
            target.remoteFiles(),
            ChecklistConstants.TASKS_FILE,
            Task.class,
            privTasks,
            latest ->
                reconcilePrivateSlice(
                    new RecurrenceReconcileSpec<>(
                        privTasks,
                        latest,
                        loadTasks,
                        saveTasks,
                        t -> sharedIds.contains(t.projectId()),
                        Task::id,
                        Task::updatedAt,
                        Task::deleted),
                    target.now())));
  }

  private void uploadPrivRecurring(
      RecurrenceUploadTarget target, List<RecurringTask> privRecurring, Set<String> sharedIds)
      throws AuthException, SyncException, SchemaVersionException {
    SyncCollections.IoSupplier<List<RecurringTask>> loadRec = repository::loadRecurringTasks;
    SyncCollections.IoConsumer<List<RecurringTask>> saveRec =
        items -> repository.saveRecurringTasks(items, target.now());
    io.uploadJsonWithRetry(
        new SyncCollections.UploadSpec<>(
            target.folderId(),
            target.remoteFiles(),
            ChecklistConstants.RECURRING_TASKS_FILE,
            RecurringTask.class,
            privRecurring,
            latest ->
                reconcilePrivateSlice(
                    new RecurrenceReconcileSpec<>(
                        privRecurring,
                        latest,
                        loadRec,
                        saveRec,
                        rt -> sharedIds.contains(rt.projectId()),
                        RecurringTask::id,
                        RecurringTask::updatedAt,
                        RecurringTask::deleted),
                    target.now())));
  }

  private record RecurrenceReconcileSpec<T>(
      List<T> pendingPriv,
      List<T> latestRemote,
      SyncCollections.IoSupplier<List<T>> loader,
      SyncCollections.IoConsumer<List<T>> saver,
      Predicate<T> sharedFn,
      Function<T, String> idFn,
      Function<T, Instant> updatedAtFn,
      Predicate<T> deletedFn) {}

  private <T> List<T> reconcilePrivateSlice(RecurrenceReconcileSpec<T> spec, Instant now)
      throws SyncException {
    List<T> latestPriv =
        spec.latestRemote().stream().filter(item -> !spec.sharedFn().test(item)).toList();
    try {
      return io.runLocked(
          () -> {
            List<T> currentAll = spec.loader().load();
            List<T> currentShared = currentAll.stream().filter(spec.sharedFn()).toList();
            List<T> currentPriv =
                currentAll.stream().filter(item -> !spec.sharedFn().test(item)).toList();
            List<T> basePriv =
                SyncMerger.mergeById(
                    spec.pendingPriv(),
                    currentPriv,
                    spec.idFn(),
                    spec.updatedAtFn(),
                    spec.deletedFn());
            List<T> mergedPriv =
                LocalRepository.prune(
                    SyncMerger.mergeById(
                        basePriv, latestPriv, spec.idFn(), spec.updatedAtFn(), spec.deletedFn()),
                    item -> spec.deletedFn().test(item),
                    spec.updatedAtFn(),
                    now);
            List<T> combined = new ArrayList<>(mergedPriv.size() + currentShared.size());
            combined.addAll(mergedPriv);
            combined.addAll(currentShared);
            spec.saver().accept(combined);
            return mergedPriv;
          });
    } catch (SchemaVersionException ex) {
      throw new SyncException("Incompatible local schema version", ex);
    }
  }

  private record PrivateSyncOutcome<T>(
      List<T> mergedPrivate, List<T> uploadPrivate, List<T> localShared) {}

  private record PrivateTarget(
      String folderId, Map<String, DriveHttpClient.RemoteFile> remoteFiles, Instant now) {}

  private <T> PrivateSyncOutcome<T> mergeAndSavePrivate(
      SyncCollections.EntitySyncSpec<T> spec, List<T> remotePrivate, Instant now)
      throws IOException {
    List<T> local = spec.loader().load();
    Map<String, T> sharedById = new HashMap<>();
    List<T> localPrivate = new ArrayList<>();
    for (T item : local) {
      T remapped = spec.remapper().apply(item);
      if (spec.sharedFn().test(remapped)) {
        sharedById.put(spec.idFn().apply(remapped), remapped);
      } else {
        localPrivate.add(remapped);
      }
    }
    List<T> movedTombstones = new ArrayList<>();
    List<T> filteredRemote =
        filterMovedRemotePrivate(remotePrivate, sharedById, spec, movedTombstones);
    List<T> mergedPrivate = mergePrivateSlice(localPrivate, filteredRemote, spec, now);
    List<T> uploadPrivate =
        movedTombstones.isEmpty()
            ? mergedPrivate
            : mergePrivateSlice(mergedPrivate, movedTombstones, spec, now);
    List<T> remainingShared = List.copyOf(sharedById.values());
    saveCombinedDirect(spec, mergedPrivate, remainingShared);
    return new PrivateSyncOutcome<>(mergedPrivate, uploadPrivate, remainingShared);
  }

  private <T> List<T> filterMovedRemotePrivate(
      List<T> remotePrivate,
      Map<String, T> sharedById,
      SyncCollections.EntitySyncSpec<T> spec,
      List<T> movedTombstones) {
    List<T> filtered = new ArrayList<>(remotePrivate.size());
    for (T item : remotePrivate) {
      String id = spec.idFn().apply(item);
      T sharedCopy = sharedById.get(id);
      if (sharedCopy == null) {
        filtered.add(item);
        continue;
      }
      Instant sharedAt = spec.updatedAtFn().apply(sharedCopy);
      if (spec.updatedAtFn().apply(item).isAfter(sharedAt)) {
        sharedById.remove(id);
        filtered.add(item);
      } else if (!spec.deletedFn().test(item)) {
        movedTombstones.add(spec.tombstoneFn().apply(item, sharedAt));
      }
    }
    return filtered;
  }

  private <T> SyncCollections.UploadSpec<T> buildPrivateUploadSpec(
      PrivateTarget target,
      SyncCollections.EntitySyncSpec<T> spec,
      AtomicReference<PrivateSyncOutcome<T>> outcomeRef) {
    return new SyncCollections.UploadSpec<>(
        target.folderId(),
        target.remoteFiles(),
        spec.filename(),
        spec.itemClass(),
        outcomeRef.get().uploadPrivate(),
        latestRemote -> {
          List<T> filtered =
              latestRemote.stream()
                  .filter(item -> !spec.sharedFn().test(item))
                  .map(spec.remapper())
                  .toList();
          try {
            PrivateSyncOutcome<T> next =
                io.runLocked(() -> mergeAndSavePrivate(spec, filtered, target.now()));
            outcomeRef.set(next);
            return next.uploadPrivate();
          } catch (SchemaVersionException ex) {
            throw new SyncException("Incompatible local schema version", ex);
          }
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

  private <T> void saveCombinedDirect(
      SyncCollections.EntitySyncSpec<T> spec, List<T> privateItems, List<T> sharedItems)
      throws IOException {
    List<T> combined = new ArrayList<>(privateItems.size() + sharedItems.size());
    combined.addAll(privateItems);
    combined.addAll(sharedItems);
    spec.saver().accept(combined);
  }
}
