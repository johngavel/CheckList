/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.sync;

import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.sync.AuthException;
import com.gavel.checklist.core.sync.AuthTokenProvider;
import com.gavel.checklist.desktop.app.AppPaths;
import com.google.api.client.auth.oauth2.AuthorizationCodeFlow;
import com.google.api.client.auth.oauth2.BearerToken;
import com.google.api.client.auth.oauth2.ClientParametersAuthentication;
import com.google.api.client.auth.oauth2.Credential;
import com.google.api.client.extensions.java6.auth.oauth2.AuthorizationCodeInstalledApp;
import com.google.api.client.extensions.jetty.auth.oauth2.LocalServerReceiver;
import com.google.api.client.http.GenericUrl;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.util.store.FileDataStoreFactory;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/** Loopback OAuth 2.0 {@link AuthTokenProvider} using Google Drive {@code drive.file} scope. */
public final class DesktopOAuthTokenProvider implements AuthTokenProvider {

  private static final String AUTH_URL =
      "https://accounts.google.com/o/oauth2/v2/auth?access_type=offline&prompt=consent";
  private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
  private static final String USER_KEY = "desktop-user";
  private static final String ENV_CLIENT_ID = "CHECKLIST_GOOGLE_CLIENT_ID";
  private static final String ENV_CLIENT_SECRET = "CHECKLIST_GOOGLE_CLIENT_SECRET";
  private static final String BUNDLED_OAUTH_RESOURCE =
      "/com/gavel/checklist/desktop/oauth-client.json";
  private static final long MIN_VALID_SECONDS = 60L;

  private final Path dataDir;
  private final String bundledResourcePath;

  public DesktopOAuthTokenProvider(Path dataDir) {
    this(dataDir, BUNDLED_OAUTH_RESOURCE);
  }

  DesktopOAuthTokenProvider(Path dataDir, String bundledResourcePath) {
    this.dataDir = Objects.requireNonNull(dataDir, "dataDir must not be null");
    this.bundledResourcePath = bundledResourcePath;
  }

  @Override
  public boolean isConfigured() {
    return loadClientCredentials() != null;
  }

  @Override
  public String getAccessToken() throws AuthException {
    ClientCredentials creds = requireCredentials();
    try {
      AuthorizationCodeFlow flow = buildFlow(creds);
      Credential credential = flow.loadCredential(USER_KEY);
      if (credential == null) {
        throw new AuthException("Google Drive is not signed in");
      }
      refreshIfNeeded(credential);
      String token = credential.getAccessToken();
      if (token == null || token.isBlank()) {
        throw new AuthException("Empty Google Drive access token");
      }
      return token;
    } catch (IOException ex) {
      throw new AuthException("Google Drive authentication failed", ex);
    }
  }

  private static void refreshIfNeeded(Credential credential) throws IOException, AuthException {
    Long expiresIn = credential.getExpiresInSeconds();
    boolean needsRefresh =
        credential.getAccessToken() == null
            || (expiresIn != null && expiresIn <= MIN_VALID_SECONDS);
    if (needsRefresh && !credential.refreshToken()) {
      throw new AuthException("Failed to refresh Google Drive access token");
    }
  }

  /** Launches browser-based loopback OAuth consent flow and persists refresh token locally. */
  public void connectInteractive() throws AuthException {
    ClientCredentials creds = requireCredentials();
    try {
      AuthorizationCodeFlow flow = buildFlow(creds);
      LocalServerReceiver receiver = new LocalServerReceiver.Builder().setPort(-1).build();
      try {
        Credential credential =
            new AuthorizationCodeInstalledApp(flow, receiver).authorize(USER_KEY);
        if (credential == null || credential.getAccessToken() == null) {
          throw new AuthException("OAuth sign-in did not complete");
        }
      } finally {
        receiver.stop();
      }
    } catch (IOException ex) {
      throw new AuthException("Interactive Google Drive sign-in failed", ex);
    }
  }

