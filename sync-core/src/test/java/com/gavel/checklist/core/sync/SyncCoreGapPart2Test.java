/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.JsonStore;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SchemaVersionException;
import com.gavel.checklist.core.storage.SeedData;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Coverage for DESIGN-02, TEST-CORE-01, and TEST-CORE-02 edge cases. */
class SyncCoreGapPart2Test {

  private static final Instant T0 = Instant.parse("2026-12-23T10:00:00Z");
  private static final Instant T1 = Instant.parse("2026-12-23T10:05:00Z");
  private static final Instant T2 = Instant.parse("2026-12-23T10:10:00Z");
  private static final int HTTP_OK = 200;
  private static final int HTTP_FORBIDDEN = 403;
  private static final int HTTP_NOT_FOUND = 404;
  private static final int HTTP_SERVER_ERROR = 500;
  private static final int CONFLICT_ATTEMPTS = 4;
  private static final int SORT_THREE = 3;
  private static final int EXPECTED_TWO_CATS = 2;

  @TempDir Path tempDir;

  @Test
  void design02_unchangedMd5SkipsPatch_andNewerSchemaOnOneFileStillSyncsOthers() throws Exception {
    MockWebServer server = new MockWebServer();
    Md5Dispatcher dispatcher = new Md5Dispatcher();
    server.setDispatcher(dispatcher);
    server.start();
    try {
      LocalRepository repo = new LocalRepository(tempDir.resolve("d2"));
      repo.saveSyncState(new SyncState(true, null, null));
      ChecklistService svc = new ChecklistService(repo, Clock.fixed(T0, ZoneOffset.UTC));
      svc.initialize();
      svc.createTask("Baseline", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, null);

      DriveHttpClient client =
          new DriveHttpClient(new OkHttpClient(), () -> "tok", server.url("/"));
      DriveSyncEngine engine = new DriveSyncEngine(repo, client, Clock.fixed(T1, ZoneOffset.UTC));
      engine.syncNow();
      int patchesAfterFirst = dispatcher.patchCount.get();

      SyncResult second = engine.syncNow();
      assertEquals(patchesAfterFirst, dispatcher.patchCount.get());
      assertTrue(second.syncEnabled());

      seedRemoteMixedSchema(dispatcher, svc.listTasks().get(0));
      DriveSyncEngine thirdEngine =
          new DriveSyncEngine(repo, client, Clock.fixed(T2, ZoneOffset.UTC));
      assertThrows(SchemaVersionException.class, thirdEngine::syncNow);
      assertTrue(
          new ChecklistService(repo)
              .listTasks().stream().anyMatch(t -> "Compatible Remote Task".equals(t.title())));
    } finally {
      server.shutdown();
    }
  }

  private static void seedRemoteMixedSchema(Md5Dispatcher dispatcher, Task localTask)
      throws IOException {
    String root = dispatcher.rootFolderId;
    dispatcher.putFile(root, ChecklistConstants.NOTES_FILE, "{\"schemaVersion\":99,\"items\":[]}");
    Task remoteTask =
        new Task(
            "remote-1",
            "Compatible Remote Task",
            SeedData.GENERAL_PROJECT_ID,
            SeedData.HIGH_PRIORITY_ID,
            null,
            T2,
            false);
    dispatcher.putFile(
        root,
        ChecklistConstants.TASKS_FILE,
        new JsonStore().toListJson(List.of(localTask, remoteTask), Task.class));
  }

  @Test
  void testCore01_httpErrorsBlankTokenQueryEscapingAndConflictExhaustion() throws Exception {
    MockWebServer server = new MockWebServer();
    AtomicInteger patchCalls = new AtomicInteger();
    AtomicInteger queryCalls = new AtomicInteger();
    server.setDispatcher(errorAndConflictDispatcher(patchCalls, queryCalls));
    server.start();
    try {
      DriveHttpClient blankAuth =
          new DriveHttpClient(new OkHttpClient(), () -> "   ", server.url("/"));
      assertThrows(AuthException.class, () -> blankAuth.findOrCreateFolder("Work", null));

      DriveHttpClient client =
          new DriveHttpClient(new OkHttpClient(), () -> "tok", server.url("/"));
      assertEquals("f1", client.findOrCreateFolder("'Quote'", null));
      assertEquals(1, queryCalls.get());
      assertThrows(SyncException.class, () -> client.downloadFileContent("err403"));
      assertThrows(SyncException.class, () -> client.downloadFileContent("err500"));
      assertThrows(SyncException.class, () -> client.downloadFileContent("missing404"));

      verifyConflictExhaustion(tempDir.resolve("exhaust"), client, patchCalls);
    } finally {
      server.shutdown();
    }
  }

