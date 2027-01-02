/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui.dialogs;

import com.gavel.checklist.core.BuildInfo;
import com.gavel.checklist.desktop.app.AppPaths;
import com.gavel.checklist.desktop.app.DiagnosticLogManager;
import com.gavel.checklist.desktop.theme.ThemeManager;
import java.awt.BorderLayout;
import java.awt.Desktop;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;

/**
 * Help / About dialog with app version, licenses, quick guide, Android link, and diagnostic log.
 */
public final class HelpAboutDialog extends JDialog {

  private static final String RELEASES_URL =
      "https://github.com/johngavel/CheckList/releases/latest";
  private static final String GITHUB_URL = "https://github.com/johngavel/CheckList";
  private static final int PAD = 16;
  private static final int WIDTH = 680;
  private static final int HEIGHT = 480;
  private static final float TITLE_SCALE = 2.0f;

  private final Path dataDir;

  /** Creates and displays the Help / About dialog. */
  public HelpAboutDialog(Frame owner, Path dataDir) {
    super(owner, "About " + BuildInfo.APP_NAME, true);
    this.dataDir = dataDir;
    buildUi();
    setSize(WIDTH, HEIGHT);
    setLocationRelativeTo(owner);
  }

  private void buildUi() {
    DialogSupport.bindEscapeToClose(this);
    JPanel root = new JPanel(new BorderLayout(PAD, PAD));
    root.setBorder(BorderFactory.createEmptyBorder(PAD, PAD, PAD, PAD));

    JLabel header =
        new JLabel(
            BuildInfo.APP_NAME
                + " v"
                + BuildInfo.getVersion()
                + " — Copyright (c) 2026-2027 John J. Gavel (MIT)");
    header.setFont(
        header.getFont().deriveFont(Font.BOLD, header.getFont().getSize2D() + TITLE_SCALE));
    root.add(header, BorderLayout.NORTH);

    JTabbedPane tabs = new JTabbedPane();
    tabs.addTab("Quick Help", readOnlyArea(quickHelpText(), false));
    tabs.addTab("Open Source Licenses", readOnlyArea(openSourceLicensesText(), true));
    tabs.addTab("Diagnostic Log", buildLogTab());
    root.add(tabs, BorderLayout.CENTER);

    JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    JButton androidBtn = new JButton("Get Android App");
    ThemeManager.stylePrimaryButton(androidBtn);
    androidBtn.addActionListener(ignored -> DialogSupport.openUrl(this, RELEASES_URL));
    JButton githubBtn = new JButton("GitHub");
    githubBtn.addActionListener(ignored -> DialogSupport.openUrl(this, GITHUB_URL));
    JButton closeBtn = new JButton("Close");
    closeBtn.addActionListener(ignored -> dispose());
    south.add(androidBtn);
    south.add(githubBtn);
    south.add(closeBtn);
    getRootPane().setDefaultButton(closeBtn);
    root.add(south, BorderLayout.SOUTH);
    setContentPane(root);
  }

  private JPanel buildLogTab() {
    JPanel panel = new JPanel(new BorderLayout(PAD, PAD));
    String logText;
    try {
      logText = DiagnosticLogManager.readRecentLogTail(dataDir);
    } catch (IOException ex) {
      logText = "Unable to read log file: " + ex.getMessage();
    }
    JTextArea area = new JTextArea(logText);
    area.setEditable(false);
    panel.add(new JScrollPane(area), BorderLayout.CENTER);

    JPanel bar = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    JButton openBtn = new JButton("Open Log File");
    openBtn.addActionListener(ignored -> openLogFile());
    JButton copyBtn = new JButton("Copy Diagnostic Log");
    copyBtn.addActionListener(
        ignored -> {
          DialogSupport.copyToClipboard(area.getText());
          JOptionPane.showMessageDialog(this, "Copied recent log entries to clipboard.");
        });
    bar.add(openBtn);
    bar.add(copyBtn);
    panel.add(bar, BorderLayout.SOUTH);
    return panel;
  }

  private void openLogFile() {
    Path activeLog = DiagnosticLogManager.resolveActiveLogFile(dataDir);
    Path logDir = AppPaths.logsDir(dataDir);
    Path target = java.nio.file.Files.exists(activeLog) ? activeLog : logDir;
    if (!java.nio.file.Files.exists(target)) {
      JOptionPane.showMessageDialog(
          this, "No diagnostic log file exists yet.\nLocation: " + target);
      return;
    }
    try {
      if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
        Desktop.getDesktop().open(target.toFile());
        return;
      }
      JOptionPane.showMessageDialog(this, "Diagnostic log location:\n" + target);
    } catch (IOException ex) {
      DialogSupport.showError(this, "Unable to open log file", ex);
    }
  }

  private static JScrollPane readOnlyArea(String content, boolean monospace) {
    JTextArea area = new JTextArea(content);
    area.setEditable(false);
    area.setLineWrap(!monospace);
    area.setWrapStyleWord(!monospace);
    if (monospace) {
      area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, area.getFont().getSize()));
    }
    return new JScrollPane(area);
  }

  /** Returns the Quick Help summary text. */
  public static String quickHelpText() {
    return """
        Cascade Checklist Quick Help

        - Waterfall Progression: Completing a task logs the step into completed-<Year>.json and
          moves the task to its Category's configured Next Category (or marks it done if none).
        - Undo (Ctrl+Z): Reverts the most recent completion (up to 50 steps) and removes its log entry.
        - Due Date Cues: Red = overdue or due today; Yellow = due within 7 days.
        - Upcoming (7d) Filter: Shows tasks due within 7 days AND keeps tasks with no due date visible.
        - Notes: Can be Stand-alone, Project-only, or Project + Category (max 500 characters).
        - How to Share a Project (2-User Sync):
          1. Both users connect Google Drive in Settings (personal data stays private in /GavelChecklistData/).
          2. Owner opens Projects -> Share... to share a project folder and send the link/ID.
          3. Collaborator opens Projects -> Join Shared... and pastes the folder link/ID.
          4. Edits sync automatically; Unshare (Keep Private Copy) converts to a private project,
             Leave & Remove Locally deletes the local copy, and if an owner leaves or revokes
             Drive access, collaborators automatically keep a private copy.
        - Keyboard Shortcuts:
          * Ctrl+N: New Task
          * Ctrl+Z: Undo last completion
          * F5: Sync Now
          * Enter: Edit selected task
          * Delete: Delete selected task
          * Esc: Unselect task (main window) or close active dialog
        """;
  }

  /** Loads the bundled third-party open-source license notices for display. */
  public static String openSourceLicensesText() {
    try (InputStream in =
        HelpAboutDialog.class.getResourceAsStream(
            "/com/gavel/checklist/desktop/third_party_notices.txt")) {
      if (in != null) {
        return new String(in.readAllBytes(), StandardCharsets.UTF_8);
      }
    } catch (IOException ignored) {
      // Fall through to fallback summary when resource is unavailable.
    }
    return "Cascade Checklist is licensed under the MIT License.\n"
        + "See THIRD_PARTY_NOTICES.md for bundled runtime library attributions.";
  }
}
