/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.theme;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import java.util.Collections;

public final class ThemeManager {

  public static final String ACCENT_HEX = "#4682B4";

  private ThemeManager() {}

  public static void applyTheme(boolean dark) {
    FlatLaf.setGlobalExtraDefaults(Collections.singletonMap("@accentColor", ACCENT_HEX));
    if (dark) {
      FlatDarkLaf.setup();
    } else {
      FlatLightLaf.setup();
    }
  }
}
