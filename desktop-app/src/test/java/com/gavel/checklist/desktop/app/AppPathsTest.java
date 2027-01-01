/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.app;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Unit tests for OS-specific path resolution in {@link AppPaths}. */
class AppPathsTest {

  @TempDir Path tempDir;

  @Test
  void resolveDataDir_handlesLinuxXdgAndWindowsLocalAppData() {
    String home = tempDir.resolve("home").toString();
    String xdg = tempDir.resolve("xdg").toString();
    String winLocal = tempDir.resolve("winLocal").toString();

    assertEquals(
        Path.of(xdg, "gavel-checklist"), AppPaths.resolveDataDir("Linux", home, null, xdg));
    assertEquals(
        Path.of(home, ".local", "share", "gavel-checklist"),
        AppPaths.resolveDataDir("Linux", home, null, "  "));
    assertEquals(
        Path.of(winLocal, "GavelChecklist"),
        AppPaths.resolveDataDir("Windows 11", home, winLocal, null));
    assertEquals(
        Path.of(home, "AppData", "Local", "GavelChecklist"),
        AppPaths.resolveDataDir("Windows 11", home, null, null));
  }
}
