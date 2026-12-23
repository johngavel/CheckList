/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.Context;
import android.os.Bundle;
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
    String email = tokenProvider.connectedEmail();
    TextView syncInfo = new TextView(context);
    syncInfo.setText(buildSyncSummary(syncController, enabled, email));
    DialogUiSupport.addLabeledField(context, form, "Google Drive Sync", syncInfo);

    ChipGroup driveButtons = DialogUiSupport.makeWrappingButtonRow(context);
    Button connectBtn = new Button(context);
    connectBtn.setText(enabled ? "Reconnect Drive" : "Connect Drive");
    Button disconnectBtn = new Button(context);
    disconnectBtn.setText(R.string.action_disconnect);
    disconnectBtn.setEnabled(enabled);
    Button syncNowBtn = new Button(context);
    syncNowBtn.setText(R.string.action_sync);
    syncNowBtn.setEnabled(enabled && !syncController.isSyncInFlight());
    driveButtons.addView(connectBtn);
    driveButtons.addView(disconnectBtn);
    driveButtons.addView(syncNowBtn);
    form.addView(driveButtons);

    RadioGroup themeGroup = new RadioGroup(context);
    RadioButton sysBtn = new RadioButton(context);
    sysBtn.setId(AndroidPreferences.THEME_SYSTEM + 1);
    sysBtn.setText(R.string.theme_system);
    RadioButton lightBtn = new RadioButton(context);
    lightBtn.setId(AndroidPreferences.THEME_LIGHT + 1);
    lightBtn.setText(R.string.theme_light);
    RadioButton darkBtn = new RadioButton(context);
    darkBtn.setId(AndroidPreferences.THEME_DARK + 1);
    darkBtn.setText(R.string.theme_dark);
    themeGroup.addView(sysBtn);
    themeGroup.addView(lightBtn);
    themeGroup.addView(darkBtn);
    themeGroup.check(prefs.themeMode() + 1);
    DialogUiSupport.addLabeledField(context, form, "Appearance", themeGroup);

    var dialog =
        DialogUiSupport.showManaged(
            context,
            new MaterialAlertDialogBuilder(context)
                .setTitle("Settings")
                .setView(DialogUiSupport.wrapInScroll(context, form))
                .setPositiveButton("Done", null),
            null,
            () -> {
              Bundle b = new Bundle();
              b.putString("kind", "settings");
              return b;
            });
    if (dialog == null) {
      return;
    }

    connectBtn.setOnClickListener(
        ignored -> {
          dialog.dismiss();
          onConnectGoogleDrive.run();
        });
    disconnectBtn.setOnClickListener(
        ignored -> {
          syncController.disableDriveSync();
          dialog.dismiss();
        });
    syncNowBtn.setOnClickListener(
        ignored -> {
          syncController.triggerSyncNow();
          dialog.dismiss();
        });
    themeGroup.setOnCheckedChangeListener(
        (group, checkedId) -> {
          int nextMode = checkedId - 1;
          if (nextMode != prefs.themeMode()) {
            dialog.dismiss();
            prefs.setThemeMode(nextMode);
          }
        });
  }

  private static String buildSyncSummary(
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
