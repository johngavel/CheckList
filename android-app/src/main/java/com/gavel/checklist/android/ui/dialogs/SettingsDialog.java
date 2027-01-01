/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.Context;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import com.gavel.checklist.R;
import com.gavel.checklist.android.app.AndroidPreferences;
import com.gavel.checklist.android.sync.AndroidOAuthTokenProvider;
import com.gavel.checklist.android.sync.AndroidSyncController;
import com.gavel.checklist.core.model.SyncState;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Settings dialog managing Google Drive OAuth connection and Light/Dark/System theme mode. */
public final class SettingsDialog {

  private SettingsDialog() {}

  public static void show(
      Context context,
      AndroidPreferences prefs,
      AndroidOAuthTokenProvider tokenProvider,
      AndroidSyncController syncController,
      Runnable onConnectGoogleDrive) {
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    boolean enabled = syncController.isSyncEnabled();
    TextView syncInfo = new TextView(context);
    syncInfo.setText(buildSyncSummary(syncController, enabled, tokenProvider.connectedEmail()));
    DialogUiSupport.addLabeledField(context, form, "Google Drive Sync", syncInfo);

    Button connectBtn = new Button(context);
    connectBtn.setText(enabled ? "Reconnect Drive" : "Connect Drive");
    Button disconnectBtn = new Button(context);
    disconnectBtn.setText(R.string.action_disconnect);
    disconnectBtn.setEnabled(enabled);
    Button syncNowBtn = new Button(context);
    syncNowBtn.setText(R.string.action_sync);
    syncNowBtn.setEnabled(enabled && !syncController.isSyncInFlight());
    addDriveButtons(context, form, connectBtn, disconnectBtn, syncNowBtn);

    RadioGroup themeGroup = buildThemeGroup(context, prefs);
    DialogUiSupport.addLabeledField(context, form, "Appearance", themeGroup);

    var dialog =
        DialogUiSupport.showManaged(
            context,
            new MaterialAlertDialogBuilder(context)
                .setTitle("Settings")
                .setView(DialogUiSupport.wrapInScroll(context, form))
                .setPositiveButton("Done", null),
            null,
            () -> DialogUiSupport.kindBundle("settings"));
    if (dialog == null) {
      return;
    }
    wireActions(
        dialog,
        prefs,
        syncController,
        onConnectGoogleDrive,
        new DriveButtons(connectBtn, disconnectBtn, syncNowBtn, themeGroup));
  }

  private record DriveButtons(
      Button connectBtn, Button disconnectBtn, Button syncNowBtn, RadioGroup themeGroup) {}

  private static void addDriveButtons(
      Context context, LinearLayout form, Button connectBtn, Button disconnectBtn, Button syncBtn) {
    ChipGroup driveButtons = DialogUiSupport.makeWrappingButtonRow(context);
    driveButtons.addView(connectBtn);
    driveButtons.addView(disconnectBtn);
    driveButtons.addView(syncBtn);
    form.addView(driveButtons);
  }

  private static RadioGroup buildThemeGroup(Context context, AndroidPreferences prefs) {
    RadioGroup themeGroup = new RadioGroup(context);
    addThemeRadio(context, themeGroup, AndroidPreferences.THEME_SYSTEM, R.string.theme_system);
    addThemeRadio(context, themeGroup, AndroidPreferences.THEME_LIGHT, R.string.theme_light);
    addThemeRadio(context, themeGroup, AndroidPreferences.THEME_DARK, R.string.theme_dark);
    themeGroup.check(prefs.themeMode() + 1);
    return themeGroup;
  }

  private static void addThemeRadio(Context context, RadioGroup group, int mode, int labelRes) {
    RadioButton btn = new RadioButton(context);
    btn.setId(mode + 1);
    btn.setText(labelRes);
    group.addView(btn);
  }

  private static void wireActions(
      androidx.appcompat.app.AlertDialog dialog,
      AndroidPreferences prefs,
      AndroidSyncController syncController,
      Runnable onConnectGoogleDrive,
      DriveButtons buttons) {
    buttons.connectBtn.setOnClickListener(
        ignored -> {
          dialog.dismiss();
          onConnectGoogleDrive.run();
        });
    buttons.disconnectBtn.setOnClickListener(
        ignored -> {
          syncController.disableDriveSync();
          dialog.dismiss();
        });
    buttons.syncNowBtn.setOnClickListener(
        ignored -> {
          syncController.triggerSyncNow();
          dialog.dismiss();
        });
    buttons.themeGroup.setOnCheckedChangeListener(
        (group, checkedId) -> {
          int nextMode = checkedId - 1;
          if (nextMode != prefs.themeMode()) {
            dialog.dismiss();
            prefs.setThemeMode(nextMode);
          }
        });
  }

  public static String buildSyncSummary(
      AndroidSyncController syncController, boolean enabled, String email) {
    if (!enabled) {
      return "Local-only (Google Drive sync disabled)";
    }
    String accountLabel = email == null || email.isBlank() ? "Google Drive" : email;
    String lastSyncText = "pending";
    try {
      SyncState state = syncController.currentSyncState();
      if (state.lastSyncAt() != null) {
        lastSyncText =
            DateTimeFormatter.ofPattern("MM/dd/yyyy HH:mm")
                .format(state.lastSyncAt().atZone(ZoneId.systemDefault()));
      }
    } catch (IOException ignored) {
      // Fallback to pending label if sync state cannot be read.
    }
    return "Connected: "
        + accountLabel
        + "\nFolder: /GavelChecklistData/\nLast sync: "
        + lastSyncText;
  }
}
