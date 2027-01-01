/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.app;

import com.gavel.checklist.core.storage.JsonStore;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Objects;

/** Loads and atomically saves {@link DesktopSettings} to {@code desktop-settings.json}. */
public final class DesktopSettingsStore {

  private final Path settingsPath;
  private final JsonStore jsonStore = new JsonStore();

  public DesktopSettingsStore(Path dataDir) {
    Objects.requireNonNull(dataDir, "dataDir must not be null");
    this.settingsPath = AppPaths.settingsFile(dataDir);
  }

  public DesktopSettings load() throws IOException {
    return jsonStore.readObject(settingsPath, DesktopSettings.class, DesktopSettings.defaults());
  }

  public void save(DesktopSettings settings) throws IOException {
    Objects.requireNonNull(settings, "settings must not be null");
    jsonStore.writeObject(settingsPath, settings);
  }
}
