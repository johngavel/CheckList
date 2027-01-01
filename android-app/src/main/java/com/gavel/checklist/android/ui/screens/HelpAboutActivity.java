/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.screens;

import android.os.Bundle;
import android.widget.TextView;
import com.gavel.checklist.R;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.android.app.DiagnosticLogManager;
import com.gavel.checklist.android.ui.dialogs.DialogUiSupport;
import com.gavel.checklist.android.ui.dialogs.HelpAboutDialog;
import java.io.IOException;
import java.nio.file.Path;

/** Full-screen Help / About screen launching full-screen Quick Help, Licenses, and Log viewers. */
public final class HelpAboutActivity extends BaseScreenActivity {

  private static final String GITHUB_URL = "https://github.com/johngavel/CheckList";
  private static final String RELEASES_URL =
      "https://github.com/johngavel/CheckList/releases/latest";

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    initScreenServices(R.layout.activity_help_about, getString(R.string.action_about));
    ((TextView) findViewById(R.id.text_about_summary)).setText(HelpAboutDialog.buildAboutSummary());
    Path dataDir = ChecklistApp.from(this).dataDir();

    findViewById(R.id.button_about_quick_help)
        .setOnClickListener(
            ignored ->
                TextViewerActivity.open(
                    this, "Quick Help", HelpAboutDialog.quickHelpText(), false, false));
    findViewById(R.id.button_about_desktop)
        .setOnClickListener(ignored -> DialogUiSupport.openUrl(this, RELEASES_URL));
    findViewById(R.id.button_about_github)
        .setOnClickListener(ignored -> DialogUiSupport.openUrl(this, GITHUB_URL));
    findViewById(R.id.button_about_licenses)
        .setOnClickListener(
            ignored ->
                TextViewerActivity.open(
                    this,
                    "Open Source Licenses",
                    HelpAboutDialog.readBundledNotices(this),
                    true,
                    false));
    findViewById(R.id.button_about_log).setOnClickListener(ignored -> openDiagnosticLog(dataDir));
  }

  @Override
  protected void refreshContent() {}

  private void openDiagnosticLog(Path dataDir) {
    String tail;
    try {
      tail = DiagnosticLogManager.readRecentLogTail(dataDir);
    } catch (IOException ex) {
      tail = "Failed to read log: " + ex.getMessage();
    }
    TextViewerActivity.open(this, "Diagnostic Log", tail, true, true);
  }
}
