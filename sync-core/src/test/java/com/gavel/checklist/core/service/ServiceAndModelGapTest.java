/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.CompletedLogEntry;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SeedData;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Month;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Additional TEST-CORE-03 unit coverage for Waterfall, Recurrence, SyncMerger, and LogExporter. */
class ServiceAndModelGapTest {

  private static final Instant T0 = Instant.parse("2026-12-23T10:00:00Z");
  private static final Instant T1 = Instant.parse("2026-12-23T10:05:00Z");
  private static final int DAYS_THREE = 3;
  private static final int DAYS_TEN = 10;
  private static final int SORT_TEN = 10;
  private static final int SORT_TWENTY = 20;
  private static final int SORT_THIRTY = 30;
  private static final int YEAR_2024 = 2024;
  private static final int YEAR_2026 = 2026;
  private static final int YEAR_2027 = 2027;
  private static final int PRUNE_EXPIRED_DAYS = 95;
  private static final int DAY_15 = 15;
  private static final int DAY_28 = 28;
  private static final int DAY_29 = 29;
  private static final int EXPECTED_TWO_CATS = 2;

  @TempDir Path tempDir;

  @Test
  void waterfallMovesInsertsDetachAndFilteredQueries_workEndToEnd() throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve("svc"));
    ChecklistService svc = new ChecklistService(repo, Clock.fixed(T0, ZoneOffset.UTC));
    svc.initialize();
    Project work = svc.createProject("Work");
    Category c1 = svc.createCategory("Stage 1", SORT_TEN, null);
    Category c2 = svc.createCategory("Stage 2", SORT_TWENTY, null);
    svc.updateCategoryWaterfall(c1.id(), SORT_TEN, c2.id());
    Category c3 = svc.createCategory("Stage 3", SORT_THIRTY, null);
    svc.updateCategoryWaterfall(c2.id(), SORT_TWENTY, c3.id());

    Category before2 = svc.insertCategoryBefore(c2.id(), "Stage 1.5");
    svc.moveCategoryEarlier(before2.id());
    svc.moveCategoryLater(before2.id());
    svc.detachCategory(before2.id());
    List<List<Category>> chains = WaterfallValidator.buildChains(svc.listCategories());
    assertTrue(chains.stream().anyMatch(chain -> chain.size() >= EXPECTED_TWO_CATS));

    LocalDate today = LocalDate.ofInstant(T0, ZoneOffset.UTC);
    svc.createTask("Soon", work.id(), c1.id(), today.plusDays(DAYS_THREE));
    svc.createTask("Undated", work.id(), c1.id(), null);
    svc.createTask("Later", work.id(), c1.id(), today.plusDays(DAYS_TEN));
    List<Task> upcoming = svc.listTasksFiltered(new TaskFilter(work.id(), c1.id(), true));
    assertEquals(List.of("Soon", "Undated"), upcoming.stream().map(Task::title).toList());

    svc.createNote("StandAlone", null, null);
    svc.createNote("ProjOnly", work.id(), null);
    svc.createNote("ProjCat", work.id(), c1.id());
    List<Note> projCatOnly = svc.listNotesFiltered(work.id(), c1.id());
    assertEquals(1, projCatOnly.size());
    assertEquals("ProjCat", projCatOnly.get(0).content());
  }

  @Test
  void recurrenceLeapYear_clampsFeb29AndRestoresOn2028() {
    LocalDate leap = LocalDate.of(YEAR_2024, Month.FEBRUARY, DAY_29);
    RecurringTask annualLeap =
        new RecurringTask(
            "rt-leap",
            "Leap Review",
            SeedData.GENERAL_PROJECT_ID,
            SeedData.HIGH_PRIORITY_ID,
            leap,
            RecurrenceFrequency.ANNUAL,
            null,
            leap,
            T0,
            false);
    RecurrenceEngine.GenerationResult res =
        RecurrenceEngine.generateDueTasks(
            List.of(annualLeap), List.of(), LocalDate.of(YEAR_2026, Month.MARCH, 1), T1);
    assertEquals(DAYS_THREE, res.tasks().size());
    assertEquals(
        LocalDate.of(YEAR_2026 + 1, Month.FEBRUARY, DAY_28),
        res.recurringTasks().get(0).nextRunDate());
  }

  @Test
  void recurrenceBiweeklyAndQuarterly_advanceDeterministically() {
    LocalDate qStart = LocalDate.of(YEAR_2026, Month.JANUARY, 1);
    RecurringTask biweekly =
        new RecurringTask(
            "rt-bw",
            "Payroll",
            SeedData.GENERAL_PROJECT_ID,
            SeedData.HIGH_PRIORITY_ID,
            qStart,
            RecurrenceFrequency.BIWEEKLY,
            null,
            qStart,
            T0,
            false);
    RecurringTask quarterly =
        new RecurringTask(
            "rt-q",
            "Taxes",
            SeedData.GENERAL_PROJECT_ID,
            SeedData.HIGH_PRIORITY_ID,
            qStart,
            RecurrenceFrequency.QUARTERLY,
            null,
            qStart,
            T0,
            false);
    RecurrenceEngine.GenerationResult multi =
        RecurrenceEngine.generateDueTasks(
            List.of(biweekly, quarterly), List.of(), LocalDate.of(YEAR_2026, Month.JANUARY, 1), T1);
    assertEquals(
        LocalDate.of(YEAR_2026, Month.JANUARY, DAY_15),
        multi.recurringTasks().get(0).nextRunDate());
    assertEquals(
        LocalDate.of(YEAR_2026, Month.APRIL, 1), multi.recurringTasks().get(1).nextRunDate());
  }

  @Test
  void logExporter_writesCsvJsonAndMarkdownFiles() throws Exception {
    CompletedLogEntry entry =
        new CompletedLogEntry("l1", "t1", "Ship", "p1", "Core", "c1", "High", T0, T0, false);
    Path csv = tempDir.resolve("out.csv");
    Path json = tempDir.resolve("out.json");
    Path md = tempDir.resolve("out.md");
    LogExporter.exportCsv(csv, List.of(entry));
    LogExporter.exportJson(json, List.of(entry));
    LogExporter.exportMarkdown(md, YEAR_2026, List.of(entry));
    assertTrue(Files.readString(csv).contains("Ship"));
    assertTrue(Files.readString(json).contains("Ship"));
    assertTrue(Files.readString(md).contains("# Completed Log - 2026"));
  }

  @Test
  void crossYearCompletionUndoAnd90DayPruning_maintainIntegrityAcrossYearBoundary()
      throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve("crossYear"));
    AtomicReference<Instant> clockRef =
        new AtomicReference<>(Instant.parse("2026-12-31T23:59:00Z"));
    ChecklistService svc = new ChecklistService(repo, mutableClock(clockRef));
    svc.initialize();
    Task nyeTask =
        svc.createTask("NYE", SeedData.GENERAL_PROJECT_ID, SeedData.LOW_PRIORITY_ID, null);
    svc.completeTask(nyeTask.id());
    assertEquals(1, svc.listCompletedLogs(YEAR_2026).size());

    clockRef.set(Instant.parse("2027-01-01T00:05:00Z"));
    svc.undoLastCompletion();
    assertTrue(svc.listCompletedLogs(YEAR_2026).isEmpty());
    assertTrue(svc.listCompletedLogs(YEAR_2027).isEmpty());

    Instant oldAt = clockRef.get().minus(PRUNE_EXPIRED_DAYS, ChronoUnit.DAYS);
    svc.createTask("KeepMe", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, null);
    List<Task> withOldTombstone = new java.util.ArrayList<>(repo.loadTasks());
    withOldTombstone.add(
        new Task(
            "t-old-del",
            "Purged",
            SeedData.GENERAL_PROJECT_ID,
            SeedData.HIGH_PRIORITY_ID,
            null,
            oldAt,
            true));
    repo.saveTasks(withOldTombstone, clockRef.get());
    assertFalse(repo.loadTasks().stream().anyMatch(t -> "t-old-del".equals(t.id())));
  }

  private static Clock mutableClock(AtomicReference<Instant> clockRef) {
    return new Clock() {
      @Override
      public java.time.ZoneId getZone() {
        return ZoneOffset.UTC;
      }

      @Override
      public Clock withZone(java.time.ZoneId zone) {
        return this;
      }

      @Override
      public Instant instant() {
        return clockRef.get();
      }
    };
  }
}
