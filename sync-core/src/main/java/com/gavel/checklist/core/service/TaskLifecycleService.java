/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.service;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.CompletedLogEntry;
import com.gavel.checklist.core.model.CompletionReceipt;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.storage.LocalRepository;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Internal service handling open tasks, completions, completion logs, and undo history. */
final class TaskLifecycleService {

  private record LastCreatedDefaults(String projectId, String categoryId) {}

  private final LocalRepository repository;
  private final Clock clock;
  private final Deque<CompletionReceipt> undoStack = new ArrayDeque<>();
  private volatile LastCreatedDefaults lastCreated = new LastCreatedDefaults(null, null);

  TaskLifecycleService(LocalRepository repository, Clock clock) {
    this.repository = repository;
    this.clock = clock;
  }

  List<Task> listTasksFiltered(TaskFilter filter) throws IOException {
    TaskFilter activeFilter = filter == null ? TaskFilter.all() : filter;
    Map<String, Category> categories =
        CatalogSupport.activeById(repository.loadCategories(), Category::deleted, Category::id);
    Map<String, Project> projects =
        CatalogSupport.activeById(repository.loadProjects(), Project::deleted, Project::id);
    LocalDate cutoff = LocalDate.now(clock).plusDays(ChecklistConstants.UPCOMING_DUE_DAYS);
    return repository.loadTasks().stream()
        .filter(t -> !t.deleted())
        .filter(
            t -> activeFilter.projectId() == null || activeFilter.projectId().equals(t.projectId()))
        .filter(
            t ->
                activeFilter.categoryId() == null
                    || activeFilter.categoryId().equals(t.categoryId()))
        .filter(
            t ->
                !activeFilter.upcomingOnly() || t.dueDate() == null || !t.dueDate().isAfter(cutoff))
        .sorted((a, b) -> CatalogSupport.compareTasks(a, b, categories, projects))
        .toList();
  }

  Task createTask(String title, String projectId, String categoryId, LocalDate dueDate)
      throws IOException {
    CatalogSupport.requireActiveProject(repository.loadProjects(), projectId);
    CatalogSupport.requireActiveCategory(repository.loadCategories(), categoryId);
    Instant now = clock.instant();
    Task created =
        new Task(CatalogSupport.newId(), title, projectId, categoryId, dueDate, now, false);
    repository.saveTasks(CatalogSupport.append(repository.loadTasks(), created), now);
    this.lastCreated = new LastCreatedDefaults(projectId, categoryId);
    return created;
  }

  String lastCreatedProjectId() {
    return lastCreated.projectId();
  }

  String lastCreatedCategoryId() {
    return lastCreated.categoryId();
  }

  synchronized void clearRememberedProject(String projectId) {
    LastCreatedDefaults current = lastCreated;
    if (projectId != null && projectId.equals(current.projectId())) {
      lastCreated = new LastCreatedDefaults(null, current.categoryId());
    }
  }

  synchronized void clearRememberedCategory(String categoryId) {
    LastCreatedDefaults current = lastCreated;
    if (categoryId != null && categoryId.equals(current.categoryId())) {
      lastCreated = new LastCreatedDefaults(current.projectId(), null);
    }
  }

  Task updateTask(
      String taskId, String title, String projectId, String categoryId, LocalDate dueDate)
      throws IOException {
    CatalogSupport.requireActiveProject(repository.loadProjects(), projectId);
    CatalogSupport.requireActiveCategory(repository.loadCategories(), categoryId);
    List<Task> all = repository.loadTasks();
    Task existing = findActiveTask(all, taskId);
    Instant now = clock.instant();
    Task updated = new Task(existing.id(), title, projectId, categoryId, dueDate, now, false);
    repository.saveTasks(CatalogSupport.replaceById(all, Task::id, taskId, updated), now);
    return updated;
  }

  void deleteTask(String taskId) throws IOException {
    List<Task> all = repository.loadTasks();
    Task existing = findActiveTask(all, taskId);
    Instant now = clock.instant();
    Task deleted =
        new Task(
            existing.id(),
            existing.title(),
            existing.projectId(),
            existing.categoryId(),
            existing.dueDate(),
            now,
            true);
    repository.saveTasks(CatalogSupport.replaceById(all, Task::id, taskId, deleted), now);
    synchronized (undoStack) {
      undoStack.removeIf(r -> taskId.equals(r.taskId()));
    }
  }

  CompletionReceipt completeTask(String taskId) throws IOException {
    List<Task> allTasks = repository.loadTasks();
    Task task = findActiveTask(allTasks, taskId);
    List<Category> allCategories = repository.loadCategories();
    Category currentCat = CatalogSupport.requireActiveCategory(allCategories, task.categoryId());
    Project project =
        CatalogSupport.requireActiveProject(repository.loadProjects(), task.projectId());
    Instant now = clock.instant();
    int year = LocalDate.ofInstant(now, clock.getZone()).getYear();
    CompletedLogEntry logEntry = appendCompletionLog(task, project, currentCat, year, now);
    String nextCategoryId = resolveActiveNextCategory(allCategories, currentCat);
    boolean finished = nextCategoryId == null;
    Task updatedTask =
        new Task(
            task.id(),
            task.title(),
            task.projectId(),
            finished ? task.categoryId() : nextCategoryId,
            task.dueDate(),
            now,
            finished);
    repository.saveTasks(CatalogSupport.replaceById(allTasks, Task::id, taskId, updatedTask), now);
    CompletionReceipt receipt =
        new CompletionReceipt(taskId, currentCat.id(), finished, logEntry.id(), year);
    pushUndoReceipt(receipt);
    return receipt;
  }

