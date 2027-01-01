/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.storage;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Deterministic initial seed records for first launch so devices merge defaults cleanly. */
public final class SeedData {

  /** Deterministic UUID for the default {@code General} project. */
  public static final String GENERAL_PROJECT_ID = deterministicId("seed:project:general");

  /** Deterministic UUID for the default {@code High Priority} category. */
  public static final String HIGH_PRIORITY_ID = deterministicId("seed:category:high-priority");

  /** Deterministic UUID for the default {@code Medium Priority} category. */
  public static final String MEDIUM_PRIORITY_ID = deterministicId("seed:category:medium-priority");

  /** Deterministic UUID for the default {@code Low Priority} category. */
  public static final String LOW_PRIORITY_ID = deterministicId("seed:category:low-priority");

  private static final int HIGH_SORT_ORDER = 1;
  private static final int MEDIUM_SORT_ORDER = 2;
  private static final int LOW_SORT_ORDER = 3;

  private SeedData() {}

  /**
   * Generates a deterministic UUID string from a stable key.
   *
   * @param key unique seed key
   * @return deterministic UUID string
   */
  public static String deterministicId(String key) {
    return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString();
  }

  /**
   * Returns the initial default project list containing {@code General}.
   *
   * @param now timestamp assigned to seeded records
   * @return immutable list of default projects
   */
  public static List<Project> defaultProjects(Instant now) {
    return List.of(new Project(GENERAL_PROJECT_ID, "General", now, false));
  }

  /**
   * Returns the initial global categories ({@code High Priority}, {@code Medium Priority}, {@code
   * Low Priority}) with {@code nextCategoryId = null}.
   *
   * @param now timestamp assigned to seeded records
   * @return immutable list of default categories
   */
  public static List<Category> defaultCategories(Instant now) {
    return List.of(
        new Category(HIGH_PRIORITY_ID, "High Priority", HIGH_SORT_ORDER, null, now, false),
        new Category(MEDIUM_PRIORITY_ID, "Medium Priority", MEDIUM_SORT_ORDER, null, now, false),
        new Category(LOW_PRIORITY_ID, "Low Priority", LOW_SORT_ORDER, null, now, false));
  }
}
