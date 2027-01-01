/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Named reusable list of {@link TemplateItem} entries that can be applied repeatedly.
 *
 * @param id unique UUID identifier
 * @param name unique single-line template name (case-insensitive)
 * @param items ordered list of template items
 * @param updatedAt UTC last modification timestamp
 * @param deleted tombstone flag for sync propagation
 */
public record TaskTemplate(
    String id, String name, List<TemplateItem> items, Instant updatedAt, boolean deleted) {

  /** Validates fields and defensively copies {@code items} for {@link TaskTemplate}. */
  public TaskTemplate {
    id = ValidationUtils.requireId(id, "TaskTemplate id");
    name = ValidationUtils.requireSingleLine(name, "TaskTemplate name");
    if (items == null || items.isEmpty()) {
      throw new IllegalArgumentException("TaskTemplate must contain at least one item");
    }
    items = List.copyOf(items);
    updatedAt = Objects.requireNonNull(updatedAt, "TaskTemplate updatedAt must not be null");
  }

  /** Returns an unmodifiable copy of template items. */
  @Override
  public List<TemplateItem> items() {
    return List.copyOf(items);
  }
}
