/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.sync;

/** Receives background sync status transitions and remote data change notifications. */
public interface SyncStatusListener {

  /** High-level status states rendered in the toolbar and settings dialog. */
  enum SyncBannerState {
    LOCAL_ONLY,
    SYNCING,
    SYNCED,
    OFFLINE,
    AUTH_REQUIRED,
    SCHEMA_UPGRADE_REQUIRED
  }

  /** Called on the Swing EDT when sync status text or state changes. */
  void onSyncStatusChanged(SyncBannerState state, String message);

  /** Called on the Swing EDT when remote changes or midnight evaluation updated local data. */
  void onDataUpdated();
}
