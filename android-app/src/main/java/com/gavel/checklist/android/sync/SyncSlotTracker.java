/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.sync;

/** Tracks foreground, worker, and share/join sync slots for {@link AndroidSyncController}. */
final class SyncSlotTracker {

  private final Object lock = new Object();
  private boolean foregroundSyncInFlight;
  private boolean workerSyncInFlight;
  private int sharedActionsInFlight;
  private boolean followUpSyncPending;

  boolean tryBeginForeground() {
    synchronized (lock) {
      if (foregroundSyncInFlight || workerSyncInFlight || sharedActionsInFlight > 0) {
        followUpSyncPending = true;
        return false;
      }
      foregroundSyncInFlight = true;
      followUpSyncPending = false;
      return true;
    }
  }

  boolean shouldContinueCoalescedLoop(boolean syncEnabled) {
    synchronized (lock) {
      if (!followUpSyncPending || !syncEnabled) {
        followUpSyncPending = false;
        foregroundSyncInFlight = false;
        return false;
      }
      followUpSyncPending = false;
      return true;
    }
  }

  void finishForeground() {
    synchronized (lock) {
      foregroundSyncInFlight = false;
      if (sharedActionsInFlight == 0) {
        followUpSyncPending = false;
      }
    }
  }

  boolean tryBeginWorker() {
    synchronized (lock) {
      if (workerSyncInFlight || foregroundSyncInFlight || sharedActionsInFlight > 0) {
        followUpSyncPending = true;
        return false;
      }
      workerSyncInFlight = true;
      return true;
    }
  }

  boolean finishWorker(boolean syncEnabled) {
    synchronized (lock) {
      workerSyncInFlight = false;
      boolean runFollowUp =
          !foregroundSyncInFlight
              && sharedActionsInFlight == 0
              && followUpSyncPending
              && syncEnabled;
      if (runFollowUp) {
        followUpSyncPending = false;
      }
      return runFollowUp;
    }
  }

  void beginSharedAction() {
    synchronized (lock) {
      sharedActionsInFlight++;
    }
  }

  boolean finishSharedAction(boolean syncEnabled) {
    synchronized (lock) {
      sharedActionsInFlight = Math.max(0, sharedActionsInFlight - 1);
      boolean runFollowUp =
          !foregroundSyncInFlight
              && !workerSyncInFlight
              && sharedActionsInFlight == 0
              && followUpSyncPending
              && syncEnabled;
      if (runFollowUp) {
        followUpSyncPending = false;
      }
      return runFollowUp;
    }
  }

  void clearFollowUp() {
    synchronized (lock) {
      followUpSyncPending = false;
    }
  }

  boolean isSyncInFlight() {
    synchronized (lock) {
      return foregroundSyncInFlight || workerSyncInFlight || sharedActionsInFlight > 0;
    }
  }

  boolean isShareOrJoinInFlight() {
    synchronized (lock) {
      return sharedActionsInFlight > 0;
    }
  }
}
