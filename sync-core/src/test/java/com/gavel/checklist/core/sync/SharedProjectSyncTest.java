/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.JsonStore;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SeedData;
import com.google.gson.Gson;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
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

class SharedProjectSyncTest {

  private static final Instant T0 = Instant.parse("2026-12-23T10:00:00Z");
  private static final Instant T1 = Instant.parse("2026-12-23T10:05:00Z");
  private static final int SORT_ERRANDS = 10;
  private static final int LOG_YEAR = 2026;
  private static final long STEP_30S = 30L;
  private static final long STEP_60S = 60L;
  private static final long STEP_90S = 90L;
  private static final long STEP_5S = 5L;
  private static final long STEP_10S = 10L;
  private static final long STEP_20S = 20L;

  @TempDir Path tempDir;

  private MockWebServer server;
  private MultiUserDriveDispatcher driveDispatcher;

  @BeforeEach
  void setUp() throws IOException {
    server = new MockWebServer();
    driveDispatcher = new MultiUserDriveDispatcher();
    server.setDispatcher(driveDispatcher);
    server.start();
  }

  @AfterEach
  void tearDown() throws IOException {
    server.shutdown();
  }

  @Test
  void twoUsers_shareJoinCollaborateAndLeaveWithoutExposingPrivateData() throws Exception {
    LocalRepository repoA = new LocalRepository(tempDir.resolve("alice"));
    LocalRepository repoB = new LocalRepository(tempDir.resolve("bob"));
    repoA.saveSyncState(new SyncState(true, null, null));
    repoB.saveSyncState(new SyncState(true, null, null));

    ChecklistService svcA = new ChecklistService(repoA, Clock.fixed(T0, ZoneOffset.UTC));
    ChecklistService svcB = new ChecklistService(repoB, Clock.fixed(T0, ZoneOffset.UTC));
    svcA.initialize();
    svcB.initialize();

    Project privA = svcA.createProject("Private A");
    svcA.createTask("Secret A", privA.id(), SeedData.HIGH_PRIORITY_ID, null);
    Project groceriesA = svcA.createProject("Groceries");
    Category errandsA = svcA.createCategory("Errands", SORT_ERRANDS, null);
    Task milk = svcA.createTask("Buy milk", groceriesA.id(), errandsA.id(), null);

    Project privB = svcB.createProject("Private B");
    svcB.createTask("Secret B", privB.id(), SeedData.HIGH_PRIORITY_ID, null);
    Category errandsB = svcB.createCategory("errands", SORT_ERRANDS, null);

    DriveSyncEngine engineA = createEngine(repoA, "token-A", T0);
    ShareProjectResult share = engineA.shareProject(groceriesA.id(), "userb@example.com");
    assertNotNull(share.folderId());
    assertTrue(driveDispatcher.grantedEmails.contains("userb@example.com"));

    DriveSyncEngine engineB = createEngine(repoB, "token-B", T1);
    Project joinedB = engineB.joinSharedProject(share.shareUrl());
    assertJoinedUserBSync(svcB, joinedB, errandsB);
    UserCtx alice = new UserCtx(repoA, svcA);
    UserCtx bob = new UserCtx(repoB, svcB);
    verifyCollaborationAndLeave(alice, bob, joinedB, milk, errandsB);
  }

  private record UserCtx(LocalRepository repo, ChecklistService svc) {}

  private void assertJoinedUserBSync(ChecklistService svcB, Project joinedB, Category errandsB)
      throws IOException {
    assertTrue(joinedB.isShared());
    assertFalse(svcB.listTasks().stream().anyMatch(t -> "Secret A".equals(t.title())));
    Task milkOnB =
        svcB.listTasks().stream()
            .filter(t -> "Buy milk".equals(t.title()))
            .findFirst()
            .orElseThrow();
    assertEquals(errandsB.id(), milkOnB.categoryId());
  }

