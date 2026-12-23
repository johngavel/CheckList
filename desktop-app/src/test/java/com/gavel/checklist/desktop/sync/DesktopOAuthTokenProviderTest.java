/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.sync;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.desktop.app.AppPaths;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DesktopOAuthTokenProviderTest {

  private static final String TEST_RESOURCE =
      "/com/gavel/checklist/desktop/sync/test-oauth-client.json";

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
  }
}
