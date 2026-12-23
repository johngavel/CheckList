/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.service;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.storage.LocalRepository;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

/** Internal service handling projects, categories, and waterfall transitions. */
final class CatalogAndWaterfallService {

  private final LocalRepository repository;
  private final Clock clock;

  CatalogAndWaterfallService(LocalRepository repository, Clock clock) {
    this.repository = repository;
    this.clock = clock;
  }

  List<Project> listProjects() throws IOException {
    return repository.loadProjects().stream()
        .filter(p -> !p.deleted())
        .sorted(Comparator.comparing(Project::name, String.CASE_INSENSITIVE_ORDER))
        .toList();
  }

  Project createProject(String name) throws IOException {
    List<Project> all = repository.loadProjects();
    CatalogSupport.requireUniqueName(activeProjectNames(all, null), name, "Project");
    Instant now = clock.instant();
    Project created = new Project(CatalogSupport.newId(), name, now, false);
    repository.saveProjects(CatalogSupport.append(all, created), now);
    return created;
  }

  Project renameProject(String projectId, String newName) throws IOException {
    List<Project> all = repository.loadProjects();
    Project existing = CatalogSupport.requireActiveProject(all, projectId);
    CatalogSupport.requireUniqueName(activeProjectNames(all, projectId), newName, "Project");
    Instant now = clock.instant();
    Project updated = new Project(existing.id(), newName, existing.sharedFolderId(), now, false);
    repository.saveProjects(CatalogSupport.replaceById(all, Project::id, projectId, updated), now);
    return updated;
  }

  void deleteProject(String projectId) throws IOException {
    List<Project> all = repository.loadProjects();
    Project existing = CatalogSupport.requireActiveProject(all, projectId);
    if (existing.isShared()) {
      throw new IllegalStateException("Shared projects must be left using Leave Shared Project");
    }
    CatalogSupport.ensureProjectUnreferenced(repository, projectId);
    Instant now = clock.instant();
    Project deleted =
        new Project(existing.id(), existing.name(), existing.sharedFolderId(), now, true);
    repository.saveProjects(CatalogSupport.replaceById(all, Project::id, projectId, deleted), now);
  }

  void leaveSharedProject(String projectId) throws IOException {
    List<Project> all = repository.loadProjects();
    Project existing = CatalogSupport.requireActiveProject(all, projectId);
    if (!existing.isShared()) {
      throw new IllegalStateException("Project is not shared");
    }
    Instant now = clock.instant();
    repository.saveProjects(all.stream().filter(p -> !p.id().equals(projectId)).toList(), now);
    removeProjectEntitiesLocally(projectId, now);
    clearSharedSyncTimestamp(existing.sharedFolderId());
  }

  private void removeProjectEntitiesLocally(String projectId, Instant now) throws IOException {
    repository.saveTasks(
        repository.loadTasks().stream().filter(t -> !projectId.equals(t.projectId())).toList(),
        now);
    repository.saveRecurringTasks(
        repository.loadRecurringTasks().stream()
            .filter(rt -> !projectId.equals(rt.projectId()))
            .toList(),
        now);
    repository.saveNotes(
        repository.loadNotes().stream().filter(n -> !projectId.equals(n.projectId())).toList(),
        now);
    pruneSharedTemplatesLocally(projectId, now);
    for (int year : repository.listCompletedLogYears()) {
      repository.saveCompletedLog(
          year,
          repository.loadCompletedLog(year).stream()
              .filter(e -> !projectId.equals(e.projectId()))
              .toList(),
          now);
    }
  }

  private void pruneSharedTemplatesLocally(String projectId, Instant now) throws IOException {
    List<com.gavel.checklist.core.model.TaskTemplate> remaining = new java.util.ArrayList<>();
    for (var tpl : repository.loadTemplates()) {
      var keptItems =
          tpl.items().stream().filter(item -> !projectId.equals(item.projectId())).toList();
      if (!keptItems.isEmpty()) {
        remaining.add(
            keptItems.size() == tpl.items().size()
                ? tpl
                : new com.gavel.checklist.core.model.TaskTemplate(
                    tpl.id(), tpl.name(), keptItems, tpl.updatedAt(), tpl.deleted()));
      }
    }
    repository.saveTemplates(remaining, now);
  }

  private void clearSharedSyncTimestamp(String sharedFolderId) throws IOException {
    var state = repository.loadSyncState();
    if (!state.sharedLastSyncAt().containsKey(sharedFolderId)) {
      return;
    }
    var updated = new java.util.HashMap<>(state.sharedLastSyncAt());
    updated.remove(sharedFolderId);
    repository.saveSyncState(
        new com.gavel.checklist.core.model.SyncState(
            state.syncEnabled(), state.driveFolderId(), state.lastSyncAt(), updated));
  }

