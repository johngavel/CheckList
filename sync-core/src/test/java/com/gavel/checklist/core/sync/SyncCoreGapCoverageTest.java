/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SeedData;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Additional unit & integration tests covering BUG-CORE-04..06, 08, 09, 11, and 12. */
class SyncCoreGapCoverageTest {

  private static final Instant T0 = Instant.parse("2026-12-23T10:00:00Z");
  private static final Instant T1 = Instant.parse("2026-12-23T10:05:00Z");
  private static final Instant T2 = Instant.parse("2026-12-23T10:10:00Z");
  private static final int SORT_CUSTOM = 15;
  private static final int HTTP_OK = 200;

  @TempDir Path tempDir;

  @Test
  void secondDevicePullsLeftSharedProject_cleansLocalItemsAndDoesNotLeakToPersonalDrive()
      throws Exception {
    MockWebServer server = new MockWebServer();
    SharedDriveTestDispatcher dispatcher = new SharedDriveTestDispatcher();
    server.setDispatcher(dispatcher);
    server.start();
    try {
      LocalRepository alice = new LocalRepository(tempDir.resolve("alice"));
      LocalRepository dev1 = new LocalRepository(tempDir.resolve("dev1"));
      LocalRepository dev2 = new LocalRepository(tempDir.resolve("dev2"));
      alice.saveSyncState(new SyncState(true, null, null));
      dev1.saveSyncState(new SyncState(true, null, null));
      dev2.saveSyncState(new SyncState(true, null, null));

      ChecklistService svcA = new ChecklistService(alice, Clock.fixed(T0, ZoneOffset.UTC));
      svcA.initialize();
      Project shared = svcA.createProject("SharedTeam");
      svcA.createTask("Shared Item", shared.id(), SeedData.HIGH_PRIORITY_ID, null);
      ShareProjectResult res = engine(alice, "tokA", T0, server).shareProject(shared.id(), "");

      engine(dev1, "tokB", T0, server).joinSharedProject(res.folderId());
      engine(dev1, "tokB", T0, server).syncNow();
      engine(dev2, "tokB", T1, server).syncNow();
      assertTrue(
          new ChecklistService(dev2, Clock.fixed(T1, ZoneOffset.UTC))
              .listTasks().stream().anyMatch(t -> "Shared Item".equals(t.title())));

      ChecklistService svcD1 = new ChecklistService(dev1, Clock.fixed(T2, ZoneOffset.UTC));
      svcD1.leaveSharedProject(shared.id());
      engine(dev1, "tokB", T2, server).syncNow();

      // Device 2 pulls deleted=true shared project; must remove Shared Item and never leak it.
      engine(dev2, "tokB", T2.plusSeconds(SORT_CUSTOM), server).syncNow();
      ChecklistService svcD2 = new ChecklistService(dev2, Clock.fixed(T2, ZoneOffset.UTC));
      assertFalse(svcD2.listProjects().stream().anyMatch(p -> p.id().equals(shared.id())));
      assertFalse(svcD2.listTasks().stream().anyMatch(t -> "Shared Item".equals(t.title())));
      String rootFolderB = dispatcher.folderIdForToken("tokB");
      if (rootFolderB != null) {
        assertFalse(
            dispatcher.readTasks(rootFolderB).stream()
                .anyMatch(t -> shared.id().equals(t.projectId())));
      }
    } finally {
      server.shutdown();
    }
  }

  @Test
  void isolatedBrokenSharedFolder_doesNotAbortPersonalSyncAndLeaveClearsUndoReceipts()
      throws Exception {
    MockWebServer server = new MockWebServer();
    SharedDriveTestDispatcher dispatcher = new SharedDriveTestDispatcher();
    server.setDispatcher(
        new Dispatcher() {
          @Override
          public MockResponse dispatch(RecordedRequest req) {
            String path = req.getPath();
            if (path != null && path.contains("missing-folder-id")) {
              return new MockResponse().setResponseCode(500).setBody("{\"error\":\"server\"}");
            }
            return dispatcher.dispatch(req);
          }
        });
    server.start();
    try {
      LocalRepository repo = new LocalRepository(tempDir.resolve("iso"));
      repo.saveSyncState(new SyncState(true, null, null));
      ChecklistService svc = new ChecklistService(repo, Clock.fixed(T0, ZoneOffset.UTC));
      svc.initialize();
      svc.createTask("Private ok", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, null);

      List<Project> projs = new ArrayList<>(repo.loadProjects());
      Project brokenShared = new Project("broken-1", "Gone", "missing-folder-id", T0, false);
      projs.add(brokenShared);
      repo.saveProjects(projs, T0);
      Task sharedTask =
          svc.createTask("Broken Task", brokenShared.id(), SeedData.HIGH_PRIORITY_ID, null);
      svc.completeTask(sharedTask.id());
      assertTrue(svc.canUndo());

      assertThrows(SyncException.class, () -> engine(repo, "tokIso", T1, server).syncNow());
      assertNotNull(repo.loadSyncState().lastSyncAt());

      svc.leaveSharedProject(brokenShared.id());
      assertFalse(svc.canUndo());
    } finally {
      server.shutdown();
    }
  }

