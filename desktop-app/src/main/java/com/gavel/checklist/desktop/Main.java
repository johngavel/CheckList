/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop;

import com.gavel.checklist.core.BuildInfo;
import com.gavel.checklist.desktop.theme.ThemeManager;
import java.awt.GraphicsEnvironment;
import java.util.Arrays;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

public final class Main {

  private static final Logger LOGGER = Logger.getLogger(Main.class.getName());
  private static final String SMOKE_TEST_FLAG = "--smoke-test";
  private static final int DEFAULT_WIDTH = 900;
  private static final int DEFAULT_HEIGHT = 600;

  private Main() {}

  public static void main(String[] args) {
    if (runSmokeTestIfRequested(args)) {
      return;
    }
    if (GraphicsEnvironment.isHeadless()) {
      LOGGER.log(Level.SEVERE, "Cannot launch GUI in a headless environment.");
      return;
    }
    SwingUtilities.invokeLater(Main::showWindow);
  }

  static boolean runSmokeTestIfRequested(String[] args) {
    if (!Arrays.asList(args).contains(SMOKE_TEST_FLAG)) {
      return false;
    }
    String summary =
        BuildInfo.APP_NAME + " v" + BuildInfo.getVersion() + " accent=" + ThemeManager.ACCENT_HEX;
    LOGGER.log(Level.INFO, "Smoke test passed: {0}", summary);
    return true;
  }

  private static void showWindow() {
    ThemeManager.applyTheme(false);
    JFrame frame = new JFrame(BuildInfo.APP_NAME + " v" + BuildInfo.getVersion());
    frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
    frame.setSize(DEFAULT_WIDTH, DEFAULT_HEIGHT);
    frame.add(new JLabel("Cascade Checklist — Setup Skeleton", JLabel.CENTER));
    frame.setLocationRelativeTo(null);
    frame.setVisible(true);
  }
}
