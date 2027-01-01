/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.service;

import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.Task;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** Generates deterministic task instances for active recurring task schedules. */
public final class RecurrenceEngine {

  private static final int BIWEEKLY_WEEKS = 2;
  private static final long WEEKLY_DAYS = 7L;
  private static final long BIWEEKLY_DAYS = 14L;
  private static final int MAX_CATCH_UP_OCCURRENCES = 2_000;
  private static final int BIMONTHLY_MONTHS = 2;
  private static final int QUARTERLY_MONTHS = 3;
  private static final int SEMI_ANNUAL_MONTHS = 6;
  private static final int ANNUAL_MONTHS = 12;
  private static final Map<RecurrenceFrequency, Integer> MONTH_INCREMENTS =
      Map.of(
          RecurrenceFrequency.MONTHLY, 1,
          RecurrenceFrequency.BIMONTHLY, BIMONTHLY_MONTHS,
          RecurrenceFrequency.QUARTERLY, QUARTERLY_MONTHS,
          RecurrenceFrequency.SEMI_ANNUAL, SEMI_ANNUAL_MONTHS,
          RecurrenceFrequency.ANNUAL, ANNUAL_MONTHS);
  private static final Map<RecurrenceFrequency, UnaryOperator<LocalDate>> FIXED_STEPPERS =
      Map.of(
          RecurrenceFrequency.DAILY, date -> date.plusDays(1),
          RecurrenceFrequency.WEEKDAYS, RecurrenceEngine::nextWeekday,
          RecurrenceFrequency.WEEKLY, date -> date.plusWeeks(1),
          RecurrenceFrequency.BIWEEKLY, date -> date.plusWeeks(BIWEEKLY_WEEKS));

  private RecurrenceEngine() {}

  /** Outcome of a recurrence generation pass across all active schedules. */
  public record GenerationResult(
      List<RecurringTask> recurringTasks, List<Task> tasks, int generatedCount, boolean changed) {

    /** Defensively copies list fields on construction. */
    public GenerationResult {
      recurringTasks = recurringTasks == null ? List.of() : List.copyOf(recurringTasks);
      tasks = tasks == null ? List.of() : List.copyOf(tasks);
    }

    /** Returns an unmodifiable copy of updated recurring tasks. */
    @Override
    public List<RecurringTask> recurringTasks() {
      return List.copyOf(recurringTasks);
    }

    /** Returns an unmodifiable copy of tasks. */
    @Override
    public List<Task> tasks() {
      return List.copyOf(tasks);
    }
  }

  /** Computes the first valid run date on or after {@code startDate}. */
  public static LocalDate initialNextRunDate(LocalDate startDate, RecurrenceFrequency frequency) {
    Objects.requireNonNull(startDate, "startDate must not be null");
    Objects.requireNonNull(frequency, "frequency must not be null");
    if (frequency != RecurrenceFrequency.WEEKDAYS) {
      return startDate;
    }
    LocalDate date = startDate;
    while (isWeekend(date)) {
      date = date.plusDays(1);
    }
    return date;
  }

  /** Computes the deterministic UUID for a recurring task on a specific run date. */
  public static String deterministicTaskId(String recurringTaskId, LocalDate runDate) {
    Objects.requireNonNull(recurringTaskId, "recurringTaskId must not be null");
    Objects.requireNonNull(runDate, "runDate must not be null");
    String key = recurringTaskId + ":" + runDate;
    return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString();
  }

