/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SeedData;
import com.gavel.checklist.desktop.app.AppPaths;
import com.gavel.checklist.desktop.app.DesktopSettings;
import com.gavel.checklist.desktop.app.DesktopSettingsStore;
import com.gavel.checklist.desktop.app.DiagnosticLogManager;
import com.gavel.checklist.desktop.app.SingleInstanceLock;
import com.gavel.checklist.desktop.sync.DesktopOAuthTokenProvider;
import com.gavel.checklist.desktop.sync.DesktopSyncController;
import com.gavel.checklist.desktop.sync.SyncStatusListener;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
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

  @Test
  void syncController_disconnectClearsTokensKeepsDataAndShutdownFlushesCleanly()
      throws IOException {
    LocalRepository repository = new LocalRepository(tempDir);
    ChecklistService service = new ChecklistService(repository);
    service.initialize();
    service.createTask(
        "Keep on disconnect", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, null);

    Path tokensDir = AppPaths.tokensDir(tempDir);
    Files.createDirectories(tokensDir);
    Path tokenFile = tokensDir.resolve("StoredCredential");
    Files.writeString(tokenFile, "token");
    repository.saveSyncState(
        new SyncState(true, "folder-1", Instant.now(), Map.of("shared-folder", Instant.now())));

    SyncStatusListener noopListener =
        new SyncStatusListener() {
          @Override
          public void onSyncStatusChanged(SyncBannerState state, String message) {}

          @Override
          public void onDataUpdated() {}
        };
    DesktopSyncController controller =
        new DesktopSyncController(
            repository, service, new DesktopOAuthTokenProvider(tempDir), noopListener);
    controller.scheduleDebouncedSync();
    controller.shutdown();

    assertEquals(1, service.listTasks().size());
    controller.disconnectDrive();
    assertFalse(controller.isSyncEnabled());
    assertTrue(controller.currentSyncState().sharedLastSyncAt().containsKey("shared-folder"));
    assertFalse(Files.exists(tokenFile));
    assertEquals(1, service.listTasks().size());
  }

  @Test
  void appPathsAndSmokeTest_resolveExpectedFilesAndPassCleanly() {
    assertEquals(tempDir.resolve("oauth-client.json"), AppPaths.oauthClientFile(tempDir));
    assertEquals(tempDir.resolve("logs").resolve("checklist.log"), AppPaths.mainLogFile(tempDir));
    assertEquals(tempDir.resolve(".lock"), AppPaths.lockFile(tempDir));
    assertNotNull(AppPaths.resolveDefaultDataDir());
    assertTrue(Main.runSmokeTestIfRequested(new String[] {"--smoke-test"}));
    assertFalse(Main.runSmokeTestIfRequested(new String[] {}));
  }
}
