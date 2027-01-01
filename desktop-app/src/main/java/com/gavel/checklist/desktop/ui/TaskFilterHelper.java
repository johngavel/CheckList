/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.desktop.theme.NavIcons;
import com.gavel.checklist.desktop.theme.VectorIcons;
import com.gavel.checklist.desktop.ui.dialogs.DialogSupport;
import java.awt.FlowLayout;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;

/** Responsive wrapping filter bar and dropdown/grouping helpers for {@link MainFrame}. */
final class TaskFilterHelper {

  private static final int PAD_H = 12;
  private static final int PAD_V = 4;
  private static final int GAP = 6;
  private static final int SPACER = 12;

  private TaskFilterHelper() {}

  record FilterWidgets(
      JComboBox<DialogSupport.ComboChoice> projectFilter,
      JComboBox<DialogSupport.ComboChoice> categoryFilter,
      JCheckBox upcomingCheck,
      JButton completeButton,
      JButton editButton,
      JButton deleteButton) {}

  record FilterCallbacks(
      Runnable onFilterChanged,
      Runnable onCompleteSelected,
      Runnable onEditSelected,
      Runnable onDeleteSelected) {}

  static JPanel buildFilterBar(FilterWidgets widgets, FilterCallbacks callbacks) {
    JPanel bar = new JPanel(new WrapLayout(FlowLayout.LEFT, GAP, PAD_V));
    bar.setOpaque(false);
    bar.setBorder(BorderFactory.createEmptyBorder(PAD_V, PAD_H, PAD_V, PAD_H));

    bar.add(
        pairedControl(
            new JLabel("Project:", NavIcons.folder(), JLabel.LEFT),
            widgets.projectFilter(),
            callbacks.onFilterChanged()));
    bar.add(
        pairedControl(
            new JLabel("Category:", NavIcons.layers(), JLabel.LEFT),
            widgets.categoryFilter(),
            callbacks.onFilterChanged()));
    widgets.upcomingCheck().setOpaque(false);
    widgets.upcomingCheck().addActionListener(ignored -> callbacks.onFilterChanged().run());
    bar.add(widgets.upcomingCheck());

    bar.add(Box.createHorizontalStrut(SPACER));
    widgets.completeButton().setIcon(VectorIcons.checkCircle(true));
    widgets.editButton().setIcon(NavIcons.pencil());
    widgets.deleteButton().setIcon(NavIcons.trash());
    widgets.completeButton().addActionListener(ignored -> callbacks.onCompleteSelected().run());
    widgets.editButton().addActionListener(ignored -> callbacks.onEditSelected().run());
    widgets.deleteButton().addActionListener(ignored -> callbacks.onDeleteSelected().run());
    bar.add(widgets.completeButton());
    bar.add(widgets.editButton());
    bar.add(widgets.deleteButton());
    return bar;
  }

  private static JPanel pairedControl(
      JLabel label, JComboBox<DialogSupport.ComboChoice> combo, Runnable onChange) {
    JPanel pair = new JPanel(new FlowLayout(FlowLayout.LEFT, GAP, 0));
    pair.setOpaque(false);
    combo.addActionListener(ignored -> onChange.run());
    pair.add(label);
    pair.add(combo);
    return pair;
  }

  static void populateFilterDropdowns(
      JComboBox<DialogSupport.ComboChoice> projectFilter,
      JComboBox<DialogSupport.ComboChoice> categoryFilter,
      List<Project> projects,
      List<Category> categories) {
    String selectedProjectId = selectedFilterId(projectFilter);
    String selectedCategoryId = selectedFilterId(categoryFilter);
    projectFilter.removeAllItems();
    projectFilter.addItem(new DialogSupport.ComboChoice(null, "All Projects"));
    for (Project project : projects) {
      String label = project.isShared() ? project.name() + " [Shared]" : project.name();
      projectFilter.addItem(new DialogSupport.ComboChoice(project.id(), label));
    }
    DialogSupport.selectChoice(projectFilter, selectedProjectId);

    categoryFilter.removeAllItems();
    categoryFilter.addItem(new DialogSupport.ComboChoice(null, "All Categories"));
    for (Category category : categories) {
      categoryFilter.addItem(new DialogSupport.ComboChoice(category.id(), category.name()));
    }
    DialogSupport.selectChoice(categoryFilter, selectedCategoryId);
  }

  static String selectedFilterId(JComboBox<DialogSupport.ComboChoice> combo) {
    DialogSupport.ComboChoice option = (DialogSupport.ComboChoice) combo.getSelectedItem();
    return option == null ? null : option.id();
  }

  static Map<String, Project> mapProjectsById(List<Project> projects) {
    Map<String, Project> map = new HashMap<>();
    for (Project project : projects) {
      map.put(project.id(), project);
    }
    return map;
  }

  static Map<String, Task> mapTasksById(List<Task> tasks) {
    Map<String, Task> map = new HashMap<>();
    for (Task task : tasks) {
      map.put(task.id(), task);
    }
    return Map.copyOf(map);
  }

  record CategoryGroup(Category category, List<Task> tasks) {}

  static final String UNCATEGORIZED_ID = "__uncategorized__";

  static List<CategoryGroup> buildCategoryGroups(List<Task> tasks, List<Category> categories) {
    Map<String, List<Task>> grouped = groupTasksByCategory(tasks, categories);
    Set<String> activeIds = new HashSet<>();
    List<CategoryGroup> sections = new ArrayList<>();
    for (Category category : categories) {
      activeIds.add(category.id());
      List<Task> catTasks = grouped.getOrDefault(category.id(), List.of());
      if (!catTasks.isEmpty()) {
        sections.add(new CategoryGroup(category, List.copyOf(catTasks)));
      }
    }
    List<Task> orphans = new ArrayList<>();
    for (Map.Entry<String, List<Task>> entry : grouped.entrySet()) {
      if (!activeIds.contains(entry.getKey())) {
        orphans.addAll(entry.getValue());
      }
    }
    if (!orphans.isEmpty()) {
      Category fallback =
          new Category(
              UNCATEGORIZED_ID, "Uncategorized", Integer.MAX_VALUE, null, Instant.EPOCH, false);
      sections.add(new CategoryGroup(fallback, List.copyOf(orphans)));
    }
    return List.copyOf(sections);
  }

  static Map<String, List<Task>> groupTasksByCategory(List<Task> tasks, List<Category> categories) {
    Map<String, List<Task>> grouped = new LinkedHashMap<>();
    for (Category category : categories) {
      grouped.put(category.id(), new ArrayList<>());
    }
    for (Task task : tasks) {
      grouped.computeIfAbsent(task.categoryId(), ignored -> new ArrayList<>()).add(task);
    }
    return grouped;
  }
}
