/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.service;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.model.ValidationUtils;
import com.gavel.checklist.core.storage.LocalRepository;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/** Shared active lookups, uniqueness checks, reference guards, and comparators. */
final class CatalogSupport {

  private CatalogSupport() {}

  static String newId() {
    return UUID.randomUUID().toString();
  }

  static <T> Map<String, T> activeById(
      List<T> items, Predicate<T> deletedFn, Function<T, String> idFn) {
    Map<String, T> map = new HashMap<>();
    for (T item : items) {
      if (!deletedFn.test(item)) {
        map.put(idFn.apply(item), item);
      }
    }
    return map;
  }

  static Project requireActiveProject(List<Project> projects, String id) {
    return projects.stream()
        .filter(p -> !p.deleted() && p.id().equals(id))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Project not found or deleted: " + id));
  }

  static Category requireActiveCategory(List<Category> categories, String id) {
    return categories.stream()
        .filter(c -> !c.deleted() && c.id().equals(id))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Category not found or deleted: " + id));
  }

  static void requireUniqueName(
      List<String> existingActiveNames, String candidate, String entityLabel) {
    String normalized = ValidationUtils.requireSingleLine(candidate, entityLabel + " name");
    for (String existing : existingActiveNames) {
      if (existing.equalsIgnoreCase(normalized)) {
        throw new IllegalArgumentException(entityLabel + " already exists: " + normalized);
      }
    }
  }

  static void ensureProjectUnreferenced(LocalRepository repository, String projectId)
      throws IOException {
    ensureNoMatch(
        repository.loadTasks(), t -> !t.deleted() && projectId.equals(t.projectId()), "task");
    ensureNoMatch(
        repository.loadRecurringTasks(),
        rt -> !rt.deleted() && projectId.equals(rt.projectId()),
        "recurring task");
    ensureNoMatch(
        repository.loadTemplates(),
        tpl -> !tpl.deleted() && templateUsesProject(tpl, projectId),
        "template");
    ensureNoMatch(
        repository.loadNotes(), n -> !n.deleted() && projectId.equals(n.projectId()), "note");
  }

  static void ensureCategoryUnreferenced(LocalRepository repository, String categoryId)
      throws IOException {
    ensureNoMatch(
        repository.loadTasks(), t -> !t.deleted() && categoryId.equals(t.categoryId()), "task");
    ensureNoMatch(
        repository.loadRecurringTasks(),
        rt -> !rt.deleted() && categoryId.equals(rt.categoryId()),
        "recurring task");
    ensureNoMatch(
        repository.loadTemplates(),
        tpl -> !tpl.deleted() && templateUsesCategory(tpl, categoryId),
        "template");
    ensureNoMatch(
        repository.loadNotes(), n -> !n.deleted() && categoryId.equals(n.categoryId()), "note");
  }

  static int compareTasks(
      Task left, Task right, Map<String, Category> categories, Map<String, Project> projects) {
    Category leftCat = categories.get(left.categoryId());
    Category rightCat = categories.get(right.categoryId());
    int cmp = compareCategories(leftCat, rightCat);
    if (cmp != 0) {
      return cmp;
    }
    cmp = compareDueDates(left.dueDate(), right.dueDate());
    if (cmp != 0) {
      return cmp;
    }
    cmp = compareProjects(projects.get(left.projectId()), projects.get(right.projectId()));
    return cmp != 0 ? cmp : left.title().compareToIgnoreCase(right.title());
  }

  static int compareNotes(
      Note left, Note right, Map<String, Category> categories, Map<String, Project> projects) {
    Category leftCat = left.categoryId() == null ? null : categories.get(left.categoryId());
    Category rightCat = right.categoryId() == null ? null : categories.get(right.categoryId());
    int cmp = compareCategories(leftCat, rightCat);
    if (cmp != 0) {
      return cmp;
    }
    Project leftProj = left.projectId() == null ? null : projects.get(left.projectId());
    Project rightProj = right.projectId() == null ? null : projects.get(right.projectId());
    cmp = compareProjects(leftProj, rightProj);
    return cmp != 0 ? cmp : left.content().compareToIgnoreCase(right.content());
  }

  static Comparator<Category> categoryComparator() {
    return Comparator.comparingInt(Category::sortOrder)
        .thenComparing(Category::name, String.CASE_INSENSITIVE_ORDER);
  }

  static <T> List<T> replaceById(
      List<T> items, Function<T, String> idFn, String id, T replacement) {
    List<T> updated = new ArrayList<>(items.size());
    boolean replaced = false;
    for (T item : items) {
      if (idFn.apply(item).equals(id)) {
        updated.add(replacement);
        replaced = true;
      } else {
        updated.add(item);
      }
    }
    if (!replaced) {
      throw new IllegalArgumentException("Record not found: " + id);
    }
    return List.copyOf(updated);
  }

  static <T> List<T> append(List<T> items, T item) {
    List<T> updated = new ArrayList<>(items.size() + 1);
    updated.addAll(items);
    updated.add(item);
    return List.copyOf(updated);
  }

  private static int compareCategories(Category left, Category right) {
    if (left == null && right == null) {
      return 0;
    }
    if (left == null) {
      return 1;
    }
    if (right == null) {
      return -1;
    }
    return categoryComparator().compare(left, right);
  }

  private static int compareDueDates(LocalDate left, LocalDate right) {
    if (left == null && right == null) {
      return 0;
    }
    if (left == null) {
      return 1;
    }
    if (right == null) {
      return -1;
    }
    return left.compareTo(right);
  }

  private static int compareProjects(Project left, Project right) {
    if (left == null && right == null) {
      return 0;
    }
    if (left == null) {
      return 1;
    }
    if (right == null) {
      return -1;
    }
    return left.name().compareToIgnoreCase(right.name());
  }

  private static <T> void ensureNoMatch(List<T> items, Predicate<T> match, String label) {
    for (T item : items) {
      if (match.test(item)) {
        throw new IllegalStateException("Cannot delete because it is referenced by a " + label);
      }
    }
  }

  private static boolean templateUsesProject(TaskTemplate template, String projectId) {
    for (TemplateItem item : template.items()) {
      if (projectId.equals(item.projectId())) {
        return true;
      }
    }
    return false;
  }

  private static boolean templateUsesCategory(TaskTemplate template, String categoryId) {
    for (TemplateItem item : template.items()) {
      if (categoryId.equals(item.categoryId())) {
        return true;
      }
    }
    return false;
  }
}
