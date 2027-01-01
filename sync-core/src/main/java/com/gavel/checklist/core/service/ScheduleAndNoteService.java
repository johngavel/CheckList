/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.service;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.storage.LocalRepository;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Internal service handling recurring schedules, task templates, and notes. */
final class ScheduleAndNoteService {

  private final LocalRepository repository;
  private final Clock clock;

  ScheduleAndNoteService(LocalRepository repository, Clock clock) {
    this.repository = repository;
    this.clock = clock;
  }

  List<RecurringTask> listRecurringTasks() throws IOException {
    return repository.loadRecurringTasks().stream()
        .filter(rt -> !rt.deleted())
        .sorted(
            java.util.Comparator.comparing(RecurringTask::nextRunDate)
                .thenComparing(RecurringTask::title, String.CASE_INSENSITIVE_ORDER))
        .toList();
  }

  RecurringTask createRecurringTask(RecurringTaskInput input) throws IOException {
    validateRecurringInput(input);
    Instant now = clock.instant();
    LocalDate initialRun =
        RecurrenceEngine.initialNextRunDate(input.startDate(), input.frequency());
    RecurrenceEngine.validateCatchUpWindow(
        input.startDate(),
        initialRun,
        input.frequency(),
        input.customIntervalDays(),
        LocalDate.now(clock));
    RecurringTask created =
        new RecurringTask(
            CatalogSupport.newId(),
            input.title(),
            input.projectId(),
            input.categoryId(),
            input.startDate(),
            input.frequency(),
            input.customIntervalDays(),
            initialRun,
            now,
            false);
    repository.saveRecurringTasks(
        CatalogSupport.append(repository.loadRecurringTasks(), created), now);
    return created;
  }

  RecurringTask updateRecurringTask(String id, RecurringTaskInput input) throws IOException {
    validateRecurringInput(input);
    List<RecurringTask> all = repository.loadRecurringTasks();
    RecurringTask existing = findActiveRecurring(all, id);
    Instant now = clock.instant();
    LocalDate nextRun = computeUpdatedNextRun(existing, input);
    RecurringTask updated =
        new RecurringTask(
            existing.id(),
            input.title(),
            input.projectId(),
            input.categoryId(),
            input.startDate(),
            input.frequency(),
            input.customIntervalDays(),
            nextRun,
            now,
            false);
    repository.saveRecurringTasks(
        CatalogSupport.replaceById(all, RecurringTask::id, id, updated), now);
    return updated;
  }

  private LocalDate computeUpdatedNextRun(RecurringTask existing, RecurringTaskInput input) {
    if (!input.startDate().equals(existing.startDate())) {
      LocalDate initialRun =
          RecurrenceEngine.initialNextRunDate(input.startDate(), input.frequency());
      RecurrenceEngine.validateCatchUpWindow(
          input.startDate(),
          initialRun,
          input.frequency(),
          input.customIntervalDays(),
          LocalDate.now(clock));
      return initialRun;
    }
    if (input.frequency() == existing.frequency()
        && Objects.equals(input.customIntervalDays(), existing.customIntervalDays())) {
      return existing.nextRunDate();
    }
    return RecurrenceEngine.nextRunOnOrAfter(
        input.startDate(), input.frequency(), input.customIntervalDays(), LocalDate.now(clock));
  }

  void deleteRecurringTask(String id) throws IOException {
    List<RecurringTask> all = repository.loadRecurringTasks();
    RecurringTask existing = findActiveRecurring(all, id);
    Instant now = clock.instant();
    RecurringTask deleted =
        new RecurringTask(
            existing.id(),
            existing.title(),
            existing.projectId(),
            existing.categoryId(),
            existing.startDate(),
            existing.frequency(),
            existing.customIntervalDays(),
            existing.nextRunDate(),
            now,
            true);
    repository.saveRecurringTasks(
        CatalogSupport.replaceById(all, RecurringTask::id, id, deleted), now);
  }

