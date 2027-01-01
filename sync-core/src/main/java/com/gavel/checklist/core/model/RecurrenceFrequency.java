/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.model;

/** Supported schedules for {@link RecurringTask} generation. */
public enum RecurrenceFrequency {
  /** Every calendar day. */
  DAILY,
  /** Monday through Friday, skipping weekends. */
  WEEKDAYS,
  /** Every 7 days. */
  WEEKLY,
  /** Every 14 days. */
  BIWEEKLY,
  /** Every 1 month (clamped to month length). */
  MONTHLY,
  /** Every 2 months (clamped to month length). */
  BIMONTHLY,
  /** Every 3 months (clamped to month length). */
  QUARTERLY,
  /** Every 6 months (clamped to month length). */
  SEMI_ANNUAL,
  /** Every 12 months (clamped to month length). */
  ANNUAL,
  /** Every custom N days ({@code customIntervalDays >= 1}). */
  CUSTOM_DAYS
}
