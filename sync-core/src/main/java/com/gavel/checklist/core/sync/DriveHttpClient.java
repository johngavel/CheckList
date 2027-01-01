/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import com.gavel.checklist.core.storage.GsonFactory;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** Minimal OkHttp client for Google Drive REST v3 {@code drive} operations. */
public final class DriveHttpClient {

  private static final String DEFAULT_BASE_URL = "https://www.googleapis.com";
  private static final String FOLDER_MIME_TYPE = "application/vnd.google-apps.folder";
  private static final String JSON_MIME_TYPE = "application/json";
  private static final MediaType JSON_MEDIA = MediaType.get("application/json; charset=utf-8");
  private static final MediaType MULTIPART_RELATED = MediaType.get("multipart/related");
  private static final int HTTP_UNAUTHORIZED = 401;
  private static final int HTTP_FORBIDDEN = 403;
  private static final int HTTP_NOT_FOUND = 404;
  private static final int PAGE_SIZE = 1000;

  private final OkHttpClient httpClient;
  private final AuthTokenProvider tokenProvider;
  private final HttpUrl baseUrl;
  private final Gson gson;

  /** Metadata summary for a Google Drive file or folder. */
  public record RemoteFile(
      String id, String name, String headRevisionId, String md5Checksum, Boolean trashed) {

    /** Returns the best available optimistic concurrency token for this file. */
    public String versionToken() {
      if (headRevisionId != null && !headRevisionId.isBlank()) {
        return headRevisionId;
      }
      return md5Checksum != null && !md5Checksum.isBlank() ? md5Checksum : null;
    }
  }

  /** Raised when a remote Drive file changed between download and upload. */
  public static final class RemoteConflictException extends Exception {
    /** Creates a conflict exception for {@code filename}. */
    public RemoteConflictException(String filename) {
      super("Remote file changed concurrently: " + filename);
    }
  }

  /** Creates a client targeting Google Drive production endpoints. */
  public DriveHttpClient(AuthTokenProvider tokenProvider) {
    this(
        DriveTransportSupport.defaultHttpClient(),
        tokenProvider,
        Objects.requireNonNull(HttpUrl.parse(DEFAULT_BASE_URL)));
  }

  /** Creates a client with injectable {@link OkHttpClient} and base {@link HttpUrl} for tests. */
  public DriveHttpClient(
      OkHttpClient httpClient, AuthTokenProvider tokenProvider, HttpUrl baseUrl) {
    this.httpClient = Objects.requireNonNull(httpClient, "httpClient must not be null");
    this.tokenProvider = Objects.requireNonNull(tokenProvider, "tokenProvider must not be null");
    this.baseUrl = Objects.requireNonNull(baseUrl, "baseUrl must not be null");
    this.gson = GsonFactory.getGson();
  }

  /** Ensures the target Drive folder exists and returns its Drive file ID. */
  public String findOrCreateFolder(String folderName, String cachedFolderId)
      throws AuthException, SyncException {
    if (cachedFolderId != null && !cachedFolderId.isBlank() && isFolderAlive(cachedFolderId)) {
      return cachedFolderId;
    }
    String existingId = findFolderByName(folderName);
    if (existingId != null) {
      return existingId;
    }
    return createFolder(folderName);
  }

  /** Lists active (non-trashed) child files by filename inside {@code folderId}. */
  public Map<String, String> listFiles(String folderId) throws AuthException, SyncException {
    Map<String, RemoteFile> entries = listFileEntries(folderId);
    Map<String, String> ids = new HashMap<>(entries.size());
    for (Map.Entry<String, RemoteFile> entry : entries.entrySet()) {
      ids.put(entry.getKey(), entry.getValue().id());
    }
    return Map.copyOf(ids);
  }

  /** Lists active (non-trashed) child file metadata entries by filename inside {@code folderId}. */
  public Map<String, RemoteFile> listFileEntries(String folderId)
      throws AuthException, SyncException {
    Map<String, RemoteFile> byName = new HashMap<>();
    String pageToken = null;
    String query =
        "'" + DriveTransportSupport.escapeQuery(folderId) + "' in parents and trashed = false";
    do {
      HttpUrl.Builder url =
          baseUrl
              .newBuilder()
              .addPathSegments("drive/v3/files")
              .addQueryParameter("q", query)
              .addQueryParameter("spaces", "drive")
              .addQueryParameter("supportsAllDrives", "true")
              .addQueryParameter("includeItemsFromAllDrives", "true")
              .addQueryParameter("orderBy", "createdTime asc")
              .addQueryParameter(
                  "fields", "nextPageToken,files(id,name,headRevisionId,md5Checksum)")
              .addQueryParameter("pageSize", Integer.toString(PAGE_SIZE));
      if (pageToken != null) {
        url.addQueryParameter("pageToken", pageToken);
      }
      DriveFileList page =
          executeJson(new Request.Builder().url(url.build()).get(), DriveFileList.class);
      if (page.files() != null) {
        for (RemoteFile ref : page.files()) {
          if (ref != null && ref.name() != null && ref.id() != null) {
            byName.putIfAbsent(ref.name(), ref);
          }
        }
      }
      pageToken = page.nextPageToken();
    } while (pageToken != null && !pageToken.isBlank());
    return Map.copyOf(byName);
  }

