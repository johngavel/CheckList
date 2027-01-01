/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.app;

import android.content.Context;
import java.nio.file.Path;

/** Resolves app-private Android directories for Checklist storage and logs. */
public final class AndroidPaths {

  private static final String DATA_DIR_NAME = "checklist";
  private static final String LOGS_DIR_NAME = "logs";
  private static final String LOG_FILE_NAME = "checklist.log";

  private AndroidPaths() {}

  public static Path dataDir(Context context) {
    return context.getFilesDir().toPath().resolve(DATA_DIR_NAME);
  }

  public static Path logsDir(Path dataDir) {
    return dataDir.resolve(LOGS_DIR_NAME);
  }

  public static Path mainLogFile(Path dataDir) {
    return logsDir(dataDir).resolve(LOG_FILE_NAME);
  }
}
