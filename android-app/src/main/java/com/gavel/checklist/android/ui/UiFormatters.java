/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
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
      List<Task> bucket = grouped.get(task.categoryId());
      if (bucket != null) {
        bucket.add(task);
      }
    }
    return grouped;
  }
}
