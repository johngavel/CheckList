/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui.dialogs;

import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.SeedData;
import com.gavel.checklist.core.sync.ShareProjectResult;
import com.gavel.checklist.desktop.sync.DesktopSyncController;
import com.gavel.checklist.desktop.theme.ThemeManager;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.io.IOException;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;

/** Modal dialog for creating, renaming, sharing, joining, and deleting/leaving projects. */
public final class ProjectsDialog extends JDialog {

  private static final int PAD = 14;
  private static final int WIDTH = 560;
  private static final int HEIGHT = 390;
  private static final int NAME_COLS = 22;

  private final ChecklistService service;
  private final DesktopSyncController syncController;
  private final Runnable onChanged;
  private final DefaultListModel<ProjectRow> model = new DefaultListModel<>();
  private final JList<ProjectRow> projectList = new JList<>(model);
  private final JTextField nameField = new JTextField(NAME_COLS);
  private final JButton shareBtn = new JButton("Share...");
  private final JButton joinBtn = new JButton("Join Shared...");
  private final JButton leaveBtn = new JButton("Leave Shared");
  private final JButton renameBtn = new JButton("Rename");
  private final JButton deleteBtn = new JButton("Delete");
  private boolean shareInProgress;
  private boolean joinInProgress;

  /** Creates and displays the Projects dialog without Drive sharing controls. */
  public ProjectsDialog(Frame owner, ChecklistService service, Runnable onChanged) {
    this(owner, service, null, onChanged);
  }

  /** Creates and displays the Projects dialog with optional Google Drive sharing controls. */
  public ProjectsDialog(
      Frame owner,
      ChecklistService service,
      DesktopSyncController syncController,
      Runnable onChanged) {
    super(owner, "Projects", true);
    this.service = service;
    this.syncController = syncController;
    this.onChanged = onChanged;
    buildUi();
    refreshList();
    setSize(WIDTH, HEIGHT);
    setLocationRelativeTo(owner);
  }

  private void buildUi() {
    DialogSupport.bindEscapeToClose(this);
    DialogSupport.setPlaceholder(nameField, "Project name...");
    JPanel root = new JPanel(new BorderLayout(PAD, PAD));
    root.setBorder(BorderFactory.createEmptyBorder(PAD, PAD, PAD, PAD));
    projectList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    projectList.addListSelectionListener(ignored -> onSelectionChanged());
    root.add(new JScrollPane(projectList), BorderLayout.CENTER);

    JPanel south = new JPanel(new BorderLayout(PAD, PAD));
    JPanel input = new JPanel(new FlowLayout(FlowLayout.LEFT));
    input.add(new JLabel("Name:"));
    input.add(nameField);
    south.add(input, BorderLayout.NORTH);
    south.add(buildActionPanel(), BorderLayout.SOUTH);
    root.add(south, BorderLayout.SOUTH);
    setContentPane(root);
  }

