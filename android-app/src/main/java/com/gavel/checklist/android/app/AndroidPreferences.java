/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.app;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.appcompat.app.AppCompatDelegate;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Android-only UI and account preferences backed by {@link SharedPreferences}. */
public final class AndroidPreferences {

  public static final int THEME_SYSTEM = 0;
  public static final int THEME_LIGHT = 1;
  public static final int THEME_DARK = 2;

  private static final String PREFS_NAME = "cascade_checklist_prefs";
  private static final String KEY_THEME_MODE = "theme_mode";
  private static final String KEY_COLLAPSED_CATS = "collapsed_category_ids";
  private static final String KEY_ACCOUNT_EMAIL = "google_account_email";

  private final SharedPreferences prefs;

  public AndroidPreferences(Context context) {
    this.prefs =
        context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
  }

  public int themeMode() {
    return prefs.getInt(KEY_THEME_MODE, THEME_SYSTEM);
  }

  public void setThemeMode(int mode) {
    prefs.edit().putInt(KEY_THEME_MODE, mode).apply();
    applyThemeMode(mode);
  }

  public static void applyThemeMode(int mode) {
    int nightMode =
        switch (mode) {
          case THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO;
          case THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES;
          default -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        };
    AppCompatDelegate.setDefaultNightMode(nightMode);
  }

  public Set<String> collapsedCategoryIds() {
    Set<String> stored = prefs.getStringSet(KEY_COLLAPSED_CATS, Collections.emptySet());
    return Collections.unmodifiableSet(new HashSet<>(stored));
  }

  public boolean toggleCategoryCollapsed(String categoryId) {
    Set<String> next = new HashSet<>(collapsedCategoryIds());
    boolean collapsed;
    if (next.contains(categoryId)) {
      next.remove(categoryId);
      collapsed = false;
    } else {
      next.add(categoryId);
      collapsed = true;
    }
    prefs.edit().putStringSet(KEY_COLLAPSED_CATS, next).apply();
    return collapsed;
  }

  public String connectedEmail() {
    return prefs.getString(KEY_ACCOUNT_EMAIL, null);
  }

  public void setConnectedEmail(String email) {
    if (email == null || email.isBlank()) {
      prefs.edit().remove(KEY_ACCOUNT_EMAIL).apply();
    } else {
      prefs.edit().putString(KEY_ACCOUNT_EMAIL, email.trim()).apply();
    }
  }
}
