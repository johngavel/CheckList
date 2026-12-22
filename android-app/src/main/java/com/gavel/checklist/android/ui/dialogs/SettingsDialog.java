/*
 * Copyright (c) 2026 John J. Gavel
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
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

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
    syncInfo.setText(
        enabled
            ? "Connected: " + (email == null || email.isBlank() ? "Google Drive" : email)
            : "Local-only (Google Drive sync disabled)");
    DialogUiSupport.addLabeledField(context, form, "Google Drive Sync", syncInfo);

    LinearLayout driveButtons = new LinearLayout(context);
    driveButtons.setOrientation(LinearLayout.HORIZONTAL);
    Button connectBtn = new Button(context);
    connectBtn.setText(enabled ? "Reconnect Drive" : "Connect Drive");
    Button disconnectBtn = new Button(context);
    disconnectBtn.setText(R.string.action_disconnect);
    disconnectBtn.setEnabled(enabled);
    driveButtons.addView(connectBtn);
    driveButtons.addView(disconnectBtn);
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
        new MaterialAlertDialogBuilder(context)
            .setTitle("Settings")
            .setView(DialogUiSupport.wrapInScroll(context, form))
            .setPositiveButton("Done", null)
            .create();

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
    themeGroup.setOnCheckedChangeListener((group, checkedId) -> prefs.setThemeMode(checkedId - 1));
    dialog.show();
  }
}
