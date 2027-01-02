/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui.dialogs;

import com.gavel.checklist.desktop.app.AppPaths;
import com.gavel.checklist.desktop.sync.DesktopSyncController;
import com.gavel.checklist.desktop.sync.SyncStatusListener;
import com.gavel.checklist.desktop.theme.ThemeManager;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridBagLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.file.Path;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;

/** Modal dialog for Google Drive sync setup/disconnect and FlatLaf Light/Dark appearance. */
public final class SettingsDialog extends JDialog {

  private static final int PAD = 16;

  private final transient Path dataDir;
  private final transient DesktopSyncController syncController;
  private final transient Consumer<Boolean> onThemeChanged;
  private final JLabel driveStatusLabel = new JLabel();
  private final JButton connectBtn = new JButton("Connect Google Drive");
  private final JButton disconnectBtn = new JButton("Disconnect");
  private final JButton syncNowBtn = new JButton("Sync Now");
  private final JCheckBox darkModeCheck = new JCheckBox("Dark Mode", ThemeManager.isDarkActive());
  private boolean connectInProgress;
  private boolean syncingNow;
  private boolean closedCleanupDone;
  private final transient SyncStatusListener syncObserver =
      new SyncStatusListener() {
        @Override
        public void onSyncStatusChanged(SyncBannerState state, String message) {
          if (isDisplayable()) {
            applyLiveStatus(state, message);
          }
        }

        @Override
        public void onDataUpdated() {
          // MainFrame reloads cards independently.
        }
      };

  /** Creates and displays the Settings dialog. */
  public SettingsDialog(
      Frame owner,
      Path dataDir,
      DesktopSyncController syncController,
      Consumer<Boolean> onThemeChanged) {
    super(owner, "Settings", true);
    this.dataDir = dataDir;
    this.syncController = syncController;
    this.onThemeChanged = onThemeChanged;
    buildUi();
    setDefaultCloseOperation(DISPOSE_ON_CLOSE);
    syncController.addStatusListener(syncObserver);
    addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowClosing(WindowEvent ignored) {
            onDialogClosed();
          }

          @Override
          public void windowClosed(WindowEvent ignored) {
            onDialogClosed();
          }
        });
    refreshState();
    pack();
    setLocationRelativeTo(owner);
  }

  private void onDialogClosed() {
    if (closedCleanupDone) {
      return;
    }
    closedCleanupDone = true;
    syncController.removeStatusListener(syncObserver);
    if (connectInProgress) {
      connectInProgress = false;
      syncController.cancelPendingConnect();
    }
  }

  private void applyLiveStatus(SyncStatusListener.SyncBannerState state, String message) {
    syncingNow = state == SyncStatusListener.SyncBannerState.SYNCING;
    boolean enabled = syncController.isSyncEnabled();
    boolean needsReauth = syncController.needsReauthentication();
    if (needsReauth) {
      driveStatusLabel.setText("Sign-in expired — click Reconnect Google Drive");
      connectBtn.setText("Reconnect Google Drive");
    } else if (enabled) {
      driveStatusLabel.setText("Connected (/GavelChecklistData/) — " + message);
      connectBtn.setText("Connect Google Drive");
    } else if (syncingNow) {
      driveStatusLabel.setText(message);
    } else {
      refreshState();
      return;
    }
    applyDriveButtonStates(enabled, needsReauth);
  }

  private void applyDriveButtonStates(boolean enabled, boolean needsReauth) {
    connectBtn.setEnabled((!enabled || needsReauth) && !connectInProgress);
    disconnectBtn.setEnabled(enabled && !connectInProgress);
    syncNowBtn.setText(syncingNow ? "Syncing..." : "Sync Now");
    syncNowBtn.setEnabled(enabled && !needsReauth && !syncingNow && !connectInProgress);
  }

  private void buildUi() {
    DialogSupport.bindEscapeToClose(this);
    JPanel root = new JPanel(new BorderLayout(PAD, PAD));
    root.setBorder(BorderFactory.createEmptyBorder(PAD, PAD, PAD, PAD));

    JPanel form = new JPanel(new GridBagLayout());
    int row = 0;
    DialogSupport.addFormRow(form, row++, "Google Drive:", driveStatusLabel);
    DialogSupport.addFormRow(form, row++, "Sync Actions:", buildDriveButtons());
    darkModeCheck.addActionListener(ignored -> onThemeChanged.accept(darkModeCheck.isSelected()));
    DialogSupport.addFormRow(form, row++, "Appearance:", darkModeCheck);
    root.add(form, BorderLayout.CENTER);

    JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    JButton closeBtn = new JButton("Close");
    closeBtn.addActionListener(ignored -> dispose());
    getRootPane().setDefaultButton(closeBtn);
    south.add(closeBtn);
    root.add(south, BorderLayout.SOUTH);
    setContentPane(root);
  }

  private JPanel buildDriveButtons() {
    JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT));
    ThemeManager.stylePrimaryButton(connectBtn);
    connectBtn.addActionListener(ignored -> connectDrive());
    disconnectBtn.addActionListener(ignored -> disconnectDrive());
    syncNowBtn.addActionListener(ignored -> syncController.triggerSyncNow());
    panel.add(connectBtn);
    panel.add(disconnectBtn);
    panel.add(syncNowBtn);
    return panel;
  }

  private void refreshState() {
    boolean enabled = syncController.isSyncEnabled();
    boolean needsReauth = syncController.needsReauthentication();
    boolean configured = syncController.isOAuthConfigured();
    if (needsReauth) {
      driveStatusLabel.setText("Sign-in expired — click Reconnect Google Drive");
      connectBtn.setText("Reconnect Google Drive");
    } else if (enabled) {
      driveStatusLabel.setText("Connected (/GavelChecklistData/)");
      connectBtn.setText("Connect Google Drive");
    } else if (configured) {
      driveStatusLabel.setText("Disconnected (Local-only)");
      connectBtn.setText("Connect Google Drive");
    } else {
      driveStatusLabel.setText("Needs oauth-client.json in " + AppPaths.oauthClientFile(dataDir));
      connectBtn.setText("Connect Google Drive");
    }
    connectBtn.setEnabled((!enabled || needsReauth) && !connectInProgress);
    disconnectBtn.setEnabled(enabled && !connectInProgress);
    syncNowBtn.setEnabled(enabled && !needsReauth && !syncingNow && !connectInProgress);
  }

  private void connectDrive() {
    if (!syncController.isOAuthConfigured()) {
      JOptionPane.showMessageDialog(
          this,
          "Place your Google Cloud Desktop oauth-client.json at:\n"
              + AppPaths.oauthClientFile(dataDir)
              + "\n(or set CHECKLIST_GOOGLE_CLIENT_ID and CHECKLIST_GOOGLE_CLIENT_SECRET).",
          "OAuth Setup Required",
          JOptionPane.INFORMATION_MESSAGE);
      return;
    }
    connectInProgress = true;
    connectBtn.setEnabled(false);
    syncController.connectDrive(
        () -> {
          connectInProgress = false;
          if (isDisplayable()) {
            refreshState();
          }
        },
        err -> {
          connectInProgress = false;
          if (!isDisplayable()) {
            return;
          }
          DialogSupport.showError(
              this, "Google Drive connect failed", new IllegalStateException(err));
          refreshState();
        });
  }

  private void disconnectDrive() {
    try {
      syncController.disconnectDrive();
      refreshState();
    } catch (IOException ex) {
      DialogSupport.showError(this, "Failed to disconnect Google Drive", ex);
    }
  }
}
