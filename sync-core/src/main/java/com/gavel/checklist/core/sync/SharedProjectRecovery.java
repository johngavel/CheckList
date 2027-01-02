/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.CompletedLogEntry;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SchemaVersionException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Copies a shared project and all of its local entities into a new private project when the owner
 * leaves the shared space or revokes/trashes Google Drive folder access.
 */
public final class SharedProjectRecovery {

  private static final int MAX_COPY_SUFFIX = 99;

  private SharedProjectRecovery() {}

  static void cleanupDeletedSharedProjects(
      LocalRepository repository, DriveIoSupport io, List<Project> projects, Instant now)
      throws SyncException, SchemaVersionException {
    for (Project project : projects) {
      if (project.deleted() && project.isShared()) {
        io.runLocked(
            () -> {
              repository.removeProjectEntities(project.id(), now);
              return null;
            });
      }
    }
  }

  static Set<String> sharedProjectIds(List<Project> projects, boolean activeFolderIdsOnly) {
    Set<String> ids = new HashSet<>();
    for (Project project : projects) {
      if (project.isShared() && (!activeFolderIdsOnly || !project.deleted())) {
        ids.add(activeFolderIdsOnly ? project.sharedFolderId() : project.id());
      }
    }
    return ids;
  }

  static void convertToPrivate(LocalRepository repository, String projectId, Instant now)
      throws SyncException {
    try {
      copySharedProjectToPrivate(repository, projectId, now);
    } catch (IOException ex) {
      throw new SyncException("Failed to preserve shared project locally", ex);
    }
  }

  static boolean notifyOwnerLeaving(
      LocalRepository repository,
      DriveHttpClient driveClient,
      DriveIoSupport io,
      String projectId,
      Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    Project project =
        io.loadProjects().stream()
            .filter(p -> p.id().equals(projectId) && !p.deleted() && p.isShared())
            .findFirst()
            .orElse(null);
    if (project == null) {
      return true;
    }
    String folderId = project.sharedFolderId();
    if (!driveClient.inspectFolder(folderId).ownedByMe()) {
      return true;
    }
    Map<String, DriveHttpClient.RemoteFile> remoteFiles =
        new HashMap<>(driveClient.listFileEntries(folderId));
    List<Project> remote =
        io.downloadList(remoteFiles, ChecklistConstants.SHARED_PROJECT_FILE, Project.class);
    Instant maxExisting = project.updatedAt();
    for (Project r : remote) {
      if (r.updatedAt().isAfter(maxExisting)) {
        maxExisting = r.updatedAt();
      }
    }
    Instant deleteStamp = now.isAfter(maxExisting) ? now : maxExisting.plusMillis(1);
    Project deletedDescriptor =
        new Project(project.id(), project.name(), folderId, deleteStamp, true);
    SharedProjectSync.uploadProjectDescriptor(io, folderId, remoteFiles, deletedDescriptor);
    return true;
  }

  /**
   * Atomically converts a local shared project and all its active entities into a new private
   * project using deterministic IDs so multiple devices recovering offline merge without
   * duplicates.
   */
  public static Project copySharedProjectToPrivate(
      LocalRepository repository, String sharedProjectId, Instant now) throws IOException {
    return repository.runLocked(
        () -> {
          List<Project> allProjects = repository.loadProjects();
          Project source = findProject(allProjects, sharedProjectId);
          if (source == null) {
            return null;
          }
          String newId = privateCopyUuid(sharedProjectId, "project", sharedProjectId);
          String uniqueName = resolvePrivateCopyName(source.name(), sharedProjectId, allProjects);
          Project tombstone =
              new Project(source.id(), source.name(), source.sharedFolderId(), now, true);
          Project privateCopy = new Project(newId, uniqueName, null, now, false);
          saveUpdatedProjects(repository, allProjects, tombstone, privateCopy, now);
          copyTasks(repository, sharedProjectId, newId, now);
          copyRecurringTasks(repository, sharedProjectId, newId, now);
          copyNotes(repository, sharedProjectId, newId, now);
          copyTemplates(repository, sharedProjectId, newId, now);
          copyCompletedLogs(repository, sharedProjectId, newId, uniqueName, now);
          repository.removeProjectEntities(sharedProjectId, now);
          clearSharedSyncTimestamp(repository, source.sharedFolderId());
          return privateCopy;
        });
  }

