/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.service;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.CompletedLogEntry;
import com.gavel.checklist.core.model.CompletionReceipt;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.storage.LocalRepository;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Main application service orchestrating projects, categories, tasks, logs, and undo. */
public final class ChecklistService {

  private final LocalRepository repository;
  private final Clock clock;
  private final CatalogAndWaterfallService catalogService;
  private final TaskLifecycleService taskService;
  private final ScheduleAndNoteService scheduleAndNoteService;

  /** Creates a service backed by {@code repository} using the system default clock. */
  public ChecklistService(LocalRepository repository) {
    this(repository, Clock.systemDefaultZone());
  }

  /** Creates a service backed by {@code repository} and an injectable {@code clock}. */
  public ChecklistService(LocalRepository repository, Clock clock) {
    this.repository = Objects.requireNonNull(repository, "repository must not be null");
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
    this.catalogService = new CatalogAndWaterfallService(repository, clock);
    this.taskService = new TaskLifecycleService(repository, clock);
    this.scheduleAndNoteService = new ScheduleAndNoteService(repository, clock);
  }

  /** Seeds initial data if absent and generates any due recurring tasks. */
  public void initialize() throws IOException {
    repository.ensureInitialized(clock.instant());
    generateDueRecurringTasks();
  }

  /** Returns active projects sorted alphabetically. */
  public List<Project> listProjects() throws IOException {
    return catalogService.listProjects();
  }

  /** Creates a project after checking active name uniqueness. */
  public Project createProject(String name) throws IOException {
    return catalogService.createProject(name);
  }

  /** Renames an existing active project. */
  public Project renameProject(String projectId, String newName) throws IOException {
    return catalogService.renameProject(projectId, newName);
  }

  /** Soft-deletes a project if no active task, recurring task, template, or note references it. */
  public void deleteProject(String projectId) throws IOException {
    catalogService.deleteProject(projectId);
  }

  /** Removes a shared project and its local items without deleting the owner's Drive folder. */
  public void leaveSharedProject(String projectId) throws IOException {
    catalogService.leaveSharedProject(projectId);
  }

  /** Returns active categories sorted by sortOrder and name. */
  public List<Category> listCategories() throws IOException {
    return catalogService.listCategories();
  }

  /** Creates a category with explicit waterfall order and next link. */
  public Category createCategory(String name, int sortOrder, String nextCategoryId)
      throws IOException {
    return catalogService.createCategory(name, sortOrder, nextCategoryId);
  }

  /** Renames an existing active category. */
  public Category renameCategory(String categoryId, String newName) throws IOException {
    return catalogService.renameCategory(categoryId, newName);
  }

  /** Updates a category's sortOrder and nextCategoryId and validates the waterfall. */
  public Category updateCategoryWaterfall(String categoryId, int sortOrder, String nextCategoryId)
      throws IOException {
    return catalogService.updateCategoryWaterfall(categoryId, sortOrder, nextCategoryId);
  }

  /** Inserts a new category before {@code anchorCategoryId} in the waterfall. */
  public Category insertCategoryBefore(String anchorCategoryId, String name) throws IOException {
    return catalogService.insertCategoryBefore(anchorCategoryId, name);
  }

  /** Inserts a new category after {@code anchorCategoryId} in the waterfall. */
  public Category insertCategoryAfter(String anchorCategoryId, String name) throws IOException {
    return catalogService.insertCategoryAfter(anchorCategoryId, name);
  }

  /** Moves a category one step earlier in its waterfall chain. */
  public void moveCategoryEarlier(String categoryId) throws IOException {
    catalogService.moveCategoryEarlier(categoryId);
  }

  /** Moves a category one step later in its waterfall chain. */
  public void moveCategoryLater(String categoryId) throws IOException {
    catalogService.moveCategoryLater(categoryId);
  }

  /** Detaches a category from its waterfall chain while bridging its predecessor. */
  public void detachCategory(String categoryId) throws IOException {
    catalogService.detachCategory(categoryId);
  }

  /** Soft-deletes an unreferenced category and bridges any incoming waterfall link past it. */
  public void deleteCategory(String categoryId) throws IOException {
    catalogService.deleteCategory(categoryId);
  }

  /** Returns all active open tasks in default checklist sort order. */
  public List<Task> listTasks() throws IOException {
    return taskService.listTasksFiltered(TaskFilter.all());
  }

  /** Returns active open tasks matching {@code filter} in default checklist sort order. */
  public List<Task> listTasksFiltered(TaskFilter filter) throws IOException {
    return taskService.listTasksFiltered(filter);
  }

  /** Creates a new open task referencing an active project and category. */
  public Task createTask(String title, String projectId, String categoryId, LocalDate dueDate)
      throws IOException {
    return taskService.createTask(title, projectId, categoryId, dueDate);
  }

