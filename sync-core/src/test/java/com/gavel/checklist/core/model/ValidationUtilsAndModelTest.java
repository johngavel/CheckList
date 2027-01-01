/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.model;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ValidationUtilsAndModelTest {

  private static final Instant NOW = Instant.parse("2026-12-21T10:00:00Z");

  @Test
  void singleLineValidation_rejectsBlankNewlinesAndExcessLength() {
    assertEquals("Alpha", ValidationUtils.requireSingleLine("  Alpha  ", "name"));
    assertThrows(
        IllegalArgumentException.class, () -> ValidationUtils.requireSingleLine("  ", "name"));
    assertThrows(
        IllegalArgumentException.class,
        () -> ValidationUtils.requireSingleLine("Line1\nLine2", "name"));
    assertThrows(
        IllegalArgumentException.class,
        () -> ValidationUtils.requireSingleLine("Line1\rLine2", "name"));
    String tooLong = "x".repeat(ChecklistConstants.MAX_TITLE_LENGTH + 1);
    assertThrows(
        IllegalArgumentException.class, () -> ValidationUtils.requireSingleLine(tooLong, "name"));
  }

  @Test
  void noteValidation_allowsMultilineWithinLimitAndEnforcesProjectWhenCategorySet() {
    Note standalone = new Note("n1", "Line 1\nLine 2", null, null, NOW, false);
    assertEquals("Line 1\nLine 2", standalone.content());

    assertDoesNotThrow(() -> new Note("n2", "Project note", "p1", null, NOW, false));
    assertDoesNotThrow(() -> new Note("n3", "Scoped note", "p1", "c1", NOW, false));
    assertThrows(
        IllegalArgumentException.class, () -> new Note("n4", "Invalid", null, "c1", NOW, false));

    String tooLongNote = "a".repeat(ChecklistConstants.MAX_NOTE_LENGTH + 1);
    assertThrows(
        IllegalArgumentException.class, () -> new Note("n5", tooLongNote, null, null, NOW, false));
  }

  @Test
  void templateAndRecurringTask_validateInvariantsAndDefensiveCopy() {
    assertThrows(
        IllegalArgumentException.class,
        () -> new TaskTemplate("t1", "Empty", List.of(), NOW, false));

    List<TemplateItem> mutable = new ArrayList<>();
    mutable.add(new TemplateItem("Step 1", "p1", "c1", 2));
    TaskTemplate tpl = new TaskTemplate("t1", "Release", mutable, NOW, false);
    mutable.clear();
    assertEquals(1, tpl.items().size());

    LocalDate today = LocalDate.of(2026, 12, 21);
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new RecurringTask(
                "r1",
                "Check",
                "p1",
                "c1",
                today,
                RecurrenceFrequency.CUSTOM_DAYS,
                0,
                today,
                NOW,
                false));
  }
}