  /** Downloads a file's raw UTF-8 text content by Drive file ID. */
  public String downloadFileContent(String fileId) throws AuthException, SyncException {
    HttpUrl url =
        baseUrl
            .newBuilder()
            .addPathSegments("drive/v3/files")
            .addPathSegment(fileId)
            .addQueryParameter("alt", "media")
            .addQueryParameter("supportsAllDrives", "true")
            .build();
    return executeText(new Request.Builder().url(url).get());
  }

  /** Creates a new JSON file inside {@code folderId} and returns its new Drive file ID. */
  public String createJsonFile(String folderId, String filename, String jsonContent)
      throws AuthException, SyncException {
    return createJsonFileWithMeta(folderId, filename, jsonContent).id();
  }

  /** Creates a new JSON file inside {@code folderId} and returns its metadata. */
  public RemoteFile createJsonFileWithMeta(String folderId, String filename, String jsonContent)
      throws AuthException, SyncException {
    HttpUrl url =
        baseUrl
            .newBuilder()
            .addPathSegments("upload/drive/v3/files")
            .addQueryParameter("uploadType", "multipart")
            .addQueryParameter("supportsAllDrives", "true")
            .addQueryParameter("fields", "id,name,headRevisionId,md5Checksum")
            .build();
    String metadataJson =
        gson.toJson(new CreateFileMetadata(filename, List.of(folderId), JSON_MIME_TYPE));
    MultipartBody body =
        new MultipartBody.Builder()
            .setType(MULTIPART_RELATED)
            .addPart(RequestBody.create(metadataJson, JSON_MEDIA))
            .addPart(RequestBody.create(jsonContent, JSON_MEDIA))
            .build();
    return executeJson(new Request.Builder().url(url).post(body), RemoteFile.class);
  }

  /** Overwrites an existing Drive JSON file's content using media upload. */
  public void updateJsonFile(String fileId, String jsonContent)
      throws AuthException, SyncException {
    HttpUrl url =
        baseUrl
            .newBuilder()
            .addPathSegments("upload/drive/v3/files")
            .addPathSegment(fileId)
            .addQueryParameter("uploadType", "media")
            .addQueryParameter("supportsAllDrives", "true")
            .build();
    RequestBody body = RequestBody.create(jsonContent, JSON_MEDIA);
    executeText(new Request.Builder().url(url).patch(body));
  }

  /**
   * Verifies that {@code current} has not changed remotely before uploading {@code jsonContent}.
   *
   * @throws RemoteConflictException if the remote revision/checksum changed since download
   */
  public RemoteFile updateJsonFileChecked(RemoteFile current, String jsonContent)
      throws AuthException, SyncException, RemoteConflictException {
    String expected = current.versionToken();
    if (expected != null) {
      RemoteFile latest = getFileMetadata(current.id());
      String actual = latest.versionToken();
      if (actual != null && !expected.equals(actual)) {
        throw new RemoteConflictException(current.name());
      }
    }
    HttpUrl url =
        baseUrl
            .newBuilder()
            .addPathSegments("upload/drive/v3/files")
            .addPathSegment(current.id())
            .addQueryParameter("uploadType", "media")
            .addQueryParameter("supportsAllDrives", "true")
            .addQueryParameter("fields", "id,name,headRevisionId,md5Checksum")
            .build();
    RequestBody body = RequestBody.create(jsonContent, JSON_MEDIA);
    return executeJson(new Request.Builder().url(url).patch(body), RemoteFile.class);
  }

  /** Fetches Drive metadata for a file or folder by ID. */
  public RemoteFile getFileMetadata(String fileId) throws AuthException, SyncException {
    HttpUrl url =
        baseUrl
            .newBuilder()
            .addPathSegments("drive/v3/files")
            .addPathSegment(fileId)
            .addQueryParameter("supportsAllDrives", "true")
            .addQueryParameter("fields", "id,name,headRevisionId,md5Checksum,trashed")
            .build();
    RemoteFile ref = executeJson(new Request.Builder().url(url).get(), RemoteFile.class);
    if (ref == null || ref.id() == null || Boolean.TRUE.equals(ref.trashed())) {
      throw new SyncException("Drive file or folder is unavailable or trashed: " + fileId);
    }
    return ref;
  }

  /** Grants writer permission on {@code folderId} to {@code collaboratorEmail}. */
  public void grantFolderWriterPermission(String folderId, String collaboratorEmail)
      throws AuthException, SyncException {
    if (collaboratorEmail == null || collaboratorEmail.isBlank()) {
      return;
    }
    HttpUrl url =
        baseUrl
            .newBuilder()
            .addPathSegments("drive/v3/files")
            .addPathSegment(folderId)
            .addPathSegments("permissions")
            .addQueryParameter("supportsAllDrives", "true")
            .addQueryParameter("sendNotificationEmail", "true")
            .build();
    String body = gson.toJson(new PermissionRequest("user", "writer", collaboratorEmail.trim()));
    executeText(new Request.Builder().url(url).post(RequestBody.create(body, JSON_MEDIA)));
  }

