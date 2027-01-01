/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SeedData;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Tests shared-space edge cases: leave persistence, empty join, cross-space moves, concurrency. */
class SharedProjectEdgeCasesTest {

  private static final Instant T0 = Instant.parse("2026-12-23T10:00:00Z");
  private static final Instant T1 = Instant.parse("2026-12-23T10:05:00Z");
  private static final Instant T2 = Instant.parse("2026-12-23T10:10:00Z");
  private static final Instant T3 = Instant.parse("2026-12-23T10:15:00Z");
  private static final int SORT_STAGE_1 = 10;
  private static final int SORT_STAGE_2 = 11;
  private static final int CONCURRENT_EDITS = 8;
  private static final int THREAD_POOL = 3;

  @TempDir Path tempDir;

  private MockWebServer server;
  private SharedDriveTestDispatcher dispatcher;

  @BeforeEach
  void setUp() throws IOException {
    server = new MockWebServer();
    dispatcher = new SharedDriveTestDispatcher();
    server.setDispatcher(dispatcher);
    server.start();
  }

  @AfterEach
  void tearDown() throws IOException {
    server.shutdown();
  }

  @Test
  void leaveSharedProject_persistsAcrossSyncAndCanBeRejoinedWithoutWipingCategories()
      throws Exception {
    LocalRepository repoA = new LocalRepository(tempDir.resolve("alice"));
    LocalRepository repoB = new LocalRepository(tempDir.resolve("bob"));
    repoA.saveSyncState(new SyncState(true, null, null));
    repoB.saveSyncState(new SyncState(true, null, null));

    ChecklistService svcA = new ChecklistService(repoA, Clock.fixed(T0, ZoneOffset.UTC));
    ChecklistService svcB = new ChecklistService(repoB, Clock.fixed(T0, ZoneOffset.UTC));
    svcA.initialize();
    svcB.initialize();

    Project sharedA = svcA.createProject("SharedBoard");
    Category tail = svcA.createCategory("StageTwo", SORT_STAGE_2, null);
    Category head = svcA.createCategory("StageOne", SORT_STAGE_1, tail.id());
    svcA.createTask("Design spec", sharedA.id(), head.id(), null);

    ShareProjectResult share = createEngine(repoA, "token-A", T0).shareProject(sharedA.id(), "");

    Project joinedB = createEngine(repoB, "token-B", T1).joinSharedProject(share.folderId());
    assertTrue(svcB.listProjects().stream().anyMatch(p -> p.id().equals(joinedB.id())));
    assertTrue(svcB.listCategories().stream().anyMatch(c -> "StageOne".equals(c.name())));
    assertNull(findCat(svcB.listCategories(), "StageOne").nextCategoryId());
    assertEquals(2, dispatcher.readCategories(share.folderId()).size());

    ChecklistService svcBLater = new ChecklistService(repoB, Clock.fixed(T2, ZoneOffset.UTC));
    svcBLater.leaveSharedProject(joinedB.id());
    assertFalse(svcBLater.listProjects().stream().anyMatch(p -> p.id().equals(joinedB.id())));

    createEngine(repoB, "token-B", T2.plusSeconds(SORT_STAGE_1)).syncNow();
    assertFalse(svcBLater.listProjects().stream().anyMatch(p -> p.id().equals(joinedB.id())));

    createEngine(repoB, "token-B", T3).joinSharedProject(share.folderId());
    assertTrue(svcBLater.listProjects().stream().anyMatch(p -> p.id().equals(joinedB.id())));
    assertTrue(svcBLater.listTasks().stream().anyMatch(t -> "Design spec".equals(t.title())));
  }

  @Test
  void movingTaskBetweenPrivateAndSharedProjects_producesNoDuplicatesOnSync() throws Exception {
    LocalRepository repoA = new LocalRepository(tempDir.resolve("moverA"));
    repoA.saveSyncState(new SyncState(true, null, null));
    ChecklistService svcA = new ChecklistService(repoA, Clock.fixed(T0, ZoneOffset.UTC));
    svcA.initialize();

    Project priv = svcA.createProject("Personal");
    Project shared = svcA.createProject("Team");
    Task promoted = svcA.createTask("Promote me", priv.id(), SeedData.HIGH_PRIORITY_ID, null);
    Task privatized = svcA.createTask("Privatize me", shared.id(), SeedData.HIGH_PRIORITY_ID, null);

    ShareProjectResult share = createEngine(repoA, "token-A", T0).shareProject(shared.id(), "");

    ChecklistService svcLater = new ChecklistService(repoA, Clock.fixed(T1, ZoneOffset.UTC));
    svcLater.updateTask(promoted.id(), promoted.title(), shared.id(), promoted.categoryId(), null);
    svcLater.updateTask(
        privatized.id(), privatized.title(), priv.id(), privatized.categoryId(), null);

    createEngine(repoA, "token-A", T2).syncNow();
    List<Task> allLocal = repoA.loadTasks().stream().filter(t -> !t.deleted()).toList();
    assertSingleTaskProject(allLocal, promoted.id(), shared.id());
    assertSingleTaskProject(allLocal, privatized.id(), priv.id());
    assertEquals(
        1, dispatcher.readTasks(share.folderId()).stream().filter(t -> !t.deleted()).count());
  }

