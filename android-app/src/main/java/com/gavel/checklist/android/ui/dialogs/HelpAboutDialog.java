/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import com.gavel.checklist.android.app.DiagnosticLogManager;
import com.gavel.checklist.core.BuildInfo;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * Help / About dialog with version, licenses, quick help, Desktop link, and diagnostic log view.
 */
public final class HelpAboutDialog {

  private static final String GITHUB_URL = "https://github.com/johngavel/CheckList";
  private static final String RELEASES_URL =
      "https://github.com/johngavel/CheckList/releases/latest";
  private static final int SUMMARY_PAD_DP = 12;
  private static final int LICENSE_PAD_DP = 16;
  private static final int LICENSE_TEXT_SP = 12;
  private static final int IO_BUFFER_SIZE = 4096;

  private HelpAboutDialog() {}

  public static void show(Context context, Path dataDir) {
    String[] options = {
      "Quick Help",
      "Get Desktop App (Linux .deb/Snap & Windows .exe/.msi)",
      "GitHub Project Homepage",
      "Open Source Licenses",
      "Diagnostic Log"
    };
    Runnable[] actions = {
      () -> showQuickHelp(context, dataDir),
      () -> DialogUiSupport.openUrl(context, RELEASES_URL),
      () -> DialogUiSupport.openUrl(context, GITHUB_URL),
      () -> showLicenses(context, dataDir),
      () -> showDiagnosticLog(context, dataDir)
    };
    LinearLayout container = DialogUiSupport.makeFormContainer(context);
    TextView summaryView = new TextView(context);
    summaryView.setText(aboutSummary());
    summaryView.setPadding(0, 0, 0, DialogUiSupport.dp(context, SUMMARY_PAD_DP));
    container.addView(summaryView);

    AlertDialog[] dialogRef = new AlertDialog[1];
    for (int i = 0; i < options.length; i++) {
      container.addView(buildOptionButton(context, options[i], actions[i], dialogRef));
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

  public static String buildAboutSummary() {
    return aboutSummary();
  }

  private static String aboutSummary() {
    return BuildInfo.APP_NAME
        + " v"
        + BuildInfo.getVersion()
        + "\nCopyright (c) 2026-2027 John J. Gavel — MIT License\n\n"
        + "Multi-stage waterfall task tracker with recurring schedules, templates, "
        + "notes, yearly log export, and optional Google Drive sync (/GavelChecklistData/).";
  }

  private static Button buildOptionButton(
      Context context, String label, Runnable action, AlertDialog[] dialogRef) {
    Button btn = new Button(context);
    btn.setText(label);
    btn.setAllCaps(false);
    btn.setOnClickListener(
        ignored -> {
          if (dialogRef[0] != null && dialogRef[0].isShowing()) {
            dialogRef[0].dismiss();
          }
          action.run();
        });
    return btn;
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
        + "4. Edits sync automatically; Leave Shared Project removes the local copy safely.";
  }

  private static void showQuickHelp(Context context, Path dataDir) {
    String guide = quickHelpText();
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
    String text = readBundledNotices(context);
    TextView tv = new TextView(context);
    int pad = DialogUiSupport.dp(context, LICENSE_PAD_DP);
    tv.setPadding(pad, pad, pad, pad);
    tv.setText(text);
    tv.setTypeface(Typeface.MONOSPACE);
    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, LICENSE_TEXT_SP);
    tv.setTextIsSelectable(true);
    DialogUiSupport.showManaged(
        context,
        new MaterialAlertDialogBuilder(context)
            .setTitle("Open Source Licenses")
            .setView(DialogUiSupport.wrapInScroll(context, tv))
            .setNeutralButton(
                "Copy", (ignored, w) -> DialogUiSupport.copyText(context, "Licenses", text))
            .setPositiveButton("Back", (ignored, w) -> show(context, dataDir)),
        () -> show(context, dataDir),
        () -> DialogUiSupport.kindBundle("help_about"));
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
