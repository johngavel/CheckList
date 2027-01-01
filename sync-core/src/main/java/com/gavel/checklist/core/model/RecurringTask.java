/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Recurring schedule definition that spawns open {@link Task} instances on trigger dates.
 *
 * @param id unique UUID identifier
 * @param title single-line title for generated tasks
 * @param projectId project ID for generated tasks
 * @param categoryId initial category ID for generated tasks
 * @param startDate anchor start date
 * @param frequency recurrence schedule
 * @param customIntervalDays required ({@code >= 1}) when {@code frequency == CUSTOM_DAYS}
 * @param nextRunDate next date to trigger a task generation
 * @param updatedAt UTC last modification timestamp
 * @param deleted tombstone flag for sync propagation
 */
public record RecurringTask(
    String id,
    String title,
    String projectId,
    String categoryId,
    LocalDate startDate,
    RecurrenceFrequency frequency,
    Integer customIntervalDays,
    LocalDate nextRunDate,
    Instant updatedAt,
    boolean deleted) {

  /** Validates fields for {@link RecurringTask}. */
  public RecurringTask {
    id = ValidationUtils.requireId(id, "RecurringTask id");
    title = ValidationUtils.requireSingleLine(title, "RecurringTask title");
    projectId = ValidationUtils.requireId(projectId, "RecurringTask projectId");
    categoryId = ValidationUtils.requireId(categoryId, "RecurringTask categoryId");
    startDate = Objects.requireNonNull(startDate, "RecurringTask startDate must not be null");
    frequency = Objects.requireNonNull(frequency, "RecurringTask frequency must not be null");
    nextRunDate = Objects.requireNonNull(nextRunDate, "RecurringTask nextRunDate must not be null");
    updatedAt = Objects.requireNonNull(updatedAt, "RecurringTask updatedAt must not be null");
    if (frequency == RecurrenceFrequency.CUSTOM_DAYS) {
      if (customIntervalDays == null || customIntervalDays < 1) {
        throw new IllegalArgumentException("customIntervalDays must be at least 1 for CUSTOM_DAYS");
      }
    } else {
      customIntervalDays = null;
    }
  }
}
