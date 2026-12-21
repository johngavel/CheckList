/*
 * Copyright (c) 2026 John J. Gavel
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
    while (!cursor.isAfter(today)) {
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