  /**
   * Computes the first scheduled run date on or after {@code floorDate} preserving anchor rules.
   */
  public static LocalDate nextRunOnOrAfter(
      LocalDate anchorStartDate,
      RecurrenceFrequency frequency,
      Integer customIntervalDays,
      LocalDate floorDate) {
    Objects.requireNonNull(anchorStartDate, "anchorStartDate must not be null");
    Objects.requireNonNull(frequency, "frequency must not be null");
    Objects.requireNonNull(floorDate, "floorDate must not be null");
    LocalDate initial = initialNextRunDate(anchorStartDate, frequency);
    if (!initial.isBefore(floorDate)) {
      return initial;
    }
    if (frequency == RecurrenceFrequency.DAILY) {
      return floorDate;
    }
    if (frequency == RecurrenceFrequency.WEEKDAYS) {
      return initialNextRunDate(floorDate, RecurrenceFrequency.WEEKDAYS);
    }
    Integer months = MONTH_INCREMENTS.get(frequency);
    if (months != null) {
      return advanceMonthsToFloor(anchorStartDate, initial, months, floorDate);
    }
    long stepDays = fixedDayStep(frequency, customIntervalDays);
    long daysBehind = ChronoUnit.DAYS.between(initial, floorDate);
    long steps = (daysBehind + stepDays - 1L) / stepDays;
    return initial.plusDays(steps * stepDays);
  }

  private static LocalDate advanceMonthsToFloor(
      LocalDate anchorStartDate, LocalDate initial, int stepMonths, LocalDate floorDate) {
    long monthsBehind =
        ChronoUnit.MONTHS.between(YearMonth.from(initial), YearMonth.from(floorDate));
    long wholeSteps = Math.max(0L, monthsBehind / stepMonths);
    LocalDate candidate =
        wholeSteps == 0L
            ? initial
            : addMonthsClamped(anchorStartDate, initial, (int) (wholeSteps * stepMonths));
    while (candidate.isBefore(floorDate)) {
      candidate = addMonthsClamped(anchorStartDate, candidate, stepMonths);
    }
    return candidate;
  }

  private static long fixedDayStep(RecurrenceFrequency frequency, Integer customIntervalDays) {
    if (frequency == RecurrenceFrequency.WEEKLY) {
      return WEEKLY_DAYS;
    }
    if (frequency == RecurrenceFrequency.BIWEEKLY) {
      return BIWEEKLY_DAYS;
    }
    if (frequency == RecurrenceFrequency.CUSTOM_DAYS) {
      if (customIntervalDays == null || customIntervalDays <= 0) {
        throw new IllegalArgumentException("customIntervalDays must be positive");
      }
      return customIntervalDays.longValue();
    }
    throw new IllegalStateException("Unhandled frequency: " + frequency);
  }

  /** Advances a run date by one interval according to {@code frequency} and anchor day. */
  public static LocalDate nextRunDate(
      LocalDate anchorStartDate,
      LocalDate currentRunDate,
      RecurrenceFrequency frequency,
      Integer customIntervalDays) {
    Integer months = MONTH_INCREMENTS.get(frequency);
    if (months != null) {
      return addMonthsClamped(anchorStartDate, currentRunDate, months);
    }
    if (frequency == RecurrenceFrequency.CUSTOM_DAYS) {
      return addCustomDays(currentRunDate, customIntervalDays);
    }
    UnaryOperator<LocalDate> stepper = FIXED_STEPPERS.get(frequency);
    if (stepper == null) {
      throw new IllegalStateException("Unhandled frequency: " + frequency);
    }
    return stepper.apply(currentRunDate);
  }

  private static LocalDate addCustomDays(LocalDate currentRunDate, Integer customIntervalDays) {
    if (customIntervalDays == null || customIntervalDays <= 0) {
      throw new IllegalArgumentException("customIntervalDays must be positive");
    }
    return currentRunDate.plusDays(customIntervalDays);
  }

  /** Validates that catching up from {@code nextRunDate} through {@code today} stays bounded. */
  public static void validateCatchUpWindow(
      LocalDate startDate,
      LocalDate nextRunDate,
      RecurrenceFrequency frequency,
      Integer customIntervalDays,
      LocalDate today) {
    LocalDate cursor = nextRunDate;
    int count = 0;
    while (!cursor.isAfter(today)) {
      if (++count > MAX_CATCH_UP_OCCURRENCES) {
        throw new IllegalArgumentException(
            "Start date is too far in the past (exceeds "
                + MAX_CATCH_UP_OCCURRENCES
                + " catch-up occurrences)");
      }
      cursor = nextRunDate(startDate, cursor, frequency, customIntervalDays);
    }
  }

