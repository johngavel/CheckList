/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui;

import com.gavel.checklist.core.model.ChecklistConstants;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

/** Shared MM/DD/YYYY date parsing/formatting and due-date urgency highlighting helpers. */
public final class DateFormats {

  private static final DateTimeFormatter US_DATE =
      DateTimeFormatter.ofPattern("MM/dd/uuuu").withResolverStyle(ResolverStyle.STRICT);
  private static final DateTimeFormatter US_DATE_TIME =
      DateTimeFormatter.ofPattern("MM/dd/yyyy HH:mm");
  private static final DateTimeFormatter LOCAL_TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

  /** Visual urgency bucket for an open task's due date. */
  public enum DueUrgency {
    OVERDUE_OR_TODAY,
    DUE_SOON,
    NORMAL
  }

  private DateFormats() {}

  /** Evaluates due-date urgency against {@code today}. */
  public static DueUrgency urgencyFor(LocalDate dueDate, LocalDate today) {
    if (dueDate == null) {
      return DueUrgency.NORMAL;
    }
    if (!dueDate.isAfter(today)) {
      return DueUrgency.OVERDUE_OR_TODAY;
    }
    LocalDate soonCutoff = today.plusDays(ChecklistConstants.UPCOMING_DUE_DAYS);
    return !dueDate.isAfter(soonCutoff) ? DueUrgency.DUE_SOON : DueUrgency.NORMAL;
  }

  /** Parses an optional {@code MM/DD/YYYY} date string, returning {@code null} when blank. */
  public static LocalDate parseOptionalUsDate(String raw) {
    if (raw == null || raw.trim().isEmpty()) {
      return null;
    }
    return parseRequiredUsDate(raw);
  }

  /**
   * Parses a required {@code MM/DD/YYYY} date string or throws {@link IllegalArgumentException}.
   */
  public static LocalDate parseRequiredUsDate(String raw) {
    if (raw == null || raw.trim().isEmpty()) {
      throw new IllegalArgumentException("Date is required in MM/DD/YYYY format");
    }
    try {
      return LocalDate.parse(raw.trim(), US_DATE);
    } catch (DateTimeParseException ex) {
      throw new IllegalArgumentException("Invalid date; use MM/DD/YYYY", ex);
    }
  }

  /** Formats {@code date} as {@code MM/DD/YYYY}, or returns {@code ""} if null. */
  public static String formatUsDate(LocalDate date) {
    return date == null ? "" : US_DATE.format(date);
  }

  /** Formats {@code instant} as {@code MM/DD/YYYY HH:mm} in {@code zone}. */
  public static String formatLocalTimestamp(Instant instant, ZoneId zone) {
    return instant == null ? "" : US_DATE_TIME.format(instant.atZone(zone));
  }

  /** Formats {@code instant} as {@code HH:mm} in {@code zone}. */
  public static String formatLocalTime(Instant instant, ZoneId zone) {
    return instant == null ? "" : LOCAL_TIME.format(instant.atZone(zone));
  }
}
