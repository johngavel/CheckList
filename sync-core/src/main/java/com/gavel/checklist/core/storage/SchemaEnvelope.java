/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.storage;

import java.util.List;

/**
 * Versioned JSON wrapper for persisted entity collections.
 *
 * @param <T> element type stored in the collection
 * @param schemaVersion JSON format schema version
 * @param items list of stored items
 */
public record SchemaEnvelope<T>(int schemaVersion, List<T> items) {

  /** Defensively copies {@code items} for immutability. */
  public SchemaEnvelope {
    items = items == null ? List.of() : List.copyOf(items);
  }

  /** Returns an unmodifiable copy of stored items. */
  @Override
  public List<T> items() {
    return List.copyOf(items);
  }
}
