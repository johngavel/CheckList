/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.service;

import com.gavel.checklist.core.model.Category;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Validates and mutates category waterfall chains and sort ordering invariants. */
public final class WaterfallValidator {

  private WaterfallValidator() {}

  /** Validates that all active category waterfall links are present and strictly increasing. */
  public static void validate(List<Category> categories) {
    Map<String, Category> activeById = activeMap(categories);
    Set<String> claimedTargets = new HashSet<>();
    for (Category category : activeById.values()) {
      validateCategoryLink(category, activeById, claimedTargets);
    }
  }

  private static void validateCategoryLink(
      Category category, Map<String, Category> activeById, Set<String> claimedTargets) {
    String nextId = category.nextCategoryId();
    if (nextId == null) {
      return;
    }
    if (nextId.equals(category.id())) {
      throw new IllegalArgumentException("Category cannot link to itself: " + category.name());
    }
    if (!claimedTargets.add(nextId)) {
      throw new IllegalArgumentException(
          "Multiple active categories cannot share the same next category target");
    }
    Category next = activeById.get(nextId);
    if (next == null) {
      throw new IllegalArgumentException(
          "Category '" + category.name() + "' points to missing or deleted category: " + nextId);
    }
    validateSortOrder(category, next);
  }

  private static void validateSortOrder(Category category, Category next) {
    if (category.sortOrder() >= next.sortOrder()) {
      throw new IllegalArgumentException(
          "Category '"
              + category.name()
              + "' sortOrder ("
              + category.sortOrder()
              + ") must be less than next category '"
              + next.name()
              + "' sortOrder ("
              + next.sortOrder()
              + ")");
    }
  }

  /** Inserts {@code newCategory} directly before {@code anchorId} in the waterfall. */
  public static List<Category> insertBefore(
      List<Category> categories, String anchorId, Category newCategory, Instant now) {
    Objects.requireNonNull(newCategory, "newCategory must not be null");
    Objects.requireNonNull(now, "now must not be null");
    Map<String, Category> activeById = activeMap(categories);
    Category anchor = requireActive(activeById, anchorId, "anchor category");
    Category prev = findPredecessor(activeById, anchorId);
    List<Category> mutable = new ArrayList<>(categories);
    int desiredOrder = prev != null ? prev.sortOrder() + 1 : Math.max(0, anchor.sortOrder() - 1);
    if (desiredOrder >= anchor.sortOrder()) {
      desiredOrder = anchor.sortOrder();
      shiftSortOrdersAtOrAbove(mutable, anchor.sortOrder(), now);
    }
    if (prev != null) {
      replaceById(
          mutable,
          new Category(
              prev.id(), prev.name(), prev.sortOrder(), newCategory.id(), now, prev.deleted()));
    }
    Category placed =
        new Category(newCategory.id(), newCategory.name(), desiredOrder, anchor.id(), now, false);
    mutable.add(placed);
    validate(mutable);
    return List.copyOf(mutable);
  }

  /** Inserts {@code newCategory} directly after {@code anchorId} in the waterfall. */
  public static List<Category> insertAfter(
      List<Category> categories, String anchorId, Category newCategory, Instant now) {
    Objects.requireNonNull(newCategory, "newCategory must not be null");
    Objects.requireNonNull(now, "now must not be null");
    Map<String, Category> activeById = activeMap(categories);
    Category anchor = requireActive(activeById, anchorId, "anchor category");
    String oldNextId = anchor.nextCategoryId();
    Category oldNext = oldNextId != null ? activeById.get(oldNextId) : null;
    List<Category> mutable = new ArrayList<>(categories);
    int desiredOrder = anchor.sortOrder() + 1;
    if (oldNext != null && desiredOrder >= oldNext.sortOrder()) {
      shiftSortOrdersAtOrAbove(mutable, oldNext.sortOrder(), now);
    }
    replaceById(
        mutable,
        new Category(anchor.id(), anchor.name(), anchor.sortOrder(), newCategory.id(), now, false));
    Category placed =
        new Category(newCategory.id(), newCategory.name(), desiredOrder, oldNextId, now, false);
    mutable.add(placed);
    validate(mutable);
    return List.copyOf(mutable);
  }

  /** Moves {@code categoryId} one step earlier by swapping with its waterfall predecessor. */
  public static List<Category> moveEarlier(
      List<Category> categories, String categoryId, Instant now) {
    Objects.requireNonNull(now, "now must not be null");
    Map<String, Category> activeById = activeMap(categories);
    Category curr = requireActive(activeById, categoryId, "category");
    Category prev = findPredecessor(activeById, categoryId);
    if (prev == null) {
      throw new IllegalArgumentException("Category has no waterfall predecessor: " + curr.name());
    }
    Category prePrev = findPredecessor(activeById, prev.id());
    List<Category> mutable = new ArrayList<>(categories);
    if (prePrev != null) {
      replaceById(
          mutable,
          new Category(prePrev.id(), prePrev.name(), prePrev.sortOrder(), curr.id(), now, false));
    }
    replaceById(
        mutable, new Category(curr.id(), curr.name(), prev.sortOrder(), prev.id(), now, false));
    replaceById(
        mutable,
        new Category(prev.id(), prev.name(), curr.sortOrder(), curr.nextCategoryId(), now, false));
    validate(mutable);
    return List.copyOf(mutable);
  }

