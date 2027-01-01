/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.app;

import java.util.Set;

/** Desktop-only UI preferences persisted separately from synced checklist entities. */
public record DesktopSettings(
    boolean darkMode,
    int windowWidth,
    int windowHeight,
    Integer windowX,
    Integer windowY,
    Set<String> collapsedCategoryIds) {

  public static final int DEFAULT_WIDTH = 980;
  public static final int DEFAULT_HEIGHT = 720;
  public static final int MIN_WIDTH = 380;
  public static final int MIN_HEIGHT = 320;

  /** Validates bounds and copies collapsed category IDs. */
  public DesktopSettings {
    windowWidth = windowWidth < MIN_WIDTH ? DEFAULT_WIDTH : windowWidth;
    windowHeight = windowHeight < MIN_HEIGHT ? DEFAULT_HEIGHT : windowHeight;
    collapsedCategoryIds =
        collapsedCategoryIds == null ? Set.of() : Set.copyOf(collapsedCategoryIds);
  }

  /** Returns default desktop settings. */
  public static DesktopSettings defaults() {
    return new DesktopSettings(false, DEFAULT_WIDTH, DEFAULT_HEIGHT, null, null, Set.of());
  }

  /** Returns an unmodifiable copy of collapsed category IDs. */
  @Override
  public Set<String> collapsedCategoryIds() {
    return Set.copyOf(collapsedCategoryIds);
  }
}