  /** Generates all due recurring tasks up through {@code today}. */
  public static GenerationResult generateDueTasks(
      List<RecurringTask> recurringTasks, List<Task> existingTasks, LocalDate today, Instant now) {
    Objects.requireNonNull(today, "today must not be null");
    Objects.requireNonNull(now, "now must not be null");
    Set<String> knownTaskIds = collectTaskIds(existingTasks);
    List<RecurringTask> updatedRecurring = new ArrayList<>(recurringTasks.size());
    List<Task> updatedTasks = new ArrayList<>(existingTasks);
    int generatedCount = 0;
    boolean changed = false;

    for (RecurringTask rt : recurringTasks) {
      if (rt.deleted() || rt.nextRunDate().isAfter(today)) {
        updatedRecurring.add(rt);
        continue;
      }
      int beforeSize = updatedTasks.size();
      LocalDate nextDate = appendDueInstances(rt, today, now, knownTaskIds, updatedTasks);
      generatedCount += updatedTasks.size() - beforeSize;
      updatedRecurring.add(withNextRunDate(rt, nextDate, now));
      changed = true;
    }
    return new GenerationResult(
        List.copyOf(updatedRecurring), List.copyOf(updatedTasks), generatedCount, changed);
  }

  private static Set<String> collectTaskIds(List<Task> existingTasks) {
    Set<String> ids = new HashSet<>();
    for (Task task : existingTasks) {
      ids.add(task.id());
    }
    return ids;
  }

  private static LocalDate appendDueInstances(
      RecurringTask rt,
      LocalDate today,
      Instant now,
      Set<String> knownTaskIds,
      List<Task> updatedTasks) {
    LocalDate cursor = rt.nextRunDate();
    int count = 0;
    while (!cursor.isAfter(today)) {
      if (++count > MAX_CATCH_UP_OCCURRENCES) {
        throw new IllegalArgumentException(
            "Recurring schedule catch-up exceeded limit of "
                + MAX_CATCH_UP_OCCURRENCES
                + " occurrences for '"
                + rt.title()
                + "'");
      }
      String taskId = deterministicTaskId(rt.id(), cursor);
      if (knownTaskIds.add(taskId)) {
        updatedTasks.add(
            new Task(taskId, rt.title(), rt.projectId(), rt.categoryId(), null, now, false));
      }
      cursor = nextRunDate(rt.startDate(), cursor, rt.frequency(), rt.customIntervalDays());
    }
    return cursor;
  }

  private static RecurringTask withNextRunDate(
      RecurringTask rt, LocalDate nextRunDate, Instant now) {
    return new RecurringTask(
        rt.id(),
        rt.title(),
        rt.projectId(),
        rt.categoryId(),
        rt.startDate(),
        rt.frequency(),
        rt.customIntervalDays(),
        nextRunDate,
        now,
        false);
  }

  private static LocalDate nextWeekday(LocalDate date) {
    LocalDate next = date.plusDays(1);
    while (isWeekend(next)) {
      next = next.plusDays(1);
    }
    return next;
  }

  private static boolean isWeekend(LocalDate date) {
    DayOfWeek day = date.getDayOfWeek();
    return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY;
  }

  private static LocalDate addMonthsClamped(
      LocalDate anchorStartDate, LocalDate currentRunDate, int months) {
    YearMonth targetMonth = YearMonth.from(currentRunDate).plusMonths(months);
    int dayOfMonth = Math.min(anchorStartDate.getDayOfMonth(), targetMonth.lengthOfMonth());
    return targetMonth.atDay(dayOfMonth);
  }
}
