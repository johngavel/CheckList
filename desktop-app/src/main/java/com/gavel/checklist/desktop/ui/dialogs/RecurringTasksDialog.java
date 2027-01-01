/*
 * Copyright (c) 2026-2027 John J. Gavel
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
import com.gavel.checklist.desktop.ui.RecurringSectionPanel;
import com.gavel.checklist.desktop.ui.WrapLayout;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridBagLayout;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;

/** Modal dialog for managing recurring task schedules across collapsible Category cards. */
public final class RecurringTasksDialog extends JDialog {

  private static final int PAD = 14;
  private static final int SMALL_GAP = 4;
  private static final int WIDTH = 920;
  private static final int HEIGHT = 540;
  private static final int LEFT_WIDTH = 440;
  private static final int CANVAS_PAD = 8;
  private static final double SPLIT_WEIGHT = 0.5;
  private static final int TITLE_COLS = 22;
  private static final int DATE_COLS = 12;
  private static final int DEFAULT_CUSTOM_DAYS = 14;
  private static final int MAX_CUSTOM_DAYS = 3650;

  private final ChecklistService service;
  private final Runnable onChanged;

  private final JComboBox<DialogSupport.ComboChoice> projectFilter = new JComboBox<>();
  private final JComboBox<DialogSupport.ComboChoice> categoryFilter = new JComboBox<>();
  private final JLabel summaryLabel = new JLabel("0 schedules");
  private final WrapLayout.ViewportTrackingPanel sectionsContainer =
      new WrapLayout.ViewportTrackingPanel();
  private final List<RecurringSectionPanel> sectionPanels = new ArrayList<>();
  private final Set<String> collapsedCategoryIds = new HashSet<>();

  private final JTextField titleField = new JTextField(TITLE_COLS);
  private final JComboBox<DialogSupport.ComboChoice> projectCombo = new JComboBox<>();
  private final JComboBox<DialogSupport.ComboChoice> categoryCombo = new JComboBox<>();
  private final JTextField startDateField =
      new JTextField(DateFormats.formatUsDate(LocalDate.now()), DATE_COLS);
  private final JComboBox<RecurrenceFrequency> frequencyCombo =
      new JComboBox<>(RecurrenceFrequency.values());
  private final JSpinner customDaysSpinner =
      new JSpinner(new SpinnerNumberModel(DEFAULT_CUSTOM_DAYS, 1, MAX_CUSTOM_DAYS, 1));

  private String selectedScheduleId;
  private boolean updatingFilters;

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
    root.add(buildFilterBar(), BorderLayout.NORTH);

    JScrollPane leftScroll = WrapLayout.createCanvasScrollPane(sectionsContainer, CANVAS_PAD);
    sectionsContainer.setBackground(ThemeManager.canvasBackground());
    leftScroll.getViewport().setBackground(ThemeManager.canvasBackground());
    leftScroll.setPreferredSize(new Dimension(LEFT_WIDTH, HEIGHT));

    JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftScroll, buildEditor());
    split.setResizeWeight(SPLIT_WEIGHT);
    root.add(split, BorderLayout.CENTER);
    setContentPane(root);
  }

  private JPanel buildFilterBar() {
    JPanel bar = new JPanel(new BorderLayout(PAD, 0));
    JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, SMALL_GAP * 2, 0));
    filters.add(new JLabel("Project:"));
    projectFilter.addActionListener(ignored -> onFilterChanged());
    filters.add(projectFilter);
    filters.add(new JLabel("Category:"));
    categoryFilter.addActionListener(ignored -> onFilterChanged());
    filters.add(categoryFilter);
    bar.add(filters, BorderLayout.WEST);
    bar.add(summaryLabel, BorderLayout.EAST);
    return bar;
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
      List<Project> projects = service.listProjects();
      List<Category> categories = service.listCategories();
      populateCombos(projects, categories);
      refreshList(selectedScheduleId);
    } catch (IOException ex) {
      DialogSupport.showError(this, "Failed to load recurring tasks", ex);
    }
  }

  private void populateCombos(List<Project> projects, List<Category> categories) {
    updatingFilters = true;
    try {
      String prevProjFilter = selectedChoiceId(projectFilter);
      String prevCatFilter = selectedChoiceId(categoryFilter);
      projectCombo.removeAllItems();
      projectFilter.removeAllItems();
      projectFilter.addItem(new DialogSupport.ComboChoice("", "All Projects"));
      for (Project project : projects) {
        String label = project.isShared() ? project.name() + " [Shared]" : project.name();
        projectCombo.addItem(new DialogSupport.ComboChoice(project.id(), project.name()));
        projectFilter.addItem(new DialogSupport.ComboChoice(project.id(), label));
      }
      categoryCombo.removeAllItems();
      categoryFilter.removeAllItems();
      categoryFilter.addItem(new DialogSupport.ComboChoice("", "All Categories"));
      for (Category category : categories) {
        categoryCombo.addItem(new DialogSupport.ComboChoice(category.id(), category.name()));
        categoryFilter.addItem(new DialogSupport.ComboChoice(category.id(), category.name()));
      }
      DialogSupport.selectChoice(projectFilter, prevProjFilter == null ? "" : prevProjFilter);
      DialogSupport.selectChoice(categoryFilter, prevCatFilter == null ? "" : prevCatFilter);
    } finally {
      updatingFilters = false;
    }
  }

  private void onFilterChanged() {
    if (updatingFilters) {
      return;
    }
    try {
      refreshList(selectedScheduleId);
    } catch (IOException ex) {
      DialogSupport.showError(this, "Failed to filter recurring tasks", ex);
    }
  }

  private void refreshList(String selectId) throws IOException {
    this.selectedScheduleId = selectId;
    List<Project> projects = service.listProjects();
    List<Category> categories = service.listCategories();
    String projId = selectedChoiceId(projectFilter);
    String catId = selectedChoiceId(categoryFilter);
    List<RecurringTask> filtered =
        service.listRecurringTasks().stream()
            .filter(rt -> projId == null || projId.isEmpty() || projId.equals(rt.projectId()))
            .filter(rt -> catId == null || catId.isEmpty() || catId.equals(rt.categoryId()))
            .toList();
    renderCards(filtered, projects, categories);
    summaryLabel.setText(filtered.size() + (filtered.size() == 1 ? " schedule" : " schedules"));
  }

  private void renderCards(
      List<RecurringTask> schedules, List<Project> projects, List<Category> categories) {
    sectionsContainer.removeAll();
    sectionPanels.clear();
    Map<String, Project> projectsById = new HashMap<>();
    for (Project p : projects) {
      projectsById.put(p.id(), p);
    }
    Map<String, List<RecurringTask>> grouped =
        RecurringSectionPanel.groupByCategory(schedules, categories);
    RecurringSectionPanel.Callbacks callbacks =
        new RecurringSectionPanel.Callbacks(this::toggleCollapse, this::selectSchedule);
    for (Category cat : categories) {
      addSectionIfNonEmpty(cat, grouped.get(cat.id()), projectsById, callbacks);
    }
    List<RecurringTask> orphans = RecurringSectionPanel.collectOrphans(grouped, categories);
    if (!orphans.isEmpty()) {
      Category uncat =
          new Category(
              "__uncategorized__", "Uncategorized", Integer.MAX_VALUE, null, Instant.EPOCH, false);
      addSectionIfNonEmpty(uncat, orphans, projectsById, callbacks);
    }
    if (sectionPanels.isEmpty()) {
      sectionsContainer.add(new JLabel("No recurring tasks match the current filters."));
    }
    sectionsContainer.revalidate();
    sectionsContainer.repaint();
  }

  private void addSectionIfNonEmpty(
      Category cat,
      List<RecurringTask> group,
      Map<String, Project> projectsById,
      RecurringSectionPanel.Callbacks callbacks) {
    if (group == null || group.isEmpty()) {
      return;
    }
    RecurringSectionPanel panel =
        new RecurringSectionPanel(
            cat,
            group,
            projectsById,
            collapsedCategoryIds.contains(cat.id()),
            selectedScheduleId,
            callbacks);
    sectionPanels.add(panel);
    sectionsContainer.add(panel);
  }

  private void toggleCollapse(Category category) {
    if (!collapsedCategoryIds.remove(category.id())) {
      collapsedCategoryIds.add(category.id());
    }
    onFilterChanged();
  }

  private void selectSchedule(RecurringTask rt) {
    this.selectedScheduleId = rt.id();
    for (RecurringSectionPanel panel : sectionPanels) {
      panel.updateSelection(selectedScheduleId);
    }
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
    if (selectedScheduleId == null) {
      throw new IllegalArgumentException("Select a recurring task to update");
    }
    return service.updateRecurringTask(selectedScheduleId, input).id();
  }

  private void deleteSelected() {
    if (selectedScheduleId == null) {
      DialogSupport.showError(
          this,
          "Select recurring task",
          new IllegalArgumentException("Select a recurring task to delete"));
      return;
    }
    if (!DialogSupport.confirmDelete(
        this, "recurring task '" + titleField.getText().trim() + "'")) {
      return;
    }
    try {
      service.deleteRecurringTask(selectedScheduleId);
      clearEditor();
      onChanged.run();
      refreshList(null);
    } catch (IOException ex) {
      DialogSupport.showError(this, "Cannot delete recurring task", ex);
    }
  }

  private void clearEditor() {
    this.selectedScheduleId = null;
    for (RecurringSectionPanel panel : sectionPanels) {
      panel.updateSelection(null);
    }
    titleField.setText("");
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

  private static String selectedChoiceId(JComboBox<DialogSupport.ComboChoice> combo) {
    DialogSupport.ComboChoice choice = (DialogSupport.ComboChoice) combo.getSelectedItem();
    return choice == null ? "" : choice.id();
  }
}
