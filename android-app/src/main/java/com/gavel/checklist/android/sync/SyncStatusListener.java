/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.sync;

/** Receives Drive sync banner state transitions and background data refresh notifications. */
public interface SyncStatusListener {

  /** High-level sync banner state matching Desktop status cues. */
  enum SyncBannerState {
    LOCAL_ONLY,
    SYNCING,
    SYNCED,
    OFFLINE,
    AUTH_REQUIRED,
    SCHEMA_UPGRADE_REQUIRED
  }

  void onSyncStatusChanged(SyncBannerState state, String message);

  void onDataUpdated();

  /**
   * Invoked on the main thread when a share/join action completes without an active dialog host.
   */
  default void onShareJoinOutcomeReady() {}
}
