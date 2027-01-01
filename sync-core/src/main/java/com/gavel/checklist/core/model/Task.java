/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/**
 * An open (or completed/deleted tombstone) task item belonging to a Project and Category.
 *
 * @param id unique UUID identifier
 * @param title single-line task description
 * @param projectId associated project ID
 * @param categoryId current category ID
 * @param dueDate optional due date ({@code null} when none)
 * @param updatedAt UTC last modification timestamp
 * @param deleted tombstone flag (also set when finished at the end of a waterfall)
 */
public record Task(
    String id,
    String title,
    String projectId,
    String categoryId,
    LocalDate dueDate,
    Instant updatedAt,
    boolean deleted) {

  /** Validates fields for {@link Task}. */
  public Task {
    id = ValidationUtils.requireId(id, "Task id");
    title = ValidationUtils.requireSingleLine(title, "Task title");
    projectId = ValidationUtils.requireId(projectId, "Task projectId");
    categoryId = ValidationUtils.requireId(categoryId, "Task categoryId");
    updatedAt = Objects.requireNonNull(updatedAt, "Task updatedAt must not be null");
  }
}