  boolean canUndo() {
    synchronized (undoStack) {
      return !undoStack.isEmpty();
    }
  }

  int undoStackSize() {
    synchronized (undoStack) {
      return undoStack.size();
    }
  }

  void clearUndoHistory() {
    synchronized (undoStack) {
      undoStack.clear();
    }
  }

  void discardReceiptsForProject(String projectId) throws IOException {
    Set<String> projectTaskIds = new HashSet<>();
    for (Task t : repository.loadTasks()) {
      if (projectId.equals(t.projectId())) {
        projectTaskIds.add(t.id());
      }
    }
    synchronized (undoStack) {
      undoStack.removeIf(r -> projectTaskIds.contains(r.taskId()));
    }
  }

  Task undoLastCompletion() throws IOException {
    CompletionReceipt receipt;
    synchronized (undoStack) {
      if (undoStack.isEmpty()) {
        throw new IllegalStateException("Nothing to undo");
      }
      receipt = undoStack.peek();
    }
    try {
      Task restored = applyUndo(receipt);
      synchronized (undoStack) {
        undoStack.remove(receipt);
      }
      return restored;
    } catch (IllegalArgumentException | IllegalStateException ex) {
      synchronized (undoStack) {
        undoStack.remove(receipt);
      }
      throw ex;
    }
  }

  private Task applyUndo(CompletionReceipt receipt) throws IOException {
    List<Task> allTasks = repository.loadTasks();
    Task task =
        allTasks.stream()
            .filter(t -> t.id().equals(receipt.taskId()))
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("Task no longer exists"));
    CatalogSupport.requireActiveProject(repository.loadProjects(), task.projectId());
    CatalogSupport.requireActiveCategory(repository.loadCategories(), receipt.previousCategoryId());
    Instant now = clock.instant();
    Task restored =
        new Task(
            task.id(),
            task.title(),
            task.projectId(),
            receipt.previousCategoryId(),
            task.dueDate(),
            now,
            false);
    repository.saveTasks(CatalogSupport.replaceById(allTasks, Task::id, task.id(), restored), now);
    tombstoneLogEntry(receipt.logYear(), receipt.logEntryId(), now);
    return restored;
  }

  List<Integer> listCompletedLogYears() throws IOException {
    return repository.listCompletedLogYears();
  }

  List<CompletedLogEntry> listCompletedLogs(int year) throws IOException {
    return repository.loadCompletedLog(year).stream()
        .filter(e -> !e.deleted())
        .sorted(Comparator.comparing(CompletedLogEntry::completedAt).reversed())
        .toList();
  }

  private CompletedLogEntry appendCompletionLog(
      Task task, Project project, Category category, int year, Instant now) throws IOException {
    CompletedLogEntry entry =
        new CompletedLogEntry(
            CatalogSupport.newId(),
            task.id(),
            task.title(),
            project.id(),
            project.name(),
            category.id(),
            category.name(),
            now,
            now,
            false);
    List<CompletedLogEntry> log = repository.loadCompletedLog(year);
    repository.saveCompletedLog(year, CatalogSupport.append(log, entry), now);
    return entry;
  }

  private void tombstoneLogEntry(int year, String logEntryId, Instant now) throws IOException {
    List<CompletedLogEntry> entries = repository.loadCompletedLog(year);
    for (CompletedLogEntry entry : entries) {
      if (entry.id().equals(logEntryId)) {
        CompletedLogEntry deleted =
            new CompletedLogEntry(
                entry.id(),
                entry.taskId(),
                entry.taskTitle(),
                entry.projectId(),
                entry.projectName(),
                entry.categoryId(),
                entry.categoryName(),
                entry.completedAt(),
                now,
                true);
        repository.saveCompletedLog(
            year,
            CatalogSupport.replaceById(entries, CompletedLogEntry::id, logEntryId, deleted),
            now);
        return;
      }
    }
  }

  private void pushUndoReceipt(CompletionReceipt receipt) {
    synchronized (undoStack) {
      if (undoStack.size() >= ChecklistConstants.MAX_UNDO_STACK) {
        undoStack.removeLast();
      }
      undoStack.push(receipt);
    }
  }

  private static String resolveActiveNextCategory(List<Category> categories, Category currentCat) {
    if (currentCat.nextCategoryId() == null) {
      return null;
    }
    return categories.stream()
            .anyMatch(c -> !c.deleted() && c.id().equals(currentCat.nextCategoryId()))
        ? currentCat.nextCategoryId()
        : null;
  }

  private static Task findActiveTask(List<Task> all, String taskId) {
    return all.stream()
        .filter(t -> !t.deleted() && t.id().equals(taskId))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Task not found or deleted: " + taskId));
  }
}
