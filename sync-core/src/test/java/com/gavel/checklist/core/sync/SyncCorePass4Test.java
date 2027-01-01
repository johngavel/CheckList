/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.RecurringTaskInput;
import com.gavel.checklist.core.storage.JsonStore;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SeedData;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Pass-4 regression tests covering BUG-CORE-31 through BUG-CORE-39. */
class SyncCorePass4Test {

  private static final Instant T1 = Instant.parse("2026-12-23T10:00:00Z");
  private static final Instant T2 = Instant.parse("2026-12-23T11:00:00Z");
  private static final Instant T3 = Instant.parse("2026-12-23T12:00:00Z");
  private static final int FAR_PAST_YEAR = 2015;
  private static final int HTTP_OK = 200;

  @TempDir Path tempDir;

  @Test
  void deduplicateThreeWayNames_flattensTransitiveRemap_andBoundsSharedSuffix() {
    Project p1 = new Project("p1", "Work", null, T1, false);
    Project p2 = new Project("p2", "Work", null, T2, false);
    Project p3 = new Project("p3", "Work", null, T3, false);
    SyncMerger.DedupResult<Project> projDedup =
        SyncMerger.deduplicateProjects(List.of(p1, p2, p3), T3);
    assertEquals("p3", projDedup.idRemap().get("p1"));
    assertEquals("p3", projDedup.idRemap().get("p2"));

    String maxName = "A".repeat(ChecklistConstants.MAX_TITLE_LENGTH);
    Project privMax = new Project("p-priv", maxName, null, T1, false);
    Project sharedMax = new Project("p-sh", maxName, "folder-1", T2, false);
    List<Project> disambiguated =
        SharedProjectSync.disambiguateActiveProjectNames(List.of(privMax, sharedMax));
    Project renamed =
        disambiguated.stream().filter(p -> "p-sh".equals(p.id())).findFirst().orElseThrow();
    assertTrue(renamed.name().length() <= ChecklistConstants.MAX_TITLE_LENGTH);
    assertTrue(renamed.name().endsWith(" (Shared)"));
  }

  @Test
  void recurringStartDateExceedingCatchUpLimit_isRejected_andBlankNoteLinksNormalize()
      throws Exception {
    Clock clock = Clock.fixed(T3, ZoneOffset.UTC);
    LocalRepository repo = new LocalRepository(tempDir.resolve("svc"));
    ChecklistService svc = new ChecklistService(repo, clock);
    svc.initialize();

    RecurringTaskInput farPast =
        new RecurringTaskInput(
            "Too Old",
            SeedData.GENERAL_PROJECT_ID,
            SeedData.HIGH_PRIORITY_ID,
            LocalDate.of(FAR_PAST_YEAR, 1, 1),
            RecurrenceFrequency.DAILY,
            null);
    assertThrows(IllegalArgumentException.class, () -> svc.createRecurringTask(farPast));

    Note standAlone = svc.createNote("Stand-alone note", "   ", "  ");
    assertNull(standAlone.projectId());
    assertNull(standAlone.categoryId());
  }

  @Test
  void jsonStore_recoversZeroByteTruncatedFilesFromBak_andPreservesBakOnSave() throws Exception {
    JsonStore store = new JsonStore();
    Path tasksFile = tempDir.resolve("tasks.json");
    Task t1 =
        new Task(
            "t1", "Keep", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, null, T1, false);
    Task t2 =
        new Task(
            "t2", "Next", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, null, T2, false);
    store.writeList(tasksFile, List.of(t1), Task.class);
    store.writeList(tasksFile, List.of(t2), Task.class);
    Files.writeString(tasksFile, "", StandardCharsets.UTF_8);

    List<Task> recovered = store.readList(tasksFile, Task.class);
    assertEquals(1, recovered.size());
    assertEquals("t1", recovered.get(0).id());

    Path stateFile = tempDir.resolve("sync-state.json");
    store.writeObject(stateFile, new SyncState(true, "folder-1", T1));
    store.writeObject(stateFile, new SyncState(true, "folder-2", T2));
    Files.writeString(stateFile, "", StandardCharsets.UTF_8);
    SyncState recoveredState =
        store.readObject(stateFile, SyncState.class, new SyncState(false, null, null));
    assertEquals("folder-1", recoveredState.driveFolderId());
  }