  @Test
  void driveHttpClient_handlesEmptyOrInvalidJsonPaginationAndDuplicatesSafely() throws Exception {
    AtomicInteger pageCalls = new AtomicInteger(0);
    MockWebServer server = new MockWebServer();
    server.setDispatcher(
        new Dispatcher() {
          @Override
          public MockResponse dispatch(RecordedRequest req) {
            String path = req.getPath();
            if (path != null && path.contains("mimeType") && path.contains("pageToken=p2")) {
              return jsonResp(
                  "{\"files\":[{\"id\":\"paged-folder\",\"name\":\"GavelChecklistData\"}]}");
            }
            if (path != null && path.contains("mimeType")) {
              pageCalls.incrementAndGet();
              return jsonResp("{\"nextPageToken\":\"p2\",\"files\":[]}");
            }
            if (path != null && path.contains("dup")) {
              return jsonResp(
                  "{\"files\":[{\"id\":\"f1\",\"name\":\"tasks.json\",\"headRevisionId\":\"r1\"},"
                      + "{\"id\":\"f2\",\"name\":\"tasks.json\",\"headRevisionId\":\"r2\"}]}");
            }
            return new MockResponse().setResponseCode(HTTP_OK).setBody("");
          }
        });
    server.start();
    try {
      DriveHttpClient client =
          new DriveHttpClient(new OkHttpClient(), () -> "tok", server.url("/"));
      assertEquals("paged-folder", client.findOrCreateFolder("GavelChecklistData", null));
      assertEquals(1, pageCalls.get());
      assertEquals("f1", client.listFileEntries("dup").get("tasks.json").id());
      assertThrows(SyncException.class, () -> client.getFileMetadata("some-id"));
    } finally {
      server.shutdown();
    }
  }

  @Test
  void sharedCategories_revivesDeletedLocalIdAndAvoidsDuplicateRemoteNames() throws Exception {
    MockWebServer server = new MockWebServer();
    SharedDriveTestDispatcher dispatcher = new SharedDriveTestDispatcher();
    server.setDispatcher(dispatcher);
    server.start();
    try {
      LocalRepository alice = new LocalRepository(tempDir.resolve("aliceCat"));
      LocalRepository bob = new LocalRepository(tempDir.resolve("bobCat"));
      alice.saveSyncState(new SyncState(true, null, null));
      bob.saveSyncState(new SyncState(true, null, null));

      ChecklistService svcA = new ChecklistService(alice, Clock.fixed(T0, ZoneOffset.UTC));
      ChecklistService svcB = new ChecklistService(bob, Clock.fixed(T0, ZoneOffset.UTC));
      svcA.initialize();
      svcB.initialize();

      Project team = svcA.createProject("CustomCats");
      Category errA = svcA.createCategory("Errands", SORT_CUSTOM, null);
      Category extraA = svcA.createCategory("FieldWork", SORT_CUSTOM + 1, null);
      svcA.createTask("Task 1", team.id(), errA.id(), null);
      svcA.createTask("Task 2", team.id(), extraA.id(), null);

      ShareProjectResult share = engine(alice, "tokA", T0, server).shareProject(team.id(), "");

      Category errB = svcB.createCategory("errands", SORT_CUSTOM, null);
      List<Category> bobCats = new ArrayList<>(bob.loadCategories());
      bobCats.add(new Category(extraA.id(), extraA.name(), SORT_CUSTOM + 2, null, T0, true));
      bob.saveCategories(bobCats, T0);

      Project bobJoined = engine(bob, "tokB", T1, server).joinSharedProject(share.folderId());
      svcB.createTask("Task 3", bobJoined.id(), errB.id(), null);
      engine(bob, "tokB", T2, server).syncNow();

      assertTrue(
          svcB.listCategories().stream().anyMatch(c -> c.id().equals(extraA.id()) && !c.deleted()));
      long errandsInShared =
          dispatcher.readCategories(share.folderId()).stream()
              .filter(c -> !c.deleted() && "errands".equalsIgnoreCase(c.name()))
              .count();
      assertEquals(1, errandsInShared);
    } finally {
      server.shutdown();
    }
  }

  @Test
  void sharedRecurrenceAdvancement_uploadsUpdatedNextRunDateWithoutGeneratingDuplicates()
      throws Exception {
    MockWebServer server = new MockWebServer();
    SharedDriveTestDispatcher dispatcher = new SharedDriveTestDispatcher();
    server.setDispatcher(dispatcher);
    server.start();
    try {
      LocalRepository alice = new LocalRepository(tempDir.resolve("recA"));
      alice.saveSyncState(new SyncState(true, null, null));
      ChecklistService svcA = new ChecklistService(alice, Clock.fixed(T0, ZoneOffset.UTC));
      svcA.initialize();
      Project team = svcA.createProject("WeeklyTeam");
      ShareProjectResult share = engine(alice, "tokA", T0, server).shareProject(team.id(), "");

      LocalDate today = LocalDate.ofInstant(T0, ZoneOffset.UTC);
      RecurringTask rt =
          new RecurringTask(
              "rt-shared-1",
              "Standup",
              team.id(),
              SeedData.HIGH_PRIORITY_ID,
              today,
              RecurrenceFrequency.DAILY,
              null,
              today,
              T1,
              false);
      alice.saveRecurringTasks(List.of(rt), T1);
      engine(alice, "tokA", T2, server).syncNow();

      List<RecurringTask> synced = alice.loadRecurringTasks();
      assertTrue(synced.get(0).nextRunDate().isAfter(today));
      assertEquals(1, new ChecklistService(alice).listTasks().size());
      assertEquals(1, dispatcher.readTasks(share.folderId()).size());
    } finally {
      server.shutdown();
    }
  }

  private static MockResponse jsonResp(String json) {
    return new MockResponse()
        .setResponseCode(HTTP_OK)
        .setHeader("Content-Type", "application/json")
        .setBody(json);
  }

  private static DriveSyncEngine engine(
      LocalRepository repo, String token, Instant time, MockWebServer server) {
    DriveHttpClient client = new DriveHttpClient(new OkHttpClient(), () -> token, server.url("/"));
    return new DriveSyncEngine(repo, client, Clock.fixed(time, ZoneOffset.UTC));
  }
}
