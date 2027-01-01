/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.desktop.theme.ThemeManager;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Headless panel, shortcut focus, hover/collapse, theme, and header responsiveness tests. */
class DesktopPanelsTest {

  private static final Instant T0 = Instant.parse("2026-12-23T12:00:00Z");
  private static final int WIDE_WIDTH = 1000;
  private static final int COMPACT_WIDTH = 700;
  private static final int OUTSIDE_X = -20;

  @TempDir Path tempDir;

  @Test
  void responsiveHeader_collapsesUnderBreakpointAndSwitchesBackAbove() throws Exception {
    ChecklistService svc = new ChecklistService(new LocalRepository(tempDir.resolve("hdr")));
    svc.initialize();
    MainFrameChrome.ToolbarWidgets widgets =
        new MainFrameChrome.ToolbarWidgets(
            new JButton("Undo"), new JButton("Sync"), new JLabel("Local"));
    MainFrameChrome.ToolbarCallbacks callbacks =
        new MainFrameChrome.ToolbarCallbacks(
            () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {});

    MainFrameChrome.ResponsiveHeader header =
        MainFrameChrome.buildHeader(null, tempDir, svc, widgets, callbacks);
    header.updateWidth(WIDE_WIDTH);
    assertTrue(hasVisibleButton(header.panel(), "Projects"));
    assertFalse(hasVisibleButton(header.panel(), "Menu"));

    header.updateWidth(COMPACT_WIDTH);
    assertFalse(hasVisibleButton(header.panel(), "Projects"));
    assertTrue(hasVisibleButton(header.panel(), "Menu"));
  }

  @Test
  void categorySectionPanel_ignoresRightClickCollapse_focusesRow_andClearsHover() {
    Category cat = new Category("c1", "High Priority", 1, null, T0, false);
    Project proj = new Project("p1", "Work", null, T0, false);
    Task task = new Task("t1", "Finish review", "p1", "c1", LocalDate.now(), T0, false);
    AtomicInteger collapseToggles = new AtomicInteger();
    AtomicInteger completed = new AtomicInteger();
    CategorySectionPanel panel =
        new CategorySectionPanel(
            cat,
            List.of(task),
            Map.of(proj.id(), proj),
            false,
            null,
            new CategorySectionPanel.SectionCallbacks(
                c -> collapseToggles.incrementAndGet(),
                t -> {},
                t -> {},
                t -> completed.incrementAndGet()));

    JPanel card = (JPanel) panel.getComponent(0);
    JPanel header = (JPanel) card.getComponent(0);
    dispatchPress(header, MouseEvent.BUTTON3);
    assertEquals(0, collapseToggles.get());
    dispatchPress(header, MouseEvent.BUTTON1);
    assertEquals(1, collapseToggles.get());

    JPanel body = (JPanel) card.getComponent(1);
    JPanel row = (JPanel) body.getComponent(1);
    assertTrue(row.isFocusable());

    JButton completeBtn = (JButton) row.getComponent(0);
    dispatchHover(completeBtn, MouseEvent.MOUSE_ENTERED, 2);
    assertEquals(ThemeManager.hoverRowBackground(), row.getBackground());
    dispatchHover(completeBtn, MouseEvent.MOUSE_EXITED, OUTSIDE_X);
    assertEquals(ThemeManager.cardBackground(), row.getBackground());

    completeBtn.doClick();
    assertEquals(1, completed.get());
    panel.updateSelection(task.id());
    assertEquals(ThemeManager.selectedRowBackground(), row.getBackground());
  }

  @Test
  void themeManagerAndFilterHelpers_behaveConsistentlyHeadless() {
    try {
      ThemeManager.applyTheme(false);
      Color lightCanvas = ThemeManager.canvasBackground();
      assertFalse(ThemeManager.isDarkActive());

      ThemeManager.applyTheme(true);
      assertTrue(ThemeManager.isDarkActive());
      assertNotEquals(lightCanvas, ThemeManager.canvasBackground());
    } finally {
      ThemeManager.applyTheme(false);
    }

    assertFalse(TaskRowSupport.isInteractiveControlFocused());
    assertTrue(TaskRowSupport.isInteractiveControl(new JCheckBox("Upcoming")));
    assertTrue(TaskRowSupport.isInteractiveControl(new JButton("Edit")));
    assertTrue(TaskRowSupport.isInteractiveControl(new JComboBox<>()));
    assertTrue(TaskRowSupport.isInteractiveControl(new JTextField()));
    assertFalse(TaskRowSupport.isInteractiveControl(new JPanel()));

    Category c1 = new Category("c1", "First", 1, null, T0, false);
    Category c2 = new Category("c2", "Second", 2, null, T0, false);
    Task t1 = new Task("t1", "One", "p1", "c1", null, T0, false);
    Task orphan = new Task("t2", "Orphan", "p1", "missing", null, T0, false);
    Map<String, List<Task>> grouped =
        TaskFilterHelper.groupTasksByCategory(List.of(t1, orphan), List.of(c1, c2));
    assertEquals(List.of(t1), grouped.get("c1"));
    assertEquals(List.of(), grouped.get("c2"));
    assertEquals(List.of(orphan), grouped.get("missing"));
  }

