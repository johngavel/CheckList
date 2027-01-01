/*
 * Copyright (c) 2026-2027 John J. Gavel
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

  @Test
  void copySharedProjectToPrivate_preservesAllEntitiesAndClearsSharedFolder() throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve("copy-test"));
    ChecklistService svc = new ChecklistService(repo, Clock.fixed(T0, ZoneOffset.UTC));
    svc.initialize();
    Project shared = seedSharedProjectWithAllEntities(repo, svc);

    Project copied = SharedProjectRecovery.copySharedProjectToPrivate(repo, shared.id(), T1);
    assertTrue(copied != null && !copied.isShared());
    assertEquals("Team Space", copied.name());
    assertTrue(
        svc.listTasks().stream()
            .anyMatch(t -> "Shared Task".equals(t.title()) && copied.id().equals(t.projectId())));
    assertEquals(1, svc.listRecurringTasks().size());
    assertEquals(copied.id(), svc.listRecurringTasks().get(0).projectId());
    assertEquals(1, svc.listNotes().size());
    assertEquals(copied.id(), svc.listNotes().get(0).projectId());
    assertEquals(1, svc.listTemplates().size());
    assertEquals(copied.id(), svc.listTemplates().get(0).items().get(0).projectId());
    assertTrue(repo.loadTasks().stream().noneMatch(t -> shared.id().equals(t.projectId())));
  }

  private static Project seedSharedProjectWithAllEntities(
      LocalRepository repo, ChecklistService svc) throws Exception {
    Project shared = svc.createProject("Team Space");
    List<Project> withFolder =
        repo.loadProjects().stream()
            .map(
                p ->
                    p.id().equals(shared.id())
                        ? new Project(p.id(), p.name(), "shared-folder-99", T0, false)
                        : p)
            .toList();
    repo.saveProjects(withFolder, T0);
    Category high = svc.listCategories().get(0);
    Category low = svc.listCategories().get(svc.listCategories().size() - 1);
    svc.createTask("Shared Task", shared.id(), high.id(), java.time.LocalDate.of(2026, 6, 1));
    Task doneTask = svc.createTask("Done Task", shared.id(), low.id(), null);
    svc.completeTask(doneTask.id());
    svc.createRecurringTask(
        new com.gavel.checklist.core.service.RecurringTaskInput(
            "Weekly Sync",
            shared.id(),
            high.id(),
            java.time.LocalDate.of(2026, 6, 1),
            com.gavel.checklist.core.model.RecurrenceFrequency.WEEKLY,
            null));
    svc.createNote("Shared Note", shared.id(), high.id());
    svc.createTemplate(
        "Team Template",
        List.of(
            new com.gavel.checklist.core.model.TemplateItem("Item 1", shared.id(), high.id(), 0)));
    return shared;
  }

  @Test
  void syncSharedProject_whenRevoked403OrDeletedDescriptor_convertsToPrivate() throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve("revoked-sync"));
    ChecklistService svc = new ChecklistService(repo, Clock.fixed(T0, ZoneOffset.UTC));
    svc.initialize();
    Project shared = new Project("shared-1", "Shared Work", "folder-revoked", T0, false);
    List<Project> projs = new java.util.ArrayList<>(repo.loadProjects());
    projs.add(shared);
    repo.saveProjects(projs, T0);
    Category high = svc.listCategories().get(0);
    svc.createTask("Keep Me", shared.id(), high.id(), null);

    OkHttpClient forbiddenHttp =
        new OkHttpClient.Builder()
            .addInterceptor(
                chain ->
                    new okhttp3.Response.Builder()
                        .request(chain.request())
                        .protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(403)
                        .message("Forbidden")
                        .body(
                            okhttp3.ResponseBody.create(
                                "{\"error\":{\"code\":403}}",
                                okhttp3.MediaType.get("application/json")))
                        .build())
            .build();
    DriveHttpClient client =
        new DriveHttpClient(forbiddenHttp, () -> "tok", okhttp3.HttpUrl.get("https://drive.test/"));
    SharedProjectSync sync = new SharedProjectSync(repo, client, new DriveIoSupport(repo, client));

    SharedProjectSync.SyncOutcome outcome = sync.syncSharedProject(shared, T1);
    assertTrue(outcome.convertedToPrivate());
    List<Project> active = svc.listProjects();
    assertTrue(active.stream().anyMatch(p -> "Shared Work".equals(p.name()) && !p.isShared()));
    assertEquals(1, svc.listTasks().size());
    assertTrue("Keep Me".equals(svc.listTasks().get(0).title()));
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