  private static String privateCopyUuid(String sharedProjectId, String kind, String oldId) {
    String seed = "private-copy:" + sharedProjectId + ":" + kind + ":" + oldId;
    return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8)).toString();
  }

  private static Project findProject(List<Project> allProjects, String projectId) {
    for (Project p : allProjects) {
      if (p.id().equals(projectId) && !p.deleted()) {
        return p;
      }
    }
    return null;
  }

  private static void saveUpdatedProjects(
      LocalRepository repository,
      List<Project> existing,
      Project tombstone,
      Project privateCopy,
      Instant now)
      throws IOException {
    List<Project> next = new ArrayList<>(existing.size() + 1);
    boolean addedCopy = false;
    for (Project p : existing) {
      if (p.id().equals(tombstone.id())) {
        next.add(tombstone);
      } else if (p.id().equals(privateCopy.id())) {
        next.add(privateCopy);
        addedCopy = true;
      } else {
        next.add(p);
      }
    }
    if (!addedCopy) {
      next.add(privateCopy);
    }
    repository.saveProjects(next, now);
  }

  private static <T> void upsertById(
      List<T> items, java.util.function.Function<T, String> idFn, T replacement) {
    String targetId = idFn.apply(replacement);
    for (int i = 0; i < items.size(); i++) {
      if (idFn.apply(items.get(i)).equals(targetId)) {
        items.set(i, replacement);
        return;
      }
    }
    items.add(replacement);
  }

  private static void copyTasks(LocalRepository repository, String oldId, String newId, Instant now)
      throws IOException {
    List<Task> all = repository.loadTasks();
    List<Task> next = new ArrayList<>(all);
    boolean changed = false;
    for (Task t : all) {
      if (!t.deleted() && oldId.equals(t.projectId())) {
        upsertById(
            next,
            Task::id,
            new Task(
                privateCopyUuid(oldId, "task", t.id()),
                t.title(),
                newId,
                t.categoryId(),
                t.dueDate(),
                now,
                false));
        changed = true;
      }
    }
    if (changed) {
      repository.saveTasks(next, now);
    }
  }

  private static void copyRecurringTasks(
      LocalRepository repository, String oldId, String newId, Instant now) throws IOException {
    List<RecurringTask> all = repository.loadRecurringTasks();
    List<RecurringTask> next = new ArrayList<>(all);
    boolean changed = false;
    for (RecurringTask rt : all) {
      if (!rt.deleted() && oldId.equals(rt.projectId())) {
        upsertById(
            next,
            RecurringTask::id,
            new RecurringTask(
                privateCopyUuid(oldId, "recurring", rt.id()),
                rt.title(),
                newId,
                rt.categoryId(),
                rt.startDate(),
                rt.frequency(),
                rt.customIntervalDays(),
                rt.nextRunDate(),
                now,
                false));
        changed = true;
      }
    }
    if (changed) {
      repository.saveRecurringTasks(next, now);
    }
  }

  private static void copyNotes(LocalRepository repository, String oldId, String newId, Instant now)
      throws IOException {
    List<Note> all = repository.loadNotes();
    List<Note> next = new ArrayList<>(all);
    boolean changed = false;
    for (Note n : all) {
      if (!n.deleted() && oldId.equals(n.projectId())) {
        upsertById(
            next,
            Note::id,
            new Note(
                privateCopyUuid(oldId, "note", n.id()),
                n.content(),
                newId,
                n.categoryId(),
                now,
                false));
        changed = true;
      }
    }
    if (changed) {
      repository.saveNotes(next, now);
    }
  }

  private static void copyTemplates(
      LocalRepository repository, String oldId, String newId, Instant now) throws IOException {
    List<TaskTemplate> all = repository.loadTemplates();
    List<TaskTemplate> next = new ArrayList<>(all);
    boolean changed = false;
    for (TaskTemplate tpl : all) {
      if (tpl.deleted()) {
        continue;
      }
      boolean refsOld = tpl.items().stream().anyMatch(i -> oldId.equals(i.projectId()));
      if (!refsOld) {
        continue;
      }
      changed = true;
      List<TemplateItem> remapped = remapTemplateItems(tpl.items(), oldId, newId);
      if (SyncCollections.isSingleSharedTemplate(tpl, Set.of(oldId))) {
        upsertById(
            next,
            TaskTemplate::id,
            new TaskTemplate(
                privateCopyUuid(oldId, "template", tpl.id()), tpl.name(), remapped, now, false));
      } else {
        upsertById(
            next, TaskTemplate::id, new TaskTemplate(tpl.id(), tpl.name(), remapped, now, false));
      }
    }
    if (changed) {
      repository.saveTemplates(next, now);
    }
  }

  private static List<TemplateItem> remapTemplateItems(
      List<TemplateItem> items, String oldId, String newId) {
    List<TemplateItem> out = new ArrayList<>(items.size());
    for (TemplateItem item : items) {
      out.add(
          oldId.equals(item.projectId())
              ? new TemplateItem(item.title(), newId, item.categoryId(), item.dueOffsetDays())
              : item);
    }
    return out;
  }

  private static void copyCompletedLogs(
      LocalRepository repository, String oldId, String newId, String newName, Instant now)
      throws IOException {
    for (int year : repository.listCompletedLogYears()) {
      List<CompletedLogEntry> all = repository.loadCompletedLog(year);
      List<CompletedLogEntry> next = new ArrayList<>(all);
      boolean changed = false;
      for (CompletedLogEntry e : all) {
        if (!e.deleted() && oldId.equals(e.projectId())) {
          upsertById(
              next,
              CompletedLogEntry::id,
              new CompletedLogEntry(
                  privateCopyUuid(oldId, "log", e.id()),
                  e.taskId(),
                  e.taskTitle(),
                  newId,
                  newName,
                  e.categoryId(),
                  e.categoryName(),
                  e.completedAt(),
                  now,
                  false));
          changed = true;
        }
      }
      if (changed) {
        repository.saveCompletedLog(year, next, now);
      }
    }
  }

  private static void clearSharedSyncTimestamp(LocalRepository repository, String folderId)
      throws IOException {
    if (folderId == null) {
      return;
    }
    SyncState state = repository.loadSyncState();
    if (!state.sharedLastSyncAt().containsKey(folderId)) {
      return;
    }
    Map<String, Instant> updated = new HashMap<>(state.sharedLastSyncAt());
    updated.remove(folderId);
    repository.saveSyncState(
        new SyncState(state.syncEnabled(), state.driveFolderId(), state.lastSyncAt(), updated));
  }

  private static String resolvePrivateCopyName(
      String baseName, String excludedId, List<Project> existing) {
    Set<String> taken = new HashSet<>();
    for (Project p : existing) {
      if (!p.deleted() && !p.id().equals(excludedId)) {
        taken.add(p.name().toLowerCase(Locale.ROOT));
      }
    }
    if (!taken.contains(baseName.toLowerCase(Locale.ROOT))) {
      return baseName;
    }
    String copy = withBoundedSuffix(baseName, " (Copy)");
    if (!taken.contains(copy.toLowerCase(Locale.ROOT))) {
      return copy;
    }
    for (int i = 2; i <= MAX_COPY_SUFFIX; i++) {
      String numbered = withBoundedSuffix(baseName, " (Copy " + i + ")");
      if (!taken.contains(numbered.toLowerCase(Locale.ROOT))) {
        return numbered;
      }
    }
    return withBoundedSuffix(baseName, " (Local)");
  }

  private static String withBoundedSuffix(String baseName, String suffix) {
    int maxBase = ChecklistConstants.MAX_TITLE_LENGTH - suffix.length();
    String trimmed = baseName.length() > maxBase ? baseName.substring(0, maxBase).trim() : baseName;
    return trimmed + suffix;
  }
}
