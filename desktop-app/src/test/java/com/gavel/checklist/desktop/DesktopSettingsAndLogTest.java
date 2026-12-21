/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.desktop.app.DesktopSettings;
import com.gavel.checklist.desktop.app.DesktopSettingsStore;
import com.gavel.checklist.desktop.app.DiagnosticLogManager;
import com.gavel.checklist.desktop.app.SingleInstanceLock;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import java.util.logging.FileHandler;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DesktopSettingsAndLogTest {

  @TempDir Path tempDir;

  @Test
  void settingsStore_roundTripsAndEnforcesMinimumBounds() throws IOException {
    DesktopSettingsStore store = new DesktopSettingsStore(tempDir);
    assertEquals(DesktopSettings.defaults(), store.load());

    DesktopSettings saved = new DesktopSettings(true, 1100, 800, 40, 50, Set.of("cat-1", "cat-2"));
    store.save(saved);
    DesktopSettings loaded = store.load();
    assertEquals(saved, loaded);

    DesktopSettings tiny = new DesktopSettings(false, 100, 100, null, null, null);
    assertEquals(DesktopSettings.DEFAULT_WIDTH, tiny.windowWidth());
    assertEquals(DesktopSettings.DEFAULT_HEIGHT, tiny.windowHeight());
  }

  @Test
  void singleInstanceLock_preventsDoubleLockAndReleasesCleanly() throws IOException {
    SingleInstanceLock first = SingleInstanceLock.tryAcquire(tempDir);
    assertNotNull(first);
    assertNull(SingleInstanceLock.tryAcquire(tempDir));
    first.close();

    SingleInstanceLock reacquired = SingleInstanceLock.tryAcquire(tempDir);
    assertNotNull(reacquired);
    reacquired.close();
  }

  @Test
  void diagnosticLogManager_writesRotatingLogEntries() throws IOException {
    FileHandler handler = DiagnosticLogManager.install(tempDir);
    try {
      Logger.getLogger("com.gavel.checklist.test").info("Phase 3 log test");
      handler.flush();
      String tail = DiagnosticLogManager.readRecentLogTail(tempDir);
      assertTrue(tail.contains("Phase 3 log test"));
    } finally {
      handler.close();
    }
  }
}