  private JPanel buildActionPanel() {
    JPanel wrapper = new JPanel(new BorderLayout(PAD, 0));
    JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT));
    shareBtn.addActionListener(ignored -> shareSelected());
    joinBtn.addActionListener(ignored -> joinShared());
    leaveBtn.addActionListener(ignored -> leaveSelected());
    boolean canShare = syncController != null;
    shareBtn.setVisible(canShare);
    joinBtn.setVisible(canShare);
    left.add(shareBtn);
    left.add(joinBtn);
    left.add(leaveBtn);

    JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    JButton addBtn = new JButton("Add");
    ThemeManager.stylePrimaryButton(addBtn);
    getRootPane().setDefaultButton(addBtn);
    addBtn.addActionListener(ignored -> addProject());
    renameBtn.addActionListener(ignored -> renameSelected());
    deleteBtn.addActionListener(ignored -> deleteSelected());
    JButton closeBtn = new JButton("Close");
    closeBtn.addActionListener(ignored -> dispose());
    right.add(addBtn);
    right.add(renameBtn);
    right.add(deleteBtn);
    right.add(closeBtn);
    wrapper.add(left, BorderLayout.WEST);
    wrapper.add(right, BorderLayout.EAST);
    return wrapper;
  }

  private void onSelectionChanged() {
    ProjectRow row = projectList.getSelectedValue();
    if (row != null) {
      nameField.setText(row.project().name());
    }
    boolean hasSelection = row != null;
    boolean isShared = hasSelection && row.project().isShared();
    boolean isGeneral = hasSelection && SeedData.GENERAL_PROJECT_ID.equals(row.project().id());
    boolean syncReady = syncController != null && syncController.isSyncEnabled();
    shareBtn.setEnabled(
        canShareProject(hasSelection ? row.project() : null, syncReady, shareInProgress));
    shareBtn.setToolTipText(
        isGeneral ? "The default General project stays private and cannot be shared" : null);
    joinBtn.setEnabled(syncReady && !joinInProgress);
    renameBtn.setEnabled(hasSelection);
    deleteBtn.setEnabled(hasSelection && !isShared);
    leaveBtn.setVisible(isShared);
    deleteBtn.setVisible(!isShared);
    if (leaveBtn.getParent() != null) {
      leaveBtn.getParent().revalidate();
      leaveBtn.getParent().repaint();
    }
  }

  static boolean canShareProject(Project project, boolean syncReady, boolean shareInProgress) {
    return project != null
        && !SeedData.GENERAL_PROJECT_ID.equals(project.id())
        && syncReady
        && !shareInProgress;
  }

  private void refreshList() {
    model.clear();
    try {
      for (Project project : service.listProjects()) {
        model.addElement(new ProjectRow(project));
      }
    } catch (IOException ex) {
      DialogSupport.showError(this, "Failed to load projects", ex);
    }
    onSelectionChanged();
  }

  private void addProject() {
    try {
      service.createProject(nameField.getText());
      nameField.setText("");
      onChanged.run();
      refreshList();
    } catch (IllegalArgumentException | IOException ex) {
      DialogSupport.showError(this, "Cannot create project", ex);
    }
  }

  private void renameSelected() {
    ProjectRow selected = projectList.getSelectedValue();
    if (selected == null) {
      return;
    }
    try {
      service.renameProject(selected.project().id(), nameField.getText());
      onChanged.run();
      refreshList();
    } catch (IllegalArgumentException | IOException ex) {
      DialogSupport.showError(this, "Cannot rename project", ex);
    }
  }

  private void deleteSelected() {
    ProjectRow selected = projectList.getSelectedValue();
    if (selected == null
        || !DialogSupport.confirmDelete(this, "project '" + selected.project().name() + "'")) {
      return;
    }
    try {
      service.deleteProject(selected.project().id());
      nameField.setText("");
      onChanged.run();
      refreshList();
    } catch (IllegalStateException | IllegalArgumentException | IOException ex) {
      DialogSupport.showError(this, "Cannot delete project", ex);
    }
  }

  private void shareSelected() {
    ProjectRow selected = projectList.getSelectedValue();
    if (selected == null || syncController == null) {
      return;
    }
    String email =
        JOptionPane.showInputDialog(
            this,
            "Optional collaborator Google email (leave blank to copy share link/ID only):",
            "Share '" + selected.project().name() + "'",
            JOptionPane.PLAIN_MESSAGE);
    if (email == null) {
      return;
    }
    shareInProgress = true;
    onSelectionChanged();
    syncController.shareProject(
        selected.project().id(),
        email.trim(),
        result -> {
          shareInProgress = false;
          if (!isDisplayable()) {
            return;
          }
          onSelectionChanged();
          showShareResult(result);
        },
        err -> {
          shareInProgress = false;
          if (!isDisplayable()) {
            return;
          }
          onSelectionChanged();
          DialogSupport.showError(this, "Could not share project", new IllegalStateException(err));
        });
  }

  private void showShareResult(ShareProjectResult result) {
    onChanged.run();
    refreshList();
    Object[] choices = {"Copy Link", "Copy Folder ID", "OK"};
    int chosen =
        JOptionPane.showOptionDialog(
            this,
            "Project '"
                + result.project().name()
                + "' is shared.\n\nFolder ID: "
                + result.folderId()
                + "\nShare Link: "
                + result.shareUrl(),
            "Shared Project Ready",
            JOptionPane.DEFAULT_OPTION,
            JOptionPane.INFORMATION_MESSAGE,
            null,
            choices,
            choices[0]);
    if (chosen == 0) {
      DialogSupport.copyToClipboard(result.shareUrl());
    } else if (chosen == 1) {
      DialogSupport.copyToClipboard(result.folderId());
    }
  }

  private void joinShared() {
    if (syncController == null) {
      return;
    }
    String linkOrId =
        JOptionPane.showInputDialog(
            this,
            "Paste the shared Google Drive folder link or folder ID:",
            "Join Shared Project",
            JOptionPane.PLAIN_MESSAGE);
    if (linkOrId == null || linkOrId.isBlank()) {
      return;
    }
    joinInProgress = true;
    onSelectionChanged();
    syncController.joinSharedProject(
        linkOrId.trim(),
        project -> {
          joinInProgress = false;
          if (!isDisplayable()) {
            return;
          }
          onSelectionChanged();
          onChanged.run();
          refreshList();
          JOptionPane.showMessageDialog(this, "Joined shared project '" + project.name() + "'.");
        },
        err -> {
          joinInProgress = false;
          if (!isDisplayable()) {
            return;
          }
          onSelectionChanged();
          DialogSupport.showError(
              this, "Could not join shared project", new IllegalStateException(err));
        });
  }

  private void leaveSelected() {
    ProjectRow selected = projectList.getSelectedValue();
    if (selected == null || !selected.project().isShared()) {
      return;
    }
    int choice = confirmLeaveChoice(selected.project().name());
    if (choice != 0 && choice != 1) {
      return;
    }
    boolean keepPrivateCopy = choice == 0;
    if (syncController == null) {
      leaveLocallyWithoutController(selected.project().id(), keepPrivateCopy);
      return;
    }
    shareInProgress = true;
    onSelectionChanged();
    syncController.leaveSharedProject(
        selected.project().id(),
        keepPrivateCopy,
        this::finishLeave,
        err -> {
          shareInProgress = false;
          if (isDisplayable()) {
            onSelectionChanged();
            DialogSupport.showError(
                this, "Cannot leave shared project", new IllegalStateException(err));
          }
        });
  }

  private int confirmLeaveChoice(String projectName) {
    Object[] options = {"Unshare (Keep Private Copy)", "Leave & Remove Locally", "Cancel"};
    return JOptionPane.showOptionDialog(
        this,
        "Leave or unshare '"
            + projectName
            + "'?\n\n"
            + "• Unshare (Keep Private Copy): keeps your tasks, notes, templates, and logs as a private project.\n"
            + "• Leave & Remove Locally: removes this shared project and its local items from this device.\n"
            + "(If you own the Drive folder, collaborators are notified to keep a private copy too.)",
        "Leave Shared Project",
        JOptionPane.DEFAULT_OPTION,
        JOptionPane.QUESTION_MESSAGE,
        null,
        options,
        options[0]);
  }

  private void finishLeave(boolean notified) {
    shareInProgress = false;
    if (!isDisplayable()) {
      return;
    }
    nameField.setText("");
    onSelectionChanged();
    onChanged.run();
    refreshList();
    if (!notified && syncController.isSyncEnabled()) {
      JOptionPane.showMessageDialog(
          this,
          "Updated locally while offline. Collaborators will recover a private copy once Drive access is revoked or synced.",
          "Offline Notice",
          JOptionPane.INFORMATION_MESSAGE);
    }
  }

  private void leaveLocallyWithoutController(String projectId, boolean keepPrivateCopy) {
    try {
      if (keepPrivateCopy) {
        service.unshareSharedProjectToPrivate(projectId);
      } else {
        service.leaveSharedProject(projectId);
      }
      nameField.setText("");
      onChanged.run();
      refreshList();
    } catch (IllegalStateException | IllegalArgumentException | IOException ex) {
      DialogSupport.showError(this, "Cannot leave shared project", ex);
    }
  }

  private record ProjectRow(Project project) {
    @Override
    public String toString() {
      return project.isShared() ? project.name() + " [Shared]" : project.name();
    }
  }
}
