/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.time.Duration;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Low-level OkHttp transport, timeout, query-escaping, and safe JSON parsing helpers. */
final class DriveTransportSupport {

  private static final int HTTP_UNAUTHORIZED = 401;
  private static final long CONNECT_TIMEOUT_SECONDS = 15L;
  private static final long IO_TIMEOUT_SECONDS = 30L;
  private static final long CALL_TIMEOUT_SECONDS = 60L;

  private DriveTransportSupport() {}

  static OkHttpClient defaultHttpClient() {
    return new OkHttpClient.Builder()
        .connectTimeout(Duration.ofSeconds(CONNECT_TIMEOUT_SECONDS))
        .readTimeout(Duration.ofSeconds(IO_TIMEOUT_SECONDS))
        .writeTimeout(Duration.ofSeconds(IO_TIMEOUT_SECONDS))
        .callTimeout(Duration.ofSeconds(CALL_TIMEOUT_SECONDS))
        .build();
  }

  static <T> T executeJson(
      OkHttpClient httpClient,
      AuthTokenProvider tokenProvider,
      Gson gson,
      Request.Builder builder,
      Class<T> type)
      throws AuthException, SyncException {
    String raw = executeText(httpClient, tokenProvider, builder);
    if (raw.isBlank()) {
      throw new SyncException("Empty JSON response from Google Drive API");
    }
    try {
      T parsed = gson.fromJson(raw, type);
      if (parsed == null) {
        throw new SyncException("Null JSON response from Google Drive API");
      }
      return parsed;
    } catch (RuntimeException ex) {
      if (isMalformedJsonError(ex)) {
        throw new SyncException("Malformed JSON response from Google Drive API", ex);
      }
      throw ex;
    }
  }

  private static boolean isMalformedJsonError(RuntimeException ex) {
    return ex instanceof JsonParseException
        || ex instanceof IllegalArgumentException
        || ex.getCause() instanceof IllegalArgumentException;
  }

  static String executeText(
      OkHttpClient httpClient, AuthTokenProvider tokenProvider, Request.Builder builder)
      throws AuthException, SyncException {
    Request request = authorizedRequest(tokenProvider, builder);
    try (Response response = httpClient.newCall(request).execute()) {
      if (response.code() == HTTP_UNAUTHORIZED) {
        invalidateBearer(tokenProvider, request);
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

  static void invalidateBearer(AuthTokenProvider tokenProvider, Request request) {
    String authHeader = request.header("Authorization");
    if (authHeader != null && authHeader.startsWith("Bearer ")) {
      tokenProvider.invalidateAccessToken(authHeader.substring("Bearer ".length()));
    }
  }

  static Request authorizedRequest(AuthTokenProvider tokenProvider, Request.Builder builder)
      throws AuthException, SyncException {
    String token = tokenProvider.getAccessToken();
    if (token == null || token.isBlank()) {
      throw new AuthException("Missing OAuth access token");
    }
    return builder.header("Authorization", "Bearer " + token).build();
  }

  static String readBody(Response response) throws IOException {
    ResponseBody body = response.body();
    return body == null ? "" : body.string();
  }

  static String escapeQuery(String value) {
    return value.replace("\\", "\\\\").replace("'", "\\'");
  }
}