  /** Updates an existing active task. */
  public Task updateTask(
      String taskId, String title, String projectId, String categoryId, LocalDate dueDate)
      throws IOException {
    return taskService.updateTask(taskId, title, projectId, categoryId, dueDate);
  }

  /** Soft-deletes an active task without logging completion. */
  public void deleteTask(String taskId) throws IOException {
    taskService.deleteTask(taskId);
  }

  /** Completes a task, logs completion, and advances or finishes it along the waterfall. */
  public CompletionReceipt completeTask(String taskId) throws IOException {
    return taskService.completeTask(taskId);
  }

  /** Returns {@code true} if at least one session completion can be undone. */
  public boolean canUndo() {
    return taskService.canUndo();
  }

  /** Returns the current depth of the session undo stack. */
  public int undoStackSize() {
    return taskService.undoStackSize();
  }

  /** Clears all in-memory undo receipts. */
  public void clearUndoHistory() {
    taskService.clearUndoHistory();
  }

  /** Reverts the most recent completion and tombstones its yearly log entry. */
  public Task undoLastCompletion() throws IOException {
    return taskService.undoLastCompletion();
  }

  /** Returns available calendar years with completed log files, newest first. */
  public List<Integer> listCompletedLogYears() throws IOException {
    return taskService.listCompletedLogYears();
  }

  /** Returns active completed log entries for {@code year}, newest first. */
  public List<CompletedLogEntry> listCompletedLogs(int year) throws IOException {
    return taskService.listCompletedLogs(year);
  }

  /** Returns active recurring tasks sorted by next run date then title. */
  public List<RecurringTask> listRecurringTasks() throws IOException {
    return scheduleAndNoteService.listRecurringTasks();
  }

  /** Creates a recurring task schedule. */
  public RecurringTask createRecurringTask(RecurringTaskInput input) throws IOException {
    return scheduleAndNoteService.createRecurringTask(input);
  }

  /** Updates an existing recurring task schedule. */
  public RecurringTask updateRecurringTask(String id, RecurringTaskInput input) throws IOException {
    return scheduleAndNoteService.updateRecurringTask(id, input);
  }

  /** Soft-deletes a recurring task schedule. */
  public void deleteRecurringTask(String id) throws IOException {
    scheduleAndNoteService.deleteRecurringTask(id);
  }

  /** Generates any due recurring tasks up through today according to the service clock. */
  public int generateDueRecurringTasks() throws IOException {
    return scheduleAndNoteService.generateDueRecurringTasks();
  }

  /** Returns active task templates sorted alphabetically. */
  public List<TaskTemplate> listTemplates() throws IOException {
    return scheduleAndNoteService.listTemplates();
  }

  /** Creates a task template with one or more preset items. */
  public TaskTemplate createTemplate(String name, List<TemplateItem> items) throws IOException {
    return scheduleAndNoteService.createTemplate(name, items);
  }

  /** Updates an existing task template. */
  public TaskTemplate updateTemplate(String id, String name, List<TemplateItem> items)
      throws IOException {
    return scheduleAndNoteService.updateTemplate(id, name, items);
  }

  /** Soft-deletes a task template. */
  public void deleteTemplate(String id) throws IOException {
    scheduleAndNoteService.deleteTemplate(id);
  }

  /** Instantiates open tasks for every item in {@code templateId}. */
  public List<Task> applyTemplate(String templateId) throws IOException {
    return scheduleAndNoteService.applyTemplate(templateId, null);
  }

  /**
   * Instantiates open tasks for every item in {@code templateId}, optionally overriding project.
   */
  public List<Task> applyTemplate(String templateId, String overrideProjectId) throws IOException {
    return scheduleAndNoteService.applyTemplate(templateId, overrideProjectId);
  }

  /** Returns all active notes sorted by category, project, and content. */
  public List<Note> listNotes() throws IOException {
    return scheduleAndNoteService.listNotes(null, null);
  }

  /** Returns active notes filtered by optional project and/or category. */
  public List<Note> listNotesFiltered(String projectId, String categoryId) throws IOException {
    return scheduleAndNoteService.listNotes(projectId, categoryId);
  }

  /** Creates a standalone, project-linked, or project-and-category-linked note. */
  public Note createNote(String content, String projectId, String categoryId) throws IOException {
    return scheduleAndNoteService.createNote(content, projectId, categoryId);
  }

  /** Updates an existing active note. */
  public Note updateNote(String noteId, String content, String projectId, String categoryId)
      throws IOException {
    return scheduleAndNoteService.updateNote(noteId, content, projectId, categoryId);
  }

  /** Soft-deletes an active note. */
  public void deleteNote(String noteId) throws IOException {
    scheduleAndNoteService.deleteNote(noteId);
  }
}