  int generateDueRecurringTasks() throws IOException {
    Instant now = clock.instant();
    LocalDate today = LocalDate.now(clock);
    RecurrenceEngine.GenerationResult result =
        RecurrenceEngine.generateDueTasks(
            repository.loadRecurringTasks(), repository.loadTasks(), today, now);
    if (!result.changed()) {
      return 0;
    }
    repository.saveTasks(result.tasks(), now);
    repository.saveRecurringTasks(result.recurringTasks(), now);
    return result.generatedCount();
  }

  List<TaskTemplate> listTemplates() throws IOException {
    return repository.loadTemplates().stream()
        .filter(t -> !t.deleted())
        .sorted(java.util.Comparator.comparing(TaskTemplate::name, String.CASE_INSENSITIVE_ORDER))
        .toList();
  }

  TaskTemplate createTemplate(String name, List<TemplateItem> items) throws IOException {
    validateTemplateItems(items);
    List<TaskTemplate> all = repository.loadTemplates();
    CatalogSupport.requireUniqueName(activeTemplateNames(all, null), name, "Template");
    Instant now = clock.instant();
    TaskTemplate created = new TaskTemplate(CatalogSupport.newId(), name, items, now, false);
    repository.saveTemplates(CatalogSupport.append(all, created), now);
    return created;
  }

  TaskTemplate updateTemplate(String id, String name, List<TemplateItem> items) throws IOException {
    validateTemplateItems(items);
    List<TaskTemplate> all = repository.loadTemplates();
    TaskTemplate existing = findActiveTemplate(all, id);
    CatalogSupport.requireUniqueName(activeTemplateNames(all, id), name, "Template");
    Instant now = clock.instant();
    TaskTemplate updated = new TaskTemplate(existing.id(), name, items, now, false);
    repository.saveTemplates(CatalogSupport.replaceById(all, TaskTemplate::id, id, updated), now);
    return updated;
  }

  void deleteTemplate(String id) throws IOException {
    List<TaskTemplate> all = repository.loadTemplates();
    TaskTemplate existing = findActiveTemplate(all, id);
    Instant now = clock.instant();
    TaskTemplate deleted =
        new TaskTemplate(existing.id(), existing.name(), existing.items(), now, true);
    repository.saveTemplates(CatalogSupport.replaceById(all, TaskTemplate::id, id, deleted), now);
  }

  List<Task> applyTemplate(String templateId, String overrideProjectId) throws IOException {
    TaskTemplate template = findActiveTemplate(repository.loadTemplates(), templateId);
    List<Project> projects = repository.loadProjects();
    List<Category> categories = repository.loadCategories();
    if (overrideProjectId != null) {
      CatalogSupport.requireActiveProject(projects, overrideProjectId);
    }
    Instant now = clock.instant();
    LocalDate today = LocalDate.now(clock);
    List<Task> allTasks = new ArrayList<>(repository.loadTasks());
    List<Task> created = new ArrayList<>(template.items().size());
    for (TemplateItem item : template.items()) {
      String targetProjectId = overrideProjectId != null ? overrideProjectId : item.projectId();
      CatalogSupport.requireActiveProject(projects, targetProjectId);
      CatalogSupport.requireActiveCategory(categories, item.categoryId());
      LocalDate due = item.dueOffsetDays() != null ? today.plusDays(item.dueOffsetDays()) : null;
      Task task =
          new Task(
              CatalogSupport.newId(),
              item.title(),
              targetProjectId,
              item.categoryId(),
              due,
              now,
              false);
      allTasks.add(task);
      created.add(task);
    }
    repository.saveTasks(allTasks, now);
    return List.copyOf(created);
  }

