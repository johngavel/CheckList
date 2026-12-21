/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui.dialogs;

import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.service.ChecklistService;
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
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;

/** Modal dialog for adding, renaming, and deleting projects with referential checks. */
public final class ProjectsDialog extends JDialog {

  private static final int PAD = 14;
  private static final int WIDTH = 460;
  private static final int HEIGHT = 360;
  private static final int NAME_COLS = 22;

  private final ChecklistService service;
  private final Runnable onChanged;
  private final DefaultListModel<ProjectRow> model = new DefaultListModel<>();
  private final JList<ProjectRow> projectList = new JList<>(model);
  private final JTextField nameField = new JTextField(NAME_COLS);

  /** Creates and displays the Projects dialog. */
  public ProjectsDialog(Frame owner, ChecklistService service, Runnable onChanged) {
    super(owner, "Projects", true);
    this.service = service;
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
    projectList.addListSelectionListener(
        ignored -> {
          ProjectRow row = projectList.getSelectedValue();
          if (row != null) {
            nameField.setText(row.project().name());
          }
        });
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
    JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    JButton addBtn = new JButton("Add");
    ThemeManager.stylePrimaryButton(addBtn);
    addBtn.addActionListener(ignored -> addProject());
    JButton renameBtn = new JButton("Rename");
    renameBtn.addActionListener(ignored -> renameSelected());
    JButton deleteBtn = new JButton("Delete");
    deleteBtn.addActionListener(ignored -> deleteSelected());
    JButton closeBtn = new JButton("Close");
    closeBtn.addActionListener(ignored -> dispose());
    actions.add(addBtn);
    actions.add(renameBtn);
    actions.add(deleteBtn);
    actions.add(closeBtn);
    return actions;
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
    if (selected == null) {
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

  private record ProjectRow(Project project) {
    @Override
    public String toString() {
      return project.name();
    }
  }
}
