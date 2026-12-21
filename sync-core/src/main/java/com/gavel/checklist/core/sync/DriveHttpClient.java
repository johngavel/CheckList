/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import com.gavel.checklist.core.storage.GsonFactory;
import com.google.gson.Gson;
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
import okhttp3.ResponseBody;

/** Minimal OkHttp client for Google Drive REST v3 {@code drive.file} operations. */
public final class DriveHttpClient {

  private static final String DEFAULT_BASE_URL = "https://www.googleapis.com";
  private static final String FOLDER_MIME_TYPE = "application/vnd.google-apps.folder";
  private static final String JSON_MIME_TYPE = "application/json";
  private static final MediaType JSON_MEDIA = MediaType.get("application/json; charset=utf-8");
  private static final MediaType MULTIPART_RELATED = MediaType.get("multipart/related");
  private static final int HTTP_UNAUTHORIZED = 401;
  private static final int HTTP_NOT_FOUND = 404;
  private static final int PAGE_SIZE = 1000;

  private final OkHttpClient httpClient;
  private final AuthTokenProvider tokenProvider;
  private final HttpUrl baseUrl;
  private final Gson gson;

  /** Creates a client targeting Google Drive production endpoints. */
  public DriveHttpClient(AuthTokenProvider tokenProvider) {
    this(
        new OkHttpClient(), tokenProvider, Objects.requireNonNull(HttpUrl.parse(DEFAULT_BASE_URL)));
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
    Map<String, String> byName = new HashMap<>();
    String pageToken = null;
    String query = "'" + escapeQuery(folderId) + "' in parents and trashed = false";
    do {
      HttpUrl.Builder url =
          baseUrl
              .newBuilder()
              .addPathSegments("drive/v3/files")
              .addQueryParameter("q", query)
              .addQueryParameter("spaces", "drive")
              .addQueryParameter("fields", "nextPageToken,files(id,name)")
              .addQueryParameter("pageSize", Integer.toString(PAGE_SIZE));
      if (pageToken != null) {
        url.addQueryParameter("pageToken", pageToken);
      }
      DriveFileList page =
          executeJson(new Request.Builder().url(url.build()).get(), DriveFileList.class);
      if (page.files() != null) {
        for (DriveFileRef ref : page.files()) {
          if (ref.name() != null && ref.id() != null) {
            byName.put(ref.name(), ref.id());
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
            .build();
    return executeText(new Request.Builder().url(url).get());
  }

  /** Creates a new JSON file inside {@code folderId} and returns its new Drive file ID. */
  public String createJsonFile(String folderId, String filename, String jsonContent)
      throws AuthException, SyncException {
    HttpUrl url =
        baseUrl
            .newBuilder()
            .addPathSegments("upload/drive/v3/files")
            .addQueryParameter("uploadType", "multipart")
            .addQueryParameter("fields", "id")
            .build();
    String metadataJson =
        gson.toJson(new CreateFileMetadata(filename, List.of(folderId), JSON_MIME_TYPE));
    MultipartBody body =
        new MultipartBody.Builder()
            .setType(MULTIPART_RELATED)
            .addPart(RequestBody.create(metadataJson, JSON_MEDIA))
            .addPart(RequestBody.create(jsonContent, JSON_MEDIA))
            .build();
    DriveFileRef created =
        executeJson(new Request.Builder().url(url).post(body), DriveFileRef.class);
    return created.id();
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
            .build();
    RequestBody body = RequestBody.create(jsonContent, JSON_MEDIA);
    executeText(new Request.Builder().url(url).patch(body));
  }

  private boolean isFolderAlive(String folderId) throws AuthException, SyncException {
    HttpUrl url =
        baseUrl
            .newBuilder()
            .addPathSegments("drive/v3/files")
            .addPathSegment(folderId)
            .addQueryParameter("fields", "id,name,trashed")
            .build();
    Request request = authorizedRequest(new Request.Builder().url(url).get());
    try (Response response = httpClient.newCall(request).execute()) {
      if (response.code() == HTTP_NOT_FOUND) {
        return false;
      }
      if (response.code() == HTTP_UNAUTHORIZED) {
        throw new AuthException("Google Drive authorization expired (HTTP 401)");
      }
      if (!response.isSuccessful()) {
        throw new SyncException("Failed to verify Drive folder: HTTP " + response.code());
      }
      String raw = readBody(response);
      DriveFileRef ref = gson.fromJson(raw, DriveFileRef.class);
      return ref != null && ref.id() != null && !Boolean.TRUE.equals(ref.trashed());
    } catch (IOException ex) {
      throw new SyncException("Network error verifying Drive folder", ex);
    }
  }

  private String findFolderByName(String folderName) throws AuthException, SyncException {
    String query =
        "name = '"
            + escapeQuery(folderName)
            + "' and mimeType = '"
            + FOLDER_MIME_TYPE
            + "' and trashed = false";
    HttpUrl url =
        baseUrl
            .newBuilder()
            .addPathSegments("drive/v3/files")
            .addQueryParameter("q", query)
            .addQueryParameter("spaces", "drive")
            .addQueryParameter("fields", "files(id,name)")
            .addQueryParameter("pageSize", "10")
            .build();
    DriveFileList list = executeJson(new Request.Builder().url(url).get(), DriveFileList.class);
    if (list.files() == null || list.files().isEmpty()) {
      return null;
    }
    return list.files().get(0).id();
  }

  private String createFolder(String folderName) throws AuthException, SyncException {
    HttpUrl url =
        baseUrl
            .newBuilder()
            .addPathSegments("drive/v3/files")
            .addQueryParameter("fields", "id")
            .build();
    String json = gson.toJson(new CreateFolderRequest(folderName, FOLDER_MIME_TYPE));
    DriveFileRef created =
        executeJson(
            new Request.Builder().url(url).post(RequestBody.create(json, JSON_MEDIA)),
            DriveFileRef.class);
    if (created.id() == null || created.id().isBlank()) {
      throw new SyncException("Drive folder creation did not return an ID");
    }
    return created.id();
  }

  private <T> T executeJson(Request.Builder builder, Class<T> type)
      throws AuthException, SyncException {
    String raw = executeText(builder);
    return gson.fromJson(raw, type);
  }

  private String executeText(Request.Builder builder) throws AuthException, SyncException {
    Request request = authorizedRequest(builder);
    try (Response response = httpClient.newCall(request).execute()) {
      if (response.code() == HTTP_UNAUTHORIZED) {
        throw new AuthException("Google Drive authorization expired (HTTP 401)");
      }
      String raw = readBody(response);
      if (!response.isSuccessful()) {
        throw new SyncException("Drive API request failed: HTTP " + response.code() + " - " + raw);
      }
      return raw;
    } catch (IOException ex) {
      throw new SyncException("Network error communicating with Google Drive", ex);
    }
  }

  private Request authorizedRequest(Request.Builder builder) throws AuthException {
    String token = tokenProvider.getAccessToken();
    if (token == null || token.isBlank()) {
      throw new AuthException("Missing OAuth access token");
    }
    return builder.header("Authorization", "Bearer " + token).build();
  }

  private static String readBody(Response response) throws IOException {
    ResponseBody body = response.body();
    return body == null ? "" : body.string();
  }

  private static String escapeQuery(String value) {
    return value.replace("\\", "\\\\").replace("'", "\\'");
  }

  private record DriveFileRef(String id, String name, Boolean trashed) {}

  private record DriveFileList(List<DriveFileRef> files, String nextPageToken) {}

  private record CreateFolderRequest(String name, String mimeType) {}

  private record CreateFileMetadata(String name, List<String> parents, String mimeType) {}
}