  /** Clears locally cached OAuth token files from {@code <dataDir>/tokens/}. */
  public void disconnect() throws IOException {
    Path tokensDir = AppPaths.tokensDir(dataDir);
    if (!Files.exists(tokensDir)) {
      return;
    }
    try (Stream<Path> walk = Files.list(tokensDir)) {
      for (Path entry : walk.toList()) {
        if (Files.isRegularFile(entry)) {
          Files.deleteIfExists(entry);
        }
      }
    }
  }

  private ClientCredentials requireCredentials() throws AuthException {
    ClientCredentials creds = loadClientCredentials();
    if (creds == null) {
      throw new AuthException(
          "Google OAuth client credentials missing. Place Desktop oauth-client.json in "
              + AppPaths.oauthClientFile(dataDir));
    }
    return creds;
  }

  private ClientCredentials loadClientCredentials() {
    Path file = AppPaths.oauthClientFile(dataDir);
    if (Files.isRegularFile(file)) {
      ClientCredentials fromFile = parseClientSecretsFile(file);
      if (fromFile != null) {
        return fromFile;
      }
    }
    String envId = System.getenv(ENV_CLIENT_ID);
    String envSecret = System.getenv(ENV_CLIENT_SECRET);
    if (envId != null && !envId.isBlank() && envSecret != null && !envSecret.isBlank()) {
      return new ClientCredentials(envId.trim(), envSecret.trim());
    }
    return loadBundledCredentials();
  }

  private ClientCredentials loadBundledCredentials() {
    if (bundledResourcePath == null || bundledResourcePath.isBlank()) {
      return null;
    }
    try (InputStream stream =
        DesktopOAuthTokenProvider.class.getResourceAsStream(bundledResourcePath)) {
      if (stream == null) {
        return null;
      }
      try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
        return parseClientSecretsReader(reader);
      }
    } catch (IOException ex) {
      return null;
    }
  }

  private static ClientCredentials parseClientSecretsFile(Path file) {
    try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
      return parseClientSecretsReader(reader);
    } catch (IOException ex) {
      return null;
    }
  }

  private static ClientCredentials parseClientSecretsReader(Reader reader) {
    try {
      JsonElement rootEl = JsonParser.parseReader(reader);
      if (!rootEl.isJsonObject()) {
        return null;
      }
      JsonObject root = rootEl.getAsJsonObject();
      JsonObject target =
          root.has("installed") && root.get("installed").isJsonObject()
              ? root.getAsJsonObject("installed")
              : root;
      String clientId = readString(target, "client_id", "clientId");
      String clientSecret = readString(target, "client_secret", "clientSecret");
      return clientId != null && clientSecret != null
          ? new ClientCredentials(clientId, clientSecret)
          : null;
    } catch (RuntimeException ex) {
      return null;
    }
  }

  private static String readString(JsonObject obj, String primaryKey, String secondaryKey) {
    JsonElement el = obj.has(primaryKey) ? obj.get(primaryKey) : obj.get(secondaryKey);
    if (el == null || !el.isJsonPrimitive()) {
      return null;
    }
    String value = el.getAsString();
    return value == null || value.isBlank() ? null : value.trim();
  }

  private AuthorizationCodeFlow buildFlow(ClientCredentials creds) throws IOException {
    Path tokensDir = AppPaths.tokensDir(dataDir);
    Files.createDirectories(tokensDir);
    return new AuthorizationCodeFlow.Builder(
            BearerToken.authorizationHeaderAccessMethod(),
            new NetHttpTransport(),
            GsonFactory.getDefaultInstance(),
            new GenericUrl(TOKEN_URL),
            new ClientParametersAuthentication(creds.clientId(), creds.clientSecret()),
            creds.clientId(),
            AUTH_URL)
        .setScopes(List.of(ChecklistConstants.DRIVE_FILE_SCOPE))
        .setDataStoreFactory(new FileDataStoreFactory(tokensDir.toFile()))
        .build();
  }

  private record ClientCredentials(String clientId, String clientSecret) {}
}
