/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.screens;

import android.content.Context;
import android.os.Bundle;
import android.widget.TextView;
import com.gavel.checklist.R;
import com.gavel.checklist.android.ui.dialogs.DialogUiSupport;
import com.gavel.checklist.core.BuildInfo;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Full-screen Help / About screen launching full-screen Quick Help, Licenses, and Log viewers. */
public final class HelpAboutActivity extends BaseScreenActivity {

  private static final int IO_BUFFER_SIZE = 4096;
  private static final String GITHUB_URL = "https://github.com/johngavel/CheckList";
  private static final String RELEASES_URL =
      "https://github.com/johngavel/CheckList/releases/latest";

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    initScreenServices(R.layout.activity_help_about, getString(R.string.action_about));
    ((TextView) findViewById(R.id.text_about_summary)).setText(buildAboutSummary());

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

  public static String buildAboutSummary() {
    return BuildInfo.APP_NAME
        + " v"
        + BuildInfo.getVersion()
        + "\nCopyright (c) 2026-2027 John J. Gavel — MIT License\n\n"
        + "Multi-stage waterfall task tracker with recurring schedules, templates, "
        + "notes, yearly log export, and optional Google Drive sync in /GavelChecklistData/.";
  }

  public static String quickHelpText() {
    return "• Tap the check circle to complete & advance a task (or finish final stage).\n"
        + "• Tap any task row to edit title, project, category, or due date.\n"
        + "• Long-press a task row (or tap Delete inside Edit) to delete without logging.\n"
        + "• Tap Undo in the toolbar to revert your most recent completion.\n"
        + "• Red due badge = due today or overdue; Amber badge = due within 7 days.\n"
        + "• Upcoming (7d) filter shows tasks due within 7 days and keeps undated tasks visible.\n"
        + "• Connect Google Drive in Settings for optional multi-device sync.\n\n"
        + "How to Share a Project (2-User Sync):\n"
        + "1. Both users connect Google Drive in Settings (personal data stays private).\n"
        + "2. Owner opens Projects -> Share Project and shares the link/ID.\n"
        + "3. Collaborator opens Projects -> Join Shared and pastes the link/ID.\n"
        + "4. Edits sync automatically; Unshare (Keep Private Copy) or Leave & Remove Locally exits.\n"
        + "5. If the owner unshares or revokes folder access, collaborators automatically keep a private copy.";
  }

  public static String readBundledNotices(Context context) {
    try (InputStream in = context.getAssets().open("third_party_notices.txt");
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      byte[] buf = new byte[IO_BUFFER_SIZE];
      int read;
      while ((read = in.read(buf)) != -1) {
        out.write(buf, 0, read);
      }
      return new String(out.toByteArray(), StandardCharsets.UTF_8);
    } catch (IOException ex) {
      return "Unable to load third-party license notices: " + ex.getMessage();
    }
  }
}