  private void verifyCollaborationAndLeave(
      UserCtx alice, UserCtx bob, Project joinedB, Task milk, Category errandsB) throws Exception {
    ChecklistService laterB =
        new ChecklistService(bob.repo(), Clock.fixed(T1.plusSeconds(STEP_30S), ZoneOffset.UTC));
    laterB.completeTask(milk.id());
    laterB.createTask("Buy eggs", joinedB.id(), errandsB.id(), null);
    createEngine(bob.repo(), "token-B", T1.plusSeconds(STEP_30S)).syncNow();

    createEngine(alice.repo(), "token-A", T1.plusSeconds(STEP_60S)).syncNow();
    assertFalse(alice.svc().listTasks().stream().anyMatch(t -> "Secret B".equals(t.title())));
    assertTrue(alice.svc().listTasks().stream().anyMatch(t -> "Buy eggs".equals(t.title())));
    assertEquals(1, alice.svc().listCompletedLogs(LOG_YEAR).size());

    bob.svc().leaveSharedProject(joinedB.id());
    assertFalse(bob.svc().listProjects().stream().anyMatch(p -> p.id().equals(joinedB.id())));
    assertFalse(bob.svc().listTasks().stream().anyMatch(t -> "Buy eggs".equals(t.title())));
    createEngine(alice.repo(), "token-A", T1.plusSeconds(STEP_90S)).syncNow();
    assertTrue(alice.svc().listTasks().stream().anyMatch(t -> "Buy eggs".equals(t.title())));
  }

  @Test
  void uploadConflict_reDownloadsReMergesAndRetriesWithoutDataLoss() throws Exception {
    LocalRepository repoA = new LocalRepository(tempDir.resolve("conflictA"));
    LocalRepository repoB = new LocalRepository(tempDir.resolve("conflictB"));
    repoA.saveSyncState(new SyncState(true, null, null));
    repoB.saveSyncState(new SyncState(true, null, null));

    ChecklistService svcA = new ChecklistService(repoA, Clock.fixed(T0, ZoneOffset.UTC));
    ChecklistService svcB = new ChecklistService(repoB, Clock.fixed(T0, ZoneOffset.UTC));
    svcA.initialize();
    svcB.initialize();

    Project sharedA = svcA.createProject("Trip");
    ShareProjectResult share = createEngine(repoA, "token-A", T0).shareProject(sharedA.id(), "");
    Project sharedB = createEngine(repoB, "token-B", T0).joinSharedProject(share.folderId());

    new ChecklistService(repoA, Clock.fixed(T1, ZoneOffset.UTC))
        .createTask("Task from A", sharedA.id(), SeedData.HIGH_PRIORITY_ID, null);
    new ChecklistService(repoB, Clock.fixed(T1.plusSeconds(STEP_5S), ZoneOffset.UTC))
        .createTask("Task from B", sharedB.id(), SeedData.HIGH_PRIORITY_ID, null);

    createEngine(repoB, "token-B", T1.plusSeconds(STEP_10S)).syncNow();
    driveDispatcher.bumpRevisionOnceOnNextPatch(share.folderId(), ChecklistConstants.TASKS_FILE);
    createEngine(repoA, "token-A", T1.plusSeconds(STEP_20S)).syncNow();

    assertTrue(svcA.listTasks().stream().anyMatch(t -> "Task from A".equals(t.title())));
    assertTrue(svcA.listTasks().stream().anyMatch(t -> "Task from B".equals(t.title())));
  }

  private DriveSyncEngine createEngine(LocalRepository repo, String token, Instant time) {
    DriveHttpClient client = new DriveHttpClient(new OkHttpClient(), () -> token, server.url("/"));
    return new DriveSyncEngine(repo, client, Clock.fixed(time, ZoneOffset.UTC));
  }

  private static final class MultiUserDriveDispatcher extends Dispatcher {

