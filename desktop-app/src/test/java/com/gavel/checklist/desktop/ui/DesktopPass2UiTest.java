/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.storage.SeedData;
import com.gavel.checklist.desktop.theme.ThemeManager;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.KeyStroke;
import org.junit.jupiter.api.Test;

/** Additional Pass-2 Swing coverage for due-date pills and keyboard shortcut bindings. */
class DesktopPass2UiTest {

  private static final Instant T0 = Instant.parse("2026-12-23T12:00:00Z");
  private static final int DAYS_THREE = 3;

  @Test
  void categorySectionPanel_rendersOverdueTodayAndUpcomingDuePills() {
    Category cat = new Category("c1", "High Priority", 1, null, T0, false);
    Project proj = new Project("p1", "Work", null, T0, false);
    LocalDate today = LocalDate.now();
    Task overdue = new Task("t1", "Late", "p1", "c1", today.minusDays(2), T0, false);
    Task dueToday = new Task("t2", "Today", "p1", "c1", today, T0, false);
    Task future = new Task("t3", "Later", "p1", "c1", today.plusDays(DAYS_THREE), T0, false);

    CategorySectionPanel panel =
        new CategorySectionPanel(
            cat,
            List.of(overdue, dueToday, future),
            Map.of(proj.id(), proj),
            false,
            null,
            new CategorySectionPanel.SectionCallbacks(c -> {}, t -> {}, t -> {}, t -> {}));

    List<JLabel> labels = collectLabels(panel, new ArrayList<>());
    JLabel overduePill = findByText(labels, DateFormats.formatUsDate(overdue.dueDate()));
    JLabel todayPill = findByText(labels, "Today");
    JLabel soonPill = findByText(labels, DateFormats.formatUsDate(future.dueDate()));
    assertEquals(ThemeManager.overduePillForeground(), overduePill.getForeground());
    assertEquals(ThemeManager.overduePillForeground(), todayPill.getForeground());
    assertEquals(ThemeManager.soonPillForeground(), soonPill.getForeground());
  }

  private static JLabel findByText(List<JLabel> labels, String token) {
    return labels.stream()
        .filter(l -> token.equals(l.getText()))
        .findFirst()
        .orElseThrow(() -> new AssertionError("Missing pill label: " + token));
  }

  @Test
  void mainFrameShortcuts_bindAndInvokeCallbacksInRootPane() {
    JRootPane rootPane = new JRootPane();
    AtomicInteger newCalls = new AtomicInteger();
    AtomicInteger undoCalls = new AtomicInteger();
    AtomicInteger syncCalls = new AtomicInteger();
    AtomicInteger editCalls = new AtomicInteger();
    AtomicInteger deleteCalls = new AtomicInteger();
    AtomicInteger escapeCalls = new AtomicInteger();

    MainFrameChrome.registerShortcuts(
        rootPane,
        new MainFrameChrome.ShortcutCallbacks(
            newCalls::incrementAndGet,
            undoCalls::incrementAndGet,
            syncCalls::incrementAndGet,
            editCalls::incrementAndGet,
            deleteCalls::incrementAndGet,
            escapeCalls::incrementAndGet));

    invokeStroke(rootPane, KeyStroke.getKeyStroke("control N"));
    invokeStroke(rootPane, KeyStroke.getKeyStroke("control Z"));
    invokeStroke(rootPane, KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0));
    invokeStroke(rootPane, KeyStroke.getKeyStroke("ENTER"));
    invokeStroke(rootPane, KeyStroke.getKeyStroke("DELETE"));
    invokeStroke(rootPane, KeyStroke.getKeyStroke("ESCAPE"));

    assertEquals(1, newCalls.get());
    assertEquals(1, undoCalls.get());
    assertEquals(1, syncCalls.get());
    assertEquals(1, editCalls.get());
    assertEquals(1, deleteCalls.get());
    assertEquals(1, escapeCalls.get());
    assertFalse(ThemeManager.isDarkActive());
  }

  @Test
  void orphanTaskConsolidation_groupsDeletedCategoriesIntoSingleUncategorizedSection() {
    Category active = new Category("c1", "High", 1, null, T0, false);
    Task t1 = new Task("t1", "Active", SeedData.GENERAL_PROJECT_ID, "c1", null, T0, false);
    Task o1 = new Task("t2", "Orphan 1", SeedData.GENERAL_PROJECT_ID, "del-1", null, T0, false);
    Task o2 = new Task("t3", "Orphan 2", SeedData.GENERAL_PROJECT_ID, "del-2", null, T0, false);

    List<TaskFilterHelper.CategoryGroup> groups =
        TaskFilterHelper.buildCategoryGroups(List.of(t1, o1, o2), List.of(active));
    assertEquals(2, groups.size());
    assertEquals("High", groups.get(0).category().name());
    assertEquals("Uncategorized", groups.get(1).category().name());
    assertEquals(2, groups.get(1).tasks().size());
  }

  private static void invokeStroke(JRootPane rootPane, KeyStroke stroke) {
    Object key = rootPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(stroke);
    assertNotNull(key, "Missing input map entry for " + stroke);
    rootPane.getActionMap().get(key).actionPerformed(new ActionEvent(rootPane, 0, ""));
  }

  private static List<JLabel> collectLabels(Container root, List<JLabel> out) {
    for (Component child : root.getComponents()) {
      if (child instanceof JLabel label) {
        out.add(label);
      } else if (child instanceof Container container
          && !(child instanceof JPanel panel && !panel.isVisible())) {
        collectLabels(container, out);
      }
    }
    return out;
  }
}
