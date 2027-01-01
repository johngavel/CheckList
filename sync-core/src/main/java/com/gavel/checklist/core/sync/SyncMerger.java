/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.CompletedLogEntry;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.storage.LocalRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/** Deterministic last-write-wins merge, case-insensitive name dedup, and ID remapping helpers. */
final class SyncMerger {

  private SyncMerger() {}

  record DedupResult<T>(List<T> items, Map<String, String> idRemap) {}

  static <T> List<T> mergeById(
      List<T> local,
      List<T> remote,
      Function<T, String> idFn,
      Function<T, Instant> updatedAtFn,
      Predicate<T> deletedFn) {
    Map<String, T> merged = new LinkedHashMap<>();
    for (T item : local) {
      merged.put(idFn.apply(item), item);
    }
    for (T incoming : remote) {
      String id = idFn.apply(incoming);
      T current = merged.get(id);
      if (current == null || shouldReplace(current, incoming, updatedAtFn, deletedFn)) {
        merged.put(id, incoming);
      }
    }
    return List.copyOf(merged.values());
  }

  static DedupResult<Project> deduplicateProjects(List<Project> merged, Instant now) {
    Map<String, Project> winnersByName = new HashMap<>();
    Map<String, String> remap = new HashMap<>();
    for (Project project : merged) {
      if (project.deleted()) {
        continue;
      }
      String key = projectDedupKey(project);
      Project winner = winnersByName.get(key);
      if (winner == null) {
        winnersByName.put(key, project);
      } else if (compareWinner(project.updatedAt(), project.id(), winner.updatedAt(), winner.id())
          > 0) {
        remap.put(winner.id(), project.id());
        winnersByName.put(key, project);
      } else {
        remap.put(project.id(), winner.id());
      }
    }
    addDeletedProjectRemaps(merged, winnersByName, remap);
    flattenRemap(remap);
    List<Project> updated =
        merged.stream()
            .map(
                p ->
                    remap.containsKey(p.id()) && !p.deleted()
                        ? new Project(p.id(), p.name(), p.sharedFolderId(), now, true)
                        : p)
            .toList();
    List<Project> uniqueNames = SharedProjectSync.disambiguateActiveProjectNames(updated);
    return new DedupResult<>(
        LocalRepository.prune(uniqueNames, Project::deleted, Project::updatedAt, now),
        Map.copyOf(remap));
  }

  static DedupResult<Category> deduplicateCategories(List<Category> merged, Instant now) {
    Map<String, Category> winnersByName = new HashMap<>();
    Map<String, String> remap = new HashMap<>();
    for (Category category : merged) {
      if (category.deleted()) {
        continue;
      }
      String key = category.name().toLowerCase(Locale.ROOT);
      Category winner = winnersByName.get(key);
      if (winner == null) {
        winnersByName.put(key, category);
      } else if (compareWinner(category.updatedAt(), category.id(), winner.updatedAt(), winner.id())
          > 0) {
        remap.put(winner.id(), category.id());
        winnersByName.put(key, category);
      } else {
        remap.put(category.id(), winner.id());
      }
    }
    addDeletedNameRemaps(
        merged,
        winnersByName,
        new NameSchema<>(Category::deleted, Category::name, Category::id),
        remap);
    flattenRemap(remap);
    List<Category> normalized = normalizeCategoryLinks(merged, remap, now);
    return new DedupResult<>(
        LocalRepository.prune(normalized, Category::deleted, Category::updatedAt, now),
        Map.copyOf(remap));
  }

  static Task remapTask(
      Task task, Map<String, String> projectRemap, Map<String, String> categoryRemap, Instant now) {
    String projId = remapId(task.projectId(), projectRemap);
    String catId = remapId(task.categoryId(), categoryRemap);
    if (projId.equals(task.projectId()) && catId.equals(task.categoryId())) {
      return task;
    }
    return new Task(
        task.id(),
        task.title(),
        projId,
        catId,
        task.dueDate(),
        now == null ? task.updatedAt() : now,
        task.deleted());
  }

  static RecurringTask remapRecurringTask(
      RecurringTask rt,
      Map<String, String> projectRemap,
      Map<String, String> categoryRemap,
      Instant now) {
    String projId = remapId(rt.projectId(), projectRemap);
    String catId = remapId(rt.categoryId(), categoryRemap);
    if (projId.equals(rt.projectId()) && catId.equals(rt.categoryId())) {
      return rt;
    }
    return new RecurringTask(
        rt.id(),
        rt.title(),
        projId,
        catId,
        rt.startDate(),
        rt.frequency(),
        rt.customIntervalDays(),
        rt.nextRunDate(),
        now == null ? rt.updatedAt() : now,
        rt.deleted());
  }

  static TaskTemplate remapTemplate(
      TaskTemplate tpl,
      Map<String, String> projectRemap,
      Map<String, String> categoryRemap,
      Instant now) {
    List<TemplateItem> items = new ArrayList<>(tpl.items().size());
    boolean changed = false;
    for (TemplateItem item : tpl.items()) {
      String projId = remapId(item.projectId(), projectRemap);
      String catId = remapId(item.categoryId(), categoryRemap);
      if (!projId.equals(item.projectId()) || !catId.equals(item.categoryId())) {
        changed = true;
      }
      items.add(new TemplateItem(item.title(), projId, catId, item.dueOffsetDays()));
    }
    if (!changed) {
      return tpl;
    }
    return new TaskTemplate(
        tpl.id(), tpl.name(), items, now == null ? tpl.updatedAt() : now, tpl.deleted());
  }

