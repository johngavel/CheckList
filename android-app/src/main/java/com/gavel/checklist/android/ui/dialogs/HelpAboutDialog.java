/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import com.gavel.checklist.android.app.DiagnosticLogManager;
import com.gavel.checklist.core.BuildInfo;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.nio.file.Path;

/**
 * Help / About dialog with version, licenses, quick help, Desktop link, and diagnostic log view.
 */
public final class HelpAboutDialog {

  private static final String GITHUB_URL = "https://github.com/johngavel/CheckList";
  private static final String RELEASES_URL =
      "https://github.com/johngavel/CheckList/releases/latest";

  private HelpAboutDialog() {}

  public static void show(Context context, Path dataDir) {
    String summary =
        BuildInfo.APP_NAME
            + " v"
            + BuildInfo.getVersion()
            + "\nCopyright (c) 2026 John J. Gavel — MIT License\n\n"
            + "Multi-stage waterfall task tracker with recurring schedules, templates, "
            + "notes, yearly log export, and optional Google Drive sync (/GavelChecklistData/).";

    String[] options = {
      "Quick Help",
      "Get Desktop App (Linux .deb/Snap & Windows .exe/.msi)",
      "GitHub Project Homepage",
      "Open Source Licenses",
      "Diagnostic Log"
    };

    DialogUiSupport.showManaged(
        context,
        new MaterialAlertDialogBuilder(context)
            .setTitle("About " + BuildInfo.APP_NAME)
            .setMessage(summary)
            .setItems(
                options,
                (ignored, which) -> {
                  switch (which) {
                    case 0 -> showQuickHelp(context, dataDir);
                    case 1 -> DialogUiSupport.openUrl(context, RELEASES_URL);
                    case 2 -> DialogUiSupport.openUrl(context, GITHUB_URL);
                    case 3 -> showLicenses(context, dataDir);
                    default -> showDiagnosticLog(context, dataDir);
                  }
                })
            .setPositiveButton("Close", null),
        null,
        () -> DialogUiSupport.kindBundle("help_about"));
  }

  private static void showQuickHelp(Context context, Path dataDir) {
    String guide =
        "• Tap the check circle to complete & advance a task (or finish final stage).\n"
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
            + "4. Edits sync automatically; Leave Shared Project removes the local copy safely.";
    DialogUiSupport.showManaged(
        context,
        new MaterialAlertDialogBuilder(context)
            .setTitle("Quick Help")
            .setMessage(guide)
            .setPositiveButton("Back", (ignored, w) -> show(context, dataDir)),
        () -> show(context, dataDir),
        () -> DialogUiSupport.kindBundle("help_about"));
  }

  private static void showLicenses(Context context, Path dataDir) {
    String text =
        "Cascade Checklist is licensed under the MIT License.\n\n"
            + "Third-party libraries:\n"
            + "• Gson (Apache 2.0)\n"
            + "• OkHttp (Apache 2.0)\n"
            + "• AndroidX AppCompat & WorkManager (Apache 2.0)\n"
            + "• Material Components for Android (Apache 2.0)\n"
            + "• Google Play Services Auth (Android SDK Terms)\n"
            + "• JUnit 4, Robolectric & ArchUnit (EPL / MIT / Apache 2.0, test only)";
    DialogUiSupport.showManaged(
        context,
        new MaterialAlertDialogBuilder(context)
            .setTitle("Open Source Licenses")
            .setMessage(text)
            .setPositiveButton("Back", (ignored, w) -> show(context, dataDir)),
        () -> show(context, dataDir),
        () -> DialogUiSupport.kindBundle("help_about"));
  }

  private static void showDiagnosticLog(Context context, Path dataDir) {
    String tail;
    try {
      tail = DiagnosticLogManager.readRecentLogTail(dataDir);
    } catch (IOException ex) {
      tail = "Failed to read log: " + ex.getMessage();
    }
    String logText = tail;
    DialogUiSupport.showManaged(
        context,
        new MaterialAlertDialogBuilder(context)
            .setTitle("Diagnostic Log")
            .setMessage(logText)
            .setPositiveButton("Back", (ignored, w) -> show(context, dataDir))
            .setNeutralButton(
                "Copy", (ignored, w) -> DialogUiSupport.copyText(context, "Log", logText))
            .setNegativeButton(
                "Share",
                (ignored, w) -> {
                  Intent share = new Intent(Intent.ACTION_SEND);
                  share.setType("text/plain");
                  share.putExtra(Intent.EXTRA_SUBJECT, "Cascade Checklist Diagnostic Log");
                  share.putExtra(Intent.EXTRA_TEXT, logText);
                  try {
                    context.startActivity(Intent.createChooser(share, "Share Diagnostic Log"));
                  } catch (ActivityNotFoundException ex) {
                    DialogUiSupport.copyText(context, "Log", logText);
                    DialogUiSupport.showError(
                        context, "No sharing app available; diagnostic log copied.", null);
                  }
                }),
        () -> show(context, dataDir),
        () -> DialogUiSupport.kindBundle("help_about"));
  }
}
