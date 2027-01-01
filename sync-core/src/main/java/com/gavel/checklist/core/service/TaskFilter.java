/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.service;

/** Filter options for querying open tasks. */
public record TaskFilter(String projectId, String categoryId, boolean upcomingOnly) {

  /** Empty filter matching all active tasks. */
  public static TaskFilter all() {
    return new TaskFilter(null, null, false);
  }
}
