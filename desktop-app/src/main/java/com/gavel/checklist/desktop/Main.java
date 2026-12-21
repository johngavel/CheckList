/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop;

import com.gavel.checklist.core.BuildInfo;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.desktop.app.AppPaths;
import com.gavel.checklist.desktop.app.DesktopSettings;
import com.gavel.checklist.desktop.app.DesktopSettingsStore;
import com.gavel.checklist.desktop.app.DiagnosticLogManager;
import com.gavel.checklist.desktop.app.SingleInstanceLock;
import com.gavel.checklist.desktop.theme.ThemeManager;
import com.gavel.checklist.desktop.ui.MainFrame;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * Desktop entrypoint for Cascade Checklist supporting normal GUI launch and {@code --smoke-test}.
 */
public final class Main {

  private static final Logger LOGGER = Logger.getLogger(Main.class.getName());
  private static final String SMOKE_TEST_FLAG = "--smoke-test";

  private Main() {}

  /** Application main entrypoint. */
  public static void main(String[] args) {
    if (runSmokeTestIfRequested(args)) {
      return;
    }
    if (GraphicsEnvironment.isHeadless()) {
      LOGGER.log(Level.SEVERE, "Cannot launch GUI in a headless environment.");
      return;
    }
    launchGui();
  }

  static boolean runSmokeTestIfRequested(String[] args) {
    if (!Arrays.asList(args).contains(SMOKE_TEST_FLAG)) {
      return false;
    }
    try {
      Path tempDir = Files.createTempDirectory("checklist-smoke-");
      LocalRepository repo = new LocalRepository(tempDir);
      ChecklistService service = new ChecklistService(repo);
      service.initialize();
      DesktopSettingsStore store = new DesktopSettingsStore(tempDir);
      store.save(DesktopSettings.defaults());
      String summary =
          BuildInfo.APP_NAME + " v" + BuildInfo.getVersion() + " accent=" + ThemeManager.ACCENT_HEX;
      LOGGER.log(Level.INFO, "Smoke test passed: {0}", summary);
      return true;
    } catch (IOException ex) {
      throw new IllegalStateException("Smoke test initialization failed", ex);
    }
  }

  private static void launchGui() {
    Path dataDir = AppPaths.resolveDefaultDataDir();
    try {
      DiagnosticLogManager.install(dataDir);
      SingleInstanceLock lock = SingleInstanceLock.tryAcquire(dataDir);
      if (lock == null) {
        SwingUtilities.invokeLater(
            () ->
                JOptionPane.showMessageDialog(
                    null,
                    BuildInfo.APP_NAME + " is already running for " + dataDir,
                    BuildInfo.APP_NAME,
                    JOptionPane.INFORMATION_MESSAGE));
        return;
      }
      LocalRepository repository = new LocalRepository(dataDir);
      ChecklistService service = new ChecklistService(repository);
      service.initialize();
      DesktopSettings settings = new DesktopSettingsStore(dataDir).load();
      configureLinuxDesktopWmClass();
      SwingUtilities.invokeLater(
          () -> {
            ThemeManager.applyTheme(settings.darkMode());
            MainFrame frame = new MainFrame(dataDir, service, repository, settings, lock);
            frame.setVisible(true);
          });
    } catch (IOException ex) {
      LOGGER.log(Level.SEVERE, "Failed to initialize desktop application", ex);
      SwingUtilities.invokeLater(
          () ->
              JOptionPane.showMessageDialog(
                  null,
                  "Unable to start Cascade Checklist:\n" + ex.getMessage(),
                  BuildInfo.APP_NAME,
                  JOptionPane.ERROR_MESSAGE));
    }
  }

  private static void configureLinuxDesktopWmClass() {
    String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
    if (!os.contains("linux")) {
      return;
    }
    try {
      Toolkit toolkit = Toolkit.getDefaultToolkit();
      Field field = toolkit.getClass().getDeclaredField("awtAppClassName");
      field.setAccessible(true);
      field.set(toolkit, "cascade-checklist");
    } catch (ReflectiveOperationException | RuntimeException ex) {
      LOGGER.log(Level.FINE, "Skipping X11 WM_CLASS assignment", ex);
    }
  }
}
