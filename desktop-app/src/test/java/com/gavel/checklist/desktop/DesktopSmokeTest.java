/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.desktop.theme.ThemeManager;
import org.junit.jupiter.api.Test;

class DesktopSmokeTest {

  @Test
  void smokeTestFlag_initializesHeadlessStackAndReportsAccent() {
    assertEquals("#4682B4", ThemeManager.ACCENT_HEX);
    assertTrue(Main.runSmokeTestIfRequested(new String[] {"--smoke-test"}));
    assertFalse(Main.runSmokeTestIfRequested(new String[] {}));
    assertFalse(ThemeManager.loadAppIcons().isEmpty());
  }
}
