/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.model;

import java.time.Instant;

/**
 * Local-only synchronization state stored in {@code sync-state.json}.
 *
 * @param syncEnabled whether Google Drive sync has been configured by the user
 * @param driveFolderId cached Google Drive folder ID for {@code /GavelChecklistData/}
 * @param lastSyncAt UTC timestamp of the last successful sync (nullable)
 */
public record SyncState(boolean syncEnabled, String driveFolderId, Instant lastSyncAt) {}