    final List<String> grantedEmails = new ArrayList<>();
    private final Gson gson = new Gson();
    private final JsonStore jsonStore = new JsonStore();
    private final AtomicInteger seq = new AtomicInteger(1);
    private final Map<String, String> ownerRootByToken = new ConcurrentHashMap<>();
    private final Map<String, Map<String, FileObj>> filesByFolder = new ConcurrentHashMap<>();
    private final Map<String, FileObj> filesById = new ConcurrentHashMap<>();
    private final Map<String, String> folderNames = new ConcurrentHashMap<>();
    private volatile String conflictFolderId;
    private volatile String conflictFilename;

    void bumpRevisionOnceOnNextPatch(String folderId, String filename) {
      this.conflictFolderId = folderId;
      this.conflictFilename = filename;
    }

    @Override
    public MockResponse dispatch(RecordedRequest request) {
      String token = Objects.requireNonNull(request.getHeader("Authorization"));
      String path = request.getPath();
      String method = request.getMethod();
      return "GET".equals(method)
          ? handleGet(token, path)
          : handleWrite(token, method, path, request);
    }

    private MockResponse handleGet(String token, String path) {
      if (path.startsWith("/drive/v3/files?")) {
        return handleQuery(token, path);
      }
      if (!path.startsWith("/drive/v3/files/")) {
        return new MockResponse().setResponseCode(404);
      }
      String id = extractSegment(path, "/drive/v3/files/");
      if (path.contains("alt=media")) {
        FileObj file = filesById.get(id);
        return file == null
            ? new MockResponse().setResponseCode(404)
            : new MockResponse().setResponseCode(200).setBody(file.content);
      }
      if (folderNames.containsKey(id)) {
        return jsonResponse(
            gson.toJson(Map.of("id", id, "name", folderNames.get(id), "trashed", false)));
      }
      FileObj file = filesById.get(id);
      return file == null ? new MockResponse().setResponseCode(404) : jsonResponse(file.metaJson());
    }

    private MockResponse handleWrite(
        String token, String method, String path, RecordedRequest request) {
      if ("PATCH".equals(method) && path.startsWith("/upload/drive/v3/files/")) {
        return handlePatch(path, request);
      }
      if (!"POST".equals(method)) {
        return new MockResponse().setResponseCode(404);
      }
      if (path.contains("/permissions")) {
        Map<?, ?> body = gson.fromJson(request.getBody().readUtf8(), Map.class);
        grantedEmails.add((String) body.get("emailAddress"));
        return jsonResponse("{\"id\":\"perm-1\"}");
      }
      if (path.startsWith("/drive/v3/files")) {
        return handleCreateFolder(token, request);
      }
      return path.startsWith("/upload/drive/v3/files")
          ? handleMultipartCreate(request)
          : new MockResponse().setResponseCode(404);
    }

    private MockResponse handlePatch(String path, RecordedRequest request) {
      String id = extractSegment(path, "/upload/drive/v3/files/");
      FileObj existing = filesById.get(id);
      if (existing == null) {
        return new MockResponse().setResponseCode(404);
      }
      String newRev = "rev-" + seq.getAndIncrement();
      FileObj updated =
          new FileObj(id, existing.folderId, existing.name, newRev, request.getBody().readUtf8());
      filesById.put(id, updated);
      filesByFolder.get(existing.folderId).put(existing.name, updated);
      return jsonResponse(updated.metaJson());
    }

    private MockResponse handleCreateFolder(String token, RecordedRequest request) {
      Map<?, ?> body = gson.fromJson(request.getBody().readUtf8(), Map.class);
      String name = (String) body.get("name");
      String id = "folder-" + seq.getAndIncrement();
      folderNames.put(id, name);
      filesByFolder.put(id, new ConcurrentHashMap<>());
      if (ChecklistConstants.DRIVE_FOLDER_NAME.equals(name)) {
        ownerRootByToken.put(token, id);
      }
      return jsonResponse("{\"id\":\"" + id + "\",\"name\":\"" + name + "\"}");
    }

