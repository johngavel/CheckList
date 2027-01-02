/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.sync;

import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.sync.AuthException;
import com.gavel.checklist.core.sync.AuthTokenProvider;
import com.gavel.checklist.core.sync.SyncException;
import com.gavel.checklist.desktop.app.AppPaths;
import com.google.api.client.auth.oauth2.AuthorizationCodeFlow;
import com.google.api.client.auth.oauth2.AuthorizationCodeRequestUrl;
import com.google.api.client.auth.oauth2.BearerToken;
import com.google.api.client.auth.oauth2.ClientParametersAuthentication;
import com.google.api.client.auth.oauth2.Credential;
import com.google.api.client.auth.oauth2.TokenResponseException;
import com.google.api.client.extensions.java6.auth.oauth2.AuthorizationCodeInstalledApp;
import com.google.api.client.extensions.jetty.auth.oauth2.LocalServerReceiver;
import com.google.api.client.http.GenericUrl;
import com.google.api.client.http.HttpResponseException;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.util.store.FileDataStoreFactory;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.Desktop;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;

/** Loopback OAuth 2.0 {@link AuthTokenProvider} using Google Drive {@code drive} scope. */
public final class DesktopOAuthTokenProvider implements AuthTokenProvider {

  private static final int HTTP_BAD_REQUEST = 400;
  private static final int HTTP_UNAUTHORIZED = 401;
  private static final int HTTP_FORBIDDEN = 403;
  private static final String AUTH_URL =
      "https://accounts.google.com/o/oauth2/v2/auth?access_type=offline&prompt=consent";
  private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
  private static final String USER_KEY = "desktop-user-drive";
  private static final String LEGACY_USER_KEY = "desktop-user";
  private static final String ENV_CLIENT_ID = "CHECKLIST_GOOGLE_CLIENT_ID";
  private static final String ENV_CLIENT_SECRET = "CHECKLIST_GOOGLE_CLIENT_SECRET";
  private static final String BUNDLED_OAUTH_RESOURCE =
      "/com/gavel/checklist/desktop/oauth-client.json";
  private static final long MIN_VALID_SECONDS = 60L;

  private final Path dataDir;
  private final String bundledResourcePath;
  private final Object receiverLock = new Object();
  private final Object connectLock = new Object();
  private final Object tokenIoLock = new Object();
  private volatile LocalServerReceiver pendingReceiver;
  private String invalidatedToken;
  private long disconnectGeneration;

  public DesktopOAuthTokenProvider(Path dataDir) {
    this(dataDir, BUNDLED_OAUTH_RESOURCE);
  }

  DesktopOAuthTokenProvider(Path dataDir, String bundledResourcePath) {
    this.dataDir = Objects.requireNonNull(dataDir, "dataDir must not be null");
    this.bundledResourcePath = bundledResourcePath;
  }

  @Override
  public boolean isConfigured() {
    return isConfigured(System::getenv);
  }

  boolean isConfigured(Function<String, String> envLookup) {
    return loadClientCredentials(envLookup) != null;
  }

  /** Returns {@code true} if a stored credential exists for the current Drive scope key. */
  public boolean hasStoredCredential() {
    ClientCredentials creds = loadClientCredentials(System::getenv);
    if (creds == null) {
      return false;
    }
    synchronized (tokenIoLock) {
      try {
        return buildFlow(creds).loadCredential(USER_KEY) != null;
      } catch (IOException ex) {
        return false;
      }
    }
  }

  @Override
  public String getAccessToken() throws AuthException, SyncException {
    ClientCredentials creds = requireCredentials();
    synchronized (tokenIoLock) {
      try {
        return loadAndRefreshToken(creds);
      } catch (IOException ex) {
        if (isAuthRejection(ex)) {
          throw new AuthException("Google Drive authentication failed", ex);
        }
        throw new SyncException("Unable to reach Google OAuth token server", ex);
      }
    }
  }

  private String loadAndRefreshToken(ClientCredentials creds) throws IOException, AuthException {
    AuthorizationCodeFlow flow = buildFlow(creds);
    Credential credential = flow.loadCredential(USER_KEY);
    if (credential == null) {
      throw new AuthException("Google Drive is not signed in");
    }
    boolean forceRefresh =
        invalidatedToken != null && invalidatedToken.equals(credential.getAccessToken());
    refreshIfNeeded(credential, forceRefresh);
    invalidatedToken = null;
    String token = credential.getAccessToken();
    if (token == null || token.isBlank()) {
      throw new AuthException("Empty Google Drive access token");
    }
    return token;
  }

  static boolean isAuthRejection(IOException ex) {
    if (ex instanceof TokenResponseException) {
      return true;
    }
    if (ex instanceof HttpResponseException httpEx) {
      return java.util.Set.of(HTTP_BAD_REQUEST, HTTP_UNAUTHORIZED, HTTP_FORBIDDEN)
          .contains(httpEx.getStatusCode());
    }
    return false;
  }

