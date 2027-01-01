/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.RecurringTaskInput;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SchemaVersionException;
import com.gavel.checklist.core.storage.SeedData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Pass-3 unit and integration regression tests for BUG-CORE-26 through BUG-CORE-30. */
class SyncCorePass3Test {

  private static final int ORDER_FOUR = 4;
  private static final int ORDER_FIVE = 5;
  private static final int INTERVAL_30 = 30;
  private static final int INTERVAL_3 = 3;
  private static final Instant T0 = Instant.parse("2026-12-21T10:00:00Z");
  private static final Instant T1 = Instant.parse("2026-12-21T10:05:00Z");
  private static final Instant T2 = Instant.parse("2026-12-21T10:10:00Z");

  @TempDir Path tempDir;

  @Test
  void jsonStore_recoversObjectFromBackupButNeverMasksSchemaVersionException() throws IOException {
    LocalRepository repo = new LocalRepository(tempDir.resolve("bakObj"));
    repo.saveSyncState(new SyncState(true, "folder-1", T0));
    repo.saveSyncState(new SyncState(true, "folder-2", T1));
    Path syncFile = tempDir.resolve("bakObj").resolve(ChecklistConstants.SYNC_STATE_FILE);
    Files.writeString(syncFile, "{truncated");
    SyncState recovered = repo.loadSyncState();
    assertTrue(recovered.syncEnabled());
    assertEquals("folder-1", recovered.driveFolderId());

    repo.ensureInitialized(T0);
    repo.saveProjects(repo.loadProjects(), T1);
    Path projFile = tempDir.resolve("bakObj").resolve(ChecklistConstants.PROJECTS_FILE);
    Files.writeString(projFile, "{\"schemaVersion\":99,\"items\":[]}");
    assertThrows(SchemaVersionException.class, repo::loadProjects);
  }

  @Test
  void deduplicateProjects_disambiguatesPrivateVsSharedSameNameWithoutDroppingEither() {
    Project priv = new Project("p-priv", "Groceries", null, T0, false);
    Project shared = new Project("p-shared", "Groceries", "folder-s1", T1, false);
    Project shared2 = new Project("p-shared-2", "Groceries", "folder-s2", T2, false);

    SyncMerger.DedupResult<Project> result =
        SyncMerger.deduplicateProjects(List.of(priv, shared, shared2), T2);
    assertEquals(3, result.items().size());
    assertEquals("Groceries", findProject(result.items(), "p-priv").name());
    assertEquals("Groceries (Shared)", findProject(result.items(), "p-shared").name());
    assertEquals("Groceries (Shared 2)", findProject(result.items(), "p-shared-2").name());
  }

  @Test
  void updateRecurringTask_recomputesCustomDaysAndAvoidsHistoricalBackfill() throws IOException {
    LocalRepository repo = new LocalRepository(tempDir.resolve("recEdit"));
    Clock clock = Clock.fixed(Instant.parse("2026-12-23T12:00:00Z"), ZoneOffset.UTC);
    ChecklistService svc = new ChecklistService(repo, clock);
    svc.initialize();

    RecurringTask custom =
        svc.createRecurringTask(
            recInput(LocalDate.of(2026, 12, 1), RecurrenceFrequency.CUSTOM_DAYS, INTERVAL_30));
    svc.generateDueRecurringTasks();
    assertEquals(LocalDate.of(2026, 12, 31), svc.listRecurringTasks().get(0).nextRunDate());

    RecurringTask shortened =
        svc.updateRecurringTask(
            custom.id(),
            recInput(LocalDate.of(2026, 12, 1), RecurrenceFrequency.CUSTOM_DAYS, INTERVAL_3));
    assertEquals(LocalDate.of(2026, 12, 25), shortened.nextRunDate());

    RecurringTask changedFreq =
        svc.updateRecurringTask(
            custom.id(), recInput(LocalDate.of(2020, 1, 1), RecurrenceFrequency.MONTHLY, null));
    assertEquals(LocalDate.of(2020, 1, 1), changedFreq.nextRunDate());

    RecurringTask monthlyToWeekly =
        svc.updateRecurringTask(
            custom.id(), recInput(LocalDate.of(2020, 1, 1), RecurrenceFrequency.WEEKLY, null));
    assertFalse(monthlyToWeekly.nextRunDate().isBefore(LocalDate.of(2026, 12, 23)));
  }

