/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.app;

import android.app.Application;
import android.content.Context;
import com.gavel.checklist.android.sync.AndroidOAuthTokenProvider;
import com.gavel.checklist.android.sync.AndroidSyncController;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.LocalRepository;
import java.io.IOException;
import java.nio.file.Path;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Android Application holding the shared repository, checklist service, and sync controller. */
public final class ChecklistApp extends Application {

  private static final Logger LOGGER = Logger.getLogger(ChecklistApp.class.getName());

  private Path dataDir;
  private AndroidPreferences preferences;
  private LocalRepository repository;
  private ChecklistService service;
  private AndroidOAuthTokenProvider tokenProvider;
  private AndroidSyncController syncController;

  @Override
  public void onCreate() {
    super.onCreate();
    this.dataDir = AndroidPaths.dataDir(this);
    this.preferences = new AndroidPreferences(this);
    AndroidPreferences.applyThemeMode(preferences.themeMode());
    try {
      DiagnosticLogManager.install(dataDir);
    } catch (IOException ex) {
      LOGGER.log(Level.WARNING, "Failed to install Android diagnostic log handler", ex);
    }
    this.repository = new LocalRepository(dataDir);
    this.service = new ChecklistService(repository);
    try {
      service.initialize();
    } catch (IOException ex) {
      LOGGER.log(Level.SEVERE, "Failed to initialize checklist storage", ex);
    }
    this.tokenProvider = new AndroidOAuthTokenProvider(this, preferences);
    this.syncController = new AndroidSyncController(this, repository, service, tokenProvider);
  }

  public static ChecklistApp from(Context context) {
    return (ChecklistApp) context.getApplicationContext();
  }

  public Path dataDir() {
    return dataDir;
  }

  public AndroidPreferences preferences() {
    return preferences;
  }

  public LocalRepository repository() {
    return repository;
  }

  public ChecklistService service() {
    return service;
  }

  public AndroidOAuthTokenProvider tokenProvider() {
    return tokenProvider;
  }

  public AndroidSyncController syncController() {
    return syncController;
  }
}
