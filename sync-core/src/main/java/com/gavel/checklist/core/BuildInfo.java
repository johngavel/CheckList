/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/** Provides application metadata and version information for Cascade Checklist. */
public final class BuildInfo {

  /** Application display title across Desktop and Android. */
  public static final String APP_NAME = "Cascade Checklist";

  private static final String RESOURCE_NAME = "/checklist-version.properties";
  private static final String UNKNOWN_VERSION = "0.1.0+0";

  private BuildInfo() {}

  /**
   * Returns the formatted application version string (e.g. {@code 0.1.0+1}).
   *
   * @return version and build number string
   */
  public static String getVersion() {
    try (InputStream in = BuildInfo.class.getResourceAsStream(RESOURCE_NAME)) {
      if (in == null) {
        return UNKNOWN_VERSION;
      }
      Properties props = new Properties();
      props.load(in);
      return props.getProperty("version", UNKNOWN_VERSION);
    } catch (IOException ex) {
      return UNKNOWN_VERSION;
    }
  }
}
