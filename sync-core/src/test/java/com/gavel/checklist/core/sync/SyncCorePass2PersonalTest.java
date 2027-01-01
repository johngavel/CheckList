/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.RecurrenceEngine;
import com.gavel.checklist.core.service.RecurringTaskInput;
import com.gavel.checklist.core.storage.JsonStore;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SchemaVersionException;
import com.gavel.checklist.core.storage.SeedData;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SyncCorePass2PersonalTest {

  private static final int HTTP_OK = 200;
  private static final int HTTP_UNAUTHORIZED = 401;
  private static final int SCHEMA_FUTURE = 99;
  private static final Instant T0 = Instant.parse("2026-12-21T10:00:00Z");
  private static final Instant T1 = Instant.parse("2026-12-22T10:00:00Z");

  @TempDir Path tempDir;

  @Test
  void schemaVersionExceptionOnTasksOrNotes_skipsOverwriteAndDoesNotAdvanceLastSyncAt()
      throws Exception {
    MockWebServer server = new MockWebServer();
    SharedDriveTestDispatcher dispatcher = new SharedDriveTestDispatcher();
    server.setDispatcher(dispatcher);
    server.start();
    try {
      LocalRepository repo = new LocalRepository(tempDir.resolve("schemaSkip"));
      ChecklistService svc = initSyncedService(repo, T0);
      createDueDaily(svc, LocalDate.of(2026, 12, 22));
      engine(repo, "tok-schema", T0, server).syncNow();
      Instant savedLastSync = repo.loadSyncState().lastSyncAt();

      String folderId = dispatcher.folderIdForToken("tok-schema");
      DriveHttpClient client =
          new DriveHttpClient(new OkHttpClient(), () -> "tok-schema", server.url("/"));
      DriveHttpClient.RemoteFile tasksFile =
          client.listFileEntries(folderId).get(ChecklistConstants.TASKS_FILE);
      client.updateJsonFileChecked(tasksFile, "{\"schemaVersion\":99,\"items\":[]}");

      SchemaVersionException ex =
          assertThrows(
              SchemaVersionException.class, () -> engine(repo, "tok-schema", T1, server).syncNow());
      assertEquals(SCHEMA_FUTURE, ex.getFoundVersion());
      assertTrue(client.downloadFileContent(tasksFile.id()).contains("\"schemaVersion\":99"));
      assertEquals(savedLastSync, repo.loadSyncState().lastSyncAt());
    } finally {
      server.shutdown();
    }
  }

  @Test
  void nextRunDateAdvanceWithoutGeneratedTask_uploadsUpdatedRecurringTaskToDrive()
      throws Exception {
    MockWebServer server = new MockWebServer();
    SharedDriveTestDispatcher dispatcher = new SharedDriveTestDispatcher();
    server.setDispatcher(dispatcher);
    server.start();
    try {
      LocalRepository repo = new LocalRepository(tempDir.resolve("recNoTask"));
      ChecklistService svc = initSyncedService(repo, T0);
      RecurringTask rt = createDueDaily(svc, LocalDate.of(2026, 12, 21));
      engine(repo, "tok-rec", T0, server).syncNow();
      saveDeletedDec22Occurrence(repo, rt.id());
      engine(repo, "tok-rec", T1, server).syncNow();

      DriveHttpClient client =
          new DriveHttpClient(new OkHttpClient(), () -> "tok-rec", server.url("/"));
      DriveHttpClient.RemoteFile recFile =
          client
              .listFileEntries(dispatcher.folderIdForToken("tok-rec"))
              .get(ChecklistConstants.RECURRING_TASKS_FILE);
      List<RecurringTask> remoteRecs =
          new JsonStore()
              .parseListJson(client.downloadFileContent(recFile.id()), RecurringTask.class);
      assertEquals(LocalDate.of(2026, 12, 23), remoteRecs.get(0).nextRunDate());
    } finally {
      server.shutdown();
    }
  }

  @Test
  void catalogConflictRetry_preservesConcurrentLocalProject() throws Exception {
    MockWebServer server = new MockWebServer();
    SharedDriveTestDispatcher inner = new SharedDriveTestDispatcher();
    AtomicBoolean triggerConflict = new AtomicBoolean(false);
    AtomicBoolean simulateConcurrentEdit = new AtomicBoolean(false);
    LocalRepository repo = new LocalRepository(tempDir.resolve("conflictRetry"));
    ChecklistService svc = initSyncedService(repo, T0);
    server.setDispatcher(
        new Dispatcher() {
          @Override
          public MockResponse dispatch(RecordedRequest request) {
            String path = request.getPath() != null ? request.getPath() : "";
            if ("GET".equals(request.getMethod())
                && path.startsWith("/drive/v3/files/file-")
                && !path.contains("alt=media")
                && triggerConflict.compareAndSet(true, false)) {
              createProjectUnchecked(svc, "Concurrent Local");
              simulateConcurrentEdit.set(true);
              return new MockResponse()
                  .setResponseCode(HTTP_OK)
                  .setHeader("Content-Type", "application/json")
                  .setBody(
                      "{\"id\":\"file-1\",\"name\":\"projects.json\",\"headRevisionId\":\"rev-bumped\",\"md5Checksum\":\"rev-bumped\"}");
            }
            return inner.dispatch(request);
          }
        });
    server.start();
    try {
      DriveSyncEngine eng = engine(repo, "tok-con", T0, server);
      eng.syncNow();
      svc.createProject("Before Conflict");
      triggerConflict.set(true);
      eng.syncNow();
      assertTrue(simulateConcurrentEdit.get());
      assertTrue(svc.listProjects().stream().anyMatch(p -> "Concurrent Local".equals(p.name())));
    } finally {
      server.shutdown();
    }
  }

  @Test
  void folderAlive401_invalidatesAccessTokenAndThrowsAuthException() throws Exception {
    MockWebServer server = new MockWebServer();
    server.setDispatcher(
        new Dispatcher() {
          @Override
          public MockResponse dispatch(RecordedRequest request) {
            return new MockResponse().setResponseCode(HTTP_UNAUTHORIZED);
          }
        });
    server.start();
    try {
      AtomicReference<String> invalidated = new AtomicReference<>();
      DriveHttpClient client =
          new DriveHttpClient(
              new OkHttpClient(),
              new AuthTokenProvider() {
                @Override
                public String getAccessToken() {
                  return "stale-bearer";
                }

                @Override
                public void invalidateAccessToken(String expiredToken) {
                  invalidated.set(expiredToken);
                }
              },
              server.url("/"));
      assertThrows(
          AuthException.class,
          () -> client.findOrCreateFolder(ChecklistConstants.DRIVE_FOLDER_NAME, "cached-folder"));
      assertEquals("stale-bearer", invalidated.get());
    } finally {
      server.shutdown();
    }
  }

  private static ChecklistService initSyncedService(LocalRepository repo, Instant now)
      throws IOException {
    repo.saveSyncState(new SyncState(true, null, null));
    ChecklistService svc = new ChecklistService(repo, Clock.fixed(now, ZoneOffset.UTC));
    svc.initialize();
    return svc;
  }

  private static RecurringTask createDueDaily(ChecklistService svc, LocalDate startDate)
      throws IOException {
    return svc.createRecurringTask(
        new RecurringTaskInput(
            "Daily",
            SeedData.GENERAL_PROJECT_ID,
            SeedData.HIGH_PRIORITY_ID,
            startDate,
            RecurrenceFrequency.DAILY,
            null));
  }

  private static void saveDeletedDec22Occurrence(LocalRepository repo, String recurringId)
      throws IOException {
    repo.saveTasks(
        List.of(
            new Task(
                RecurrenceEngine.deterministicTaskId(recurringId, LocalDate.of(2026, 12, 22)),
                "Daily",
                SeedData.GENERAL_PROJECT_ID,
                SeedData.HIGH_PRIORITY_ID,
                null,
                T1,
                true)),
        T1);
  }

  private static void createProjectUnchecked(ChecklistService svc, String name) {
    try {
      svc.createProject(name);
    } catch (IOException ignored) {
      // ignore
    }
  }

  private static DriveSyncEngine engine(
      LocalRepository repo, String token, Instant time, MockWebServer server) {
    DriveHttpClient client = new DriveHttpClient(new OkHttpClient(), () -> token, server.url("/"));
    return new DriveSyncEngine(repo, client, Clock.fixed(time, ZoneOffset.UTC));
  }
}
