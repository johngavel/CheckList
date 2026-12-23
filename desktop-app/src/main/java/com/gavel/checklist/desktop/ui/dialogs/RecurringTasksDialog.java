/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui.dialogs;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.RecurringTaskInput;
import com.gavel.checklist.desktop.theme.ThemeManager;
import com.gavel.checklist.desktop.ui.DateFormats;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridBagLayout;
import java.io.IOException;
import java.time.LocalDate;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;

/** Modal dialog for managing recurring task schedules across all 10 frequency options. */
public final class RecurringTasksDialog extends JDialog {

  private static final int PAD = 14;
  private static final int SMALL_GAP = 4;
  private static final int WIDTH = 820;
  private static final int HEIGHT = 480;
  private static final int LIST_WIDTH = 280;
  private static final int TITLE_COLS = 22;
  private static final int DATE_COLS = 12;
  private static final int DEFAULT_CUSTOM_DAYS = 14;
  private static final int MAX_CUSTOM_DAYS = 3650;

  private final ChecklistService service;
  private final Runnable onChanged;

  private final DefaultListModel<RecurringRow> model = new DefaultListModel<>();
  private final JList<RecurringRow> scheduleList = new JList<>(model);
  private final JTextField titleField = new JTextField(TITLE_COLS);
  private final JComboBox<DialogSupport.ComboChoice> projectCombo = new JComboBox<>();
  private final JComboBox<DialogSupport.ComboChoice> categoryCombo = new JComboBox<>();
  private final JTextField startDateField =
      new JTextField(DateFormats.formatUsDate(LocalDate.now()), DATE_COLS);
  private final JComboBox<RecurrenceFrequency> frequencyCombo =
      new JComboBox<>(RecurrenceFrequency.values());
  private final JSpinner customDaysSpinner =
      new JSpinner(new SpinnerNumberModel(DEFAULT_CUSTOM_DAYS, 1, MAX_CUSTOM_DAYS, 1));

  /** Creates and displays the Recurring Tasks dialog. */
  public RecurringTasksDialog(Frame owner, ChecklistService service, Runnable onChanged) {
    super(owner, "Recurring Tasks", true);
    this.service = service;
    this.onChanged = onChanged;
    buildUi();
    loadData();
    setSize(WIDTH, HEIGHT);
    setLocationRelativeTo(owner);
  }

