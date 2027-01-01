/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.RecurringTaskInput;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SchemaVersionException;
import com.gavel.checklist.core.storage.SeedData;
import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TwoDeviceSyncSimulationTest {

  private static final Instant T0 = Instant.parse("2026-12-21T09:00:00Z");
  private static final Instant T1 = Instant.parse("2026-12-21T10:00:00Z");

  @TempDir Path tempDir;

  private MockWebServer server;
  private FakeDriveDispatcher driveDispatcher;

  @BeforeEach
  void setUp() throws IOException {
    server = new MockWebServer();
    driveDispatcher = new FakeDriveDispatcher();
    server.setDispatcher(driveDispatcher);
    server.start();
  }

  @AfterEach
  void tearDown() throws IOException {
    server.shutdown();
  }

  @Test
  void twoDevices_convergeDedupProjectsPropagateUndoAndRunRecurrence() throws Exception {
    LocalRepository repoA = new LocalRepository(tempDir.resolve("deviceA"));
    LocalRepository repoB = new LocalRepository(tempDir.resolve("deviceB"));
    repoA.saveSyncState(new SyncState(true, null, null));
    repoB.saveSyncState(new SyncState(true, null, null));

    ChecklistService serviceA = new ChecklistService(repoA, Clock.fixed(T0, ZoneOffset.UTC));
    ChecklistService serviceB = new ChecklistService(repoB, Clock.fixed(T1, ZoneOffset.UTC));
    serviceA.initialize();
    serviceB.initialize();

    Project homeA = serviceA.createProject("home");
    Task taskA = serviceA.createTask("Paint fence", homeA.id(), SeedData.HIGH_PRIORITY_ID, null);

    Project homeB = serviceB.createProject("Home");
    serviceB.updateCategoryWaterfall(SeedData.HIGH_PRIORITY_ID, 1, SeedData.MEDIUM_PRIORITY_ID);
    Task taskB = serviceB.createTask("Mow lawn", homeB.id(), SeedData.HIGH_PRIORITY_ID, null);
    serviceB.createRecurringTask(
        new RecurringTaskInput(
            "Check mail",
            homeB.id(),
            SeedData.MEDIUM_PRIORITY_ID,
            LocalDate.of(2026, 12, 21),
            RecurrenceFrequency.DAILY,
            null));

    syncPair(repoA, repoB, 10);
    assertInitialConvergence(serviceA, serviceB);

    ChecklistService laterA =
        new ChecklistService(repoA, Clock.fixed(T1.plusSeconds(30), ZoneOffset.UTC));
    ChecklistService laterB =
        new ChecklistService(repoB, Clock.fixed(T1.plusSeconds(40), ZoneOffset.UTC));
    laterA.completeTask(taskA.id());
    laterA.undoLastCompletion();
    laterB.completeTask(taskB.id());

    syncPair(repoA, repoB, 60);
    assertPostUndoSyncState(laterA, laterB, taskB);
  }

  private void syncPair(LocalRepository repoA, LocalRepository repoB, long offsetSeconds)
      throws Exception {
    createEngine(repoA, Clock.fixed(T1.plusSeconds(offsetSeconds), ZoneOffset.UTC)).syncNow();
    createEngine(repoB, Clock.fixed(T1.plusSeconds(offsetSeconds + 10), ZoneOffset.UTC)).syncNow();
    createEngine(repoA, Clock.fixed(T1.plusSeconds(offsetSeconds + 20), ZoneOffset.UTC)).syncNow();
  }

  private static void assertInitialConvergence(ChecklistService serviceA, ChecklistService serviceB)
      throws IOException {
    assertEquals(2, serviceA.listProjects().size());
    assertEquals(2, serviceB.listProjects().size());
    assertEquals(3, serviceA.listTasks().size());
    assertEquals(3, serviceB.listTasks().size());
  }

  private static void assertPostUndoSyncState(
      ChecklistService serviceA, ChecklistService serviceB, Task taskB) throws IOException {
    List<Category> catsOnA = serviceA.listCategories();
    assertEquals(3, catsOnA.size());
    assertEquals(1, serviceA.listCompletedLogs(2026).size());
    assertEquals(1, serviceB.listCompletedLogs(2026).size());
    Task syncedB =
        serviceA.listTasks().stream()
            .filter(t -> t.id().equals(taskB.id()))
            .findFirst()
            .orElseThrow();
    assertEquals(SeedData.MEDIUM_PRIORITY_ID, syncedB.categoryId());
  }

  @Test
  void syncDisabledUnauthorizedAndFutureSchema_behaveSafely() throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve("disabled"));
    DriveSyncEngine disabledEngine =
        new DriveSyncEngine(
            repo,
            new DriveHttpClient(new OkHttpClient(), () -> "token", server.url("/")),
            Clock.fixed(T0, ZoneOffset.UTC));

    SyncResult disabledResult = disabledEngine.syncNow();
    assertFalse(disabledResult.syncEnabled());
    assertEquals(0, server.getRequestCount());

    repo.saveSyncState(new SyncState(true, null, null));
    driveDispatcher.failNextWith401.set(true);
    assertThrows(AuthException.class, disabledEngine::syncNow);

    driveDispatcher.failNextWith401.set(false);
    disabledEngine.syncNow();
    driveDispatcher.putRawFile(
        ChecklistConstants.TASKS_FILE, "{\"schemaVersion\":999,\"items\":[]}");
    assertThrows(SchemaVersionException.class, disabledEngine::syncNow);
  }

  private DriveSyncEngine createEngine(LocalRepository repo, Clock clock) {
    DriveHttpClient client =
        new DriveHttpClient(new OkHttpClient(), () -> "valid-token", server.url("/"));
    return new DriveSyncEngine(repo, client, clock);
  }

  private static final class FakeDriveDispatcher extends Dispatcher {

    final AtomicBoolean failNextWith401 = new AtomicBoolean(false);
    private final Gson gson = new Gson();
    private final AtomicInteger seq = new AtomicInteger(1);
    private final Map<String, String> fileIdByName = new ConcurrentHashMap<>();
    private final Map<String, String> nameById = new ConcurrentHashMap<>();
    private final Map<String, String> contentById = new ConcurrentHashMap<>();
    private volatile String folderId;

    void putRawFile(String name, String json) {
      String id = fileIdByName.computeIfAbsent(name, ignored -> "file-" + seq.getAndIncrement());
      nameById.put(id, name);
      contentById.put(id, json);
    }

    @Override
    public MockResponse dispatch(RecordedRequest request) {
      if (failNextWith401.get()) {
        return new MockResponse().setResponseCode(401).setBody("Unauthorized");
      }
      String path = request.getPath();
      String method = request.getMethod();
      return "GET".equals(method) ? handleGet(path) : handleWrite(method, path, request);
    }

    private MockResponse handleGet(String path) {
      if (path.startsWith("/drive/v3/files?")) {
        return handleQuery(path);
      }
      if (!path.startsWith("/drive/v3/files/")) {
        return new MockResponse().setResponseCode(404);
      }
      String id = extractSegment(path, "/drive/v3/files/");
      if (path.contains("alt=media")) {
        String body = contentById.get(id);
        return body == null
            ? new MockResponse().setResponseCode(404)
            : new MockResponse().setResponseCode(200).setBody(body);
      }
      return id.equals(folderId)
          ? jsonResponse(
              "{\"id\":\"" + id + "\",\"name\":\"GavelChecklistData\",\"trashed\":false}")
          : new MockResponse().setResponseCode(404);
    }

    private MockResponse handleWrite(String method, String path, RecordedRequest request) {
      if ("POST".equals(method) && path.startsWith("/drive/v3/files")) {
        folderId = "folder-1";
        return jsonResponse("{\"id\":\"folder-1\",\"name\":\"GavelChecklistData\"}");
      }
      if ("POST".equals(method) && path.startsWith("/upload/drive/v3/files")) {
        return handleMultipartCreate(request);
      }
      if ("PATCH".equals(method) && path.startsWith("/upload/drive/v3/files/")) {
        String id = extractSegment(path, "/upload/drive/v3/files/");
        contentById.put(id, request.getBody().readUtf8());
        return jsonResponse("{\"id\":\"" + id + "\"}");
      }
      return new MockResponse().setResponseCode(404);
    }

    private MockResponse handleQuery(String path) {
      if (path.contains("mimeType")) {
        String filesJson =
            folderId == null
                ? "[]"
                : "[{\"id\":\"" + folderId + "\",\"name\":\"GavelChecklistData\"}]";
        return jsonResponse("{\"files\":" + filesJson + "}");
      }
      List<Map<String, String>> entries = new ArrayList<>();
      for (Map.Entry<String, String> entry : fileIdByName.entrySet()) {
        entries.add(Map.of("id", entry.getValue(), "name", entry.getKey()));
      }
      return jsonResponse(gson.toJson(Map.of("files", entries)));
    }

    @SuppressWarnings("unchecked")
    private MockResponse handleMultipartCreate(RecordedRequest request) {
      String contentType = Objects.requireNonNull(request.getHeader("Content-Type"));
      String boundary = contentType.substring(contentType.indexOf("boundary=") + 9);
      String raw = request.getBody().readUtf8();
      String[] chunks = raw.split("--" + boundary);
      List<String> parts = new ArrayList<>();
      for (String chunk : chunks) {
        int headerEnd = chunk.indexOf("\r\n\r\n");
        if (headerEnd >= 0) {
          String body = chunk.substring(headerEnd + 4);
          if (body.endsWith("\r\n")) {
            body = body.substring(0, body.length() - 2);
          }
          parts.add(body);
        }
      }
      Map<String, Object> meta = gson.fromJson(parts.get(0), Map.class);
      String name = (String) meta.get("name");
      String id = "file-" + seq.getAndIncrement();
      fileIdByName.put(name, id);
      nameById.put(id, name);
      contentById.put(id, parts.get(1));
      return jsonResponse("{\"id\":\"" + id + "\"}");
    }

    private static String extractSegment(String path, String prefix) {
      String rest = path.substring(prefix.length());
      int q = rest.indexOf('?');
      return q >= 0 ? rest.substring(0, q) : rest;
    }

    private static MockResponse jsonResponse(String json) {
      return new MockResponse()
          .setResponseCode(200)
          .setHeader("Content-Type", "application/json")
          .setBody(json);
    }
  }
}
