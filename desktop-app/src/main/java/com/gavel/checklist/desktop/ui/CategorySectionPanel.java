/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.desktop.theme.NavIcons;
import com.gavel.checklist.desktop.theme.ThemeManager;
import com.gavel.checklist.desktop.theme.VectorIcons;
import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Point;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * Modern rounded card section showing a collapsible category header, due/project pills, and rows.
 */
public final class CategorySectionPanel extends JPanel {

  private static final int SECTION_GAP = 10;
  private static final int HEADER_PAD_V = 9;
  private static final int HEADER_ACCENT_BAR = 3;
  private static final float TITLE_SCALE = 1.5f;

  private final Category category;
  private final Map<String, JPanel> rowPanels = new HashMap<>();
  private final Map<String, Boolean> hoveredRows = new HashMap<>();
  private String activeSelectedTaskId;

  /** Interaction callbacks wired by {@link MainFrame}. */
  public record SectionCallbacks(
      Consumer<Category> onToggleCollapse,
      Consumer<Task> onSelectTask,
      Consumer<Task> onEditTask,
      Consumer<Task> onCompleteTask) {}

  /** Builds a rounded card section for {@code category} displaying its sorted tasks. */
  public CategorySectionPanel(
      Category category,
      List<Task> tasks,
      Map<String, Project> projectsById,
      boolean collapsed,
      String selectedTaskId,
      SectionCallbacks callbacks) {
    this(
        category,
        tasks,
        projectsById,
        collapsed,
        selectedTaskId,
        TaskRowSupport.PROJECT_COL_WIDTH_WIDE,
        callbacks);
  }

  /** Builds a rounded card section with an explicit {@code projectColWidth}. */
  public CategorySectionPanel(
      Category category,
      List<Task> tasks,
      Map<String, Project> projectsById,
      boolean collapsed,
      String selectedTaskId,
      int projectColWidth,
      SectionCallbacks callbacks) {
    super(new BorderLayout());
    this.category = category;
    this.activeSelectedTaskId = selectedTaskId;
    setOpaque(false);
    setBorder(BorderFactory.createEmptyBorder(0, 0, SECTION_GAP, 0));

    JPanel card = TaskRowSupport.createCardContainer();
    card.add(createHeaderPanel(tasks.size(), collapsed, callbacks), BorderLayout.NORTH);
    if (!collapsed) {
      card.add(
          buildTasksBody(tasks, projectsById, projectColWidth, callbacks), BorderLayout.CENTER);
    }
    add(card, BorderLayout.CENTER);
    setMaximumSize(new Dimension(Integer.MAX_VALUE, getPreferredSize().height));
  }

  /** Highlights or clears selection state across task rows in this section. */
  public void updateSelection(String selectedTaskId) {
    this.activeSelectedTaskId = selectedTaskId;
    for (Map.Entry<String, JPanel> entry : rowPanels.entrySet()) {
      boolean selected = entry.getKey().equals(activeSelectedTaskId);
      boolean hovered = Boolean.TRUE.equals(hoveredRows.get(entry.getKey()));
      TaskRowSupport.applyRowState(entry.getValue(), selected, hovered);
    }
  }

