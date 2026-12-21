/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui.dialogs;

import com.gavel.checklist.desktop.app.AppPaths;
import com.gavel.checklist.desktop.sync.DesktopSyncController;
import com.gavel.checklist.desktop.theme.ThemeManager;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridBagLayout;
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

  private final Path dataDir;
  private final DesktopSyncController syncController;
  private final Consumer<Boolean> onThemeChanged;
  private final JLabel driveStatusLabel = new JLabel();
  private final JButton connectBtn = new JButton("Connect Google Drive");
  private final JButton disconnectBtn = new JButton("Disconnect");
  private final JButton syncNowBtn = new JButton("Sync Now");
  private final JCheckBox darkModeCheck = new JCheckBox("Dark Mode", ThemeManager.isDarkActive());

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
    refreshState();
    pack();
    setLocationRelativeTo(owner);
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
    boolean configured = syncController.isOAuthConfigured();
    if (enabled) {
      driveStatusLabel.setText("Connected (/GavelChecklistData/)");
    } else if (configured) {
      driveStatusLabel.setText("Disconnected (Local-only)");
    } else {
      driveStatusLabel.setText("Needs oauth-client.json in " + AppPaths.oauthClientFile(dataDir));
    }
    connectBtn.setEnabled(!enabled);
    disconnectBtn.setEnabled(enabled);
    syncNowBtn.setEnabled(enabled);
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
    connectBtn.setEnabled(false);
    syncController.connectDrive(
        this::refreshState,
        err -> {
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
