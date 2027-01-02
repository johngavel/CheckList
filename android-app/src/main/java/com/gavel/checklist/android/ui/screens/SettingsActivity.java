/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.screens;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.RadioGroup;
import android.widget.TextView;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import com.gavel.checklist.R;
import com.gavel.checklist.android.app.AndroidPreferences;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.android.sync.AndroidOAuthTokenProvider;
import com.gavel.checklist.android.sync.AndroidSyncController;
import com.gavel.checklist.android.sync.SyncStatusListener;
import com.gavel.checklist.android.ui.dialogs.DialogUiSupport;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.common.api.CommonStatusCodes;

/** Full-screen Settings screen for Google Drive sync controls and Light/Dark/System theme. */
public final class SettingsActivity extends BaseScreenActivity implements SyncStatusListener {

  private TextView syncSummaryView;
  private Button disconnectBtn;
  private Button syncNowBtn;
  private RadioGroup themeGroup;

  private final ActivityResultLauncher<Intent> signInLauncher =
      registerForActivityResult(
          new ActivityResultContracts.StartActivityForResult(),
          result -> {
            handleGoogleSignInResult(result);
            refreshContent();
          });

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    initScreenServices(R.layout.activity_settings, getString(R.string.action_settings));
    this.syncSummaryView = findViewById(R.id.text_settings_sync_summary);
    this.disconnectBtn = findViewById(R.id.button_settings_disconnect);
    this.syncNowBtn = findViewById(R.id.button_settings_sync_now);
    this.themeGroup = findViewById(R.id.radio_theme_group);

    findViewById(R.id.button_settings_connect).setOnClickListener(ignored -> launchGoogleSignIn());
    disconnectBtn.setOnClickListener(
        ignored -> {
          syncController().disableDriveSync();
          refreshContent();
        });
    syncNowBtn.setOnClickListener(
        ignored -> {
          syncController().triggerSyncNow();
          refreshContent();
        });
    bindThemeGroup();
    refreshContent();
  }

  @Override
  protected void onStart() {
    super.onStart();
    refreshContent();
  }

  @SuppressWarnings("deprecation")
  private void launchGoogleSignIn() {
    var signInClient = AndroidOAuthTokenProvider.buildSignInClient(this);
    if (syncController() != null && syncController().isSyncEnabled()) {
      signInClient
          .signOut()
          .addOnCompleteListener(
              ignored -> {
                if (DialogUiSupport.isContextAlive(this)) {
                  signInLauncher.launch(signInClient.getSignInIntent());
                } else {
                  reconcileIfSignedOut();
                }
              });
      return;
    }
    signInLauncher.launch(signInClient.getSignInIntent());
  }

  @SuppressWarnings("deprecation")
  private void handleGoogleSignInResult(ActivityResult result) {
    Intent data = result.getData();
    if (result.getResultCode() == RESULT_CANCELED || data == null) {
      reconcileIfSignedOut();
      return;
    }
    try {
      GoogleSignInAccount account =
          GoogleSignIn.getSignedInAccountFromIntent(data).getResult(ApiException.class);
      ChecklistApp.from(this).tokenProvider().recordConnectedAccount(account);
      syncController().enableDriveSync();
    } catch (ApiException ex) {
      int code = ex.getStatusCode();
      if (code == GoogleSignInStatusCodes.SIGN_IN_CANCELLED || code == CommonStatusCodes.CANCELED) {
        reconcileIfSignedOut();
        return;
      }
      DialogUiSupport.showError(this, "Google Sign-In failed (" + code + ")", ex);
    }
  }

  private void reconcileIfSignedOut() {
    if (syncController() != null
        && syncController().isSyncEnabled()
        && !ChecklistApp.from(this).tokenProvider().isConfigured()) {
      syncController().disableDriveSync();
    }
  }

  private void bindThemeGroup() {
    int checkedId =
        switch (preferences().themeMode()) {
          case AndroidPreferences.THEME_LIGHT -> R.id.radio_theme_light;
          case AndroidPreferences.THEME_DARK -> R.id.radio_theme_dark;
          default -> R.id.radio_theme_system;
        };
    themeGroup.check(checkedId);
    themeGroup.setOnCheckedChangeListener(
        (group, id) -> {
          int next =
              id == R.id.radio_theme_light
                  ? AndroidPreferences.THEME_LIGHT
                  : (id == R.id.radio_theme_dark
                      ? AndroidPreferences.THEME_DARK
                      : AndroidPreferences.THEME_SYSTEM);
          if (next != preferences().themeMode()) {
            preferences().setThemeMode(next);
          }
        });
  }

  @Override
  protected void refreshContent() {
    if (syncController() == null) {
      return;
    }
    boolean enabled = syncController().isSyncEnabled();
    boolean syncing = syncController().isSyncInFlight();
    AndroidOAuthTokenProvider provider = ChecklistApp.from(this).tokenProvider();
    String email = provider.connectedEmail();
    syncSummaryView.setText(buildSyncSummary(syncController(), enabled, email));
    disconnectBtn.setEnabled(enabled);
    syncNowBtn.setText(syncing ? "Syncing..." : "Sync Now");
    syncNowBtn.setEnabled(enabled && !syncing);
  }

  public static String buildSyncSummary(
      AndroidSyncController controller, boolean enabled, String email) {
    if (!enabled) {
      return "Local-only (Drive sync disabled)";
    }
    String account = (email == null || email.isBlank()) ? "Signed in" : "Connected as " + email;
    return controller.isSyncInFlight()
        ? account + " (/GavelChecklistData/) — Syncing..."
        : account + " (/GavelChecklistData/)";
  }

  @Override
  public void onSyncStatusChanged(SyncBannerState state, String message) {
    refreshContent();
  }

  @Override
  public void onDataUpdated() {
    refreshContent();
  }
}