    private MockResponse handleQuery(String token, String path) {
      if (path.contains("mimeType")) {
        String rootId = ownerRootByToken.get(token);
        String filesJson =
            rootId == null ? "[]" : "[{\"id\":\"" + rootId + "\",\"name\":\"GavelChecklistData\"}]";
        return jsonResponse("{\"files\":" + filesJson + "}");
      }
      String folderId = extractParentFolderId(path);
      maybeInjectConflict(folderId);
      Map<String, FileObj> map = filesByFolder.getOrDefault(folderId, Map.of());
      List<Map<String, String>> entries = new ArrayList<>();
      for (FileObj file : map.values()) {
        entries.add(
            Map.of(
                "id", file.id,
                "name", file.name,
                "headRevisionId", file.revision,
                "md5Checksum", file.revision));
      }
      return jsonResponse(gson.toJson(Map.of("files", entries)));
    }

    private void maybeInjectConflict(String folderId) {
      if (folderId.equals(conflictFolderId) && conflictFilename != null) {
        FileObj target = filesByFolder.getOrDefault(folderId, Map.of()).get(conflictFilename);
        if (target != null) {
          conflictFolderId = null;
          FileObj bumped =
              new FileObj(
                  target.id,
                  target.folderId,
                  target.name,
                  "rev-" + seq.getAndIncrement(),
                  target.content);
          filesById.put(target.id, bumped);
          filesByFolder.get(folderId).put(target.name, bumped);
          // Keep existing content valid JSON via JsonStore sanity.
          try {
            jsonStore.parseListJson(bumped.content, Task.class);
          } catch (IOException ignored) {
            // No-op in dispatcher.
          }
        }
      }
    }

    @SuppressWarnings("unchecked")
    private MockResponse handleMultipartCreate(RecordedRequest request) {
      String contentType = Objects.requireNonNull(request.getHeader("Content-Type"));
      String boundary =
          contentType.substring(contentType.indexOf("boundary=") + "boundary=".length());
      String raw = request.getBody().readUtf8();
      String[] chunks = raw.split("--" + boundary);
      List<String> parts = new ArrayList<>();
      for (String chunk : chunks) {
        int headerEnd = chunk.indexOf("\r\n\r\n");
        if (headerEnd >= 0) {
          String body = chunk.substring(headerEnd + "\r\n\r\n".length());
          if (body.endsWith("\r\n")) {
            body = body.substring(0, body.length() - 2);
          }
          parts.add(body);
        }
      }
      Map<String, Object> meta = gson.fromJson(parts.get(0), Map.class);
      String name = (String) meta.get("name");
      List<String> parents = (List<String>) meta.get("parents");
      String folderId = parents.get(0);
      String id = "file-" + seq.getAndIncrement();
      String rev = "rev-" + seq.getAndIncrement();
      FileObj created = new FileObj(id, folderId, name, rev, parts.get(1));
      filesById.put(id, created);
      filesByFolder
          .computeIfAbsent(folderId, ignored -> new ConcurrentHashMap<>())
          .put(name, created);
      return jsonResponse(created.metaJson());
    }

    private static String extractParentFolderId(String path) {
      String decoded = URLDecoder.decode(path, StandardCharsets.UTF_8);
      int qIdx = decoded.indexOf("q=");
      String rest = decoded.substring(qIdx + 2);
      int firstQuote = rest.indexOf("'");
      int secondQuote = rest.indexOf("'", firstQuote + 1);
      return firstQuote >= 0 && secondQuote > firstQuote
          ? rest.substring(firstQuote + 1, secondQuote)
          : "";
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

    private record FileObj(
        String id, String folderId, String name, String revision, String content) {
      String metaJson() {
        return "{\"id\":\""
            + id
            + "\",\"name\":\""
            + name
            + "\",\"headRevisionId\":\""
            + revision
            + "\",\"md5Checksum\":\""
            + revision
            + "\"}";
      }
    }
  }
}