  private static void verifyConflictExhaustion(
      Path dir, DriveHttpClient client, AtomicInteger patchCalls) {
    DriveIoSupport io = new DriveIoSupport(new LocalRepository(dir), client);
    var file = new DriveHttpClient.RemoteFile("stale-meta", "tasks.json", "rev-old", null, false);
    var files = new HashMap<>(Map.of("tasks.json", file));
    assertThrows(
        SyncException.class,
        () ->
            io.uploadJsonWithRetry(
                new SyncCollections.UploadSpec<>(
                    "root", files, "tasks.json", Task.class, List.of(), latest -> latest)));
    assertTrue(patchCalls.get() < CONFLICT_ATTEMPTS);
  }

  private static Dispatcher errorAndConflictDispatcher(
      AtomicInteger patchCalls, AtomicInteger queryCalls) {
    return new Dispatcher() {
      @Override
      public MockResponse dispatch(RecordedRequest req) {
        return routeErrorTestRequest(req, patchCalls, queryCalls);
      }
    };
  }

  private static MockResponse routeErrorTestRequest(
      RecordedRequest req, AtomicInteger patchCalls, AtomicInteger queryCalls) {
    String path = req.getPath() == null ? "" : req.getPath();
    if ("PATCH".equals(req.getMethod())) {
      patchCalls.incrementAndGet();
      return okJson("{\"id\":\"stale-meta\",\"headRevisionId\":\"rev-server\"}");
    }
    if (path.contains("files?")) {
      queryCalls.incrementAndGet();
      assertTrue(URLDecoder.decode(path, StandardCharsets.UTF_8).contains("\\'Quote\\'"));
      return okJson("{\"files\":[{\"id\":\"f1\",\"name\":\"n\"}]}");
    }
    return routeErrorGetPath(path, queryCalls);
  }

  private static MockResponse routeErrorGetPath(String path, AtomicInteger queryCalls) {
    if (path.contains("err403")) {
      return new MockResponse().setResponseCode(HTTP_FORBIDDEN).setBody("forbidden");
    }
    if (path.contains("err500")) {
      return new MockResponse().setResponseCode(HTTP_SERVER_ERROR).setBody("oops");
    }
    if (path.contains("stale-meta")) {
      return path.contains("alt=media")
          ? okJson("{\"schemaVersion\":2,\"items\":[]}")
          : okJson(
              "{\"id\":\"stale-meta\",\"headRevisionId\":\"rev-"
                  + queryCalls.incrementAndGet()
                  + "\"}");
    }
    return new MockResponse().setResponseCode(HTTP_NOT_FOUND);
  }

  private static MockResponse okJson(String body) {
    return new MockResponse().setResponseCode(HTTP_OK).setBody(body);
  }

