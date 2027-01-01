/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.storage.SeedData;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class RecurrenceEngineTest {

  private static final Instant NOW = Instant.parse("2026-12-21T08:00:00Z");

  @Test
  void weekdays_skipsWeekendsAndGeneratesIdempotently() {
    LocalDate saturday = LocalDate.of(2026, 12, 19);
    LocalDate initial = RecurrenceEngine.initialNextRunDate(saturday, RecurrenceFrequency.WEEKDAYS);
    assertEquals(LocalDate.of(2026, 12, 21), initial);

    RecurringTask rt =
        new RecurringTask(
            "rec-1",
            "Standup",
            SeedData.GENERAL_PROJECT_ID,
            SeedData.HIGH_PRIORITY_ID,
            saturday,
            RecurrenceFrequency.WEEKDAYS,
            null,
            initial,
            NOW,
            false);
    Task deletedFirstOccurrence =
        new Task(
            RecurrenceEngine.deterministicTaskId("rec-1", initial),
            "Standup",
            SeedData.GENERAL_PROJECT_ID,
            SeedData.HIGH_PRIORITY_ID,
            null,
            NOW,
            true);

    LocalDate wednesday = LocalDate.of(2026, 12, 23);
    RecurrenceEngine.GenerationResult result =
        RecurrenceEngine.generateDueTasks(
            List.of(rt), List.of(deletedFirstOccurrence), wednesday, NOW);

    assertEquals(2, result.generatedCount());
    assertEquals(LocalDate.of(2026, 12, 24), result.recurringTasks().get(0).nextRunDate());
    Task secondTask = result.tasks().get(1);
    assertNull(secondTask.dueDate());
    assertFalse(secondTask.deleted());
  }

  @Test
  void monthEndClampingAndExtendedFrequencies_advanceAccurately() {
    LocalDate jan31 = LocalDate.of(2026, 1, 31);
    LocalDate feb = RecurrenceEngine.nextRunDate(jan31, jan31, RecurrenceFrequency.MONTHLY, null);
    LocalDate mar = RecurrenceEngine.nextRunDate(jan31, feb, RecurrenceFrequency.MONTHLY, null);
    assertEquals(LocalDate.of(2026, 2, 28), feb);
    assertEquals(LocalDate.of(2026, 3, 31), mar);

    LocalDate leapDay = LocalDate.of(2024, 2, 29);
    LocalDate nextYear =
        RecurrenceEngine.nextRunDate(leapDay, leapDay, RecurrenceFrequency.ANNUAL, null);
    assertEquals(LocalDate.of(2025, 2, 28), nextYear);

    assertEquals(
        LocalDate.of(2026, 3, 31),
        RecurrenceEngine.nextRunDate(jan31, jan31, RecurrenceFrequency.BIMONTHLY, null));
    assertEquals(
        LocalDate.of(2026, 7, 31),
        RecurrenceEngine.nextRunDate(jan31, jan31, RecurrenceFrequency.SEMI_ANNUAL, null));
    assertEquals(
        LocalDate.of(2026, 2, 10),
        RecurrenceEngine.nextRunDate(jan31, jan31, RecurrenceFrequency.CUSTOM_DAYS, 10));
  }

  @Test
  void dstTransitionsInAmericaNewYork_keepCalendarDateBoundariesExact() {
    ZoneId ny = ZoneId.of("America/New_York");
    LocalDate springForward = ZonedDateTime.of(2026, 3, 8, 9, 0, 0, 0, ny).toLocalDate();
    LocalDate fallBack = ZonedDateTime.of(2026, 11, 1, 9, 0, 0, 0, ny).toLocalDate();
    assertEquals(
        LocalDate.of(2026, 3, 9),
        RecurrenceEngine.nextRunDate(
            springForward, springForward, RecurrenceFrequency.DAILY, null));
    assertEquals(
        LocalDate.of(2026, 11, 2),
        RecurrenceEngine.nextRunDate(fallBack, fallBack, RecurrenceFrequency.DAILY, null));
  }
}