  List<Category> listCategories() throws IOException {
    return repository.loadCategories().stream()
        .filter(c -> !c.deleted())
        .sorted(CatalogSupport.categoryComparator())
        .toList();
  }

  Category createCategory(String name, int sortOrder, String nextCategoryId) throws IOException {
    List<Category> all = repository.loadCategories();
    CatalogSupport.requireUniqueName(activeCategoryNames(all, null), name, "Category");
    Instant now = clock.instant();
    Category created =
        new Category(CatalogSupport.newId(), name, sortOrder, nextCategoryId, now, false);
    List<Category> updated = CatalogSupport.append(all, created);
    WaterfallValidator.validate(updated);
    repository.saveCategories(updated, now);
    return created;
  }

  Category renameCategory(String categoryId, String newName) throws IOException {
    List<Category> all = repository.loadCategories();
    Category existing = CatalogSupport.requireActiveCategory(all, categoryId);
    CatalogSupport.requireUniqueName(activeCategoryNames(all, categoryId), newName, "Category");
    Instant now = clock.instant();
    Category updated =
        new Category(
            existing.id(), newName, existing.sortOrder(), existing.nextCategoryId(), now, false);
    repository.saveCategories(
        CatalogSupport.replaceById(all, Category::id, categoryId, updated), now);
    return updated;
  }

  Category updateCategoryWaterfall(String categoryId, int sortOrder, String nextCategoryId)
      throws IOException {
    List<Category> all = repository.loadCategories();
    Category existing = CatalogSupport.requireActiveCategory(all, categoryId);
    Instant now = clock.instant();
    Category updated =
        new Category(existing.id(), existing.name(), sortOrder, nextCategoryId, now, false);
    List<Category> next = CatalogSupport.replaceById(all, Category::id, categoryId, updated);
    WaterfallValidator.validate(next);
    repository.saveCategories(next, now);
    return updated;
  }

  Category insertCategoryBefore(String anchorCategoryId, String name) throws IOException {
    List<Category> all = repository.loadCategories();
    CatalogSupport.requireUniqueName(activeCategoryNames(all, null), name, "Category");
    Instant now = clock.instant();
    Category stub = new Category(CatalogSupport.newId(), name, 0, anchorCategoryId, now, false);
    List<Category> updated = WaterfallValidator.insertBefore(all, anchorCategoryId, stub, now);
    repository.saveCategories(updated, now);
    return CatalogSupport.requireActiveCategory(updated, stub.id());
  }

  Category insertCategoryAfter(String anchorCategoryId, String name) throws IOException {
    List<Category> all = repository.loadCategories();
    CatalogSupport.requireUniqueName(activeCategoryNames(all, null), name, "Category");
    Instant now = clock.instant();
    Category stub = new Category(CatalogSupport.newId(), name, 0, null, now, false);
    List<Category> updated = WaterfallValidator.insertAfter(all, anchorCategoryId, stub, now);
    repository.saveCategories(updated, now);
    return CatalogSupport.requireActiveCategory(updated, stub.id());
  }

  void moveCategoryEarlier(String categoryId) throws IOException {
    Instant now = clock.instant();
    repository.saveCategories(
        WaterfallValidator.moveEarlier(repository.loadCategories(), categoryId, now), now);
  }

  void moveCategoryLater(String categoryId) throws IOException {
    Instant now = clock.instant();
    repository.saveCategories(
        WaterfallValidator.moveLater(repository.loadCategories(), categoryId, now), now);
  }

  void detachCategory(String categoryId) throws IOException {
    Instant now = clock.instant();
    repository.saveCategories(
        WaterfallValidator.detachCategory(repository.loadCategories(), categoryId, now), now);
  }

  void deleteCategory(String categoryId) throws IOException {
    List<Category> all = repository.loadCategories();
    CatalogSupport.requireActiveCategory(all, categoryId);
    CatalogSupport.ensureCategoryUnreferenced(repository, categoryId);
    Instant now = clock.instant();
    repository.saveCategories(WaterfallValidator.bridgeOnDelete(all, categoryId, now), now);
  }

  private static List<String> activeProjectNames(List<Project> all, String excludeId) {
    return all.stream()
        .filter(p -> !p.deleted() && !p.id().equals(excludeId))
        .map(Project::name)
        .toList();
  }

  private static List<String> activeCategoryNames(List<Category> all, String excludeId) {
    return all.stream()
        .filter(c -> !c.deleted() && !c.id().equals(excludeId))
        .map(Category::name)
        .toList();
  }
}