  private void buildUi() {
    DialogSupport.bindEscapeToClose(this);
    DialogSupport.setPlaceholder(titleField, "Recurring task title...");
    DialogSupport.setPlaceholder(startDateField, "MM/DD/YYYY");
    JPanel root = new JPanel(new BorderLayout(PAD, PAD));
    root.setBorder(BorderFactory.createEmptyBorder(PAD, PAD, PAD, PAD));

    scheduleList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    scheduleList.addListSelectionListener(ignored -> loadSelected());
    JScrollPane left = new JScrollPane(scheduleList);
    left.setPreferredSize(new Dimension(LIST_WIDTH, HEIGHT));

    JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, buildEditor());
    root.add(split, BorderLayout.CENTER);
    setContentPane(root);
  }

  private JPanel buildEditor() {
    JPanel panel = new JPanel(new BorderLayout(PAD, PAD));
    JPanel form = new JPanel(new GridBagLayout());
    int row = 0;
    DialogSupport.addFormRow(form, row++, "Title:", titleField);
    DialogSupport.addFormRow(form, row++, "Project:", projectCombo);
    DialogSupport.addFormRow(form, row++, "Category:", categoryCombo);
    DialogSupport.addFormRow(form, row++, "Start (MM/DD/YYYY):", buildStartDateRow());
    frequencyCombo.addActionListener(ignored -> syncCustomDaysEnablement());
    DialogSupport.addFormRow(form, row++, "Frequency:", frequencyCombo);
    DialogSupport.addFormRow(form, row++, "Every N days:", customDaysSpinner);
    syncCustomDaysEnablement();
    panel.add(form, BorderLayout.CENTER);

    JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    JButton addBtn = new JButton("Add New");
    ThemeManager.stylePrimaryButton(addBtn);
    getRootPane().setDefaultButton(addBtn);
    addBtn.addActionListener(ignored -> saveSchedule(false));
    JButton updateBtn = new JButton("Update Selected");
    updateBtn.addActionListener(ignored -> saveSchedule(true));
    JButton deleteBtn = new JButton("Delete");
    deleteBtn.addActionListener(ignored -> deleteSelected());
    JButton closeBtn = new JButton("Close");
    closeBtn.addActionListener(ignored -> dispose());
    actions.add(addBtn);
    actions.add(updateBtn);
    actions.add(deleteBtn);
    actions.add(closeBtn);
    panel.add(actions, BorderLayout.SOUTH);
    return panel;
  }

  private JPanel buildStartDateRow() {
    JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, SMALL_GAP, 0));
    row.add(startDateField);
    JButton todayBtn = new JButton("Today");
    todayBtn.addActionListener(
        ignored -> startDateField.setText(DateFormats.formatUsDate(LocalDate.now())));
    row.add(todayBtn);
    return row;
  }

  private void loadData() {
    try {
      projectCombo.removeAllItems();
      for (Project project : service.listProjects()) {
        projectCombo.addItem(new DialogSupport.ComboChoice(project.id(), project.name()));
      }
      categoryCombo.removeAllItems();
      for (Category category : service.listCategories()) {
        categoryCombo.addItem(new DialogSupport.ComboChoice(category.id(), category.name()));
      }
      refreshList();
    } catch (IOException ex) {
      DialogSupport.showError(this, "Failed to load recurring tasks", ex);
    }
  }

  private void refreshList(String selectId) throws IOException {
    model.clear();
    int selectIdx = -1;
    for (RecurringTask rt : service.listRecurringTasks()) {
      model.addElement(new RecurringRow(rt));
      if (rt.id().equals(selectId)) {
        selectIdx = model.size() - 1;
      }
    }
    if (selectIdx >= 0) {
      scheduleList.setSelectedIndex(selectIdx);
    }
  }

  private void refreshList() throws IOException {
    refreshList(null);
  }

  private void loadSelected() {
    RecurringRow selected = scheduleList.getSelectedValue();
    if (selected == null) {
      return;
    }
    RecurringTask rt = selected.task();
    titleField.setText(rt.title());
    DialogSupport.selectChoice(projectCombo, rt.projectId());
    DialogSupport.selectChoice(categoryCombo, rt.categoryId());
    startDateField.setText(DateFormats.formatUsDate(rt.startDate()));
    frequencyCombo.setSelectedItem(rt.frequency());
    customDaysSpinner.setValue(rt.customIntervalDays() != null ? rt.customIntervalDays() : 1);
    syncCustomDaysEnablement();
  }

  private void syncCustomDaysEnablement() {
    customDaysSpinner.setEnabled(
        frequencyCombo.getSelectedItem() == RecurrenceFrequency.CUSTOM_DAYS);
  }

  private void saveSchedule(boolean updateExisting) {
    DialogSupport.ComboChoice proj = (DialogSupport.ComboChoice) projectCombo.getSelectedItem();
    DialogSupport.ComboChoice cat = (DialogSupport.ComboChoice) categoryCombo.getSelectedItem();
    RecurrenceFrequency freq = (RecurrenceFrequency) frequencyCombo.getSelectedItem();
    if (proj == null || cat == null || freq == null) {
      return;
    }
    try {
      LocalDate start = DateFormats.parseRequiredUsDate(startDateField.getText());
      Integer customDays =
          freq == RecurrenceFrequency.CUSTOM_DAYS ? (Integer) customDaysSpinner.getValue() : null;
      RecurringTaskInput input =
          new RecurringTaskInput(
              titleField.getText(), proj.id(), cat.id(), start, freq, customDays);
      String savedId = persistSchedule(updateExisting, input);
      service.generateDueRecurringTasks();
      onChanged.run();
      refreshList(updateExisting ? savedId : null);
      if (!updateExisting) {
        clearEditor();
      }
    } catch (IllegalArgumentException | IOException ex) {
      DialogSupport.showError(this, "Cannot save recurring task", ex);
    }
  }

  private String persistSchedule(boolean updateExisting, RecurringTaskInput input)
      throws IOException {
    if (!updateExisting) {
      return service.createRecurringTask(input).id();
    }
    RecurringRow selected = scheduleList.getSelectedValue();
    if (selected == null) {
      throw new IllegalArgumentException("Select a recurring task to update");
    }
    return service.updateRecurringTask(selected.task().id(), input).id();
  }

  private void deleteSelected() {
    RecurringRow selected = scheduleList.getSelectedValue();
    if (selected == null) {
      DialogSupport.showError(
          this,
          "Select recurring task",
          new IllegalArgumentException("Select a recurring task to delete"));
      return;
    }
    if (!DialogSupport.confirmDelete(this, "recurring task '" + selected.task().title() + "'")) {
      return;
    }
    try {
      service.deleteRecurringTask(selected.task().id());
      clearEditor();
      onChanged.run();
      refreshList(null);
    } catch (IOException ex) {
      DialogSupport.showError(this, "Cannot delete recurring task", ex);
    }
  }

  private void clearEditor() {
    titleField.setText("");
    scheduleList.clearSelection();
    if (projectCombo.getItemCount() > 0) {
      projectCombo.setSelectedIndex(0);
    }
    if (categoryCombo.getItemCount() > 0) {
      categoryCombo.setSelectedIndex(0);
    }
    startDateField.setText(DateFormats.formatUsDate(LocalDate.now()));
    frequencyCombo.setSelectedIndex(0);
    customDaysSpinner.setValue(DEFAULT_CUSTOM_DAYS);
    syncCustomDaysEnablement();
  }

  private record RecurringRow(RecurringTask task) {
    @Override
    public String toString() {
      return task.title()
          + " ("
          + task.frequency()
          + ", next "
          + DateFormats.formatUsDate(task.nextRunDate())
          + ")";
    }
  }
}
