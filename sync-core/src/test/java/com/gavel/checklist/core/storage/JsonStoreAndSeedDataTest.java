/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.CompletedLogEntry;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JsonStoreAndSeedDataTest {

  private static final Instant NOW = Instant.parse("2026-12-21T12:00:00Z");

  @TempDir Path tempDir;

  @Test
  void ensureInitialized_seedsDeterministicDefaultsIdempotently() throws IOException {
    LocalRepository repo = new LocalRepository(tempDir);
    repo.ensureInitialized(NOW);
    repo.ensureInitialized(NOW.plusSeconds(60));

    List<Project> projects = repo.loadProjects();
    assertEquals(1, projects.size());
    assertEquals(SeedData.GENERAL_PROJECT_ID, projects.get(0).id());
    assertEquals("General", projects.get(0).name());

    List<Category> categories = repo.loadCategories();
    assertEquals(3, categories.size());
    assertEquals(SeedData.HIGH_PRIORITY_ID, categories.get(0).id());
    assertEquals(null, categories.get(0).nextCategoryId());
    assertEquals(null, categories.get(1).nextCategoryId());
    assertEquals(null, categories.get(2).nextCategoryId());
  }

  @Test
  void tasksAndSchemaVersionGuard_roundTripAndRejectFutureVersion() throws IOException {
    LocalRepository repo = new LocalRepository(tempDir);
    repo.ensureInitialized(NOW);
    Task task =
        new Task(
            "task-1",
            "Write tests",
            SeedData.GENERAL_PROJECT_ID,
            SeedData.HIGH_PRIORITY_ID,
            LocalDate.of(2026, 12, 24),
            NOW,
            false);
    repo.saveTasks(List.of(task), NOW);
    assertEquals(List.of(task), repo.loadTasks());

    Path tasksFile = tempDir.resolve(ChecklistConstants.TASKS_FILE);
    Files.writeString(tasksFile, "{\"schemaVersion\":99,\"items\":[]}");
    SchemaVersionException ex = assertThrows(SchemaVersionException.class, repo::loadTasks);
    assertEquals(99, ex.getFoundVersion());
    assertEquals(ChecklistConstants.SCHEMA_VERSION, ex.getSupportedVersion());
  }

  @Test
  void pruneAndCompletedLogYears_filterOldTombstonesAndSortYearsDesc() throws IOException {
    LocalRepository repo = new LocalRepository(tempDir);
    Instant oldDeletedAt =
        NOW.minus(ChecklistConstants.TOMBSTONE_RETENTION_DAYS + 1L, ChronoUnit.DAYS);
    Instant recentDeletedAt = NOW.minus(10, ChronoUnit.DAYS);
    Project active = new Project("p1", "Active", oldDeletedAt, false);
    Project expired = new Project("p2", "Expired", oldDeletedAt, true);
    Project recent = new Project("p3", "Recent", recentDeletedAt, true);

    List<Project> pruned =
        LocalRepository.prune(
            List.of(active, expired, recent), Project::deleted, Project::updatedAt, NOW);
    assertTrue(pruned.contains(active));
    assertTrue(pruned.contains(recent));
    assertFalse(pruned.contains(expired));

    repo.saveCompletedLog(
        2024,
        List.of(
            new CompletedLogEntry(
                "e1", "t1", "Old", "p1", "General", "c1", "High", NOW, NOW, false)),
        NOW);
    repo.saveCompletedLog(
        2026,
        List.of(
            new CompletedLogEntry(
                "e2", "t2", "New", "p1", "General", "c1", "High", NOW, NOW, false)),
        NOW);
    Files.writeString(tempDir.resolve("completed-bad.json"), "{}");
    assertEquals(List.of(2026, 2024), repo.listCompletedLogYears());
  }
}
