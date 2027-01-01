/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Short multi-line note (max 500 characters), stand-alone or linked to Project / Category.
 *
 * @param id unique UUID identifier
 * @param content multi-line note body (1–500 characters)
 * @param projectId optional project ID ({@code null} for stand-alone note)
 * @param categoryId optional category ID (requires {@code projectId} when non-null)
 * @param updatedAt UTC last modification timestamp
 * @param deleted tombstone flag for sync propagation
 */
public record Note(
    String id,
    String content,
    String projectId,
    String categoryId,
    Instant updatedAt,
    boolean deleted) {

  /** Validates fields and association rules for {@link Note}. */
  public Note {
    id = ValidationUtils.requireId(id, "Note id");
    content = ValidationUtils.requireNoteContent(content);
    projectId = normalizeNullableId(projectId);
    categoryId = normalizeNullableId(categoryId);
    if (categoryId != null && projectId == null) {
      throw new IllegalArgumentException("Note categoryId requires a projectId");
    }
    updatedAt = Objects.requireNonNull(updatedAt, "Note updatedAt must not be null");
  }

  private static String normalizeNullableId(String value) {
    if (value == null || value.trim().isEmpty()) {
      return null;
    }
    return value.trim();
  }
}
