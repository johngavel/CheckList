/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.model;

import java.time.Instant;
import java.util.Map;

/**
 * Local-only synchronization state stored in {@code sync-state.json}.
 *
 * @param syncEnabled whether Google Drive sync has been configured by the user
 * @param driveFolderId cached Google Drive folder ID for {@code /GavelChecklistData/}
 * @param lastSyncAt UTC timestamp of the last successful personal sync (nullable)
 * @param sharedLastSyncAt UTC timestamps of the last sync per shared Drive folder ID
 */
public record SyncState(
    boolean syncEnabled,
    String driveFolderId,
    Instant lastSyncAt,
    Map<String, Instant> sharedLastSyncAt) {

  /** Normalizes {@code sharedLastSyncAt} to an immutable non-null map. */
  public SyncState {
    sharedLastSyncAt = sharedLastSyncAt == null ? Map.of() : Map.copyOf(sharedLastSyncAt);
  }

  /** Creates a {@link SyncState} with no shared-folder sync timestamps. */
  public SyncState(boolean syncEnabled, String driveFolderId, Instant lastSyncAt) {
    this(syncEnabled, driveFolderId, lastSyncAt, Map.of());
  }
}
