/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.service;

import com.gavel.checklist.core.model.RecurrenceFrequency;
import java.time.LocalDate;
import java.util.Objects;

/** Input parameters for creating or updating a {@code RecurringTask}. */
public record RecurringTaskInput(
    String title,
    String projectId,
    String categoryId,
    LocalDate startDate,
    RecurrenceFrequency frequency,
    Integer customIntervalDays) {

  /** Validates that required fields are present. */
  public RecurringTaskInput {
    Objects.requireNonNull(title, "title must not be null");
    Objects.requireNonNull(projectId, "projectId must not be null");
    Objects.requireNonNull(categoryId, "categoryId must not be null");
    Objects.requireNonNull(startDate, "startDate must not be null");
    Objects.requireNonNull(frequency, "frequency must not be null");
  }
}
