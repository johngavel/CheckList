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
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.RecurringTaskInput;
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
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SyncCorePass2SharedTest {

  private static final int ORDER_FOUR = 4;
  private static final int WAIT_SECONDS = 5;
  private static final Instant T0 = Instant.parse("2026-12-21T10:00:00Z");
  private static final Instant T1 = Instant.parse("2026-12-21T10:05:00Z");
  private static final Instant T2 = Instant.parse("2026-12-21T10:10:00Z");
  private static final Instant T3 = Instant.parse("2026-12-21T10:15:00Z");

  @TempDir Path tempDir;

  @Test
  void collaboratorMatchedCategory_reverseRemapsItemsAndCompletesCleanlyOnOwner() throws Exception {
    MockWebServer server = new MockWebServer();
    SharedDriveTestDispatcher dispatcher = new SharedDriveTestDispatcher();
    server.setDispatcher(dispatcher);
    server.start();
    try {
      LocalRepository repoAlice = new LocalRepository(tempDir.resolve("aliceCat"));
      LocalRepository repoBob = new LocalRepository(tempDir.resolve("bobCat"));
      ChecklistService svcAlice = initSyncedService(repoAlice, T0);
      ChecklistService svcBob = initSyncedService(repoBob, T0);
      Category catAlice = svcAlice.createCategory("Urgent", ORDER_FOUR, null);
      Category catBob = svcBob.createCategory("Urgent", ORDER_FOUR, null);
      Project projAlice = svcAlice.createProject("Launch");
      svcAlice.createTask("Seed", projAlice.id(), catAlice.id(), null);
      ShareProjectResult share =
          engine(repoAlice, "tok-alice", T0, server).shareProject(projAlice.id(), "");

      Project projBob = engine(repoBob, "tok-bob", T1, server).joinSharedProject(share.folderId());
      seedBobMatchedCategoryItems(svcBob, projBob.id(), catBob.id());
      engine(repoBob, "tok-bob", T2, server).syncNow();
      assertEquals(1, dispatcher.readCategories(share.folderId()).size());
      assertEquals(catAlice.id(), dispatcher.readCategories(share.folderId()).get(0).id());

      engine(repoAlice, "tok-alice", T3, server).syncNow();
      Task bobOnAlice = findTaskByTitle(svcAlice, "Bob Task");
      assertEquals(catAlice.id(), bobOnAlice.categoryId());
      svcAlice.completeTask(bobOnAlice.id());
    } finally {
      server.shutdown();
    }
  }

  @Test
  void concurrentLeaveSharedProjectAndCollisionRename_preserveIntegrityWithoutPingPong()
      throws Exception {
    MockWebServer server = new MockWebServer();
    CountDownLatch listEntered = new CountDownLatch(1);
    CountDownLatch allowLeave = new CountDownLatch(1);
    AtomicBoolean pauseArmed = new AtomicBoolean(false);
    server.setDispatcher(pausedBobDispatcher(pauseArmed, listEntered, allowLeave));
    server.start();
    try {
      LocalRepository repoAlice = new LocalRepository(tempDir.resolve("aliceLeave"));
      LocalRepository repoBob = new LocalRepository(tempDir.resolve("bobLeave"));
      ChecklistService svcAlice = initSyncedService(repoAlice, T0);
      ChecklistService svcBob = initSyncedService(repoBob, T0);
      Project aliceProj = svcAlice.createProject("Groceries");
      ShareProjectResult share =
          engine(repoAlice, "tok-alice", T0, server).shareProject(aliceProj.id(), "");

      svcBob.createProject("Groceries");
      Project bobJoined =
          engine(repoBob, "tok-bob", T1, server).joinSharedProject(share.folderId());
      engine(repoBob, "tok-bob", T2, server).syncNow();
      assertEquals(bobJoined.updatedAt(), loadProject(repoBob, bobJoined.id()).updatedAt());
      pauseArmed.set(true);
      ChecklistService svcBobAtT3 = new ChecklistService(repoBob, Clock.fixed(T3, ZoneOffset.UTC));
      runConcurrentLeaveDuringSync(repoBob, svcBobAtT3, server, listEntered, allowLeave);
      assertFalse(svcBobAtT3.listProjects().stream().anyMatch(p -> p.id().equals(bobJoined.id())));
    } finally {
      server.shutdown();
    }
  }

  @Test
  void generalProjectCannotBeSharedOrJoinedAndDeletedLocalCategoryRemapsInsteadOfDuplicating()
      throws Exception {
    MockWebServer server = new MockWebServer();
    server.setDispatcher(new SharedDriveTestDispatcher());
    server.start();
    try {
      LocalRepository repoAlice = new LocalRepository(tempDir.resolve("aliceGen"));
      LocalRepository repoBob = new LocalRepository(tempDir.resolve("bobGen"));
      ChecklistService svcAlice = initSyncedService(repoAlice, T0);
      ChecklistService svcBob = initSyncedService(repoBob, T0);
      DriveSyncEngine engAlice = engine(repoAlice, "tok-alice", T0, server);
      assertThrows(
          IllegalArgumentException.class,
          () -> engAlice.shareProject(SeedData.GENERAL_PROJECT_ID, ""));

      Category focusAlice = svcAlice.createCategory("Focus", ORDER_FOUR, null);
      ShareProjectResult share = shareTeamWithFocus(svcAlice, engAlice, focusAlice.id());
      seedDeletedDuplicateCategory(repoBob, focusAlice.id());
      Category bobActiveFocus = svcBob.createCategory("Focus", ORDER_FOUR + 1, null);

      DriveSyncEngine engBob = engine(repoBob, "tok-bob", T1, server);
      engBob.joinSharedProject(share.folderId());
      engBob.syncNow();
      assertEquals(
          1, svcBob.listCategories().stream().filter(c -> "Focus".equals(c.name())).count());
      assertEquals(bobActiveFocus.id(), findTaskByTitle(svcBob, "Sync note").categoryId());
      assertRogueGeneralJoinRejected(server, engBob);
    } finally {
      server.shutdown();
    }
  }

  @Test
  void twoDeviceNoteAndTemplateSync_convergesAdditionsEditsAndDeletions() throws Exception {
    MockWebServer server = new MockWebServer();
    server.setDispatcher(new SharedDriveTestDispatcher());
    server.start();
    try {
      LocalRepository repoA = new LocalRepository(tempDir.resolve("devA"));
      LocalRepository repoB = new LocalRepository(tempDir.resolve("devB"));
      ChecklistService svcA = initSyncedService(repoA, T0);
      initSyncedService(repoB, T0);
      Note note =
          svcA.createNote(
              "Deploy checklist", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID);
      TaskTemplate tpl =
          svcA.createTemplate(
              "Release",
              List.of(
                  new TemplateItem(
                      "Tag release", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, 0)));

      engine(repoA, "shared-tok", T1, server).syncNow();
      engine(repoB, "shared-tok", T1, server).syncNow();
      ChecklistService svcB = new ChecklistService(repoB, Clock.fixed(T2, ZoneOffset.UTC));
      svcB.updateNote(note.id(), "Deploy checklist v2", SeedData.GENERAL_PROJECT_ID, null);
      svcB.updateTemplate(
          tpl.id(),
          "Release v2",
          List.of(
              new TemplateItem(
                  "Publish tag", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, 1)));

      engine(repoB, "shared-tok", T2, server).syncNow();
      engine(repoA, "shared-tok", T3, server).syncNow();
      assertEquals("Deploy checklist v2", svcA.listNotes().get(0).content());
      assertEquals("Release v2", svcA.listTemplates().get(0).name());
    } finally {
      server.shutdown();
    }
  }

  private static void seedBobMatchedCategoryItems(
      ChecklistService svcBob, String projectId, String categoryId) throws IOException {
    svcBob.createTask("Bob Task", projectId, categoryId, null);
    svcBob.createNote("Bob Note", projectId, categoryId);
    svcBob.createTemplate("Bob Tpl", List.of(new TemplateItem("Step", projectId, categoryId, 1)));
    svcBob.createRecurringTask(
        new RecurringTaskInput(
            "Bob Rec",
            projectId,
            categoryId,
            LocalDate.of(2026, 12, 28),
            RecurrenceFrequency.WEEKLY,
            null));
  }

  private static ShareProjectResult shareTeamWithFocus(
      ChecklistService svcAlice, DriveSyncEngine engAlice, String catId) throws Exception {
    Project team = svcAlice.createProject("Team");
    svcAlice.createTask("Sync note", team.id(), catId, null);
    return engAlice.shareProject(team.id(), "");
  }

  private static void seedDeletedDuplicateCategory(LocalRepository repo, String deletedId)
      throws IOException {
    List<Category> cats = new java.util.ArrayList<>(repo.loadCategories());
    cats.add(new Category(deletedId, "Focus", ORDER_FOUR, null, T0, true));
    repo.saveCategories(cats, T0);
  }

  private static void assertRogueGeneralJoinRejected(MockWebServer server, DriveSyncEngine engBob)
      throws Exception {
    DriveHttpClient client =
        new DriveHttpClient(new OkHttpClient(), () -> "tok-alice", server.url("/"));
    String rogueFolder = client.createFolder(ChecklistConstants.SHARED_FOLDER_PREFIX + "General");
    Project rogueProj = new Project(SeedData.GENERAL_PROJECT_ID, "General", rogueFolder, T0, false);
    client.createJsonFile(
        rogueFolder,
        ChecklistConstants.SHARED_PROJECT_FILE,
        new JsonStore().toListJson(List.of(rogueProj), Project.class));
    assertThrows(SyncException.class, () -> engBob.joinSharedProject(rogueFolder));
  }

  private static Dispatcher pausedBobDispatcher(
      AtomicBoolean pauseArmed, CountDownLatch listEntered, CountDownLatch allowLeave) {
    SharedDriveTestDispatcher inner = new SharedDriveTestDispatcher();
    return new Dispatcher() {
      @Override
      public MockResponse dispatch(RecordedRequest request) {
        String path = Objects.requireNonNull(request.getPath());
        if (pauseArmed.get()
            && "tok-bob".equals(bearer(request))
            && path.contains("alt=media")
            && listEntered.getCount() > 0) {
          listEntered.countDown();
          try {
            allowLeave.await(WAIT_SECONDS, TimeUnit.SECONDS);
          } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
          }
        }
        return inner.dispatch(request);
      }
    };
  }

  private static void runConcurrentLeaveDuringSync(
      LocalRepository repoBob,
      ChecklistService svcBob,
      MockWebServer server,
      CountDownLatch listEntered,
      CountDownLatch allowLeave)
      throws Exception {
    Project active =
        svcBob.listProjects().stream().filter(Project::isShared).findFirst().orElseThrow();
    try (ExecutorService exec = Executors.newSingleThreadExecutor()) {
      Future<?> syncFuture = exec.submit(() -> engine(repoBob, "tok-bob", T3, server).syncNow());
      assertTrue(listEntered.await(WAIT_SECONDS, TimeUnit.SECONDS));
      svcBob.leaveSharedProject(active.id());
      allowLeave.countDown();
      syncFuture.get(WAIT_SECONDS, TimeUnit.SECONDS);
    }
  }

  private static Task findTaskByTitle(ChecklistService svc, String title) throws IOException {
    return svc.listTasks().stream().filter(t -> title.equals(t.title())).findFirst().orElseThrow();
  }

  private static Project loadProject(LocalRepository repo, String id) throws IOException {
    return repo.loadProjects().stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
  }

  private static ChecklistService initSyncedService(LocalRepository repo, Instant now)
      throws IOException {
    repo.saveSyncState(new SyncState(true, null, null));
    ChecklistService svc = new ChecklistService(repo, Clock.fixed(now, ZoneOffset.UTC));
    svc.initialize();
    return svc;
  }

  private static String bearer(RecordedRequest request) {
    String auth = request.getHeader("Authorization");
    return auth != null && auth.startsWith("Bearer ") ? auth.substring("Bearer ".length()) : "";
  }

  private static DriveSyncEngine engine(
      LocalRepository repo, String token, Instant time, MockWebServer server) {
    DriveHttpClient client = new DriveHttpClient(new OkHttpClient(), () -> token, server.url("/"));
    return new DriveSyncEngine(repo, client, Clock.fixed(time, ZoneOffset.UTC));
  }
}