  List<Note> listNotes(String projectId, String categoryId) throws IOException {
    Map<String, Category> cats =
        CatalogSupport.activeById(repository.loadCategories(), Category::deleted, Category::id);
    Map<String, Project> projs =
        CatalogSupport.activeById(repository.loadProjects(), Project::deleted, Project::id);
    return repository.loadNotes().stream()
        .filter(n -> !n.deleted())
        .filter(n -> projectId == null || projectId.equals(n.projectId()))
        .filter(n -> categoryId == null || categoryId.equals(n.categoryId()))
        .sorted((a, b) -> CatalogSupport.compareNotes(a, b, cats, projs))
        .toList();
  }

  Note createNote(String content, String projectId, String categoryId) throws IOException {
    validateNoteLinks(projectId, categoryId);
    Instant now = clock.instant();
    Note created = new Note(CatalogSupport.newId(), content, projectId, categoryId, now, false);
    repository.saveNotes(CatalogSupport.append(repository.loadNotes(), created), now);
    return created;
  }

  Note updateNote(String noteId, String content, String projectId, String categoryId)
      throws IOException {
    validateNoteLinks(projectId, categoryId);
    List<Note> all = repository.loadNotes();
    Note existing = findActiveNote(all, noteId);
    Instant now = clock.instant();
    Note updated = new Note(existing.id(), content, projectId, categoryId, now, false);
    repository.saveNotes(CatalogSupport.replaceById(all, Note::id, noteId, updated), now);
    return updated;
  }

  void deleteNote(String noteId) throws IOException {
    List<Note> all = repository.loadNotes();
    Note existing = findActiveNote(all, noteId);
    Instant now = clock.instant();
    Note deleted =
        new Note(
            existing.id(),
            existing.content(),
            existing.projectId(),
            existing.categoryId(),
            now,
            true);
    repository.saveNotes(CatalogSupport.replaceById(all, Note::id, noteId, deleted), now);
  }

  private void validateRecurringInput(RecurringTaskInput input) throws IOException {
    CatalogSupport.requireActiveProject(repository.loadProjects(), input.projectId());
    CatalogSupport.requireActiveCategory(repository.loadCategories(), input.categoryId());
    if (input.frequency() == RecurrenceFrequency.CUSTOM_DAYS
        && (input.customIntervalDays() == null || input.customIntervalDays() <= 0)) {
      throw new IllegalArgumentException("customIntervalDays must be positive for CUSTOM_DAYS");
    }
  }

  private void validateTemplateItems(List<TemplateItem> items) throws IOException {
    if (items == null || items.isEmpty()) {
      throw new IllegalArgumentException("Template must contain at least one item");
    }
    List<Project> projects = repository.loadProjects();
    List<Category> categories = repository.loadCategories();
    for (TemplateItem item : items) {
      CatalogSupport.requireActiveProject(projects, item.projectId());
      CatalogSupport.requireActiveCategory(categories, item.categoryId());
    }
  }

  private void validateNoteLinks(String projectId, String categoryId) throws IOException {
    if (projectId != null && !projectId.isBlank()) {
      CatalogSupport.requireActiveProject(repository.loadProjects(), projectId);
    }
    if (categoryId != null && !categoryId.isBlank()) {
      CatalogSupport.requireActiveCategory(repository.loadCategories(), categoryId);
    }
  }

  private static List<String> activeTemplateNames(List<TaskTemplate> all, String excludeId) {
    return all.stream()
        .filter(t -> !t.deleted() && !t.id().equals(excludeId))
        .map(TaskTemplate::name)
        .toList();
  }

  private static RecurringTask findActiveRecurring(List<RecurringTask> all, String id) {
    return all.stream()
        .filter(rt -> !rt.deleted() && rt.id().equals(id))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Recurring task not found: " + id));
  }

  private static TaskTemplate findActiveTemplate(List<TaskTemplate> all, String id) {
    return all.stream()
        .filter(t -> !t.deleted() && t.id().equals(id))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Template not found: " + id));
  }

  private static Note findActiveNote(List<Note> all, String id) {
    return all.stream()
        .filter(n -> !n.deleted() && n.id().equals(id))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Note not found: " + id));
  }
}
