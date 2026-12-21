/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Represents a Project under which tasks and notes can be organized.
 *
 * @param id unique UUID identifier
 * @param name single-line project name (unique case-insensitively)
 * @param updatedAt UTC last modification timestamp
 * @param deleted tombstone flag for sync propagation
 */
public record Project(String id, String name, Instant updatedAt, boolean deleted) {

  /** Validates fields for {@link Project}. */
  public Project {
    id = ValidationUtils.requireId(id, "Project id");
    name = ValidationUtils.requireSingleLine(name, "Project name");
    updatedAt = Objects.requireNonNull(updatedAt, "Project updatedAt must not be null");
  }
}
