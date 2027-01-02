/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.RecurringTaskInput;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.desktop.theme.ThemeManager;
import com.gavel.checklist.desktop.ui.dialogs.HelpAboutDialog;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.BoxLayout;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Headless offscreen Swing PNG mockup generator and responsive layout tests for Desktop UI. */
final class DesktopUiMockupTest {

  @TempDir Path tempDir;

  @Test
  void helpQuickHelp_documentsLowercaseCompletedLogFilename() {
    assertTrue(HelpAboutDialog.quickHelpText().contains("completed-<Year>.json"));
  }

  @Test
  void projectColWidth_isResponsiveAcrossNarrowAndWideBreakpoints() {
    assertEquals(TaskRowSupport.PROJECT_COL_WIDTH_NARROW, TaskRowSupport.projectColWidthFor(380));
    assertEquals(TaskRowSupport.PROJECT_COL_WIDTH_NARROW, TaskRowSupport.projectColWidthFor(559));
    assertEquals(TaskRowSupport.PROJECT_COL_WIDTH_WIDE, TaskRowSupport.projectColWidthFor(560));
    assertEquals(TaskRowSupport.PROJECT_COL_WIDTH_WIDE, TaskRowSupport.projectColWidthFor(900));
  }

  @Test
  void renderDesktopBoardAndRecurringMockups_producesValidPngs() throws Exception {
    ThemeManager.applyTheme(false);
    LocalRepository repo = new LocalRepository(tempDir.resolve("desk-mockups"));
    ChecklistService svc = new ChecklistService(repo);
    svc.initialize();
    Project release = svc.createProject("Release");
    Project home = svc.createProject("Home");
    List<Category> cats = svc.listCategories();
    Category high = cats.get(0);
    LocalDate today = LocalDate.now();
    svc.createTask("Submit final changelog & release notes", release.id(), high.id(), today);
    svc.createTask("Prepare weekend equipment checklist", home.id(), high.id(), today.plusDays(3));
    svc.createRecurringTask(
        new RecurringTaskInput(
            "Review sprint backlog",
            release.id(),
            high.id(),
            today,
            RecurrenceFrequency.WEEKLY,
            null));

    List<Task> tasks = svc.listTasks();
    List<RecurringTask> schedules = svc.listRecurringTasks();
    Map<String, Project> projMap = TaskFilterHelper.mapProjectsById(svc.listProjects());
    renderAllDesktopMockups(svc, high, tasks, schedules, projMap);
  }

