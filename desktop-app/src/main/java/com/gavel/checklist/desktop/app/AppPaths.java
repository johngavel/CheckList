/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.app;

import java.nio.file.Path;
import java.util.Locale;

/** Resolves OS-specific application storage, log, lock, and OAuth token directories. */
public final class AppPaths {

  private static final String LINUX_APP_DIR = "gavel-checklist";
  private static final String WINDOWS_APP_DIR = "GavelChecklist";
  private static final String SETTINGS_FILE = "desktop-settings.json";
  private static final String OAUTH_CLIENT_FILE = "oauth-client.json";
  private static final String LOGS_DIR = "logs";
  private static final String LOG_FILE = "checklist.log";
  private static final String TOKENS_DIR = "tokens";
  private static final String LOCK_FILE = ".lock";

  private AppPaths() {}

  /** Returns the OS-appropriate persistent data directory for Cascade Checklist. */
  public static Path resolveDefaultDataDir() {
    return resolveDataDir(
        System.getProperty("os.name", ""),
        System.getProperty("user.home"),
        System.getenv("LOCALAPPDATA"),
        System.getenv("XDG_DATA_HOME"));
  }

  static Path resolveDataDir(String osName, String home, String localAppData, String xdgDataHome) {
    String os = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
    if (os.contains("win")) {
      Path base =
          localAppData != null && !localAppData.isBlank()
              ? Path.of(localAppData)
              : Path.of(home, "AppData", "Local");
      return base.resolve(WINDOWS_APP_DIR);
    }
    Path base =
        xdgDataHome != null && !xdgDataHome.isBlank()
            ? Path.of(xdgDataHome)
            : Path.of(home, ".local", "share");
    return base.resolve(LINUX_APP_DIR);
  }

  public static Path settingsFile(Path dataDir) {
    return dataDir.resolve(SETTINGS_FILE);
  }

  public static Path oauthClientFile(Path dataDir) {
    return dataDir.resolve(OAUTH_CLIENT_FILE);
  }

  public static Path logsDir(Path dataDir) {
    return dataDir.resolve(LOGS_DIR);
  }

  public static Path mainLogFile(Path dataDir) {
    return logsDir(dataDir).resolve(LOG_FILE);
  }

  public static Path tokensDir(Path dataDir) {
    return dataDir.resolve(TOKENS_DIR);
  }

  public static Path lockFile(Path dataDir) {
    return dataDir.resolve(LOCK_FILE);
  }
}
