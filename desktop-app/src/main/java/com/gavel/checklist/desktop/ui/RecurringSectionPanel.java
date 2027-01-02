/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.desktop.theme.NavIcons;
import com.gavel.checklist.desktop.theme.ThemeManager;
import com.gavel.checklist.desktop.theme.VectorIcons;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/** Collapsible category card rendering recurring task schedules in 3 aligned columns. */
public final class RecurringSectionPanel extends JPanel {

  private static final int SECTION_GAP = 10;
  private static final int HEADER_PAD_V = 8;
  private static final int HEADER_ACCENT_BAR = 3;
  private static final int NEXT_RUN_COL_WIDTH = 82;
  private static final int FREQ_COL_WIDTH = 92;
  private static final int ROW_HEIGHT = 48;
  private static final int SUBHEADER_HEIGHT = 24;
  private static final int CELL_PAD_V = 10;
  private static final float TITLE_SCALE = 1.35f;
  private static final float SMALL_DELTA = -1.0f;
  private static final Map<RecurrenceFrequency, String> FREQ_LABELS =
      Map.of(
          RecurrenceFrequency.DAILY, "Daily",
          RecurrenceFrequency.WEEKDAYS, "Weekdays",
          RecurrenceFrequency.WEEKLY, "Weekly",
          RecurrenceFrequency.BIWEEKLY, "Biweekly",
          RecurrenceFrequency.MONTHLY, "Monthly",
          RecurrenceFrequency.BIMONTHLY, "Bimonthly",
          RecurrenceFrequency.QUARTERLY, "Quarterly",
          RecurrenceFrequency.SEMI_ANNUAL, "Semiannual",
          RecurrenceFrequency.ANNUAL, "Yearly",
          RecurrenceFrequency.CUSTOM_DAYS, "Custom");

  private final Category category;
  private final Map<String, JPanel> rowPanels = new HashMap<>();
  private String selectedScheduleId;

  /** Interaction callbacks for {@link RecurringSectionPanel}. */
  public record Callbacks(
      Consumer<Category> onToggleCollapse, Consumer<RecurringTask> onSelectSchedule) {}

  /** Builds a rounded card section for {@code category} displaying its recurring schedules. */
  public RecurringSectionPanel(
      Category category,
      List<RecurringTask> schedules,
      Map<String, Project> projectsById,
      boolean collapsed,
      String selectedScheduleId,
      Callbacks callbacks) {
    super(new BorderLayout());
    this.category = category;
    this.selectedScheduleId = selectedScheduleId;
    setOpaque(false);
    setBorder(BorderFactory.createEmptyBorder(0, 0, SECTION_GAP, 0));

    JPanel card = TaskRowSupport.createCardContainer();
    card.add(createHeaderPanel(schedules.size(), collapsed, callbacks), BorderLayout.NORTH);
    if (!collapsed) {
      card.add(buildBody(schedules, projectsById, callbacks), BorderLayout.CENTER);
    }
    add(card, BorderLayout.CENTER);
    setMaximumSize(new Dimension(Integer.MAX_VALUE, getPreferredSize().height));
  }

  /** Updates row highlight state for {@code selectedId}. */
  public void updateSelection(String selectedId) {
    this.selectedScheduleId = selectedId;
    for (Map.Entry<String, JPanel> entry : rowPanels.entrySet()) {
      TaskRowSupport.applyRowState(entry.getValue(), entry.getKey().equals(selectedId), false);
    }
  }

