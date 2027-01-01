/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.sync.AuthException;
import com.gavel.checklist.desktop.app.AppPaths;
import com.google.api.client.auth.oauth2.BearerToken;
import com.google.api.client.auth.oauth2.ClientParametersAuthentication;
import com.google.api.client.auth.oauth2.Credential;
import com.google.api.client.http.HttpStatusCodes;
import com.google.api.client.http.LowLevelHttpRequest;
import com.google.api.client.http.LowLevelHttpResponse;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.testing.http.MockHttpTransport;
import com.google.api.client.testing.http.MockLowLevelHttpRequest;
import com.google.api.client.testing.http.MockLowLevelHttpResponse;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DesktopOAuthTokenProviderTest {

  private static final String TEST_RESOURCE =
      "/com/gavel/checklist/desktop/sync/test-oauth-client.json";
  private static final long ONE_HOUR_SECONDS = 3_600L;

  @TempDir Path tempDir;

  @Test
  void isConfigured_checksLocalOverrideAndBundledResourceFallback() throws IOException {
    DesktopOAuthTokenProvider missing = new DesktopOAuthTokenProvider(tempDir, "/nonexistent.json");
    assertFalse(missing.isConfigured());

    DesktopOAuthTokenProvider bundled = new DesktopOAuthTokenProvider(tempDir, TEST_RESOURCE);
    assertTrue(bundled.isConfigured());

    Path localOverride = AppPaths.oauthClientFile(tempDir);
    Files.writeString(
        localOverride,
        "{\"installed\":{\"client_id\":\"override-id\",\"client_secret\":\"override-secret\"}}");
    DesktopOAuthTokenProvider overridden =
        new DesktopOAuthTokenProvider(tempDir, "/nonexistent.json");
    assertTrue(overridden.isConfigured());

    Path tokensDir = AppPaths.tokensDir(tempDir);
    Files.createDirectories(tokensDir);
    Path cred = tokensDir.resolve("StoredCredential");
    Files.writeString(cred, "secret-token");
    overridden.disconnect();
    assertFalse(Files.exists(cred));

    Files.writeString(localOverride, "{invalid-json");
    DesktopOAuthTokenProvider malformed =
        new DesktopOAuthTokenProvider(tempDir, "/nonexistent.json");
    assertFalse(malformed.isConfigured());
    malformed.cancelInteractive();
    assertThrows(AuthException.class, malformed::getAccessToken);
    assertThrows(AuthException.class, bundled::getAccessToken);

    assertTrue(
        malformed.isConfigured(
            key ->
                switch (key) {
                  case "CHECKLIST_GOOGLE_CLIENT_ID" -> "env-client";
                  case "CHECKLIST_GOOGLE_CLIENT_SECRET" -> "env-secret";
                  default -> null;
                }));
    if (GraphicsEnvironment.isHeadless()) {
      AuthException headlessEx = assertThrows(AuthException.class, bundled::connectInteractive);
      assertTrue(
          headlessEx.getMessage().contains("browser")
              || headlessEx.getMessage().contains("failed"));
    }
  }

  @Test
  void invalidateAccessToken_recordsAndForcesRefreshEvenWhenNotExpired() throws Exception {
    DesktopOAuthTokenProvider provider = new DesktopOAuthTokenProvider(tempDir, TEST_RESOURCE);
    provider.invalidateAccessToken("stale-401-token");
    assertEquals("stale-401-token", provider.currentInvalidatedTokenForTest());
    provider.disconnect();
    assertNull(provider.currentInvalidatedTokenForTest());

    AtomicInteger refreshRequests = new AtomicInteger();
    Credential cred = buildMockCredential(refreshRequests);
    DesktopOAuthTokenProvider.refreshIfNeeded(cred, false);
    assertEquals(0, refreshRequests.get());

    DesktopOAuthTokenProvider.refreshIfNeeded(cred, true);
    assertEquals(1, refreshRequests.get());
    assertEquals("fresh-tok", cred.getAccessToken());
  }

  private static Credential buildMockCredential(AtomicInteger refreshRequests) {
    MockHttpTransport transport =
        new MockHttpTransport() {
          @Override
          public LowLevelHttpRequest buildRequest(String method, String url) {
            return new MockLowLevelHttpRequest() {
              @Override
              public LowLevelHttpResponse execute() {
                refreshRequests.incrementAndGet();
                return new MockLowLevelHttpResponse()
                    .setStatusCode(HttpStatusCodes.STATUS_CODE_OK)
                    .setContentType("application/json")
                    .setContent("{\"access_token\":\"fresh-tok\",\"expires_in\":3600}");
              }
            };
          }
        };
    return new Credential.Builder(BearerToken.authorizationHeaderAccessMethod())
        .setTransport(transport)
        .setJsonFactory(GsonFactory.getDefaultInstance())
        .setTokenServerEncodedUrl("https://oauth.test/token")
        .setClientAuthentication(new ClientParametersAuthentication("id", "secret"))
        .build()
        .setAccessToken("stale-401-token")
        .setRefreshToken("refresh-1")
        .setExpiresInSeconds(ONE_HOUR_SECONDS);
  }
}