  @Override
  public void invalidateAccessToken(String token) {
    if (token != null && !token.isBlank()) {
      synchronized (tokenIoLock) {
        invalidatedToken = token;
      }
    }
  }

  String currentInvalidatedTokenForTest() {
    synchronized (tokenIoLock) {
      return invalidatedToken;
    }
  }

  static void refreshIfNeeded(Credential credential, boolean forceRefresh)
      throws IOException, AuthException {
    Long expiresIn = credential.getExpiresInSeconds();
    boolean needsRefresh =
        forceRefresh
            || credential.getAccessToken() == null
            || (expiresIn != null && expiresIn <= MIN_VALID_SECONDS);
    if (needsRefresh && !credential.refreshToken()) {
      throw new AuthException("Failed to refresh Google Drive access token");
    }
  }

  /** Launches browser-based loopback OAuth consent flow and persists refresh token locally. */
  public void connectInteractive() throws AuthException {
    ClientCredentials creds = requireCredentials();
    synchronized (connectLock) {
      cancelInteractive();
      LocalServerReceiver receiver = new LocalServerReceiver.Builder().setPort(-1).build();
      synchronized (receiverLock) {
        pendingReceiver = receiver;
      }
      try {
        long startGen;
        AuthorizationCodeFlow flow;
        synchronized (tokenIoLock) {
          startGen = disconnectGeneration;
          flow = buildFlow(creds);
          invalidatedToken = null;
          flow.getCredentialDataStore().delete(USER_KEY);
          flow.getCredentialDataStore().delete(LEGACY_USER_KEY);
        }
        Credential credential = createInstalledApp(flow, receiver).authorize(USER_KEY);
        if (credential == null || credential.getAccessToken() == null) {
          throw new AuthException("OAuth sign-in did not complete");
        }
        finalizeConnect(flow, startGen);
      } catch (IOException ex) {
        throw new AuthException("Interactive Google Drive sign-in failed: " + ex.getMessage(), ex);
      } finally {
        synchronized (receiverLock) {
          if (pendingReceiver == receiver) {
            pendingReceiver = null;
          }
        }
        stopReceiverQuietly(receiver);
      }
    }
  }

  private void finalizeConnect(AuthorizationCodeFlow flow, long startGen)
      throws IOException, AuthException {
    synchronized (tokenIoLock) {
      if (disconnectGeneration != startGen) {
        flow.getCredentialDataStore().delete(USER_KEY);
        throw new AuthException("Interactive Google Drive sign-in was cancelled");
      }
      invalidatedToken = null;
      flow.getCredentialDataStore().delete(LEGACY_USER_KEY);
    }
  }

  private static AuthorizationCodeInstalledApp createInstalledApp(
      AuthorizationCodeFlow flow, LocalServerReceiver receiver) {
    return new AuthorizationCodeInstalledApp(flow, receiver) {
      @Override
      protected void onAuthorization(AuthorizationCodeRequestUrl authorizationUrl)
          throws IOException {
        if (GraphicsEnvironment.isHeadless()
            || !Desktop.isDesktopSupported()
            || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
          throw new IOException(
              "No desktop browser available to open Google sign-in URL: "
                  + authorizationUrl.build());
        }
        super.onAuthorization(authorizationUrl);
      }
    };
  }

  /** Stops any active interactive OAuth receiver to abort a pending sign-in. */
  public void cancelInteractive() {
    LocalServerReceiver receiver;
    synchronized (receiverLock) {
      receiver = pendingReceiver;
      pendingReceiver = null;
    }
    stopReceiverQuietly(receiver);
  }

  private static void stopReceiverQuietly(LocalServerReceiver receiver) {
    if (receiver != null) {
      try {
        receiver.stop();
      } catch (IOException ignored) {
        // Best-effort cleanup of loopback OAuth server socket.
      }
    }
  }

  /** Clears locally cached OAuth token files from {@code <dataDir>/tokens/}. */
  public void disconnect() throws IOException {
    synchronized (tokenIoLock) {
      disconnectGeneration++;
      invalidatedToken = null;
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
    return loadClientCredentials(System::getenv);
  }

  private ClientCredentials loadClientCredentials(Function<String, String> envLookup) {
    Path file = AppPaths.oauthClientFile(dataDir);
    if (Files.isRegularFile(file)) {
      ClientCredentials fromFile = parseClientSecretsFile(file);
      if (fromFile != null) {
        return fromFile;
      }
    }
    String envId = envLookup.apply(ENV_CLIENT_ID);
    String envSecret = envLookup.apply(ENV_CLIENT_SECRET);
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
    if (el != null && el.isJsonPrimitive()) {
      String value = el.getAsString().trim();
      return value.isEmpty() ? null : value;
    }
    return null;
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
        .setScopes(List.of(ChecklistConstants.DRIVE_SCOPE))
        .setDataStoreFactory(new FileDataStoreFactory(tokensDir.toFile()))
        .build();
  }

  private record ClientCredentials(String clientId, String clientSecret) {}
}