  /** Moves {@code categoryId} one step later by swapping with its waterfall successor. */
  public static List<Category> moveLater(
      List<Category> categories, String categoryId, Instant now) {
    Map<String, Category> activeById = activeMap(categories);
    Category curr = requireActive(activeById, categoryId, "category");
    if (curr.nextCategoryId() == null) {
      throw new IllegalArgumentException("Category has no waterfall successor: " + curr.name());
    }
    return moveEarlier(categories, curr.nextCategoryId(), now);
  }

  /** Detaches {@code categoryId} from its waterfall chain while bridging its predecessor. */
  public static List<Category> detachCategory(
      List<Category> categories, String categoryId, Instant now) {
    Objects.requireNonNull(now, "now must not be null");
    Map<String, Category> activeById = activeMap(categories);
    Category target = requireActive(activeById, categoryId, "category");
    List<Category> mutable = new ArrayList<>(categories);
    bridgePredecessors(mutable, target.id(), target.nextCategoryId(), now);
    replaceById(
        mutable, new Category(target.id(), target.name(), target.sortOrder(), null, now, false));
    validate(mutable);
    return List.copyOf(mutable);
  }

  /** Soft-deletes {@code deletedCategoryId} and bridges any predecessor links past it. */
  public static List<Category> bridgeOnDelete(
      List<Category> categories, String deletedCategoryId, Instant now) {
    Objects.requireNonNull(now, "now must not be null");
    Map<String, Category> activeById = activeMap(categories);
    Category target = requireActive(activeById, deletedCategoryId, "category");
    List<Category> mutable = new ArrayList<>(categories);
    bridgePredecessors(mutable, target.id(), target.nextCategoryId(), now);
    replaceById(
        mutable, new Category(target.id(), target.name(), target.sortOrder(), null, now, true));
    validate(mutable);
    return List.copyOf(mutable);
  }

  /** Builds ordered active waterfall chains for display, sorted by chain head sortOrder. */
  public static List<List<Category>> buildChains(List<Category> categories) {
    Map<String, Category> activeById = activeMap(categories);
    List<Category> heads =
        activeById.values().stream()
            .filter(c -> findPredecessor(activeById, c.id()) == null)
            .sorted(CatalogSupport.categoryComparator())
            .toList();
    List<List<Category>> chains = new ArrayList<>(heads.size());
    for (Category head : heads) {
      chains.add(followChain(head, activeById));
    }
    return List.copyOf(chains);
  }

  private static List<Category> followChain(Category head, Map<String, Category> activeById) {
    List<Category> chain = new ArrayList<>();
    Set<String> visited = new HashSet<>();
    Category cursor = head;
    while (cursor != null && visited.add(cursor.id())) {
      chain.add(cursor);
      String nextId = cursor.nextCategoryId();
      cursor = nextId == null ? null : activeById.get(nextId);
    }
    return List.copyOf(chain);
  }

  private static Map<String, Category> activeMap(List<Category> categories) {
    Map<String, Category> map = new HashMap<>();
    for (Category category : categories) {
      if (!category.deleted()) {
        map.put(category.id(), category);
      }
    }
    return map;
  }

  private static Category requireActive(Map<String, Category> activeById, String id, String label) {
    Category found = activeById.get(id);
    if (found == null) {
      throw new IllegalArgumentException("Missing or deleted " + label + ": " + id);
    }
    return found;
  }

  private static Category findPredecessor(Map<String, Category> activeById, String targetId) {
    for (Category candidate : activeById.values()) {
      if (targetId.equals(candidate.nextCategoryId())) {
        return candidate;
      }
    }
    return null;
  }

  private static void bridgePredecessors(
      List<Category> mutable, String targetId, String bridgedNextId, Instant now) {
    for (int i = 0; i < mutable.size(); i++) {
      Category candidate = mutable.get(i);
      if (!candidate.deleted() && targetId.equals(candidate.nextCategoryId())) {
        mutable.set(
            i,
            new Category(
                candidate.id(),
                candidate.name(),
                candidate.sortOrder(),
                bridgedNextId,
                now,
                false));
      }
    }
  }

  private static void shiftSortOrdersAtOrAbove(
      List<Category> mutable, int thresholdSortOrder, Instant now) {
    for (int i = 0; i < mutable.size(); i++) {
      Category candidate = mutable.get(i);
      if (!candidate.deleted() && candidate.sortOrder() >= thresholdSortOrder) {
        mutable.set(
            i,
            new Category(
                candidate.id(),
                candidate.name(),
                candidate.sortOrder() + 1,
                candidate.nextCategoryId(),
                now,
                false));
      }
    }
  }

  private static void replaceById(List<Category> mutable, Category updated) {
    for (int i = 0; i < mutable.size(); i++) {
      if (mutable.get(i).id().equals(updated.id())) {
        mutable.set(i, updated);
        return;
      }
    }
    throw new IllegalArgumentException("Category not found: " + updated.id());
  }
}
