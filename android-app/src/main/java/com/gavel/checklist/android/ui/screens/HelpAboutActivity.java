/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.screens;

import android.os.Bundle;
import android.widget.TextView;
import com.gavel.checklist.R;
import com.gavel.checklist.android.ui.dialogs.DialogUiSupport;
import com.gavel.checklist.android.ui.dialogs.HelpAboutDialog;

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

    findViewById(R.id.button_about_quick_help)
        .setOnClickListener(
            ignored -> TextViewerActivity.openSource(this, TextViewerActivity.Source.QUICK_HELP));
    findViewById(R.id.button_about_desktop)
        .setOnClickListener(ignored -> DialogUiSupport.openUrl(this, RELEASES_URL));
    findViewById(R.id.button_about_github)
        .setOnClickListener(ignored -> DialogUiSupport.openUrl(this, GITHUB_URL));
    findViewById(R.id.button_about_licenses)
        .setOnClickListener(
            ignored -> TextViewerActivity.openSource(this, TextViewerActivity.Source.LICENSES));
    findViewById(R.id.button_about_log)
        .setOnClickListener(
            ignored ->
                TextViewerActivity.openSource(this, TextViewerActivity.Source.DIAGNOSTIC_LOG));
  }

  @Override
  protected void refreshContent() {}
}
