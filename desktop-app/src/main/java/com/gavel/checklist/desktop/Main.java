/*
 * Copyright (c) 2026-2027 John J. Gavel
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
import java.util.Comparator;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;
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
    Path tempDir = null;
    try {
      tempDir = Files.createTempDirectory("checklist-smoke-");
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
    } finally {
      deleteRecursivelyQuietly(tempDir);
    }
  }

  private static void deleteRecursivelyQuietly(Path dir) {
    if (dir == null || !Files.exists(dir)) {
      return;
    }
    try (Stream<Path> walk = Files.walk(dir)) {
      walk.sorted(Comparator.reverseOrder())
          .forEach(
              path -> {
                try {
                  Files.deleteIfExists(path);
                } catch (IOException ignored) {
                  // Best-effort cleanup of temp smoke-test directory.
                }
              });
    } catch (IOException ignored) {
      // Best-effort cleanup of temp smoke-test directory.
    }
  }

  private static void launchGui() {
    Path dataDir = AppPaths.resolveDefaultDataDir();
    SingleInstanceLock lock = null;
    try {
      lock = SingleInstanceLock.tryAcquire(dataDir);
      if (lock == null) {
        showStartupDialog(
            BuildInfo.APP_NAME + " is already running for " + dataDir,
            JOptionPane.INFORMATION_MESSAGE);
        return;
      }
      DiagnosticLogManager.install(dataDir);
      LocalRepository repository = new LocalRepository(dataDir);
      ChecklistService service = new ChecklistService(repository);
      service.initialize();
      DesktopSettings settings = new DesktopSettingsStore(dataDir).load();
      configureLinuxDesktopWmClass();
      SingleInstanceLock acquiredLock = lock;
      SwingUtilities.invokeLater(
          () -> {
            ThemeManager.applyTheme(settings.darkMode());
            new MainFrame(dataDir, service, repository, settings, acquiredLock).setVisible(true);
          });
    } catch (IOException ex) {
      if (lock != null) {
        lock.close();
      }
      LOGGER.log(Level.SEVERE, "Failed to initialize desktop application", ex);
      showStartupDialog(
          "Unable to start Cascade Checklist:\n" + ex.getMessage(), JOptionPane.ERROR_MESSAGE);
    }
  }

  private static void showStartupDialog(String message, int messageType) {
    SwingUtilities.invokeLater(
        () -> JOptionPane.showMessageDialog(null, message, BuildInfo.APP_NAME, messageType));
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