  @Test
  void testCore02_sharedTemplateAndNoteSyncWithUrlVariants() throws Exception {
    assertEquals(
        "folderABC",
        SharedProjectSync.extractFolderId(
            "https://drive.google.com/drive/folders/folderABC#section"));
    assertEquals(
        "folderQ",
        SharedProjectSync.extractFolderId(
            "https://drive.google.com/open?foo=1&id=folderQ&usp=sharing"));
    assertThrows(IllegalArgumentException.class, () -> SharedProjectSync.extractFolderId("bad id"));

    MockWebServer server = new MockWebServer();
    server.setDispatcher(new SharedDriveTestDispatcher());
    server.start();
    try {
      LocalRepository alice = new LocalRepository(tempDir.resolve("alice"));
      LocalRepository bob = new LocalRepository(tempDir.resolve("bob"));
      alice.saveSyncState(new SyncState(true, null, null));
      bob.saveSyncState(new SyncState(true, null, null));
      Project shared = seedSharedAliceEntities(alice);

      DriveHttpClient aliceClient =
          new DriveHttpClient(new OkHttpClient(), () -> "tokA", server.url("/"));
      DriveHttpClient bobClient =
          new DriveHttpClient(new OkHttpClient(), () -> "tokB", server.url("/"));
      ShareProjectResult share =
          new DriveSyncEngine(alice, aliceClient, Clock.fixed(T0, ZoneOffset.UTC))
              .shareProject(shared.id(), "");

      DriveSyncEngine bobEngine =
          new DriveSyncEngine(bob, bobClient, Clock.fixed(T1, ZoneOffset.UTC));
      bobEngine.joinSharedProject(share.folderId());
      bobEngine.syncNow();
      ChecklistService svcB = new ChecklistService(bob, Clock.fixed(T2, ZoneOffset.UTC));
      assertTrue(svcB.listNotes().stream().anyMatch(n -> "Alice note".equals(n.content())));
      assertTrue(svcB.listTemplates().stream().anyMatch(t -> "Release Tpl".equals(t.name())));
      assertEquals(1, alice.loadNotes().stream().filter(n -> !n.deleted()).count());
      assertEquals(1, alice.loadTemplates().stream().filter(t -> !t.deleted()).count());
    } finally {
      server.shutdown();
    }
  }

  private static Project seedSharedAliceEntities(LocalRepository alice) throws IOException {
    ChecklistService svcA = new ChecklistService(alice, Clock.fixed(T0, ZoneOffset.UTC));
    svcA.initialize();
    Project shared = svcA.createProject("SharedSpecs");
    svcA.createNote("Alice note", shared.id(), SeedData.HIGH_PRIORITY_ID);
    svcA.createTemplate(
        "Release Tpl", List.of(new TemplateItem("Tag", shared.id(), SeedData.HIGH_PRIORITY_ID, 1)));
    return shared;
  }

  @Test
  void syncMerger_deduplicatesCaseInsensitiveCategoriesAndNormalizesLinks() {
    Category winner = new Category("c-new", "Triage", 1, "c-next", T1, false);
    Category olderDup = new Category("c-old", "triage", 2, "c-next", T0, false);
    Category rival = new Category("c-rival", "Other", SORT_THREE, "c-next", T0, false);
    Category target = new Category("c-next", "DoneStage", SORT_THREE + 1, null, T0, false);
    SyncMerger.DedupResult<Category> dedup =
        SyncMerger.deduplicateCategories(List.of(olderDup, winner, rival, target), T1);
    assertEquals("c-new", dedup.idRemap().get("c-old"));
    assertEquals(EXPECTED_TWO_CATS + 1, dedup.items().stream().filter(c -> !c.deleted()).count());
    Category rivalAfter =
        dedup.items().stream().filter(c -> "c-rival".equals(c.id())).findFirst().orElseThrow();
    assertNull(rivalAfter.nextCategoryId());
  }

  private static final class Md5Dispatcher extends Dispatcher {
    final AtomicInteger patchCount = new AtomicInteger();
    final Map<String, StoredFile> filesById = new ConcurrentHashMap<>();
    final Map<String, Map<String, StoredFile>> byFolder = new ConcurrentHashMap<>();
    volatile String rootFolderId;

    void putFile(String folderId, String name, String content) {
      StoredFile existing =
          byFolder.computeIfAbsent(folderId, k -> new ConcurrentHashMap<>()).get(name);
      String id = existing == null ? "file-" + filesById.size() : existing.id;
      StoredFile next = new StoredFile(id, folderId, name, DriveIoSupport.md5Hex(content), content);
      filesById.put(id, next);
      byFolder.get(folderId).put(name, next);
    }

    @Override
    public MockResponse dispatch(RecordedRequest req) {
      String path = req.getPath() == null ? "" : req.getPath();
      String method = req.getMethod();
      return "GET".equals(method) ? dispatchGet(path) : dispatchWrite(method, path, req);
    }

    private MockResponse dispatchGet(String path) {
      if (path.startsWith("/drive/v3/files?")) {
        return handleList(path);
      }
      if (path.startsWith("/drive/v3/files/")) {
        StoredFile f = filesById.get(extractId(path, "/drive/v3/files/"));
        return f == null
            ? new MockResponse().setResponseCode(HTTP_NOT_FOUND)
            : okJson(path.contains("alt=media") ? f.content : f.metaJson());
      }
      return new MockResponse().setResponseCode(HTTP_NOT_FOUND);
    }