  private static void dispatchPress(Component comp, int button) {
    MouseEvent event =
        new MouseEvent(comp, MouseEvent.MOUSE_PRESSED, 0L, 0, 2, 2, 1, false, button);
    for (MouseListener ml : comp.getMouseListeners()) {
      ml.mousePressed(event);
    }
  }

  @Test
  void projectColumnWidth_isDoubledAndClampsLongPillLabels() {
    assertEquals(208, TaskRowSupport.PROJECT_COL_WIDTH);
    JLabel pill =
        TaskRowSupport.createPillLabel(
            "Very Long Collaborative Shared Project Name That Should Ellipsize",
            Color.LIGHT_GRAY,
            Color.BLACK);
    JPanel cell = TaskRowSupport.wrapFixedCell(pill, TaskRowSupport.PROJECT_COL_WIDTH);
    assertEquals(TaskRowSupport.PROJECT_COL_WIDTH, cell.getPreferredSize().width);
    assertTrue(pill.getPreferredSize().width <= TaskRowSupport.PROJECT_COL_WIDTH);
  }

  @Test
  void taskDefaults_resolvesFilterThenLastCreatedProjectAndCategory() throws Exception {
    ChecklistService svc = new ChecklistService(new LocalRepository(tempDir.resolve("defaults")));
    svc.initialize();
    Project home = svc.createProject("Home");
    List<Category> cats = svc.listCategories();
    Category medium = cats.get(1);

    assertEquals(home.id(), svc.resolveNewTaskProjectId(home.id(), svc.listProjects()));
    assertEquals(medium.id(), svc.resolveNewTaskCategoryId(medium.id(), cats));

    svc.createTask("Batch 1", home.id(), medium.id(), null);
    assertEquals(
        com.gavel.checklist.core.storage.SeedData.GENERAL_PROJECT_ID,
        svc.resolveNewTaskProjectId(
            com.gavel.checklist.core.storage.SeedData.GENERAL_PROJECT_ID, svc.listProjects()));
    assertEquals(cats.get(0).id(), svc.resolveNewTaskCategoryId(cats.get(0).id(), cats));
    assertEquals(home.id(), svc.resolveNewTaskProjectId(null, svc.listProjects()));
    assertEquals(medium.id(), svc.resolveNewTaskCategoryId(null, cats));
  }

  private static void dispatchHover(Component comp, int eventId, int x) {
    MouseEvent event = new MouseEvent(comp, eventId, 0L, 0, x, 2, 0, false);
    for (MouseListener ml : comp.getMouseListeners()) {
      if (eventId == MouseEvent.MOUSE_ENTERED) {
        ml.mouseEntered(event);
      } else {
        ml.mouseExited(event);
      }
    }
  }

  private static boolean hasVisibleButton(Container root, String prefix) {
    for (JButton button : collectButtons(root, new ArrayList<>())) {
      if (button.getText().startsWith(prefix) && allAncestorsVisible(button, root)) {
        return true;
      }
    }
    return false;
  }

  private static boolean allAncestorsVisible(Component comp, Container stopAt) {
    for (Component cur = comp; cur != null; cur = cur.getParent()) {
      if (!cur.isVisible()) {
        return false;
      }
      if (cur == stopAt) {
        return true;
      }
    }
    return true;
  }

  private static List<JButton> collectButtons(Container root, List<JButton> out) {
    for (Component child : root.getComponents()) {
      if (child instanceof JButton btn) {
        out.add(btn);
      } else if (child instanceof Container container) {
        collectButtons(container, out);
      }
    }
    return out;
  }
}