  private JPanel createHeaderPanel(int count, boolean collapsed, Callbacks callbacks) {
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

    JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, TaskRowSupport.HEADER_GAP, 0));
    left.setOpaque(false);
    left.add(new JLabel(VectorIcons.chevron(collapsed)));
    left.add(new JLabel(NavIcons.layers()));
    JLabel title = new JLabel(category.name());
    title.setFont(title.getFont().deriveFont(Font.BOLD, title.getFont().getSize2D() + TITLE_SCALE));
    left.add(title);
    String badge = count + (count == 1 ? " schedule" : " schedules");
    JLabel countBadge =
        TaskRowSupport.createPillLabel(
            badge, ThemeManager.accentPillBackground(), ThemeManager.accentPillForeground());

    header.add(left, BorderLayout.WEST);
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

  private JPanel buildBody(
      List<RecurringTask> schedules, Map<String, Project> projectsById, Callbacks callbacks) {
    JPanel body = new JPanel();
    body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
    body.setOpaque(false);
    body.add(buildColumnHeader());

    for (RecurringTask rt : schedules) {
      Project p = projectsById.get(rt.projectId());
      String projectName = p == null ? "Unknown" : p.name();
      JPanel row = createScheduleRow(rt, projectName, callbacks);
      rowPanels.put(rt.id(), row);
      body.add(row);
    }
    return body;
  }

  private static JPanel buildColumnHeader() {
    JPanel row = new JPanel();
    row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
    row.setOpaque(false);
    row.setPreferredSize(new Dimension(0, SUBHEADER_HEIGHT));
    row.setMaximumSize(new Dimension(Integer.MAX_VALUE, SUBHEADER_HEIGHT));
    row.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(1, 0, 1, 0, ThemeManager.cardBorderColor()),
            BorderFactory.createEmptyBorder(
                0, TaskRowSupport.HEADER_PAD_H, 0, TaskRowSupport.HEADER_PAD_H)));
    row.add(colHeader("NEXT RUN", NEXT_RUN_COL_WIDTH));
    row.add(Box.createHorizontalStrut(TaskRowSupport.HEADER_GAP));
    row.add(colHeader("FREQUENCY", FREQ_COL_WIDTH));
    row.add(Box.createHorizontalStrut(TaskRowSupport.HEADER_GAP));
    JLabel scheduleCol = colHeader("SCHEDULE", 0);
    scheduleCol.setMaximumSize(new Dimension(Integer.MAX_VALUE, SUBHEADER_HEIGHT));
    row.add(scheduleCol);
    return row;
  }

  private static JLabel colHeader(String text, int width) {
    JLabel label = new JLabel(text);
    label.setFont(label.getFont().deriveFont(Font.BOLD, label.getFont().getSize2D() + SMALL_DELTA));
    Color muted = UIManager.getColor("Label.disabledForeground");
    if (muted != null) {
      label.setForeground(muted);
    }
    Dimension dim = new Dimension(width, SUBHEADER_HEIGHT);
    label.setPreferredSize(dim);
    label.setMinimumSize(width > 0 ? dim : new Dimension(0, SUBHEADER_HEIGHT));
    label.setMaximumSize(dim);
    return label;
  }

  private JPanel createScheduleRow(RecurringTask rt, String projectName, Callbacks callbacks) {
    JPanel row = new JPanel();
    row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
    row.setOpaque(true);
    row.setPreferredSize(new Dimension(0, ROW_HEIGHT));
    row.setMaximumSize(new Dimension(Integer.MAX_VALUE, ROW_HEIGHT));

    JLabel nextRun = new JLabel(DateFormats.formatUsDate(rt.nextRunDate()));
    nextRun.setFont(
        nextRun.getFont().deriveFont(Font.BOLD, nextRun.getFont().getSize2D() + SMALL_DELTA));
    row.add(wrapCell(nextRun, NEXT_RUN_COL_WIDTH));
    row.add(Box.createHorizontalStrut(TaskRowSupport.HEADER_GAP));

    JLabel freqPill =
        TaskRowSupport.createPillLabel(
            formatFrequency(rt),
            ThemeManager.accentPillBackground(),
            ThemeManager.accentPillForeground());
    row.add(wrapCell(freqPill, FREQ_COL_WIDTH));
    row.add(Box.createHorizontalStrut(TaskRowSupport.HEADER_GAP));

    JPanel scheduleCol = buildScheduleColumn(rt, projectName);
    row.add(scheduleCol);

    TaskRowSupport.applyRowState(row, rt.id().equals(selectedScheduleId), false);
    TaskRowSupport.attachRowMouseListener(
        row,
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent event) {
            if (SwingUtilities.isLeftMouseButton(event)) {
              callbacks.onSelectSchedule().accept(rt);
            }
          }
        });
    return row;
  }

  private static JPanel buildScheduleColumn(RecurringTask rt, String projectName) {
    JPanel scheduleCol = new JPanel();
    scheduleCol.setLayout(new BoxLayout(scheduleCol, BoxLayout.Y_AXIS));
    scheduleCol.setOpaque(false);
    scheduleCol.setMinimumSize(new Dimension(0, ROW_HEIGHT));
    JLabel titleLabel = new JLabel(rt.title());
    titleLabel.setToolTipText(rt.title());
    titleLabel.setMinimumSize(new Dimension(0, titleLabel.getPreferredSize().height));
    scheduleCol.add(titleLabel);
    JLabel projPill =
        TaskRowSupport.createPillLabel(
            projectName,
            ThemeManager.neutralChipBackground(),
            ThemeManager.neutralChipForeground());
    projPill.setIcon(NavIcons.folderMicro(ThemeManager.neutralChipForeground()));
    scheduleCol.add(projPill);
    return scheduleCol;
  }

  private static JPanel wrapCell(JLabel content, int width) {
    JPanel cell = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, CELL_PAD_V));
    cell.setOpaque(false);
    Dimension dim = new Dimension(width, ROW_HEIGHT);
    cell.setPreferredSize(dim);
    cell.setMinimumSize(dim);
    cell.setMaximumSize(dim);
    cell.add(content);
    return cell;
  }

  private static String formatFrequency(RecurringTask rt) {
    if (rt.frequency() == RecurrenceFrequency.CUSTOM_DAYS && rt.customIntervalDays() != null) {
      return "Every " + rt.customIntervalDays() + "d";
    }
    return FREQ_LABELS.getOrDefault(rt.frequency(), "Custom");
  }

  public static Map<String, List<RecurringTask>> groupByCategory(
      List<RecurringTask> schedules, List<Category> categories) {
    Map<String, List<RecurringTask>> grouped = new java.util.LinkedHashMap<>();
    for (Category c : categories) {
      grouped.put(c.id(), new java.util.ArrayList<>());
    }
    for (RecurringTask rt : schedules) {
      grouped.computeIfAbsent(rt.categoryId(), ignored -> new java.util.ArrayList<>()).add(rt);
    }
    return grouped;
  }

  public static List<RecurringTask> collectOrphans(
      Map<String, List<RecurringTask>> grouped, List<Category> categories) {
    java.util.Set<String> activeIds = new java.util.HashSet<>();
    for (Category c : categories) {
      activeIds.add(c.id());
    }
    List<RecurringTask> orphans = new java.util.ArrayList<>();
    for (Map.Entry<String, List<RecurringTask>> entry : grouped.entrySet()) {
      if (!activeIds.contains(entry.getKey())) {
        orphans.addAll(entry.getValue());
      }
    }
    return orphans;
  }

  public static Category uncategorizedCategory() {
    return new Category(
        "__uncategorized__",
        "Uncategorized",
        Integer.MAX_VALUE,
        null,
        java.time.Instant.EPOCH,
        false);
  }

  public static void populateProjectCombos(
      javax.swing.JComboBox<com.gavel.checklist.desktop.ui.dialogs.DialogSupport.ComboChoice>
          editor,
      javax.swing.JComboBox<com.gavel.checklist.desktop.ui.dialogs.DialogSupport.ComboChoice>
          filter,
      List<Project> projects) {
    editor.removeAllItems();
    filter.removeAllItems();
    filter.addItem(
        new com.gavel.checklist.desktop.ui.dialogs.DialogSupport.ComboChoice("", "All Projects"));
    for (Project p : projects) {
      editor.addItem(
          new com.gavel.checklist.desktop.ui.dialogs.DialogSupport.ComboChoice(p.id(), p.name()));
      String label = p.isShared() ? p.name() + " [Shared]" : p.name();
      filter.addItem(
          new com.gavel.checklist.desktop.ui.dialogs.DialogSupport.ComboChoice(p.id(), label));
    }
  }

  public static void populateCategoryCombos(
      javax.swing.JComboBox<com.gavel.checklist.desktop.ui.dialogs.DialogSupport.ComboChoice>
          editor,
      javax.swing.JComboBox<com.gavel.checklist.desktop.ui.dialogs.DialogSupport.ComboChoice>
          filter,
      List<Category> categories) {
    editor.removeAllItems();
    filter.removeAllItems();
    filter.addItem(
        new com.gavel.checklist.desktop.ui.dialogs.DialogSupport.ComboChoice("", "All Categories"));
    for (Category c : categories) {
      var choice =
          new com.gavel.checklist.desktop.ui.dialogs.DialogSupport.ComboChoice(c.id(), c.name());
      editor.addItem(choice);
      filter.addItem(choice);
    }
  }
}
