/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Immutable yearly log entry recording a single completed task step.
 *
 * @param id unique UUID log entry identifier
 * @param taskId ID of the completed task
 * @param taskTitle snapshot of task title at completion time
 * @param projectId project ID at completion time
 * @param projectName snapshot of project name at completion time
 * @param categoryId completed category ID
 * @param categoryName snapshot of completed category name at completion time
 * @param completedAt UTC timestamp when the step was completed
 * @param updatedAt UTC last modification timestamp (for Undo tombstone sync)
 * @param deleted tombstone flag set when completion is undone
 */
public record CompletedLogEntry(
    String id,
    String taskId,
    String taskTitle,
    String projectId,
    String projectName,
    String categoryId,
    String categoryName,
    Instant completedAt,
    Instant updatedAt,
    boolean deleted) {

  /** Validates fields for {@link CompletedLogEntry}. */
  public CompletedLogEntry {
    id = ValidationUtils.requireId(id, "CompletedLogEntry id");
    taskId = ValidationUtils.requireId(taskId, "CompletedLogEntry taskId");
    taskTitle = ValidationUtils.requireSingleLine(taskTitle, "CompletedLogEntry taskTitle");
    projectId = ValidationUtils.requireId(projectId, "CompletedLogEntry projectId");
    projectName = ValidationUtils.requireSingleLine(projectName, "CompletedLogEntry projectName");
    categoryId = ValidationUtils.requireId(categoryId, "CompletedLogEntry categoryId");
    categoryName =
        ValidationUtils.requireSingleLine(categoryName, "CompletedLogEntry categoryName");
    completedAt =
        Objects.requireNonNull(completedAt, "CompletedLogEntry completedAt must not be null");
    updatedAt = Objects.requireNonNull(updatedAt, "CompletedLogEntry updatedAt must not be null");
  }
}
