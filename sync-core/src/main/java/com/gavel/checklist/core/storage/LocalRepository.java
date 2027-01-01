/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.storage;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.CompletedLogEntry;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.model.TaskTemplate;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.stream.Stream;

/** Local filesystem repository managing all Checklist JSON files, lazy logs, and pruning. */
public final class LocalRepository {

  private static final int YEAR_DIGITS = 4;

  /** Callback executed while holding this repository's exclusive I/O lock. */
  @FunctionalInterface
  public interface LockedAction<T> {
    /** Runs the repository action and returns its result. */
    T run() throws IOException;
  }

  private final Path dataDir;
  private final JsonStore jsonStore;
  private final ReentrantLock ioLock = new ReentrantLock();

  /**
   * Creates a {@link LocalRepository} rooted at {@code dataDir}.
   *
   * @param dataDir directory where JSON state and log files reside
   */
  public LocalRepository(Path dataDir) {
    this.dataDir = Objects.requireNonNull(dataDir, "dataDir must not be null");
    this.jsonStore = new JsonStore();
  }

  /**
   * Executes {@code action} atomically with respect to other repository operations on this
   * instance.
   *
   * @param action read-modify-write callback
   * @param <T> return type
   * @return value returned by {@code action}
   * @throws IOException on filesystem errors
   */
  public <T> T runLocked(LockedAction<T> action) throws IOException {
    ioLock.lock();
    try {
      return action.run();
    } finally {
      ioLock.unlock();
    }
  }

  /**
   * Ensures {@code dataDir} exists and seeds initial defaults if {@code projects.json} or {@code
   * categories.json} are absent.
   *
   * @param now timestamp for newly seeded records
   * @throws IOException on filesystem errors
   */
  public void ensureInitialized(Instant now) throws IOException {
    ioLock.lock();
    try {
      Files.createDirectories(dataDir);
      if (!Files.exists(resolve(ChecklistConstants.PROJECTS_FILE))) {
        saveProjects(SeedData.defaultProjects(now), now);
      }
      if (!Files.exists(resolve(ChecklistConstants.CATEGORIES_FILE))) {
        saveCategories(SeedData.defaultCategories(now), now);
      }
    } finally {
      ioLock.unlock();
    }
  }

  /**
   * Returns the root data directory path.
   *
   * @return data directory
   */
  public Path getDataDir() {
    return dataDir;
  }

  /** Loads all projects (including tombstones). */
  public List<Project> loadProjects() throws IOException {
    return runLocked(
        () -> jsonStore.readList(resolve(ChecklistConstants.PROJECTS_FILE), Project.class));
  }

  /** Prunes old tombstones and persists projects atomically. */
  public void saveProjects(List<Project> projects, Instant now) throws IOException {
    runLocked(
        () -> {
          List<Project> pruned = prune(projects, Project::deleted, Project::updatedAt, now);
          jsonStore.writeList(resolve(ChecklistConstants.PROJECTS_FILE), pruned, Project.class);
          return null;
        });
  }

  /** Loads all categories (including tombstones). */
  public List<Category> loadCategories() throws IOException {
    return runLocked(
        () -> jsonStore.readList(resolve(ChecklistConstants.CATEGORIES_FILE), Category.class));
  }

  /** Prunes old tombstones and persists categories atomically. */
  public void saveCategories(List<Category> categories, Instant now) throws IOException {
    runLocked(
        () -> {
          List<Category> pruned = prune(categories, Category::deleted, Category::updatedAt, now);
          jsonStore.writeList(resolve(ChecklistConstants.CATEGORIES_FILE), pruned, Category.class);
          return null;
        });
  }

  /** Loads all tasks (including tombstones). */
  public List<Task> loadTasks() throws IOException {
    return runLocked(() -> jsonStore.readList(resolve(ChecklistConstants.TASKS_FILE), Task.class));
  }

  /** Prunes old tombstones and persists tasks atomically. */
  public void saveTasks(List<Task> tasks, Instant now) throws IOException {
    runLocked(
        () -> {
          List<Task> pruned = prune(tasks, Task::deleted, Task::updatedAt, now);
          jsonStore.writeList(resolve(ChecklistConstants.TASKS_FILE), pruned, Task.class);
          return null;
        });
  }

  /** Loads all recurring tasks (including tombstones). */
  public List<RecurringTask> loadRecurringTasks() throws IOException {
    return runLocked(
        () ->
            jsonStore.readList(
                resolve(ChecklistConstants.RECURRING_TASKS_FILE), RecurringTask.class));
  }

  /** Prunes old tombstones and persists recurring tasks atomically. */
  public void saveRecurringTasks(List<RecurringTask> items, Instant now) throws IOException {
    runLocked(
        () -> {
          List<RecurringTask> pruned =
              prune(items, RecurringTask::deleted, RecurringTask::updatedAt, now);
          jsonStore.writeList(
              resolve(ChecklistConstants.RECURRING_TASKS_FILE), pruned, RecurringTask.class);
          return null;
        });
  }

  /** Loads all task templates (including tombstones). */
  public List<TaskTemplate> loadTemplates() throws IOException {
    return runLocked(
        () -> jsonStore.readList(resolve(ChecklistConstants.TEMPLATES_FILE), TaskTemplate.class));
  }

  /** Prunes old tombstones and persists task templates atomically. */
  public void saveTemplates(List<TaskTemplate> templates, Instant now) throws IOException {
    runLocked(
        () -> {
          List<TaskTemplate> pruned =
              prune(templates, TaskTemplate::deleted, TaskTemplate::updatedAt, now);
          jsonStore.writeList(
              resolve(ChecklistConstants.TEMPLATES_FILE), pruned, TaskTemplate.class);
          return null;
        });
  }

