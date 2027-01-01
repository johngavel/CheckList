/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.CompletedLogEntry;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LogExporterTest {

  @TempDir Path tempDir;

  @Test
  void csvAndMarkdown_escapeFieldsFilterDeletedAndWriteFiles() throws IOException {
    Instant t1 = Instant.parse("2026-12-20T10:00:00Z");
    Instant t2 = Instant.parse("2026-12-21T10:00:00Z");
    CompletedLogEntry older =
        new CompletedLogEntry(
            "l1", "t1", "Review \"docs\", Q4", "p1", "Work", "c1", "High", t1, t1, false);
    CompletedLogEntry newer =
        new CompletedLogEntry("l2", "t2", "Ship release", "p1", "Work", "c2", "Low", t2, t2, false);
    CompletedLogEntry deleted =
        new CompletedLogEntry("l3", "t3", "Undone item", "p1", "Work", "c1", "High", t2, t2, true);

    List<CompletedLogEntry> entries = List.of(older, newer, deleted);
    String csv = LogExporter.toCsv(entries, ZoneOffset.UTC);
    assertTrue(csv.contains("12/21/2026 10:00"));
    assertTrue(csv.contains("\"Review \"\"docs\"\", Q4\""));
    assertFalse(csv.contains("Undone item"));
    assertTrue(csv.indexOf("Ship release") < csv.indexOf("Review"));

    String json = LogExporter.toJson(entries);
    assertTrue(json.contains("\"schemaVersion\": " + ChecklistConstants.SCHEMA_VERSION));
    assertTrue(json.contains("Ship release"));
    assertFalse(json.contains("Undone item"));

    String mdText = LogExporter.toMarkdown(2026, entries, ZoneOffset.UTC);
    assertTrue(mdText.contains("12/21/2026 10:00"));
    Path mdPath = tempDir.resolve("summary.md");
    LogExporter.exportMarkdown(mdPath, 2026, entries);
    String md = Files.readString(mdPath);
    assertTrue(md.contains("# Completed Log - 2026"));
    assertTrue(md.contains("Total completed actions: 2"));
    assertTrue(md.contains("Ship release"));
  }
}
