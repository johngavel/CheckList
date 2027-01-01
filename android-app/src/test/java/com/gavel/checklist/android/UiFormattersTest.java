/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import com.gavel.checklist.android.ui.UiFormatters;
import java.time.LocalDate;
import org.junit.Test;

/** Unit tests for Android date formatting, parsing, and urgency highlighting logic. */
public class UiFormattersTest {

  @Test
  public void dateFormatAndParseRoundTrip() {
    LocalDate date = LocalDate.of(2026, 12, 21);
    String formatted = UiFormatters.formatUsDate(date);
    assertEquals("12/21/2026", formatted);
    assertEquals(date, UiFormatters.parseUsDate(formatted));
    assertNull(UiFormatters.parseUsDate("  "));
    assertThrows(IllegalArgumentException.class, () -> UiFormatters.parseUsDate("13/99/2026"));
  }

  @Test
  public void urgencyMatchesDesktopColorRules() {
    LocalDate today = LocalDate.of(2026, 12, 21);
    assertEquals(UiFormatters.DueUrgency.NONE, UiFormatters.urgencyFor(null, today));
    assertEquals(
        UiFormatters.DueUrgency.OVERDUE_OR_TODAY,
        UiFormatters.urgencyFor(today.minusDays(1), today));
    assertEquals(UiFormatters.DueUrgency.OVERDUE_OR_TODAY, UiFormatters.urgencyFor(today, today));
    assertEquals(
        UiFormatters.DueUrgency.DUE_SOON, UiFormatters.urgencyFor(today.plusDays(7), today));
    assertEquals(UiFormatters.DueUrgency.FUTURE, UiFormatters.urgencyFor(today.plusDays(8), today));
  }
}
