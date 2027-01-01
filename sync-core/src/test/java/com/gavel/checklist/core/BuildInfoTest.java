/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

class BuildInfoTest {

  @Test
  void getVersion_readsGeneratedBuildInfo() {
    String version = BuildInfo.getVersion();
    assertNotNull(version);
    assertFalse(version.isBlank());
    assertEquals("Cascade Checklist", BuildInfo.APP_NAME);
  }
}
