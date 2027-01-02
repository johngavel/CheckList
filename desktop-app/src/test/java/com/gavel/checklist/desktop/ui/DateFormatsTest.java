/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class DateFormatsTest {

  @Test
  void usDatesAndDueUrgency_parseFormatAndClassifyAccurately() {
    LocalDate today = LocalDate.of(2026, 12, 21);
    assertEquals(today, DateFormats.parseRequiredUsDate("12/21/2026"));
    assertEquals("12/21/2026", DateFormats.formatUsDate(today));
    assertNull(DateFormats.parseOptionalUsDate("   "));
    assertThrows(
        IllegalArgumentException.class, () -> DateFormats.parseRequiredUsDate("2026-12-21"));
    assertThrows(
        IllegalArgumentException.class, () -> DateFormats.parseRequiredUsDate("02/30/2026"));

    assertEquals(DateFormats.DueUrgency.OVERDUE_OR_TODAY, DateFormats.urgencyFor(today, today));
    assertEquals(
        DateFormats.DueUrgency.OVERDUE_OR_TODAY, DateFormats.urgencyFor(today.minusDays(1), today));
    assertEquals(DateFormats.DueUrgency.DUE_SOON, DateFormats.urgencyFor(today.plusDays(1), today));
    assertEquals(DateFormats.DueUrgency.DUE_SOON, DateFormats.urgencyFor(today.plusDays(7), today));
    assertEquals(DateFormats.DueUrgency.NORMAL, DateFormats.urgencyFor(today.plusDays(8), today));
    assertEquals(DateFormats.DueUrgency.NORMAL, DateFormats.urgencyFor(null, today));

    Instant ts = Instant.parse("2026-12-21T14:05:00Z");
    assertEquals("12/21/2026 14:05", DateFormats.formatLocalTimestamp(ts, ZoneOffset.UTC));
    assertEquals("14:05:00", DateFormats.formatLocalTime(ts, ZoneOffset.UTC));
  }
}
