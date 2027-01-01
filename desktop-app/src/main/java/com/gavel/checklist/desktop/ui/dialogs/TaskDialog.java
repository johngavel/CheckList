/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui.dialogs;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.desktop.theme.ThemeManager;
import com.gavel.checklist.desktop.ui.DateFormats;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridBagLayout;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JTextField;

/** Modal dialog to create or edit an open task with MM/DD/YYYY quick-date actions. */
public final class TaskDialog extends JDialog {

  private static final int TITLE_COLS = 28;
  private static final int DATE_COLS = 12;
  private static final int NEXT_WEEK_DAYS = 7;
  private static final int SMALL_GAP = 4;
  private static final int PAD = 16;

  /** Optional pre-selected Project and Category IDs for New Task creation. */
  public record TaskDefaults(String projectId, String categoryId) {}

  private final ChecklistService service;
  private final Task existing;
  private final TaskDefaults defaults;
  private final Runnable onSaved;

  private final JTextField titleField = new JTextField(TITLE_COLS);
  private final JComboBox<DialogSupport.ComboChoice> projectCombo = new JComboBox<>();
  private final JComboBox<DialogSupport.ComboChoice> categoryCombo = new JComboBox<>();
  private final JTextField dueDateField = new JTextField(DATE_COLS);

  /** Opens an Add Task ({@code existing == null}) or Edit Task dialog. */
  public TaskDialog(Frame owner, ChecklistService service, Task existing, Runnable onSaved) {
    this(owner, service, existing, null, onSaved);
  }

  /** Opens an Add/Edit Task dialog with optional New Task defaults. */
  public TaskDialog(
      Frame owner,
      ChecklistService service,
      Task existing,
      TaskDefaults defaults,
      Runnable onSaved) {
    super(owner, existing == null ? "New Task" : "Edit Task", true);
    this.service = service;
    this.existing = existing;
    this.defaults = defaults;
    this.onSaved = onSaved;
    buildUi();
    loadValues();
    pack();
    setLocationRelativeTo(owner);
  }

  private void buildUi() {
    DialogSupport.bindEscapeToClose(this);
    DialogSupport.setPlaceholder(titleField, "Enter task title...");
    DialogSupport.setPlaceholder(dueDateField, "MM/DD/YYYY");
    JPanel root = new JPanel(new BorderLayout(PAD, PAD));
    root.setBorder(BorderFactory.createEmptyBorder(PAD, PAD, PAD, PAD));
    JPanel form = new JPanel(new GridBagLayout());
    int row = 0;
    DialogSupport.addFormRow(form, row++, "Title:", titleField);
    DialogSupport.addFormRow(form, row++, "Project:", projectCombo);
    DialogSupport.addFormRow(form, row++, "Category:", categoryCombo);
    DialogSupport.addFormRow(form, row++, "Due (MM/DD/YYYY):", buildDueRow());
    root.add(form, BorderLayout.CENTER);

    JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    JButton saveBtn = new JButton("Save");
    ThemeManager.stylePrimaryButton(saveBtn);
    saveBtn.addActionListener(ignored -> saveTask());
    JButton cancelBtn = new JButton("Cancel");
    cancelBtn.addActionListener(ignored -> dispose());
    actions.add(cancelBtn);
    actions.add(saveBtn);
    getRootPane().setDefaultButton(saveBtn);
    root.add(actions, BorderLayout.SOUTH);
    setContentPane(root);
  }

  private JPanel buildDueRow() {
    JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, SMALL_GAP, 0));
    row.add(dueDateField);
    JButton todayBtn = new JButton("Today");
    todayBtn.addActionListener(
        ignored -> dueDateField.setText(DateFormats.formatUsDate(LocalDate.now())));
    JButton plus7Btn = new JButton("+7 Days");
    plus7Btn.addActionListener(
        ignored ->
            dueDateField.setText(
                DateFormats.formatUsDate(LocalDate.now().plusDays(NEXT_WEEK_DAYS))));
    JButton clearBtn = new JButton("Clear");
    clearBtn.addActionListener(ignored -> dueDateField.setText(""));
    row.add(todayBtn);
    row.add(plus7Btn);
    row.add(clearBtn);
    return row;
  }

  private void loadValues() {
    try {
      List<Project> projects = service.listProjects();
      for (Project project : projects) {
        projectCombo.addItem(new DialogSupport.ComboChoice(project.id(), project.name()));
      }
      List<Category> categories = service.listCategories();
      for (Category category : categories) {
        categoryCombo.addItem(new DialogSupport.ComboChoice(category.id(), category.name()));
      }
      if (existing != null) {
        titleField.setText(existing.title());
        DialogSupport.selectChoice(projectCombo, existing.projectId());
        DialogSupport.selectChoice(categoryCombo, existing.categoryId());
        dueDateField.setText(DateFormats.formatUsDate(existing.dueDate()));
      } else {
        String filterProj = defaults == null ? null : defaults.projectId();
        String filterCat = defaults == null ? null : defaults.categoryId();
        String initProj = service.resolveNewTaskProjectId(filterProj, projects);
        String initCat = service.resolveNewTaskCategoryId(filterCat, categories);
        if (initProj != null) {
          DialogSupport.selectChoice(projectCombo, initProj);
        }
        if (initCat != null) {
          DialogSupport.selectChoice(categoryCombo, initCat);
        }
      }
    } catch (IOException ex) {
      DialogSupport.showError(this, "Failed to load task options", ex);
    }
  }

  private void saveTask() {
    DialogSupport.ComboChoice proj = (DialogSupport.ComboChoice) projectCombo.getSelectedItem();
    DialogSupport.ComboChoice cat = (DialogSupport.ComboChoice) categoryCombo.getSelectedItem();
    if (proj == null || cat == null) {
      DialogSupport.showError(
          this,
          "Missing selection",
          new IllegalArgumentException("Project and Category are required"));
      return;
    }
    try {
      LocalDate dueDate = DateFormats.parseOptionalUsDate(dueDateField.getText());
      if (existing == null) {
        service.createTask(titleField.getText(), proj.id(), cat.id(), dueDate);
      } else {
        service.updateTask(existing.id(), titleField.getText(), proj.id(), cat.id(), dueDate);
      }
      onSaved.run();
      dispose();
    } catch (IllegalArgumentException | IOException ex) {
      DialogSupport.showError(this, "Cannot save task", ex);
    }
  }
}