  /** Loads all notes (including tombstones). */
  public List<Note> loadNotes() throws IOException {
    return runLocked(() -> jsonStore.readList(resolve(ChecklistConstants.NOTES_FILE), Note.class));
  }

  /** Prunes old tombstones and persists notes atomically. */
  public void saveNotes(List<Note> notes, Instant now) throws IOException {
    runLocked(
        () -> {
          List<Note> pruned = prune(notes, Note::deleted, Note::updatedAt, now);
          jsonStore.writeList(resolve(ChecklistConstants.NOTES_FILE), pruned, Note.class);
          return null;
        });
  }

  /** Lazily loads completed log entries for {@code year}. */
  public List<CompletedLogEntry> loadCompletedLog(int year) throws IOException {
    return runLocked(
        () -> jsonStore.readList(resolve(completedLogFilename(year)), CompletedLogEntry.class));
  }

  /** Prunes old tombstones and persists completed log entries for {@code year}. */
  public void saveCompletedLog(int year, List<CompletedLogEntry> entries, Instant now)
      throws IOException {
    runLocked(
        () -> {
          List<CompletedLogEntry> pruned =
              prune(entries, CompletedLogEntry::deleted, CompletedLogEntry::updatedAt, now);
          jsonStore.writeList(resolve(completedLogFilename(year)), pruned, CompletedLogEntry.class);
          return null;
        });
  }

  /** Lists available completed log years on disk, sorted newest first. */
  public List<Integer> listCompletedLogYears() throws IOException {
    return runLocked(
        () -> {
          if (!Files.exists(dataDir)) {
            return List.of();
          }
          try (Stream<Path> files = Files.list(dataDir)) {
            return files
                .map(Path::getFileName)
                .filter(Objects::nonNull)
                .map(Path::toString)
                .map(LocalRepository::parseCompletedLogYear)
                .filter(Objects::nonNull)
                .sorted(Comparator.reverseOrder())
                .toList();
          }
        });
  }

  /** Loads local sync configuration, returning disabled defaults when absent. */
  public SyncState loadSyncState() throws IOException {
    return runLocked(
        () ->
            jsonStore.readObject(
                resolve(ChecklistConstants.SYNC_STATE_FILE),
                SyncState.class,
                new SyncState(false, null, null)));
  }

  /** Persists local sync configuration atomically. */
  public void saveSyncState(SyncState syncState) throws IOException {
    runLocked(
        () -> {
          jsonStore.writeObject(resolve(ChecklistConstants.SYNC_STATE_FILE), syncState);
          return null;
        });
  }

  /** Removes all local tasks, recurring tasks, notes, templates, and logs for {@code projectId}. */
  public void removeProjectEntities(String projectId, Instant now) throws IOException {
    runLocked(
        () -> {
          saveTasks(
              loadTasks().stream().filter(t -> !projectId.equals(t.projectId())).toList(), now);
          saveRecurringTasks(
              loadRecurringTasks().stream()
                  .filter(rt -> !projectId.equals(rt.projectId()))
                  .toList(),
              now);
          saveNotes(
              loadNotes().stream().filter(n -> !projectId.equals(n.projectId())).toList(), now);
          pruneTemplatesForProject(projectId, now);
          for (int year : listCompletedLogYears()) {
            saveCompletedLog(
                year,
                loadCompletedLog(year).stream()
                    .filter(e -> !projectId.equals(e.projectId()))
                    .toList(),
                now);
          }
          return null;
        });
  }

  private void pruneTemplatesForProject(String projectId, Instant now) throws IOException {
    List<TaskTemplate> remaining = new java.util.ArrayList<>();
    for (TaskTemplate tpl : loadTemplates()) {
      var keptItems =
          tpl.items().stream().filter(item -> !projectId.equals(item.projectId())).toList();
      if (!keptItems.isEmpty()) {
        remaining.add(
            keptItems.size() == tpl.items().size()
                ? tpl
                : new TaskTemplate(tpl.id(), tpl.name(), keptItems, now, tpl.deleted()));
      }
    }
    saveTemplates(remaining, now);
  }

  /** Returns the filename for the given calendar year's completion log. */
  public static String completedLogFilename(int year) {
    return ChecklistConstants.COMPLETED_LOG_PREFIX + year + ChecklistConstants.JSON_EXTENSION;
  }

  /** Prunes records marked {@code deleted} older than {@code TOMBSTONE_RETENTION_DAYS}. */
  public static <T> List<T> prune(
      List<T> items,
      Function<T, Boolean> isDeleted,
      Function<T, Instant> updatedAtFn,
      Instant now) {
    if (items == null || items.isEmpty()) {
      return List.of();
    }
    Instant cutoff = now.minus(ChecklistConstants.TOMBSTONE_RETENTION_DAYS, ChronoUnit.DAYS);
    return items.stream()
        .filter(
            item ->
                !Boolean.TRUE.equals(isDeleted.apply(item))
                    || !updatedAtFn.apply(item).isBefore(cutoff))
        .toList();
  }

  private Path resolve(String filename) {
    return dataDir.resolve(filename);
  }

  /** Parses the calendar year from a completed log filename, or {@code null} if invalid. */
  public static Integer parseCompletedLogYear(String filename) {
    String prefix = ChecklistConstants.COMPLETED_LOG_PREFIX;
    String suffix = ChecklistConstants.JSON_EXTENSION;
    if (filename == null || !filename.startsWith(prefix) || !filename.endsWith(suffix)) {
      return null;
    }
    String middle = filename.substring(prefix.length(), filename.length() - suffix.length());
    if (middle.length() != YEAR_DIGITS) {
      return null;
    }
    try {
      return Integer.parseInt(middle);
    } catch (NumberFormatException ex) {
      return null;
    }
  }
}
