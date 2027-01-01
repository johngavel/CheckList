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
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.RecurrenceEngine;
import com.gavel.checklist.core.service.WaterfallValidator;
import com.gavel.checklist.core.storage.JsonStore;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SeedData;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Regression tests for shared-naming, move-tombstones, fan-in dedup, undo, and bounds. */
class SyncCoreRobustnessTest {

  private static final Instant T0 = Instant.parse("2026-12-23T10:00:00Z");
  private static final Instant T1 = Instant.parse("2026-12-23T10:05:00Z");
  private static final Instant T2 = Instant.parse("2026-12-23T10:10:00Z");
  private static final int ORDER_1 = 10;
  private static final int ORDER_2 = 20;
  private static final int ORDER_3 = 30;
  private static final int BAD_YEAR = 1;
  private static final int HTTP_ERROR = 500;
  private static final String DRIVE_URL =
      "https://drive.google.com/drive/folders/abc_123?usp=sharing#section";

  @TempDir Path tempDir;

  @Test
  void collaboratorCollisionRename_preservesOwnerCanonicalSharedProjectName() throws Exception {
    MockWebServer server = new MockWebServer();
    SharedDriveTestDispatcher dispatcher = new SharedDriveTestDispatcher();
    server.setDispatcher(dispatcher);
    server.start();
    try {
      LocalRepository repoA = new LocalRepository(tempDir.resolve("alice"));
      LocalRepository repoB = new LocalRepository(tempDir.resolve("bob"));
      repoA.saveSyncState(new SyncState(true, null, null));
      repoB.saveSyncState(new SyncState(true, null, null));
      ChecklistService svcA = new ChecklistService(repoA, Clock.fixed(T0, ZoneOffset.UTC));
      ChecklistService svcB = new ChecklistService(repoB, Clock.fixed(T0, ZoneOffset.UTC));
      svcA.initialize();
      svcB.initialize();

      Project aliceProj = svcA.createProject("Groceries");
      svcB.createProject("Groceries");
      ShareProjectResult share =
          engine(repoA, "token-A", T0, server).shareProject(aliceProj.id(), "");

      Project bobJoined = engine(repoB, "token-B", T1, server).joinSharedProject(share.folderId());
      assertEquals("Groceries (Shared)", bobJoined.name());

      engine(repoA, "token-A", T2, server).syncNow();
      assertEquals(
          "Groceries",
          svcA.listProjects().stream().filter(Project::isShared).findFirst().orElseThrow().name());
    } finally {
      server.shutdown();
    }
  }

  @Test
  void moveOutFromSharedProject_tombstonesRemoteSoCollaboratorDoesNotResurrect() throws Exception {
    MockWebServer server = new MockWebServer();
    SharedDriveTestDispatcher dispatcher = new SharedDriveTestDispatcher();
    server.setDispatcher(dispatcher);
    server.start();
    try {
      LocalRepository repoA = new LocalRepository(tempDir.resolve("aliceMove"));
      LocalRepository repoB = new LocalRepository(tempDir.resolve("bobMove"));
      repoA.saveSyncState(new SyncState(true, null, null));
      repoB.saveSyncState(new SyncState(true, null, null));
      ChecklistService svcA = new ChecklistService(repoA, Clock.fixed(T0, ZoneOffset.UTC));
      ChecklistService svcB = new ChecklistService(repoB, Clock.fixed(T0, ZoneOffset.UTC));
      svcA.initialize();
      svcB.initialize();

      Project shared = svcA.createProject("Team");
      Task task = svcA.createTask("Move out", shared.id(), SeedData.HIGH_PRIORITY_ID, null);
      ShareProjectResult share = engine(repoA, "token-A", T0, server).shareProject(shared.id(), "");
      engine(repoB, "token-B", T0, server).joinSharedProject(share.folderId());

      new ChecklistService(repoA, Clock.fixed(T1, ZoneOffset.UTC))
          .updateTask(
              task.id(), task.title(), SeedData.GENERAL_PROJECT_ID, task.categoryId(), null);
      engine(repoA, "token-A", T1, server).syncNow();
      engine(repoB, "token-B", T2, server).syncNow();
      engine(repoA, "token-A", T2.plusSeconds(ORDER_1), server).syncNow();

      assertFalse(svcB.listTasks().stream().anyMatch(t -> t.id().equals(task.id())));
      assertEquals(
          SeedData.GENERAL_PROJECT_ID,
          svcA.listTasks().stream()
              .filter(t -> t.id().equals(task.id()))
              .findFirst()
              .orElseThrow()
              .projectId());
    } finally {
      server.shutdown();
    }
  }

  @Test
  void templateClassification_handlesMultiSharedAndMixedWithoutDropping() {
    Set<String> sharedIds = Set.of("s1", "s2");
    TaskTemplate singleShared =
        new TaskTemplate(
            "t1", "TeamOne", List.of(new TemplateItem("A", "s1", "c1", null)), T0, false);
    TaskTemplate multiShared =
        new TaskTemplate(
            "t2",
            "CrossTeam",
            List.of(
                new TemplateItem("A", "s1", "c1", null), new TemplateItem("B", "s2", "c1", null)),
            T0,
            false);
    assertTrue(SyncCollections.isSingleSharedTemplate(singleShared, sharedIds));
    assertFalse(SyncCollections.isSingleSharedTemplate(multiShared, sharedIds));
  }

