/*
 * Copyright (c) 2026-2027 John J. Gavel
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
  private static final long STEP_60S = 60L;
  private static final long RECENT_DAYS = 10L;
  private static final int EXPECTED_CATEGORIES = 3;
  private static final int DUE_DAY = 24;
  private static final int YEAR_2024 = 2024;
  private static final int YEAR_2026 = 2026;
  private static final int BAD_VERSION = 99;

  @TempDir Path tempDir;

  @Test
  void ensureInitialized_seedsDeterministicDefaultsIdempotently() throws IOException {
    LocalRepository repo = new LocalRepository(tempDir);
    repo.ensureInitialized(NOW);
    repo.ensureInitialized(NOW.plusSeconds(STEP_60S));

    List<Project> projects = repo.loadProjects();
    assertEquals(1, projects.size());
    assertEquals(SeedData.GENERAL_PROJECT_ID, projects.get(0).id());
    assertEquals("General", projects.get(0).name());

    List<Category> categories = repo.loadCategories();
    assertEquals(EXPECTED_CATEGORIES, categories.size());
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
            LocalDate.of(YEAR_2026, 12, DUE_DAY),
            NOW,
            false);
    repo.saveTasks(List.of(task), NOW);
    assertEquals(List.of(task), repo.loadTasks());

    Path tasksFile = tempDir.resolve(ChecklistConstants.TASKS_FILE);
    Files.writeString(tasksFile, "{\"schemaVersion\":99,\"items\":[]}");
    SchemaVersionException ex = assertThrows(SchemaVersionException.class, repo::loadTasks);
    assertEquals(BAD_VERSION, ex.getFoundVersion());
    assertEquals(ChecklistConstants.SCHEMA_VERSION, ex.getSupportedVersion());
  }

  @Test
  void jsonStore_supportsSchemaV1CreatesBackupAndWrapsCorruptJson() throws IOException {
    LocalRepository repo = new LocalRepository(tempDir);
    repo.ensureInitialized(NOW);
    Path projectsFile = tempDir.resolve(ChecklistConstants.PROJECTS_FILE);
    String v1Payload =
        "{\"schemaVersion\":1,\"items\":[{\"id\":\"p1\",\"name\":\"Legacy\",\"updatedAt\":\"2026-12-21T12:00:00Z\",\"deleted\":false}]}";
    Files.writeString(projectsFile, v1Payload);
    List<Project> loaded = repo.loadProjects();
    assertEquals(1, loaded.size());
    assertEquals(null, loaded.get(0).sharedFolderId());

    repo.saveProjects(loaded, NOW.plusSeconds(STEP_60S));
    Path backupFile = tempDir.resolve(ChecklistConstants.PROJECTS_FILE + ".bak");
    assertTrue(Files.exists(backupFile));

    Files.writeString(projectsFile, "{not-valid-json");
    assertEquals(1, repo.loadProjects().size());
    assertEquals("Legacy", repo.loadProjects().get(0).name());

    Files.delete(backupFile);
    assertThrows(IOException.class, repo::loadProjects);
    Files.writeString(projectsFile, "{\"schemaVersion\":null,\"items\":[]}");
    assertEquals(List.of(), repo.loadProjects());

    Path tasksFile = tempDir.resolve(ChecklistConstants.TASKS_FILE);
    Files.writeString(
        tasksFile,
        "{\"schemaVersion\":2,\"items\":[{\"id\":\"t1\",\"title\":\"Bad\",\"projectId\":\"p1\",\"categoryId\":\"c1\",\"dueDate\":\"not-a-date\",\"updatedAt\":\"2026-12-21T12:00:00Z\",\"deleted\":false}]}");
    assertThrows(IOException.class, repo::loadTasks);

    Path syncFile = tempDir.resolve(ChecklistConstants.SYNC_STATE_FILE);
    Files.writeString(syncFile, "{\"syncEnabled\":true,\"lastSyncAt\":\"bad-timestamp\"}");
    assertThrows(IOException.class, repo::loadSyncState);
  }

  @Test
  void pruneAndCompletedLogYears_filterOldTombstonesAndSortYearsDesc() throws IOException {
    LocalRepository repo = new LocalRepository(tempDir);
    Instant oldDeletedAt =
        NOW.minus(ChecklistConstants.TOMBSTONE_RETENTION_DAYS + 1L, ChronoUnit.DAYS);
    Instant recentDeletedAt = NOW.minus(RECENT_DAYS, ChronoUnit.DAYS);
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
        YEAR_2024,
        List.of(
            new CompletedLogEntry(
                "e1", "t1", "Old", "p1", "General", "c1", "High", NOW, NOW, false)),
        NOW);
    repo.saveCompletedLog(
        YEAR_2026,
        List.of(
            new CompletedLogEntry(
                "e2", "t2", "New", "p1", "General", "c1", "High", NOW, NOW, false)),
        NOW);
    Files.writeString(tempDir.resolve("completed-bad.json"), "{}");
    assertEquals(List.of(YEAR_2026, YEAR_2024), repo.listCompletedLogYears());
  }
}