    private MockResponse dispatchWrite(String method, String path, RecordedRequest req) {
      if ("POST".equals(method) && path.startsWith("/drive/v3/files")) {
        rootFolderId = "root-1";
        filesById.put(
            rootFolderId,
            new StoredFile(rootFolderId, "root", ChecklistConstants.DRIVE_FOLDER_NAME, "0", ""));
        byFolder.putIfAbsent(rootFolderId, new ConcurrentHashMap<>());
        return okJson("{\"id\":\"" + rootFolderId + "\"}");
      }
      if ("POST".equals(method) && path.startsWith("/upload/drive/v3/files")) {
        return createMultipart(req);
      }
      if ("PATCH".equals(method) && path.startsWith("/upload/drive/v3/files/")) {
        return patchFile(path, req);
      }
      return new MockResponse().setResponseCode(HTTP_NOT_FOUND);
    }

    private MockResponse patchFile(String path, RecordedRequest req) {
      patchCount.incrementAndGet();
      StoredFile old = filesById.get(extractId(path, "/upload/drive/v3/files/"));
      if (old == null) {
        return new MockResponse().setResponseCode(HTTP_NOT_FOUND);
      }
      String body = req.getBody().readUtf8();
      StoredFile updated =
          new StoredFile(old.id, old.folderId, old.name, DriveIoSupport.md5Hex(body), body);
      filesById.put(old.id, updated);
      byFolder.get(old.folderId).put(old.name, updated);
      return okJson(updated.metaJson());
    }

    private MockResponse handleList(String path) {
      String decoded = URLDecoder.decode(path, StandardCharsets.UTF_8);
      if (decoded.contains("application/vnd.google-apps.folder")) {
        String json =
            rootFolderId == null
                ? "{\"files\":[]}"
                : "{\"files\":[{\"id\":\"" + rootFolderId + "\",\"name\":\"GavelChecklistData\"}]}";
        return okJson(json);
      }
      Map<String, StoredFile> map = byFolder.getOrDefault(rootFolderId, Map.of());
      String entries = String.join(",", map.values().stream().map(StoredFile::metaJson).toList());
      return okJson("{\"files\":[" + entries + "]}");
    }

    private MockResponse createMultipart(RecordedRequest req) {
      String ct = Objects.requireNonNull(req.getHeader("Content-Type"));
      String boundary = ct.substring(ct.indexOf("boundary=") + "boundary=".length());
      String[] chunks = req.getBody().readUtf8().split("--" + boundary);
      String metaRaw = extractBody(chunks[1]);
      String dataRaw = extractBody(chunks[2]);
      int nameIdx = metaRaw.indexOf("\"name\":\"") + "\"name\":\"".length();
      String name = metaRaw.substring(nameIdx, metaRaw.indexOf('"', nameIdx));
      String id = "f-" + (filesById.size() + 1);
      StoredFile created =
          new StoredFile(id, rootFolderId, name, DriveIoSupport.md5Hex(dataRaw), dataRaw);
      filesById.put(id, created);
      byFolder.computeIfAbsent(rootFolderId, k -> new ConcurrentHashMap<>()).put(name, created);
      return okJson(created.metaJson());
    }

    private static String extractBody(String part) {
      int idx = part.indexOf("\r\n\r\n");
      String body = part.substring(idx + "\r\n\r\n".length());
      return body.endsWith("\r\n") ? body.substring(0, body.length() - 2) : body;
    }

    private static String extractId(String path, String prefix) {
      String rest = path.substring(prefix.length());
      int q = rest.indexOf('?');
      return q >= 0 ? rest.substring(0, q) : rest;
    }

    private record StoredFile(String id, String folderId, String name, String md5, String content) {
      String metaJson() {
        return "{\"id\":\""
            + id
            + "\",\"name\":\""
            + name
            + "\",\"headRevisionId\":\""
            + md5
            + "\",\"md5Checksum\":\""
            + md5
            + "\"}";
      }
    }
  }
}