  static Note remapNote(
      Note note, Map<String, String> projectRemap, Map<String, String> categoryRemap, Instant now) {
    String projId = remapNullable(note.projectId(), projectRemap);
    String catId = remapNullable(note.categoryId(), categoryRemap);
    if (java.util.Objects.equals(projId, note.projectId())
        && java.util.Objects.equals(catId, note.categoryId())) {
      return note;
    }
    return new Note(
        note.id(),
        note.content(),
        projId,
        catId,
        now == null ? note.updatedAt() : now,
        note.deleted());
  }

  static CompletedLogEntry remapLogEntry(
      CompletedLogEntry entry,
      Map<String, String> projectRemap,
      Map<String, String> categoryRemap,
      Instant now) {
    String projId = remapId(entry.projectId(), projectRemap);
    String catId = remapId(entry.categoryId(), categoryRemap);
    if (projId.equals(entry.projectId()) && catId.equals(entry.categoryId())) {
      return entry;
    }
    return new CompletedLogEntry(
        entry.id(),
        entry.taskId(),
        entry.taskTitle(),
        projId,
        entry.projectName(),
        catId,
        entry.categoryName(),
        entry.completedAt(),
        now == null ? entry.updatedAt() : now,
        entry.deleted());
  }

  private record NameSchema<T>(
      Predicate<T> deletedFn, Function<T, String> nameFn, Function<T, String> idFn) {}

  private static String projectDedupKey(Project project) {
    return project.isShared()
        ? "S:" + project.sharedFolderId()
        : "P:" + project.name().toLowerCase(Locale.ROOT);
  }

  private static void addDeletedProjectRemaps(
      List<Project> merged, Map<String, Project> winnersByKey, Map<String, String> remap) {
    for (Project project : merged) {
      if (!project.deleted()) {
        continue;
      }
      Project winner = winnersByKey.get(projectDedupKey(project));
      if (winner != null) {
        remap.putIfAbsent(project.id(), winner.id());
      }
    }
  }

  private static <T> void addDeletedNameRemaps(
      List<T> items,
      Map<String, T> winnersByName,
      NameSchema<T> schema,
      Map<String, String> remap) {
    for (T item : items) {
      if (!schema.deletedFn().test(item)) {
        continue;
      }
      T winner = winnersByName.get(schema.nameFn().apply(item).toLowerCase(Locale.ROOT));
      if (winner != null) {
        remap.putIfAbsent(schema.idFn().apply(item), schema.idFn().apply(winner));
      }
    }
  }

  private static List<Category> normalizeCategoryLinks(
      List<Category> merged, Map<String, String> remap, Instant now) {
    Map<String, Category> byId = new HashMap<>();
    for (Category category : merged) {
      if (!category.deleted() && !remap.containsKey(category.id())) {
        byId.put(category.id(), category);
      }
    }
    List<Category> sortedActive =
        byId.values().stream()
            .sorted(
                Comparator.comparingInt(Category::sortOrder)
                    .thenComparing(Category::name, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(Category::id))
            .toList();
    Set<String> claimedTargets = new HashSet<>();
    Map<String, String> validatedNext = new HashMap<>();
    for (Category active : sortedActive) {
      String candidateNext = remapNullable(active.nextCategoryId(), remap);
      if (isValidNextLink(active, candidateNext, byId) && claimedTargets.add(candidateNext)) {
        validatedNext.put(active.id(), candidateNext);
      }
    }
    List<Category> result = new ArrayList<>(merged.size());
    for (Category category : merged) {
      result.add(normalizeSingleCategory(category, validatedNext, remap, now));
    }
    return result;
  }

  private static Category normalizeSingleCategory(
      Category category,
      Map<String, String> validatedNext,
      Map<String, String> remap,
      Instant now) {
    if (remap.containsKey(category.id()) && !category.deleted()) {
      return new Category(category.id(), category.name(), category.sortOrder(), null, now, true);
    }
    String nextId = category.deleted() ? null : validatedNext.get(category.id());
    boolean linkChanged = !java.util.Objects.equals(nextId, category.nextCategoryId());
    return new Category(
        category.id(),
        category.name(),
        category.sortOrder(),
        nextId,
        linkChanged ? now : category.updatedAt(),
        category.deleted());
  }

  private static boolean isValidNextLink(
      Category category, String nextId, Map<String, Category> byId) {
    if (nextId == null || nextId.equals(category.id())) {
      return false;
    }
    Category target = byId.get(nextId);
    return target != null && category.sortOrder() < target.sortOrder();
  }

  private static <T> boolean shouldReplace(
      T current, T incoming, Function<T, Instant> updatedAtFn, Predicate<T> deletedFn) {
    int cmp = updatedAtFn.apply(incoming).compareTo(updatedAtFn.apply(current));
    if (cmp != 0) {
      return cmp > 0;
    }
    return deletedFn.test(current) && !deletedFn.test(incoming);
  }

  private static int compareWinner(Instant t1, String id1, Instant t2, String id2) {
    int timeCmp = t1.compareTo(t2);
    return timeCmp != 0 ? timeCmp : id2.compareTo(id1);
  }

  private static void flattenRemap(Map<String, String> remap) {
    for (Map.Entry<String, String> entry : remap.entrySet()) {
      String target = entry.getValue();
      int hops = 0;
      while (remap.containsKey(target) && hops++ < remap.size()) {
        target = remap.get(target);
      }
      entry.setValue(target);
    }
  }

  private static String remapId(String id, Map<String, String> remap) {
    return remap.getOrDefault(id, id);
  }

  private static String remapNullable(String id, Map<String, String> remap) {
    return id == null ? null : remap.getOrDefault(id, id);
  }
}