  private JPanel createHeaderPanel(int count, boolean collapsed, SectionCallbacks callbacks) {
    JPanel header = new JPanel(new BorderLayout());
    header.setOpaque(false);
    header.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    header.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, HEADER_ACCENT_BAR, 0, 0, ThemeManager.ACCENT_COLOR),
            BorderFactory.createEmptyBorder(
                HEADER_PAD_V,
                TaskRowSupport.HEADER_PAD_H,
                HEADER_PAD_V,
                TaskRowSupport.HEADER_PAD_H)));

    JPanel leftHeader = new JPanel(new FlowLayout(FlowLayout.LEFT, TaskRowSupport.HEADER_GAP, 0));
    leftHeader.setOpaque(false);
    leftHeader.add(new JLabel(VectorIcons.chevron(collapsed)));
    leftHeader.add(new JLabel(NavIcons.layers()));
    JLabel title = new JLabel(category.name());
    title.setFont(title.getFont().deriveFont(Font.BOLD, title.getFont().getSize2D() + TITLE_SCALE));
    leftHeader.add(title);
    String badgeText = count + (count == 1 ? " task" : " tasks");
    JLabel countBadge =
        TaskRowSupport.createPillLabel(
            badgeText, ThemeManager.accentPillBackground(), ThemeManager.accentPillForeground());

    header.add(leftHeader, BorderLayout.WEST);
    header.add(countBadge, BorderLayout.EAST);
    header.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent event) {
            if (SwingUtilities.isLeftMouseButton(event)) {
              callbacks.onToggleCollapse().accept(category);
            }
          }
        });
    return header;
  }

  private JPanel buildTasksBody(
      List<Task> tasks,
      Map<String, Project> projectsById,
      int projectColWidth,
      SectionCallbacks callbacks) {
    JPanel body = new JPanel();
    body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
    body.setOpaque(false);
    body.add(TaskRowSupport.buildColumnHeader(projectColWidth));

    LocalDate today = LocalDate.now();
    for (Task task : tasks) {
      Project project = projectsById.get(task.projectId());
      String projectName = project == null ? "Unknown" : project.name();
      JPanel row = createTaskRow(task, projectName, today, projectColWidth, callbacks);
      rowPanels.put(task.id(), row);
      body.add(row);
    }
    return body;
  }

  private JPanel createTaskRow(
      Task task,
      String projectName,
      LocalDate today,
      int projectColWidth,
      SectionCallbacks callbacks) {
    JPanel row = new JPanel();
    row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
    row.setOpaque(true);
    row.setFocusable(true);
    row.setPreferredSize(new Dimension(0, TaskRowSupport.ROW_HEIGHT));
    row.setMaximumSize(new Dimension(Integer.MAX_VALUE, TaskRowSupport.ROW_HEIGHT));

    row.add(createCompleteButton(task, row, callbacks));
    row.add(Box.createHorizontalStrut(TaskRowSupport.HEADER_GAP));
    row.add(
        TaskRowSupport.wrapFixedCell(
            TaskRowSupport.createDueCell(task, today), TaskRowSupport.DUE_COL_WIDTH));
    row.add(Box.createHorizontalStrut(TaskRowSupport.HEADER_GAP));
    JLabel projPill =
        TaskRowSupport.createPillLabel(
            projectName,
            ThemeManager.neutralChipBackground(),
            ThemeManager.neutralChipForeground());
    projPill.setIcon(NavIcons.folderMicro(ThemeManager.neutralChipForeground()));
    projPill.setToolTipText(projectName);
    row.add(TaskRowSupport.wrapFixedCell(projPill, projectColWidth));
    row.add(Box.createHorizontalStrut(TaskRowSupport.HEADER_GAP));

    JLabel titleLabel = new JLabel(task.title());
    titleLabel.setToolTipText(task.title());
    titleLabel.setMinimumSize(new Dimension(0, TaskRowSupport.ROW_HEIGHT));
    row.add(titleLabel);
    row.add(Box.createHorizontalGlue());

    row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    TaskRowSupport.applyRowState(row, task.id().equals(activeSelectedTaskId), false);
    wireRowMouseEvents(row, task, callbacks);
    return row;
  }

  private JButton createCompleteButton(Task task, JPanel row, SectionCallbacks callbacks) {
    JButton checkBtn = new JButton(VectorIcons.checkCircle(false));
    checkBtn.setToolTipText("Complete task");
    checkBtn.setBorderPainted(false);
    checkBtn.setContentAreaFilled(false);
    checkBtn.setFocusPainted(false);
    checkBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    Dimension dim = new Dimension(TaskRowSupport.DONE_COL_WIDTH, TaskRowSupport.ROW_HEIGHT);
    checkBtn.setPreferredSize(dim);
    checkBtn.setMinimumSize(dim);
    checkBtn.setMaximumSize(dim);
    checkBtn.addActionListener(ignored -> callbacks.onCompleteTask().accept(task));
    checkBtn.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mouseEntered(MouseEvent ignored) {
            checkBtn.setIcon(VectorIcons.checkCircle(true));
            hoveredRows.put(task.id(), true);
            TaskRowSupport.applyRowState(row, task.id().equals(activeSelectedTaskId), true);
          }

          @Override
          public void mouseExited(MouseEvent event) {
            checkBtn.setIcon(VectorIcons.checkCircle(false));
            Point pt = SwingUtilities.convertPoint(checkBtn, event.getPoint(), row);
            if (!row.contains(pt)) {
              hoveredRows.put(task.id(), false);
              TaskRowSupport.applyRowState(row, task.id().equals(activeSelectedTaskId), false);
            }
          }
        });
    return checkBtn;
  }

  private void wireRowMouseEvents(JPanel row, Task task, SectionCallbacks callbacks) {
    MouseAdapter adapter =
        new MouseAdapter() {
          @Override
          public void mouseEntered(MouseEvent ignored) {
            hoveredRows.put(task.id(), true);
            TaskRowSupport.applyRowState(row, task.id().equals(activeSelectedTaskId), true);
          }

          @Override
          public void mouseExited(MouseEvent event) {
            Point pt = SwingUtilities.convertPoint(event.getComponent(), event.getPoint(), row);
            if (!row.contains(pt)) {
              hoveredRows.put(task.id(), false);
              TaskRowSupport.applyRowState(row, task.id().equals(activeSelectedTaskId), false);
            }
          }

          @Override
          public void mousePressed(MouseEvent event) {
            if (!SwingUtilities.isLeftMouseButton(event)) {
              return;
            }
            row.requestFocusInWindow();
            if (event.getClickCount() >= 2) {
              callbacks.onEditTask().accept(task);
            } else {
              callbacks.onSelectTask().accept(task);
            }
          }
        };
    TaskRowSupport.attachRowMouseListener(row, adapter);
  }
}
