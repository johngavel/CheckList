/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.app;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.FileHandler;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/** Configures rotating diagnostic logging (1 MB x 3 files) without ever logging secrets. */
public final class DiagnosticLogManager {

  public static final int MAX_BYTES_PER_FILE = 1_048_576;
  public static final int MAX_ROTATING_FILES = 3;
  private static final int MAX_TAIL_LINES = 200;
  private static final Logger APP_LOGGER = Logger.getLogger("com.gavel.checklist");

  private DiagnosticLogManager() {}

  /** Attaches a rotating {@link FileHandler} under {@code dataDir/logs/checklist.log}. */
  public static FileHandler install(Path dataDir) throws IOException {
    Path logsDir = AppPaths.logsDir(dataDir);
    Files.createDirectories(logsDir);
    String pattern = AppPaths.mainLogFile(dataDir).toAbsolutePath().toString();
    FileHandler handler = new FileHandler(pattern, MAX_BYTES_PER_FILE, MAX_ROTATING_FILES, true);
    handler.setFormatter(new SimpleFormatter());
    handler.setLevel(Level.INFO);
    APP_LOGGER.setLevel(Level.INFO);
    for (Handler existing : APP_LOGGER.getHandlers()) {
      if (existing instanceof FileHandler) {
        APP_LOGGER.removeHandler(existing);
        existing.close();
      }
    }
    APP_LOGGER.addHandler(handler);
    return handler;
  }

  /** Resolves the active rotating log file ({@code checklist.log.0} or {@code checklist.log}). */
  public static Path resolveActiveLogFile(Path dataDir) {
    Path base = AppPaths.mainLogFile(dataDir);
    Path rotatedZero = AppPaths.logsDir(dataDir).resolve(base.getFileName() + ".0");
    return Files.exists(rotatedZero) ? rotatedZero : base;
  }

  /** Reads up to the last 200 lines of the active rotating log file for Help / About. */
  public static String readRecentLogTail(Path dataDir) throws IOException {
    Path target = resolveActiveLogFile(dataDir);
    if (!Files.exists(target)) {
      return "No diagnostic log entries recorded yet.";
    }
    List<String> lines = Files.readAllLines(target, StandardCharsets.UTF_8);
    int fromIndex = Math.max(0, lines.size() - MAX_TAIL_LINES);
    return String.join(System.lineSeparator(), lines.subList(fromIndex, lines.size()));
  }
}
