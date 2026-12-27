/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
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

    LinearLayout container = DialogUiSupport.makeFormContainer(context);
    TextView summaryView = new TextView(context);
    summaryView.setText(summary);
    summaryView.setPadding(0, 0, 0, DialogUiSupport.dp(context, 12));
    container.addView(summaryView);

    AlertDialog[] dialogRef = new AlertDialog[1];
    Runnable[] actions = {
      () -> showQuickHelp(context, dataDir),
      () -> DialogUiSupport.openUrl(context, RELEASES_URL),
      () -> DialogUiSupport.openUrl(context, GITHUB_URL),
      () -> showLicenses(context, dataDir),
      () -> showDiagnosticLog(context, dataDir)
    };
    for (int i = 0; i < options.length; i++) {
      final int index = i;
      Button btn = new Button(context);
      btn.setText(options[i]);
      btn.setAllCaps(false);
      btn.setOnClickListener(
          ignored -> {
            if (dialogRef[0] != null && dialogRef[0].isShowing()) {
              dialogRef[0].dismiss();
            }
            actions[index].run();
          });
      container.addView(btn);
    }

    dialogRef[0] =
        DialogUiSupport.showManaged(
            context,
            new MaterialAlertDialogBuilder(context)
                .setTitle("About " + BuildInfo.APP_NAME)
                .setView(DialogUiSupport.wrapInScroll(context, container))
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
