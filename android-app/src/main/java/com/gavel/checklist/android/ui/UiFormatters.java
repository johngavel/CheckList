/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.Task;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Shared MM/DD/YYYY date formatting, urgency calculation, and category grouping helpers. */
public final class UiFormatters {

  private static final int UPCOMING_WINDOW_DAYS = 7;
  private static final DateTimeFormatter US_DATE_FORMAT =
      DateTimeFormatter.ofPattern("MM/dd/uuuu").withResolverStyle(ResolverStyle.STRICT);
  private static final Map<RecurrenceFrequency, String> FREQUENCY_LABELS =
      Map.of(
          RecurrenceFrequency.DAILY, "Daily",
          RecurrenceFrequency.WEEKDAYS, "Weekdays (Mon-Fri)",
          RecurrenceFrequency.WEEKLY, "Weekly",
          RecurrenceFrequency.BIWEEKLY, "Bi-weekly",
          RecurrenceFrequency.MONTHLY, "Monthly",
          RecurrenceFrequency.BIMONTHLY, "Bi-monthly (2m)",
          RecurrenceFrequency.QUARTERLY, "Quarterly (3m)",
          RecurrenceFrequency.SEMI_ANNUAL, "Semi-annual (6m)",
          RecurrenceFrequency.ANNUAL, "Annual (Yearly)",
          RecurrenceFrequency.CUSTOM_DAYS, "Custom (Every N days)");

  /** Formats a recurring schedule's frequency for display. */
  public static String formatFrequencyLabel(RecurringTask r) {
    if (r.frequency() == RecurrenceFrequency.CUSTOM_DAYS) {
      return "Every " + r.customIntervalDays() + " days";
    }
    return FREQUENCY_LABELS.getOrDefault(r.frequency(), r.frequency().name());
  }

  private static final Map<RecurrenceFrequency, String> PILL_LABELS =
      Map.of(
          RecurrenceFrequency.DAILY, "Daily",
          RecurrenceFrequency.WEEKDAYS, "Weekdays",
          RecurrenceFrequency.WEEKLY, "Weekly",
          RecurrenceFrequency.BIWEEKLY, "Bi-weekly",
          RecurrenceFrequency.MONTHLY, "Monthly",
          RecurrenceFrequency.BIMONTHLY, "Bi-monthly",
          RecurrenceFrequency.QUARTERLY, "Quarterly",
          RecurrenceFrequency.SEMI_ANNUAL, "Semi-annual",
          RecurrenceFrequency.ANNUAL, "Annual");

  /** Concise pill label sized to fit the Recurring Tasks table column without truncation. */
  public static String frequencyPillLabel(RecurringTask r) {
    if (r.frequency() == RecurrenceFrequency.CUSTOM_DAYS) {
      return "Every " + r.customIntervalDays() + "d";
    }
    return PILL_LABELS.getOrDefault(r.frequency(), r.frequency().name());
  }

  /** Returns Spinner choices for all 10 recurrence frequencies. */
  public static List<ComboChoice> frequencyChoices() {
    List<ComboChoice> list = new ArrayList<>();
    for (RecurrenceFrequency f : RecurrenceFrequency.values()) {
      list.add(new ComboChoice(f.name(), FREQUENCY_LABELS.getOrDefault(f, f.name())));
    }
    return list;
  }

  /** Returns Spinner choices for active projects. */
  public static List<ComboChoice> projectChoices(List<Project> projects) {
    List<ComboChoice> list = new ArrayList<>();
    for (Project p : projects) {
      list.add(new ComboChoice(p.id(), p.name()));
    }
    return list;
  }

  /** Returns Spinner choices for active categories. */
  public static List<ComboChoice> categoryChoices(List<Category> categories) {
    List<ComboChoice> list = new ArrayList<>();
    for (Category c : categories) {
      list.add(new ComboChoice(c.id(), c.name()));
    }
    return list;
  }

  /** Urgency tier matching Desktop red/amber cues. */
  public enum DueUrgency {
    NONE,
    OVERDUE_OR_TODAY,
    DUE_SOON,
    FUTURE
  }

  /** Choice pair rendered inside Spinners without polluting model {@code toString()}. */
  public record ComboChoice(String id, String label) {
    @Override
    public String toString() {
      return label;
    }
  }

  private UiFormatters() {}

  public static String formatUsDate(LocalDate date) {
    return date == null ? "" : US_DATE_FORMAT.format(date);
  }

  public static LocalDate parseUsDate(String text) {
    if (text == null || text.isBlank()) {
      return null;
    }
    try {
      return LocalDate.parse(text.trim(), US_DATE_FORMAT);
    } catch (DateTimeParseException ex) {
      throw new IllegalArgumentException("Date must use MM/DD/YYYY format (e.g., 12/31/2026).", ex);
    }
  }

  public static DueUrgency urgencyFor(LocalDate dueDate, LocalDate today) {
    if (dueDate == null) {
      return DueUrgency.NONE;
    }
    if (!dueDate.isAfter(today)) {
      return DueUrgency.OVERDUE_OR_TODAY;
    }
    if (!dueDate.isAfter(today.plusDays(UPCOMING_WINDOW_DAYS))) {
      return DueUrgency.DUE_SOON;
    }
    return DueUrgency.FUTURE;
  }

  public static Map<String, Project> mapProjectsById(List<Project> projects) {
    Map<String, Project> map = new LinkedHashMap<>();
    for (Project project : projects) {
      map.put(project.id(), project);
    }
    return map;
  }

  public static Map<String, Category> mapCategoriesById(List<Category> categories) {
    Map<String, Category> map = new LinkedHashMap<>();
    for (Category category : categories) {
      map.put(category.id(), category);
    }
    return map;
  }

  public static Map<String, List<Task>> groupTasksByCategory(
      List<Task> tasks, List<Category> categories) {
    Map<String, List<Task>> grouped = new LinkedHashMap<>();
    for (Category category : categories) {
      grouped.put(category.id(), new ArrayList<>());
    }
    for (Task task : tasks) {
      grouped.computeIfAbsent(task.categoryId(), ignored -> new ArrayList<>()).add(task);
    }
    return grouped;
  }
}
