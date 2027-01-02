/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.RecurringTaskInput;
import com.gavel.checklist.core.storage.LocalRepository;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SharedProjectRecoveryTest {

  private static final Instant T0 = Instant.parse("2026-12-21T10:00:00Z");
  private static final Instant T1 = Instant.parse("2026-12-21T11:00:00Z");
  private static final int HTTP_OK = 200;
  private static final int HTTP_NOT_FOUND = 404;
  private static final int LOG_YEAR = 2026;
  private static final long FUTURE_OFFSET_SEC = 60L;

  @TempDir Path tempDir;

  @Test
  void syncSharedProject_whenRemoteDescriptorDeleted_convertsWithDeterministicIds()
      throws Exception {
    LocalRepository repo1 = new LocalRepository(tempDir.resolve("deleted-desc-1"));
    ChecklistService svc1 = new ChecklistService(repo1, Clock.fixed(T0, ZoneOffset.UTC));
    svc1.initialize();
    Project shared1 = seedSharedProject(repo1, svc1);

    LocalRepository repo2 = new LocalRepository(tempDir.resolve("deleted-desc-2"));
    ChecklistService svc2 = new ChecklistService(repo2, Clock.fixed(T0, ZoneOffset.UTC));
    svc2.initialize();
    repo2.saveProjects(repo1.loadProjects(), T0);
    repo2.saveTasks(repo1.loadTasks(), T0);

    DriveHttpClient client = buildDeletedDescriptorClient(shared1);
    SharedProjectSync sync1 =
        new SharedProjectSync(repo1, client, new DriveIoSupport(repo1, client));
    SharedProjectSync sync2 =
        new SharedProjectSync(repo2, client, new DriveIoSupport(repo2, client));

    assertTrue(sync1.syncSharedProject(shared1, T1).convertedToPrivate());
    assertTrue(sync2.syncSharedProject(shared1, T1).convertedToPrivate());

    Project copy1 = findPrivateCopy(svc1, "Team Space");
    Project copy2 = findPrivateCopy(svc2, "Team Space");
    assertEquals(copy1.id(), copy2.id());
    assertEquals(svc1.listTasks().get(0).id(), svc2.listTasks().get(0).id());
    assertEquals(1, svc1.listRecurringTasks().size());
    assertEquals(1, svc1.listNotes().size());
    assertEquals(1, svc1.listTemplates().size());
    assertEquals(1, svc1.listCompletedLogs(LOG_YEAR).size());
  }

  @Test
  void syncSharedProject_whenCollaboratorOwnsFileInTrashedFolder_recovers() throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve("owned-file-trashed"));
    ChecklistService svc = new ChecklistService(repo, Clock.fixed(T0, ZoneOffset.UTC));
    svc.initialize();
    Project shared = seedSharedProject(repo, svc);

    DriveHttpClient trashedClient = buildTrashedFolderClient();
    SharedProjectSync sync =
        new SharedProjectSync(repo, trashedClient, new DriveIoSupport(repo, trashedClient));
    assertTrue(sync.syncSharedProject(shared, T1).convertedToPrivate());
    findPrivateCopy(svc, "Team Space");
    assertEquals(1, svc.listTasks().size());
  }

  @Test
  void notifyOwnerLeaving_beatsFutureRemoteTimestamp() throws Exception {
    LocalRepository ownerRepo = new LocalRepository(tempDir.resolve("owner-skew"));
    ChecklistService ownerSvc = new ChecklistService(ownerRepo, Clock.fixed(T0, ZoneOffset.UTC));
    ownerSvc.initialize();
    Project ownerShared = seedSharedProject(ownerRepo, ownerSvc);
    AtomicReference<String> uploadedBody = new AtomicReference<>();
    DriveHttpClient ownerClient = buildOwnerSkewClient(ownerShared, uploadedBody);
    assertTrue(
        SharedProjectRecovery.notifyOwnerLeaving(
            ownerRepo,
            ownerClient,
            new DriveIoSupport(ownerRepo, ownerClient),
            ownerShared.id(),
            T1));
    assertTrue(
        uploadedBody.get().contains("\"deleted\": true")
            || uploadedBody.get().contains("\"deleted\":true"));
  }

  private static Project seedSharedProject(LocalRepository repo, ChecklistService svc)
      throws Exception {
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
    svc.createTask("Shared Task", shared.id(), high.id(), LocalDate.of(LOG_YEAR, 6, 1));
    var done = svc.createTask("Done Task", shared.id(), low.id(), null);
    svc.completeTask(done.id());
    svc.createRecurringTask(
        new RecurringTaskInput(
            "Weekly Sync",
            shared.id(),
            high.id(),
            LocalDate.of(LOG_YEAR, 6, 1),
            RecurrenceFrequency.WEEKLY,
            null));
    svc.createNote("Shared Note", shared.id(), high.id());
    svc.createTemplate(
        "Team Template", List.of(new TemplateItem("Item 1", shared.id(), high.id(), 0)));
    return new Project(shared.id(), shared.name(), "shared-folder-99", T0, false);
  }

  private static Project findPrivateCopy(ChecklistService svc, String name) throws Exception {
    return svc.listProjects().stream()
        .filter(p -> name.equals(p.name()) && !p.isShared())
        .findFirst()
        .orElseThrow();
  }

  private static DriveHttpClient buildDeletedDescriptorClient(Project shared) {
    String deletedJson =
        "{\"schemaVersion\":2,\"items\":[{\"id\":\""
            + shared.id()
            + "\",\"name\":\"Team Space\",\"sharedFolderId\":\""
            + shared.sharedFolderId()
            + "\",\"updatedAt\":\""
            + T1
            + "\",\"deleted\":true}]}";
    OkHttpClient http =
        new OkHttpClient.Builder()
            .addInterceptor(
                chain -> {
                  String path = chain.request().url().encodedPath();
                  String query = chain.request().url().encodedQuery();
                  if (path.endsWith("/files") && query != null) {
                    return jsonOk(
                        chain.request(),
                        "{\"files\":[{\"id\":\"pfile-1\",\"name\":\"project.json\","
                            + "\"md5Checksum\":\"m1\",\"headRevisionId\":\"r1\"}]}");
                  }
                  if (path.endsWith("/pfile-1")
                      && "media".equals(chain.request().url().queryParameter("alt"))) {
                    return jsonOk(chain.request(), deletedJson);
                  }
                  return jsonOk(
                      chain.request(),
                      "{\"id\":\"pfile-1\",\"name\":\"project.json\",\"headRevisionId\":\"r1\"}");
                })
            .build();
    return new DriveHttpClient(http, () -> "tok", HttpUrl.get("https://drive.test/"));
  }

  private static DriveHttpClient buildTrashedFolderClient() {
    OkHttpClient http =
        new OkHttpClient.Builder()
            .addInterceptor(
                chain -> {
                  String path = chain.request().url().encodedPath();
                  String query = chain.request().url().encodedQuery();
                  if (path.endsWith("/files") && query != null) {
                    return jsonOk(
                        chain.request(),
                        "{\"files\":[{\"id\":\"nfile-1\",\"name\":\"notes.json\","
                            + "\"md5Checksum\":\"m1\",\"headRevisionId\":\"r1\"}]}");
                  }
                  return new Response.Builder()
                      .request(chain.request())
                      .protocol(Protocol.HTTP_1_1)
                      .code(HTTP_NOT_FOUND)
                      .message("Not Found")
                      .body(
                          ResponseBody.create(
                              "{\"error\":{\"code\":404}}", MediaType.get("application/json")))
                      .build();
                })
            .build();
    return new DriveHttpClient(http, () -> "tok", HttpUrl.get("https://drive.test/"));
  }

  private static DriveHttpClient buildOwnerSkewClient(
      Project ownerShared, AtomicReference<String> uploadedBody) {
    Instant futureRemote = T1.plusSeconds(FUTURE_OFFSET_SEC);
    String activeRemoteJson =
        "{\"schemaVersion\":2,\"items\":[{\"id\":\""
            + ownerShared.id()
            + "\",\"name\":\"Team Space\",\"sharedFolderId\":\""
            + ownerShared.sharedFolderId()
            + "\",\"updatedAt\":\""
            + futureRemote
            + "\",\"deleted\":false}]}";
    OkHttpClient http =
        new OkHttpClient.Builder()
            .addInterceptor(
                chain -> handleOwnerSkewRequest(chain.request(), activeRemoteJson, uploadedBody))
            .build();
    return new DriveHttpClient(http, () -> "tok", HttpUrl.get("https://drive.test/"));
  }

  private static Response handleOwnerSkewRequest(
      Request req, String activeRemoteJson, AtomicReference<String> uploadedBody)
      throws java.io.IOException {
    if ("GET".equals(req.method())) {
      return handleOwnerSkewGet(req, activeRemoteJson);
    }
    Buffer buf = new Buffer();
    okhttp3.RequestBody body = req.body();
    if (body != null) {
      body.writeTo(buf);
    }
    uploadedBody.set(buf.readUtf8());
    return jsonOk(req, "{\"id\":\"pfile-1\",\"name\":\"project.json\",\"headRevisionId\":\"r2\"}");
  }

  private static Response handleOwnerSkewGet(Request req, String activeRemoteJson) {
    String path = req.url().encodedPath();
    String query = req.url().encodedQuery();
    if (path.endsWith("/files") && query != null) {
      return jsonOk(
          req,
          "{\"files\":[{\"id\":\"pfile-1\",\"name\":\"project.json\","
              + "\"md5Checksum\":\"m1\",\"headRevisionId\":\"r1\"}]}");
    }
    if (path.endsWith("/pfile-1") && "media".equals(req.url().queryParameter("alt"))) {
      return jsonOk(req, activeRemoteJson);
    }
    return jsonOk(
        req,
        "{\"id\":\"pfile-1\",\"name\":\"project.json\","
            + "\"ownedByMe\":true,\"trashed\":false,\"headRevisionId\":\"r1\"}");
  }

  private static Response jsonOk(Request req, String body) {
    return new Response.Builder()
        .request(req)
        .protocol(Protocol.HTTP_1_1)
        .code(HTTP_OK)
        .message("OK")
        .body(ResponseBody.create(body, MediaType.get("application/json")))
        .build();
  }
}
