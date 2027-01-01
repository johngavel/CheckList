/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.service;

import com.gavel.checklist.core.model.CompletedLogEntry;
import com.gavel.checklist.core.storage.JsonStore;
import java.io.IOException;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Formats and exports yearly completion logs to CSV, JSON, or Markdown for review. */
public final class LogExporter {

  private static final String CSV_HEADER =
      "Completed At,Task Title,Project,Category,Task ID,Log Entry ID\n";
  private static final DateTimeFormatter LOCAL_TIMESTAMP_FORMAT =
      DateTimeFormatter.ofPattern("MM/dd/yyyy HH:mm");
  private static final JsonStore JSON_STORE = new JsonStore();

  private LogExporter() {}

  /** Renders active log entries as RFC 4180 CSV in the local system timezone, newest first. */
  public static String toCsv(List<CompletedLogEntry> entries) {
    return toCsv(entries, ZoneId.systemDefault());
  }

  /** Renders active log entries as RFC 4180 CSV in {@code zoneId}, newest first. */
  public static String toCsv(List<CompletedLogEntry> entries, ZoneId zoneId) {
    Objects.requireNonNull(zoneId, "zoneId must not be null");
    StringBuilder sb = new StringBuilder(CSV_HEADER);
    for (CompletedLogEntry entry : sortedActiveEntries(entries)) {
      String formattedTime = LOCAL_TIMESTAMP_FORMAT.format(entry.completedAt().atZone(zoneId));
      sb.append(csvField(formattedTime))
          .append(',')
          .append(csvField(entry.taskTitle()))
          .append(',')
          .append(csvField(entry.projectName()))
          .append(',')
          .append(csvField(entry.categoryName()))
          .append(',')
          .append(csvField(entry.taskId()))
          .append(',')
          .append(csvField(entry.id()))
          .append('\n');
    }
    return sb.toString();
  }

  /** Renders active log entries inside a versioned JSON envelope, newest first. */
  public static String toJson(List<CompletedLogEntry> entries) {
    return JSON_STORE.toListJson(sortedActiveEntries(entries), CompletedLogEntry.class);
  }

  /** Renders active log entries as a Markdown summary for the given year. */
  public static String toMarkdown(int year, List<CompletedLogEntry> entries) {
    return toMarkdown(year, entries, ZoneId.systemDefault());
  }

  /**
   * Renders active log entries as a Markdown summary using timestamps formatted in {@code zoneId}.
   */
  public static String toMarkdown(int year, List<CompletedLogEntry> entries, ZoneId zoneId) {
    Objects.requireNonNull(zoneId, "zoneId must not be null");
    List<CompletedLogEntry> active = sortedActiveEntries(entries);
    StringBuilder sb = new StringBuilder();
    sb.append("# Completed Log - ").append(year).append("\n\n");
    sb.append("Total completed actions: ").append(active.size()).append("\n\n");
    for (CompletedLogEntry entry : active) {
      String formattedTime = LOCAL_TIMESTAMP_FORMAT.format(entry.completedAt().atZone(zoneId));
      sb.append("- **")
          .append(entry.taskTitle())
          .append("** (")
          .append(entry.projectName())
          .append(" / ")
          .append(entry.categoryName())
          .append(") - ")
          .append(formattedTime)
          .append('\n');
    }
    return sb.toString();
  }

  /** Writes active log entries as CSV atomically to {@code destination}. */
  public static void exportCsv(Path destination, List<CompletedLogEntry> entries)
      throws IOException {
    Objects.requireNonNull(destination, "destination must not be null");
    JSON_STORE.writeAtomic(destination, toCsv(entries));
  }

  /** Writes active log entries as JSON atomically to {@code destination}. */
  public static void exportJson(Path destination, List<CompletedLogEntry> entries)
      throws IOException {
    Objects.requireNonNull(destination, "destination must not be null");
    JSON_STORE.writeAtomic(destination, toJson(entries));
  }

  /** Writes active log entries as Markdown atomically to {@code destination}. */
  public static void exportMarkdown(Path destination, int year, List<CompletedLogEntry> entries)
      throws IOException {
    Objects.requireNonNull(destination, "destination must not be null");
    JSON_STORE.writeAtomic(destination, toMarkdown(year, entries));
  }

  private static List<CompletedLogEntry> sortedActiveEntries(List<CompletedLogEntry> entries) {
    if (entries == null || entries.isEmpty()) {
      return List.of();
    }
    return entries.stream()
        .filter(entry -> !entry.deleted())
        .sorted(Comparator.comparing(CompletedLogEntry::completedAt).reversed())
        .toList();
  }

  private static String csvField(String raw) {
    String safe = raw == null ? "" : raw;
    boolean needsQuotes =
        safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r");
    if (!needsQuotes) {
      return safe;
    }
    return "\"" + safe.replace("\"", "\"\"") + "\"";
  }
}
