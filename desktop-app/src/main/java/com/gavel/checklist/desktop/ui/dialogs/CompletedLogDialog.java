/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui.dialogs;

import com.gavel.checklist.core.model.CompletedLogEntry;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.LogExporter;
import com.gavel.checklist.desktop.theme.ThemeManager;
import com.gavel.checklist.desktop.ui.DateFormats;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;

/** Modal read-only dialog browsing yearly completion logs with Project filtering and export. */
public final class CompletedLogDialog extends JDialog {

  private static final int PAD = 14;
  private static final int WIDTH = 800;
  private static final int HEIGHT = 500;
  private static final String[] COLUMNS = {"Timestamp", "Category", "Project", "Task"};

  private final ChecklistService service;
  private final JComboBox<Integer> yearCombo = new JComboBox<>();
  private final JComboBox<DialogSupport.ComboChoice> projectCombo = new JComboBox<>();
  private final JButton csvBtn = new JButton("Export CSV");
  private final JButton jsonBtn = new JButton("Export JSON");
  private final DefaultTableModel tableModel =
      new DefaultTableModel(COLUMNS, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
          return false;
        }
      };
  private List<CompletedLogEntry> currentFilteredEntries = List.of();
  private boolean initializing;

  /** Creates and displays the Completed Log viewer dialog. */
  public CompletedLogDialog(Frame owner, ChecklistService service) {
    super(owner, "Completed Log", true);
    this.service = service;
    buildUi();
    loadFilters();
    reloadTable();
    setSize(WIDTH, HEIGHT);
    setLocationRelativeTo(owner);
  }

  private void buildUi() {
    DialogSupport.bindEscapeToClose(this);
    JPanel root = new JPanel(new BorderLayout(PAD, PAD));
    root.setBorder(BorderFactory.createEmptyBorder(PAD, PAD, PAD, PAD));

    JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
    top.add(new JLabel("Year:"));
    yearCombo.addActionListener(ignored -> onFilterChange());
    top.add(yearCombo);
    top.add(new JLabel("Project:"));
    projectCombo.addActionListener(ignored -> onFilterChange());
    top.add(projectCombo);
    root.add(top, BorderLayout.NORTH);

    JTable table = new JTable(tableModel);
    table.setAutoCreateRowSorter(true);
    DialogSupport.styleTable(table);
    root.add(new JScrollPane(table), BorderLayout.CENTER);

    JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    ThemeManager.stylePrimaryButton(csvBtn);
    csvBtn.addActionListener(ignored -> exportEntries(true));
    jsonBtn.addActionListener(ignored -> exportEntries(false));
    JButton closeBtn = new JButton("Close");
    closeBtn.addActionListener(ignored -> dispose());
    getRootPane().setDefaultButton(closeBtn);
    south.add(csvBtn);
    south.add(jsonBtn);
    south.add(closeBtn);
    root.add(south, BorderLayout.SOUTH);
    setContentPane(root);
  }

  private void loadFilters() {
    initializing = true;
    try {
      yearCombo.removeAllItems();
      for (Integer year :
          resolveAvailableYears(service.listCompletedLogYears(), LocalDate.now().getYear())) {
        yearCombo.addItem(year);
      }
      refreshProjectChoices(List.of());
    } catch (IOException ex) {
      DialogSupport.showError(this, "Failed to load log filters", ex);
    } finally {
      initializing = false;
    }
  }

  private void refreshProjectChoices(List<CompletedLogEntry> yearEntries) throws IOException {
    DialogSupport.ComboChoice previous = (DialogSupport.ComboChoice) projectCombo.getSelectedItem();
    String selectedId = previous == null ? null : previous.id();
    boolean wasInitializing = initializing;
    initializing = true;
    try {
      projectCombo.removeAllItems();
      for (DialogSupport.ComboChoice choice :
          buildProjectChoices(service.listProjects(), yearEntries)) {
        projectCombo.addItem(choice);
      }
      DialogSupport.selectChoice(projectCombo, selectedId);
    } finally {
      initializing = wasInitializing;
    }
  }

  static List<Integer> resolveAvailableYears(List<Integer> persistedYears, int fallbackYear) {
    return persistedYears.isEmpty() ? List.of(fallbackYear) : persistedYears;
  }

  static List<DialogSupport.ComboChoice> buildProjectChoices(
      List<Project> activeProjects, List<CompletedLogEntry> entries) {
    Map<String, String> byId = new LinkedHashMap<>();
    for (Project project : activeProjects) {
      byId.put(project.id(), project.name());
    }
    for (CompletedLogEntry entry : entries) {
      if (entry.projectId() != null && !entry.projectId().isBlank()) {
        byId.putIfAbsent(entry.projectId(), entry.projectName());
      }
    }
    List<DialogSupport.ComboChoice> choices = new ArrayList<>();
    choices.add(new DialogSupport.ComboChoice(null, "All Projects"));
    for (Map.Entry<String, String> item : byId.entrySet()) {
      choices.add(new DialogSupport.ComboChoice(item.getKey(), item.getValue()));
    }
    return choices;
  }

  private void onFilterChange() {
    if (!initializing) {
      reloadTable();
    }
  }

  private void reloadTable() {
    tableModel.setRowCount(0);
    Integer year = (Integer) yearCombo.getSelectedItem();
    if (year == null) {
      currentFilteredEntries = List.of();
      updateExportButtons();
      return;
    }
    ZoneId zone = ZoneId.systemDefault();
    try {
      List<CompletedLogEntry> entries = service.listCompletedLogs(year);
      refreshProjectChoices(entries);
      DialogSupport.ComboChoice proj = (DialogSupport.ComboChoice) projectCombo.getSelectedItem();
      String projId = proj == null ? null : proj.id();
      currentFilteredEntries =
          entries.stream().filter(e -> projId == null || projId.equals(e.projectId())).toList();
      for (CompletedLogEntry entry : currentFilteredEntries) {
        tableModel.addRow(
            new Object[] {
              DateFormats.formatLocalTimestamp(entry.completedAt(), zone),
              entry.categoryName(),
              entry.projectName(),
              entry.taskTitle()
            });
      }
    } catch (IOException ex) {
      currentFilteredEntries = List.of();
      DialogSupport.showError(this, "Failed to load completed logs", ex);
    }
    updateExportButtons();
  }

  private void updateExportButtons() {
    boolean hasRows = !currentFilteredEntries.isEmpty();
    csvBtn.setEnabled(hasRows);
    jsonBtn.setEnabled(hasRows);
  }

  private void exportEntries(boolean csv) {
    if (currentFilteredEntries.isEmpty()) {
      return;
    }
    JFileChooser chooser = new JFileChooser();
    Integer year = (Integer) yearCombo.getSelectedItem();
    String ext = csv ? "csv" : "json";
    chooser.setSelectedFile(
        new java.io.File("completed-" + (year == null ? "log" : year) + "." + ext));
    if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
      return;
    }
    Path destination = chooser.getSelectedFile().toPath();
    try {
      if (csv) {
        LogExporter.exportCsv(destination, currentFilteredEntries);
      } else {
        LogExporter.exportJson(destination, currentFilteredEntries);
      }
      JOptionPane.showMessageDialog(this, "Exported log to " + destination.getFileName());
    } catch (IOException ex) {
      DialogSupport.showError(this, "Failed to export log", ex);
    }
  }
}
