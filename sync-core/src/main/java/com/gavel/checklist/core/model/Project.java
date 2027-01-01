/*
 * Copyright (c) 2026-2027 John J. Gavel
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
 * @param sharedFolderId nullable Google Drive folder ID when shared between users
 * @param updatedAt UTC last modification timestamp
 * @param deleted tombstone flag for sync propagation
 */
public record Project(
    String id, String name, String sharedFolderId, Instant updatedAt, boolean deleted) {

  /** Validates fields for {@link Project}. */
  public Project {
    id = ValidationUtils.requireId(id, "Project id");
    name = ValidationUtils.requireSingleLine(name, "Project name");
    if (sharedFolderId != null) {
      String trimmed = sharedFolderId.trim();
      sharedFolderId = trimmed.isEmpty() ? null : trimmed;
    }
    updatedAt = Objects.requireNonNull(updatedAt, "Project updatedAt must not be null");
  }

  /** Creates a private (non-shared) {@link Project}. */
  public Project(String id, String name, Instant updatedAt, boolean deleted) {
    this(id, name, null, updatedAt, deleted);
  }

  /** Returns {@code true} if this project syncs via a shared Google Drive folder. */
  public boolean isShared() {
    return sharedFolderId != null;
  }

  /** Returns a copy of this project with {@code nextSharedFolderId} and {@code nextUpdatedAt}. */
  public Project withSharedFolderId(String nextSharedFolderId, Instant nextUpdatedAt) {
    return new Project(id, name, nextSharedFolderId, nextUpdatedAt, deleted);
  }
}