  /** Accessibility and ownership status of a Drive folder. */
  public record FolderStatus(boolean accessible, boolean ownedByMe) {}

  /** Checks whether {@code folderId} is accessible, untrashed, and owned by the current user. */
  public FolderStatus inspectFolder(String folderId) throws AuthException, SyncException {
    HttpUrl url =
        baseUrl
            .newBuilder()
            .addPathSegments("drive/v3/files")
            .addPathSegment(folderId)
            .addQueryParameter("supportsAllDrives", "true")
            .addQueryParameter("fields", "id,name,trashed,ownedByMe")
            .build();
    Request request =
        DriveTransportSupport.authorizedRequest(
            tokenProvider, new Request.Builder().url(url).get());
    try (Response response = httpClient.newCall(request).execute()) {
      int code = response.code();
      if (code == HTTP_NOT_FOUND || code == HTTP_FORBIDDEN) {
        return new FolderStatus(false, false);
      }
      if (code == HTTP_UNAUTHORIZED) {
        DriveTransportSupport.invalidateBearer(tokenProvider, request);
        throw new AuthException("Google Drive authorization expired (HTTP 401)");
      }
      if (!response.isSuccessful()) {
        throw new SyncException("Failed to verify Drive folder: HTTP " + code, code);
      }
      return parseFolderStatus(DriveTransportSupport.readBody(response));
    } catch (IOException ex) {
      throw new SyncException("Network error verifying Drive folder", ex);
    }
  }

  /** Checks whether {@code cachedFolderId} exists and is not trashed in Google Drive. */
  private boolean isFolderAlive(String folderId) throws AuthException, SyncException {
    return inspectFolder(folderId).accessible();
  }

  private FolderStatus parseFolderStatus(String raw) throws SyncException {
    try {
      FolderMeta ref = gson.fromJson(raw, FolderMeta.class);
      boolean alive = ref != null && ref.id() != null && !Boolean.TRUE.equals(ref.trashed());
      boolean owned = alive && Boolean.TRUE.equals(ref.ownedByMe());
      return new FolderStatus(alive, owned);
    } catch (JsonParseException ex) {
      throw new SyncException("Malformed Drive folder response", ex);
    }
  }

  private String findFolderByName(String folderName) throws AuthException, SyncException {
    String query =
        "'root' in parents and name = '"
            + DriveTransportSupport.escapeQuery(folderName)
            + "' and mimeType = '"
            + FOLDER_MIME_TYPE
            + "' and trashed = false";
    String pageToken = null;
    do {
      HttpUrl.Builder url =
          baseUrl
              .newBuilder()
              .addPathSegments("drive/v3/files")
              .addQueryParameter("q", query)
              .addQueryParameter("spaces", "drive")
              .addQueryParameter("supportsAllDrives", "true")
              .addQueryParameter("includeItemsFromAllDrives", "true")
              .addQueryParameter("orderBy", "createdTime asc")
              .addQueryParameter("fields", "nextPageToken,files(id,name)")
              .addQueryParameter("pageSize", Integer.toString(PAGE_SIZE));
      if (pageToken != null) {
        url.addQueryParameter("pageToken", pageToken);
      }
      DriveFileList list =
          executeJson(new Request.Builder().url(url.build()).get(), DriveFileList.class);
      if (list.files() != null) {
        for (RemoteFile ref : list.files()) {
          if (ref != null && ref.id() != null) {
            return ref.id();
          }
        }
      }
      pageToken = list.nextPageToken();
    } while (pageToken != null && !pageToken.isBlank());
    return null;
  }

  /** Creates a Google Drive folder with {@code folderName} and returns its file ID. */
  public String createFolder(String folderName) throws AuthException, SyncException {
    HttpUrl url =
        baseUrl
            .newBuilder()
            .addPathSegments("drive/v3/files")
            .addQueryParameter("fields", "id")
            .build();
    String json = gson.toJson(new CreateFolderRequest(folderName, FOLDER_MIME_TYPE));
    RemoteFile created =
        executeJson(
            new Request.Builder().url(url).post(RequestBody.create(json, JSON_MEDIA)),
            RemoteFile.class);
    if (created.id() == null || created.id().isBlank()) {
      throw new SyncException("Drive folder creation did not return an ID");
    }
    return created.id();
  }

  private <T> T executeJson(Request.Builder builder, Class<T> type)
      throws AuthException, SyncException {
    return DriveTransportSupport.executeJson(httpClient, tokenProvider, gson, builder, type);
  }

  private String executeText(Request.Builder builder) throws AuthException, SyncException {
    return DriveTransportSupport.executeText(httpClient, tokenProvider, builder);
  }

  private record FolderMeta(String id, Boolean trashed, Boolean ownedByMe) {}

  private record DriveFileList(List<RemoteFile> files, String nextPageToken) {}

  private record CreateFolderRequest(String name, String mimeType) {}

  private record CreateFileMetadata(String name, List<String> parents, String mimeType) {}

  private record PermissionRequest(String type, String role, String emailAddress) {}
}