  @Test
  void syncMerger_isolatesPrivateFromSharedProjectsAndResolvesCategoryFanIn() {
    Project priv = new Project("p1", "Work", null, T0, false);
    Project shared = new Project("s1", "Work", "folder-1", T1, false);
    SyncMerger.DedupResult<Project> mergedProj =
        SyncMerger.deduplicateProjects(List.of(priv, shared), T2);
    assertEquals(2, mergedProj.items().stream().filter(p -> !p.deleted()).count());
    assertTrue(mergedProj.idRemap().isEmpty());

    Category a = new Category("c1", "A", ORDER_1, "c3", T0, false);
    Category b = new Category("c2", "B", ORDER_2, "c3", T1, false);
    Category c = new Category("c3", "C", ORDER_3, null, T0, false);
    SyncMerger.DedupResult<Category> mergedCats =
        SyncMerger.deduplicateCategories(List.of(a, b, c), T2);
    WaterfallValidator.validate(mergedCats.items());
    assertEquals("c3", findCat(mergedCats.items(), "c1").nextCategoryId());
    assertNull(findCat(mergedCats.items(), "c2").nextCategoryId());
  }

  @Test
  void urlParsingUndoGuardJsonNullsAndRecurrenceBound_behaveSafely() throws Exception {
    assertEquals("abc_123", SharedProjectSync.extractFolderId(DRIVE_URL));

    JsonStore store = new JsonStore();
    assertThrows(
        IOException.class,
        () -> store.parseListJson("{\"schemaVersion\":2,\"items\":[{\"id\":\"t1\"}]}", Task.class));

    LocalRepository repo = new LocalRepository(tempDir.resolve("undoSvc"));
    ChecklistService svc = new ChecklistService(repo, Clock.fixed(T0, ZoneOffset.UTC));
    svc.initialize();
    Category custom = svc.createCategory("Temp", ORDER_1, null);
    Task t = svc.createTask("Task", SeedData.GENERAL_PROJECT_ID, custom.id(), null);
    svc.completeTask(t.id());
    svc.deleteCategory(custom.id());
    assertThrows(IllegalArgumentException.class, svc::undoLastCompletion);
    assertFalse(svc.canUndo());

    RecurringTask ancient =
        new RecurringTask(
            "r1",
            "Ancient",
            SeedData.GENERAL_PROJECT_ID,
            SeedData.HIGH_PRIORITY_ID,
            LocalDate.of(BAD_YEAR, 1, 1),
            RecurrenceFrequency.DAILY,
            null,
            LocalDate.of(BAD_YEAR, 1, 1),
            T0,
            false);
    assertThrows(
        IllegalArgumentException.class,
        () -> RecurrenceEngine.generateDueTasks(List.of(ancient), List.of(), LocalDate.now(), T0));
  }

  @Test
  void coalescedSyncNow_propagatesActiveFailureToWaitingThread() throws Exception {
    MockWebServer server = new MockWebServer();
    server.setDispatcher(
        new okhttp3.mockwebserver.Dispatcher() {
          @Override
          public MockResponse dispatch(okhttp3.mockwebserver.RecordedRequest req) {
            return new MockResponse()
                .setResponseCode(HTTP_ERROR)
                .setBody("oops")
                .setHeadersDelay(ORDER_3, java.util.concurrent.TimeUnit.MILLISECONDS);
          }
        });
    server.start();
    try {
      LocalRepository repo = new LocalRepository(tempDir.resolve("failCoalesce"));
      repo.saveSyncState(new SyncState(true, null, null));
      DriveSyncEngine eng = engine(repo, "tok", T0, server);
      try (var pool = Executors.newFixedThreadPool(2)) {
        CountDownLatch gate = new CountDownLatch(1);
        Callable<SyncResult> call =
            () -> {
              gate.await();
              return eng.syncNow();
            };
        Future<SyncResult> f1 = pool.submit(call);
        Future<SyncResult> f2 = pool.submit(call);
        gate.countDown();
        assertThrows(ExecutionException.class, f1::get);
        assertThrows(ExecutionException.class, f2::get);
      }
    } finally {
      server.shutdown();
    }
  }

  private static Category findCat(List<Category> cats, String id) {
    return cats.stream().filter(c -> id.equals(c.id())).findFirst().orElseThrow();
  }

  private static DriveSyncEngine engine(
      LocalRepository repo, String token, Instant time, MockWebServer server) {
    DriveHttpClient client = new DriveHttpClient(new OkHttpClient(), () -> token, server.url("/"));
    return new DriveSyncEngine(repo, client, Clock.fixed(time, ZoneOffset.UTC));
  }
}