  @Test
  void driveHttpClient_usesRootParentAndOrderBy_andWrapsMalformedFolderJson() throws Exception {
    try (MockWebServer server = new MockWebServer()) {
      server.enqueue(
          new MockResponse()
              .setResponseCode(HTTP_OK)
              .setBody("{\"files\":[{\"id\":\"root-folder\",\"name\":\"GavelChecklistData\"}]}"));
      server.enqueue(new MockResponse().setResponseCode(HTTP_OK).setBody("<html>proxy</html>"));
      server.start();

      DriveHttpClient client =
          new DriveHttpClient(new OkHttpClient(), () -> "tok", server.url("/"));
      assertEquals("root-folder", client.findOrCreateFolder("GavelChecklistData", null));
      RecordedRequest listReq = server.takeRequest();
      assertTrue(listReq.getPath().contains("orderBy=createdTime"));
      assertTrue(listReq.getPath().contains("root"));

      assertThrows(
          SyncException.class, () -> client.findOrCreateFolder("GavelChecklistData", "cached-id"));
    }
  }

  @Test
  void privateToSharedMove_emitsPersonalTombstone_andSharedCategoriesStayCanonical()
      throws Exception {
    try (MockWebServer server = new MockWebServer()) {
      SharedDriveTestDispatcher dispatcher = new SharedDriveTestDispatcher();
      server.setDispatcher(dispatcher);
      server.start();
      HttpUrl baseUrl = server.url("/");

      LocalRepository ownerRepo = initSyncedRepo("owner");
      ChecklistService ownerSvc = new ChecklistService(ownerRepo, Clock.fixed(T1, ZoneOffset.UTC));
      Task t =
          ownerSvc.createTask(
              "Move Me", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, null);
      engine(ownerRepo, baseUrl, T1).syncNow();

      Project shared = ownerSvc.createProject("Team");
      engine(ownerRepo, baseUrl, T1).shareProject(shared.id(), "collab@example.com");
      new ChecklistService(ownerRepo, Clock.fixed(T2, ZoneOffset.UTC))
          .updateTask(t.id(), t.title(), shared.id(), t.categoryId(), null);
      engine(ownerRepo, baseUrl, T2).syncNow();

      String personalFolder = dispatcher.folderIdForToken("owner-tok");
      Task personalRemote =
          dispatcher.readTasks(personalFolder).stream()
              .filter(item -> t.id().equals(item.id()))
              .findFirst()
              .orElseThrow();
      assertTrue(personalRemote.deleted());
      assertFalse(
          ownerRepo.loadTasks().stream()
              .filter(item -> t.id().equals(item.id()))
              .findFirst()
              .orElseThrow()
              .deleted());

      String sharedFolderId =
          ownerRepo.loadProjects().stream()
              .filter(p -> shared.id().equals(p.id()))
              .findFirst()
              .orElseThrow()
              .sharedFolderId();
      List<Category> sharedCats = dispatcher.readCategories(sharedFolderId);
      assertTrue(sharedCats.size() >= 1);
    }
  }

  private LocalRepository initSyncedRepo(String name) throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve(name));
    new ChecklistService(repo, Clock.fixed(T1, ZoneOffset.UTC)).initialize();
    repo.saveSyncState(new SyncState(true, null, null));
    return repo;
  }

  private static DriveSyncEngine engine(LocalRepository repo, HttpUrl baseUrl, Instant at) {
    return new DriveSyncEngine(
        repo,
        new DriveHttpClient(new OkHttpClient(), () -> "owner-tok", baseUrl),
        Clock.fixed(at, ZoneOffset.UTC));
  }
}
