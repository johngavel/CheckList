/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import com.gavel.checklist.android.app.AndroidPaths;
import com.gavel.checklist.android.app.AndroidPreferences;
import com.gavel.checklist.android.app.DiagnosticLogManager;
import com.gavel.checklist.android.sync.AndroidOAuthTokenProvider;
import com.gavel.checklist.android.sync.AndroidSyncController;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SeedData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import java.util.logging.FileHandler;
import java.util.logging.Logger;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** Robolectric unit tests for Android preferences persistence, paths, and rotating log files. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class AndroidStorageAndLogTest {

  @Test
  public void preferencesPersistThemeCollapseAndAccountEmail() {
    Context ctx = RuntimeEnvironment.getApplication();
    AndroidPreferences prefs = new AndroidPreferences(ctx);
    prefs.setThemeMode(AndroidPreferences.THEME_DARK);
    assertEquals(AndroidPreferences.THEME_DARK, prefs.themeMode());

    assertTrue(prefs.toggleCategoryCollapsed("cat-1"));
    assertTrue(prefs.collapsedCategoryIds().contains("cat-1"));
    assertFalse(prefs.toggleCategoryCollapsed("cat-1"));
    assertFalse(prefs.collapsedCategoryIds().contains("cat-1"));

    prefs.setConnectedEmail("user@example.com");
    assertEquals("user@example.com", prefs.connectedEmail());
    prefs.setConnectedEmail(null);
    assertNull(prefs.connectedEmail());
  }

  @Test
  public void diagnosticLogInstallsAndReadsTail() throws IOException {
    Path tempDir = Files.createTempDirectory("checklist-android-log-");
    FileHandler handler = DiagnosticLogManager.install(tempDir);
    Logger.getLogger("com.gavel.checklist.test").info("Android log sanity check");
    handler.flush();
    handler.close();
    String tail = DiagnosticLogManager.readRecentLogTail(tempDir);
    Path logZero = AndroidPaths.logsDir(tempDir).resolve("checklist.log.0");
    assertTrue(Files.exists(logZero) || Files.exists(AndroidPaths.mainLogFile(tempDir)));
    assertTrue(tail.contains("Android log sanity check"));
  }

  @Test
  public void syncController_promotesPendingDebounceOnStopAndDisconnectKeepsLocalData()
      throws IOException {
    Context ctx = RuntimeEnvironment.getApplication();
    Path tempDir = Files.createTempDirectory("checklist-android-sync-");
    LocalRepository repository = new LocalRepository(tempDir);
    ChecklistService service = new ChecklistService(repository);
    service.initialize();
    service.createTask(
        "Android local task", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, null);
    repository.saveSyncState(
        new SyncState(false, "folder-1", Instant.now(), Map.of("shared-folder", Instant.now())));

    AndroidPreferences prefs = new AndroidPreferences(ctx);
    AndroidSyncController controller =
        new AndroidSyncController(
            ctx, repository, service, new AndroidOAuthTokenProvider(ctx, prefs));
    assertTrue(controller.enableDriveSync());
    assertTrue(controller.currentSyncState().sharedLastSyncAt().containsKey("shared-folder"));
    controller.scheduleDebouncedSync();
    controller.onForegroundStop();
    controller.disableDriveSync();

    assertFalse(controller.isSyncEnabled());
    assertTrue(controller.currentSyncState().sharedLastSyncAt().containsKey("shared-folder"));
    assertEquals(1, service.listTasks().size());
  }
}
