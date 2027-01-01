/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.storage;

import java.io.IOException;

/** Thrown when a local or remote JSON file has a newer {@code schemaVersion} than supported. */
public class SchemaVersionException extends IOException {

  private static final long serialVersionUID = 1L;

  private final int foundVersion;
  private final int supportedVersion;

  /**
   * Creates a new {@link SchemaVersionException}.
   *
   * @param foundVersion schema version encountered in the JSON payload
   * @param supportedVersion maximum schema version supported by this app
   */
  public SchemaVersionException(int foundVersion, int supportedVersion) {
    super(
        "Unsupported schemaVersion "
            + foundVersion
            + " (max supported: "
            + supportedVersion
            + "). Please update the application.");
    this.foundVersion = foundVersion;
    this.supportedVersion = supportedVersion;
  }

  /**
   * Returns the unsupported schema version found in the JSON payload.
   *
   * @return found schema version
   */
  public int getFoundVersion() {
    return foundVersion;
  }

  /**
   * Returns the maximum schema version supported by this application build.
   *
   * @return max supported schema version
   */
  public int getSupportedVersion() {
    return supportedVersion;
  }
}
