/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Global category that orders open tasks and optionally links to a next waterfall stage.
 *
 * @param id unique UUID identifier
 * @param name single-line category name (unique case-insensitively)
 * @param sortOrder numeric priority/display order (lower = higher priority)
 * @param nextCategoryId nullable ID of the next category in the waterfall pipeline
 * @param updatedAt UTC last modification timestamp
 * @param deleted tombstone flag for sync propagation
 */
public record Category(
    String id,
    String name,
    int sortOrder,
    String nextCategoryId,
    Instant updatedAt,
    boolean deleted) {

  /** Validates fields for {@link Category}. */
  public Category {
    id = ValidationUtils.requireId(id, "Category id");
    name = ValidationUtils.requireSingleLine(name, "Category name");
    if (nextCategoryId != null && nextCategoryId.trim().isEmpty()) {
      nextCategoryId = null;
    }
    updatedAt = Objects.requireNonNull(updatedAt, "Category updatedAt must not be null");
  }
}
