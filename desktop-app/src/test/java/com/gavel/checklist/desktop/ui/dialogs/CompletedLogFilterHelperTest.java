/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui.dialogs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gavel.checklist.core.model.CompletedLogEntry;
import com.gavel.checklist.core.model.Project;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link CompletedLogDialog} filter list helpers. */
class CompletedLogFilterHelperTest {

  private static final int YEAR_2026 = 2026;
  private static final int YEAR_2025 = 2025;
  private static final Instant T0 = Instant.parse("2026-12-23T12:00:00Z");

  @Test
  void resolveAvailableYears_fallsBackToCurrentYearWhenEmpty() {
    assertEquals(
        List.of(YEAR_2026), CompletedLogDialog.resolveAvailableYears(List.of(), YEAR_2026));
    assertEquals(
        List.of(YEAR_2025, YEAR_2026),
        CompletedLogDialog.resolveAvailableYears(List.of(YEAR_2025, YEAR_2026), YEAR_2026));
  }

  @Test
  void buildProjectChoices_includesHistoricalDeletedProjectsWithoutDuplicatingActiveOnes() {
    Project active = new Project("p-active", "Active Proj", null, T0, false);
    CompletedLogEntry activeEntry =
        new CompletedLogEntry(
            "e1", "t1", "Done 1", "p-active", "Active Proj", "c1", "High", T0, T0, false);
    CompletedLogEntry oldEntry =
        new CompletedLogEntry(
            "e2", "t2", "Done 2", "p-archived", "Old Proj", "c1", "High", T0, T0, false);

    List<DialogSupport.ComboChoice> choices =
        CompletedLogDialog.buildProjectChoices(List.of(active), List.of(activeEntry, oldEntry));
    assertEquals(3, choices.size());
    assertEquals(new DialogSupport.ComboChoice(null, "All Projects"), choices.get(0));
    assertEquals(new DialogSupport.ComboChoice("p-active", "Active Proj"), choices.get(1));
    assertEquals(new DialogSupport.ComboChoice("p-archived", "Old Proj"), choices.get(2));
  }
}