  private static void renderAllDesktopMockups(
      ChecklistService svc,
      Category high,
      List<Task> tasks,
      List<RecurringTask> schedules,
      Map<String, Project> projMap)
      throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          try {
            renderSectionMockup(
                buildTaskCanvas(high, tasks, projMap, 900), 900, 640, "desktop_main_wide.png");
            renderSectionMockup(
                buildTaskCanvas(high, tasks, projMap, 380), 380, 560, "desktop_main_narrow.png");
            renderSectionMockup(
                buildFrameChromeCanvas(svc, high, tasks, projMap, 900),
                900,
                640,
                "desktop_frame_wide.png");
            renderSectionMockup(
                buildFrameChromeCanvas(svc, high, tasks, projMap, 380),
                380,
                560,
                "desktop_frame_narrow.png");
            renderSectionMockup(
                buildRecurringCanvas(high, schedules, projMap),
                880,
                520,
                "desktop_recurring_cards.png");
          } catch (IOException ex) {
            throw new IllegalStateException(ex);
          }
        });
  }

  private static JPanel buildTaskCanvas(
      Category cat, List<Task> tasks, Map<String, Project> projMap, int width) {
    JPanel root = new JPanel(new BorderLayout());
    root.setBackground(ThemeManager.canvasBackground());
    JPanel stack = new JPanel();
    stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
    stack.setOpaque(false);
    int colWidth = TaskRowSupport.projectColWidthFor(width);
    stack.add(
        new CategorySectionPanel(
            cat,
            tasks,
            projMap,
            false,
            null,
            colWidth,
            new CategorySectionPanel.SectionCallbacks(c -> {}, t -> {}, t -> {}, t -> {})));
    root.add(stack, BorderLayout.NORTH);
    return root;
  }

  private static JPanel buildFrameChromeCanvas(
      ChecklistService svc, Category cat, List<Task> tasks, Map<String, Project> projMap, int width)
      throws IOException {
    JPanel root = new JPanel(new BorderLayout());
    root.setBackground(ThemeManager.canvasBackground());
    var undoBtn = new javax.swing.JButton("Undo");
    var syncBtn = new javax.swing.JButton("Sync");
    var statusLabel = new javax.swing.JLabel("Local-only");
    var progressBar = new javax.swing.JProgressBar();
    var header =
        MainFrameChrome.buildHeader(
            null,
            Path.of("."),
            svc,
            new MainFrameChrome.ToolbarWidgets(undoBtn, syncBtn, statusLabel),
            new MainFrameChrome.ToolbarCallbacks(
                () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {}));
    header.updateWidth(width);
    JPanel top = new JPanel(new BorderLayout());
    top.setOpaque(false);
    top.add(header.panel(), BorderLayout.NORTH);
    top.add(buildMockFilterBar(svc), BorderLayout.SOUTH);
    root.add(top, BorderLayout.NORTH);
    root.add(buildTaskCanvas(cat, tasks, projMap, width), BorderLayout.CENTER);
    root.add(
        MainFrameChrome.buildStatusBar(
            new javax.swing.JLabel("2 tasks"), syncBtn, statusLabel, progressBar),
        BorderLayout.SOUTH);
    return root;
  }

  private static JPanel buildMockFilterBar(ChecklistService svc) throws IOException {
    var projCombo =
        new javax.swing.JComboBox<
            com.gavel.checklist.desktop.ui.dialogs.DialogSupport.ComboChoice>();
    var catCombo =
        new javax.swing.JComboBox<
            com.gavel.checklist.desktop.ui.dialogs.DialogSupport.ComboChoice>();
    TaskFilterHelper.populateFilterDropdowns(
        projCombo, catCombo, svc.listProjects(), svc.listCategories());
    return TaskFilterHelper.buildFilterBar(
        new TaskFilterHelper.FilterWidgets(
            projCombo,
            catCombo,
            new javax.swing.JCheckBox("Upcoming (7d)"),
            new javax.swing.JButton("Complete"),
            new javax.swing.JButton("Edit"),
            new javax.swing.JButton("Delete")),
        new TaskFilterHelper.FilterCallbacks(() -> {}, () -> {}, () -> {}, () -> {}));
  }

  private static JPanel buildRecurringCanvas(
      Category cat, List<RecurringTask> schedules, Map<String, Project> projMap) {
    JPanel root = new JPanel(new BorderLayout());
    root.setBackground(ThemeManager.canvasBackground());
    JPanel stack = new JPanel();
    stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
    stack.setOpaque(false);
    stack.add(
        new RecurringSectionPanel(
            cat,
            schedules,
            projMap,
            false,
            null,
            new RecurringSectionPanel.Callbacks(c -> {}, r -> {})));
    root.add(stack, BorderLayout.NORTH);
    return root;
  }

  private static void renderSectionMockup(JPanel panel, int width, int height, String fileName)
      throws IOException {
    panel.setSize(new Dimension(width, height));
    layoutRecursively(panel);
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g2 = image.createGraphics();
    try {
      g2.setColor(ThemeManager.canvasBackground());
      g2.fillRect(0, 0, width, height);
      panel.paint(g2);
    } finally {
      g2.dispose();
    }
    Path dir = resolveMockupDir();
    Files.createDirectories(dir);
    Path out = dir.resolve(fileName);
    assertTrue(ImageIO.write(image, "png", out.toFile()));
    assertTrue(Files.size(out) > 100);
  }

  private static void layoutRecursively(Component c) {
    c.doLayout();
    if (c instanceof Container container) {
      for (Component child : container.getComponents()) {
        layoutRecursively(child);
      }
    }
  }

  private static Path resolveMockupDir() {
    Path cwd = Paths.get("").toAbsolutePath().normalize();
    Path nested = cwd.resolve("desktop-app");
    if (Files.isDirectory(nested)) {
      return nested.resolve("build").resolve("mockups");
    }
    return cwd.resolve("build").resolve("mockups");
  }
}