  private static RecurringTaskInput recInput(
      LocalDate start, RecurrenceFrequency freq, Integer customDays) {
    return new RecurringTaskInput(
        "Filter", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, start, freq, customDays);
  }

  @Test
  void deleteTask_purgesUndoReceiptsSoUndoCannotResurrectDeletedTask() throws IOException {
    LocalRepository repo = new LocalRepository(tempDir.resolve("delUndo"));
    ChecklistService svc = new ChecklistService(repo, Clock.fixed(T0, ZoneOffset.UTC));
    svc.initialize();
    svc.updateCategoryWaterfall(SeedData.HIGH_PRIORITY_ID, 1, SeedData.MEDIUM_PRIORITY_ID);
    Task t = svc.createTask("Stage1", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, null);
    svc.completeTask(t.id());
    assertTrue(svc.canUndo());

    svc.deleteTask(t.id());
    assertFalse(svc.canUndo());
    assertTrue(svc.listTasks().isEmpty());
  }

  @Test
  void sharedCategorySync_remapsUploadedNextCategoryIdWhenTargetMatchesRemoteByName()
      throws Exception {
    MockWebServer server = new MockWebServer();
    SharedDriveTestDispatcher dispatcher = new SharedDriveTestDispatcher();
    server.setDispatcher(dispatcher);
    server.start();
    try {
      LocalRepository repoAlice = new LocalRepository(tempDir.resolve("aliceLink"));
      LocalRepository repoBob = new LocalRepository(tempDir.resolve("bobLink"));
      ChecklistService svcAlice = initSyncedService(repoAlice, T0);
      ChecklistService svcBob = initSyncedService(repoBob, T0);

      Category reviewAlice = svcAlice.createCategory("Review", ORDER_FIVE, null);
      Project team = svcAlice.createProject("Specs");
      svcAlice.createTask("Seed", team.id(), reviewAlice.id(), null);
      ShareProjectResult share =
          engine(repoAlice, "tok-alice", T0, server).shareProject(team.id(), "");

      Category reviewBob = svcBob.createCategory("Review", ORDER_FIVE, null);
      Category draftBob = svcBob.createCategory("Draft", ORDER_FOUR, reviewBob.id());
      Project bobTeam = engine(repoBob, "tok-bob", T1, server).joinSharedProject(share.folderId());
      svcBob.createTask("Write doc", bobTeam.id(), draftBob.id(), null);
      engine(repoBob, "tok-bob", T2, server).syncNow();

      List<Category> remoteCats = dispatcher.readCategories(share.folderId());
      Category uploadedDraft =
          remoteCats.stream().filter(c -> "Draft".equals(c.name())).findFirst().orElseThrow();
      assertEquals(reviewAlice.id(), uploadedDraft.nextCategoryId());
      assertFalse(remoteCats.stream().anyMatch(c -> reviewBob.id().equals(c.id())));
    } finally {
      server.shutdown();
    }
  }

  private static Project findProject(List<Project> list, String id) {
    return list.stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
  }

  private static ChecklistService initSyncedService(LocalRepository repo, Instant now)
      throws IOException {
    repo.saveSyncState(new SyncState(true, null, null));
    ChecklistService svc = new ChecklistService(repo, Clock.fixed(now, ZoneOffset.UTC));
    svc.initialize();
    return svc;
  }

  private static DriveSyncEngine engine(
      LocalRepository repo, String token, Instant time, MockWebServer server) {
    DriveHttpClient client = new DriveHttpClient(new OkHttpClient(), () -> token, server.url("/"));
    return new DriveSyncEngine(repo, client, Clock.fixed(time, ZoneOffset.UTC));
  }
}
