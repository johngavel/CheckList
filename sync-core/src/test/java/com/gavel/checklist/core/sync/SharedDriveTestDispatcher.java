/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.storage.JsonStore;
import com.google.gson.Gson;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.RecordedRequest;

/** Lightweight multi-user Google Drive REST v3 dispatcher for sync-core tests. */
final class SharedDriveTestDispatcher extends Dispatcher {

  private static final int HTTP_OK = 200;
  private static final int HTTP_NOT_FOUND = 404;

  private final Gson gson = new Gson();
  private final JsonStore jsonStore = new JsonStore();
  private final AtomicInteger seq = new AtomicInteger(1);
  private final Map<String, String> ownerRootByToken = new ConcurrentHashMap<>();
  private final Map<String, Map<String, FileObj>> filesByFolder = new ConcurrentHashMap<>();
  private final Map<String, FileObj> filesById = new ConcurrentHashMap<>();

  List<Category> readCategories(String folderId) throws IOException {
    FileObj obj =
        filesByFolder.getOrDefault(folderId, Map.of()).get(ChecklistConstants.CATEGORIES_FILE);
    return obj == null ? List.of() : jsonStore.parseListJson(obj.content, Category.class);
  }

  String folderIdForToken(String token) {
    return ownerRootByToken.get("Bearer " + token);
  }

  List<Task> readTasks(String folderId) throws IOException {
    FileObj obj = filesByFolder.getOrDefault(folderId, Map.of()).get(ChecklistConstants.TASKS_FILE);
    return obj == null ? List.of() : jsonStore.parseListJson(obj.content, Task.class);
  }

  @Override
  public MockResponse dispatch(RecordedRequest request) {
    String token = Objects.requireNonNull(request.getHeader("Authorization"));
    String path = Objects.requireNonNull(request.getPath());
    String method = request.getMethod();
    if ("GET".equals(method)) {
      return dispatchGet(token, path);
    }
    return dispatchWrite(token, method, path, request);
  }

  private MockResponse dispatchGet(String token, String path) {
    if (path.startsWith("/drive/v3/files?")) {
      return handleList(token, path);
    }
    if (path.startsWith("/drive/v3/files/")) {
      String id = extractSegment(path, "/drive/v3/files/");
      FileObj file = filesById.get(id);
      if (file == null) {
        return new MockResponse().setResponseCode(HTTP_NOT_FOUND);
      }
      return path.contains("alt=media")
          ? new MockResponse().setResponseCode(HTTP_OK).setBody(file.content)
          : jsonResponse(file.metaJson());
    }
    return new MockResponse().setResponseCode(HTTP_NOT_FOUND);
  }

  private MockResponse dispatchWrite(
      String token, String method, String path, RecordedRequest request) {
    if (path.startsWith("/drive/v3/files/") && path.contains("/permissions")) {
      return jsonResponse("{\"id\":\"perm-1\"}");
    }
    if ("POST".equals(method) && path.startsWith("/upload/drive/v3/files")) {
      return handleMultipartCreate(request);
    }
    if ("POST".equals(method) && path.startsWith("/drive/v3/files")) {
      return handleJsonCreate(token, request);
    }
    if ("PATCH".equals(method) && path.startsWith("/upload/drive/v3/files/")) {
      return handleMediaPatch(path, request);
    }
    return new MockResponse().setResponseCode(HTTP_NOT_FOUND);
  }

  private MockResponse handleList(String token, String path) {
    String decoded = URLDecoder.decode(path, StandardCharsets.UTF_8);
    if (decoded.contains("application/vnd.google-apps.folder")) {
      String existing = ownerRootByToken.get(token);
      String body =
          existing == null
              ? "{\"files\":[]}"
              : "{\"files\":[{\"id\":\""
                  + existing
                  + "\",\"name\":\""
                  + ChecklistConstants.DRIVE_FOLDER_NAME
                  + "\"}]}";
      return jsonResponse(body);
    }
    String folderId = extractParentFolderId(path);
    Map<String, FileObj> map = filesByFolder.get(folderId);
    if (map == null) {
      return new MockResponse().setResponseCode(HTTP_NOT_FOUND);
    }
    String filesJson = String.join(",", map.values().stream().map(FileObj::metaJson).toList());
    return jsonResponse("{\"files\":[" + filesJson + "]}");
  }

  @SuppressWarnings("unchecked")
  private MockResponse handleJsonCreate(String token, RecordedRequest request) {
    Map<String, Object> meta = gson.fromJson(request.getBody().readUtf8(), Map.class);
    String name = (String) meta.get("name");
    String id = "folder-" + seq.getAndIncrement();
    if (ChecklistConstants.DRIVE_FOLDER_NAME.equals(name)) {
      ownerRootByToken.put(token, id);
    }
    FileObj folder = new FileObj(id, "root", name, "rev-0", "");
    filesById.put(id, folder);
    filesByFolder.put(id, new ConcurrentHashMap<>());
    return jsonResponse("{\"id\":\"" + id + "\",\"name\":\"" + name + "\"}");
  }

  private MockResponse handleMediaPatch(String path, RecordedRequest request) {
    String id = extractSegment(path, "/upload/drive/v3/files/");
    FileObj old = filesById.get(id);
    if (old == null) {
      return new MockResponse().setResponseCode(HTTP_NOT_FOUND);
    }
    FileObj next =
        new FileObj(
            id,
            old.folderId,
            old.name,
            "rev-" + seq.getAndIncrement(),
            request.getBody().readUtf8());
    filesById.put(id, next);
    filesByFolder.get(old.folderId).put(old.name, next);
    return jsonResponse(next.metaJson());
  }

  @SuppressWarnings("unchecked")
  private MockResponse handleMultipartCreate(RecordedRequest request) {
    String contentType = Objects.requireNonNull(request.getHeader("Content-Type"));
    String boundary =
        contentType.substring(contentType.indexOf("boundary=") + "boundary=".length());
    String raw = request.getBody().readUtf8();
    List<String> parts = extractMultipartBodies(raw, boundary);
    Map<String, Object> meta = gson.fromJson(parts.get(0), Map.class);
    String name = (String) meta.get("name");
    List<String> parents = (List<String>) meta.get("parents");
    String folderId = parents.get(0);
    String id = "file-" + seq.getAndIncrement();
    FileObj created = new FileObj(id, folderId, name, "rev-" + seq.getAndIncrement(), parts.get(1));
    filesById.put(id, created);
    filesByFolder
        .computeIfAbsent(folderId, ignored -> new ConcurrentHashMap<>())
        .put(name, created);
    return jsonResponse(created.metaJson());
  }

  private static List<String> extractMultipartBodies(String raw, String boundary) {
    List<String> parts = new ArrayList<>();
    for (String chunk : raw.split("--" + boundary)) {
      int headerEnd = chunk.indexOf("\r\n\r\n");
      if (headerEnd >= 0) {
        String body = chunk.substring(headerEnd + "\r\n\r\n".length());
        parts.add(body.endsWith("\r\n") ? body.substring(0, body.length() - 2) : body);
      }
    }
    return parts;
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
        .setResponseCode(HTTP_OK)
        .setHeader("Content-Type", "application/json")
        .setBody(json);
  }

  private record FileObj(String id, String folderId, String name, String revision, String content) {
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