  @Test
  void concurrentServiceEditsAndCoalescedSync_preserveAllTasks() throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve("concurrent"));
    repo.saveSyncState(new SyncState(true, null, null));
    ChecklistService svc = new ChecklistService(repo, Clock.fixed(T0, ZoneOffset.UTC));
    svc.initialize();
    DriveSyncEngine engine = createEngine(repo, "token-C", T1);

    try (var pool = Executors.newFixedThreadPool(THREAD_POOL)) {
      CountDownLatch startGate = new CountDownLatch(1);
      Callable<SyncResult> syncJob =
          () -> {
            startGate.await();
            return engine.syncNow();
          };
      Callable<Integer> writerJob =
          () -> {
            startGate.await();
            for (int i = 0; i < CONCURRENT_EDITS; i++) {
              svc.createTask(
                  "Task " + i, SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, null);
            }
            return CONCURRENT_EDITS;
          };
      Future<SyncResult> f1 = pool.submit(syncJob);
      Future<SyncResult> f2 = pool.submit(syncJob);
      Future<Integer> fw = pool.submit(writerJob);
      startGate.countDown();
      f1.get();
      f2.get();
      fw.get();
    }
    engine.syncNow();
    assertEquals(CONCURRENT_EDITS, svc.listTasks().size());
  }

  @Test
  void driveScopeAndSharedDriveParams_coverSharedFolderRequests() throws Exception {
    assertEquals("https://www.googleapis.com/auth/drive", ChecklistConstants.DRIVE_SCOPE);
    List<String> queries = new java.util.ArrayList<>();
    OkHttpClient recordingHttp =
        new OkHttpClient.Builder()
            .addInterceptor(
                chain -> {
                  okhttp3.Request req = chain.request();
                  queries.add(req.url().encodedPath() + "?" + req.url().query());
                  String body =
                      req.url().encodedPath().endsWith("/files") && "GET".equals(req.method())
                          ? "{\"files\":[]}"
                          : "{\"id\":\"f1\",\"name\":\"project.json\",\"headRevisionId\":\"r1\"}";
                  return new okhttp3.Response.Builder()
                      .request(req)
                      .protocol(okhttp3.Protocol.HTTP_1_1)
                      .code(200)
                      .message("OK")
                      .body(
                          okhttp3.ResponseBody.create(
                              body, okhttp3.MediaType.get("application/json")))
                      .build();
                })
            .build();
    DriveHttpClient client =
        new DriveHttpClient(recordingHttp, () -> "tok", okhttp3.HttpUrl.get("https://drive.test/"));
    client.getFileMetadata("folder-1");
    client.listFileEntries("folder-1");
    client.downloadFileContent("f1");
    client.createJsonFileWithMeta("folder-1", "project.json", "{}");
    client.updateJsonFile("f1", "{}");
    client.updateJsonFileChecked(
        new DriveHttpClient.RemoteFile("f1", "p", "r1", null, false), "{}");
    client.grantFolderWriterPermission("folder-1", "user@example.com");

    assertEquals(8, queries.size());
    assertTrue(queries.stream().allMatch(q -> q.contains("supportsAllDrives=true")));
    assertTrue(queries.get(1).contains("includeItemsFromAllDrives=true"));
  }

  private static void assertSingleTaskProject(
      List<Task> tasks, String taskId, String expectedProjectId) {
    List<Task> matching = tasks.stream().filter(t -> t.id().equals(taskId)).toList();
    assertEquals(1, matching.size());
    assertEquals(expectedProjectId, matching.get(0).projectId());
  }

  private static Category findCat(List<Category> cats, String name) {
    return cats.stream().filter(c -> name.equals(c.name())).findFirst().orElseThrow();
  }

  private DriveSyncEngine createEngine(LocalRepository repo, String token, Instant time) {
    DriveHttpClient client = new DriveHttpClient(new OkHttpClient(), () -> token, server.url("/"));
    return new DriveSyncEngine(repo, client, Clock.fixed(time, ZoneOffset.UTC));
  }
}
