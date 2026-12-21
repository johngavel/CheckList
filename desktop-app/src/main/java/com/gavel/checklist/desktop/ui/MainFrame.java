/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui;

import com.gavel.checklist.core.BuildInfo;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.TaskFilter;
import com.gavel.checklist.desktop.app.DesktopSettings;
import com.gavel.checklist.desktop.app.DesktopSettingsStore;
import com.gavel.checklist.desktop.app.SingleInstanceLock;
import com.gavel.checklist.desktop.sync.DesktopOAuthTokenProvider;
import com.gavel.checklist.desktop.sync.DesktopSyncController;
import com.gavel.checklist.desktop.sync.SyncStatusListener;
import com.gavel.checklist.desktop.theme.ThemeManager;
import com.gavel.checklist.desktop.theme.VectorIcons;
import com.gavel.checklist.desktop.ui.dialogs.DialogSupport;
import com.gavel.checklist.desktop.ui.dialogs.SettingsDialog;
import com.gavel.checklist.desktop.ui.dialogs.TaskDialog;
import java.awt.BorderLayout;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.WindowConstants;

/** Primary Swing window displaying responsive category cards and management controls. */
public final class MainFrame extends JFrame implements SyncStatusListener {

  private static final Logger LOGGER = Logger.getLogger(MainFrame.class.getName());
  private static final int CANVAS_PAD = 12;

  private final Path dataDir;
  private final ChecklistService service;
  private final DesktopSyncController syncController;
  private final DesktopSettingsStore settingsStore;
  private final SingleInstanceLock instanceLock;
  private DesktopSettings settings;

  private final JButton undoButton = new JButton("Undo");
  private final JButton syncButton = new JButton("Sync");
  private final JLabel syncStatusLabel = new JLabel("Local-only");
  private final JLabel summaryLabel = new JLabel("0 tasks");
  private final JButton completeButton = new JButton("Complete");
  private final JButton editButton = new JButton("Edit");
  private final JButton deleteButton = new JButton("Delete");
  private final JComboBox<DialogSupport.ComboChoice> projectFilter = new JComboBox<>();
  private final JComboBox<DialogSupport.ComboChoice> categoryFilter = new JComboBox<>();
  private final JCheckBox upcomingCheck = new JCheckBox("Upcoming (7d)");
  private final WrapLayout.ViewportTrackingPanel sectionsContainer =
      new WrapLayout.ViewportTrackingPanel();
  private final List<CategorySectionPanel> sectionPanels = new ArrayList<>();

  private MainFrameChrome.ResponsiveHeader header;
  private JPanel statusBar;
  private Map<String, Task> visibleTasksById = Map.of();
  private String selectedTaskId;
  private boolean updatingFilters;

  /** Creates and wires the main window and starts background sync/midnight timers. */
  public MainFrame(
      Path dataDir,
      ChecklistService service,
      com.gavel.checklist.core.storage.LocalRepository repository,
      DesktopSettings initialSettings,
      SingleInstanceLock instanceLock) {
    super(BuildInfo.APP_NAME + " v" + BuildInfo.getVersion());
    this.dataDir = dataDir;
    this.service = service;
    this.settings = initialSettings;
    this.instanceLock = instanceLock;
    DesktopOAuthTokenProvider tokenProvider = new DesktopOAuthTokenProvider(dataDir);
    this.syncController = new DesktopSyncController(repository, service, tokenProvider, this);
    this.settingsStore = new DesktopSettingsStore(dataDir);

    configureWindow();
    buildLayout();
    registerShortcuts();
    refreshAll();
    header.updateWidth(getWidth());
    syncController.start();
  }

  @Override
  public void onSyncStatusChanged(SyncBannerState state, String message) {
    syncStatusLabel.setText(message);
    syncStatusLabel.setIcon(VectorIcons.statusDot(MainFrameChrome.statusColor(state)));
    syncButton.setEnabled(state != SyncBannerState.SYNCING && syncController.isSyncEnabled());
  }

  @Override
  public void onDataUpdated() {
    refreshAll();
  }

  private void configureWindow() {
    setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    MainFrameChrome.applyWindowDefaults(this, settings);
    addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowClosing(WindowEvent event) {
            shutdownAndExit();
          }
        });
    addComponentListener(
        new ComponentAdapter() {
          @Override
          public void componentResized(ComponentEvent ignored) {
            if (header != null) {
              header.updateWidth(getWidth());
            }
          }
        });
  }

  private void buildLayout() {
    JPanel root = new JPanel(new BorderLayout());
    root.setBackground(ThemeManager.canvasBackground());
    root.add(buildTopHeader(), BorderLayout.NORTH);

    JScrollPane scrollPane = WrapLayout.createCanvasScrollPane(sectionsContainer, CANVAS_PAD);
    sectionsContainer.setBackground(ThemeManager.canvasBackground());
    scrollPane.getViewport().setBackground(ThemeManager.canvasBackground());
    Runnable clearSelection = () -> setSelectedTaskId(null);
    TaskRowSupport.installBackgroundClearListener(sectionsContainer, clearSelection);
    TaskRowSupport.installBackgroundClearListener(scrollPane.getViewport(), clearSelection);
    root.add(scrollPane, BorderLayout.CENTER);
    statusBar = MainFrameChrome.buildStatusBar(summaryLabel, syncButton, syncStatusLabel);
    root.add(statusBar, BorderLayout.SOUTH);
    setContentPane(root);
  }

  private JPanel buildTopHeader() {
    JPanel top = new JPanel(new BorderLayout());
    top.setOpaque(false);
    MainFrameChrome.ToolbarCallbacks callbacks =
        new MainFrameChrome.ToolbarCallbacks(
            this::openNewTaskDialog,
            this::performUndo,
            this::onLocalEdit,
            syncController::triggerSyncNow,
            () ->
                new SettingsDialog(this, dataDir, syncController, this::applyNewSettings)
                    .setVisible(true));
    MainFrameChrome.ToolbarWidgets widgets =
        new MainFrameChrome.ToolbarWidgets(undoButton, syncButton, syncStatusLabel);
    header = MainFrameChrome.buildHeader(this, dataDir, service, widgets, callbacks);
    top.add(header.panel(), BorderLayout.NORTH);
    top.add(buildFilterBar(), BorderLayout.SOUTH);
    return top;
  }

  private JPanel buildFilterBar() {
    return TaskFilterHelper.buildFilterBar(
        new TaskFilterHelper.FilterWidgets(
            projectFilter, categoryFilter, upcomingCheck, completeButton, editButton, deleteButton),
        new TaskFilterHelper.FilterCallbacks(
            this::onFilterChanged,
            this::completeSelectedTask,
            this::editSelectedTask,
            this::deleteSelectedTask));
  }

  private void registerShortcuts() {
    MainFrameChrome.registerShortcuts(
        getRootPane(),
        new MainFrameChrome.ShortcutCallbacks(
            this::openNewTaskDialog,
            this::performUndo,
            syncController::triggerSyncNow,
            this::editSelectedTask,
            this::deleteSelectedTask,
            () -> setSelectedTaskId(null)));
  }

  private void refreshAll() {
    try {
      List<Project> projects = service.listProjects();
      List<Category> categories = service.listCategories();
      populateFilterDropdowns(projects, categories);
      List<Task> tasks = service.listTasksFiltered(currentFilter());
      rebuildSections(tasks, projects, categories);
      summaryLabel.setText(tasks.size() + (tasks.size() == 1 ? " task" : " tasks"));
      updateActionButtons();
    } catch (IOException ex) {
      DialogSupport.showError(this, "Failed to load checklist data", ex);
    }
  }

  private void populateFilterDropdowns(List<Project> projects, List<Category> categories) {
    updatingFilters = true;
    try {
      TaskFilterHelper.populateFilterDropdowns(projectFilter, categoryFilter, projects, categories);
    } finally {
      updatingFilters = false;
    }
  }

  private void rebuildSections(
      List<Task> tasks, List<Project> projects, List<Category> categories) {
    sectionsContainer.removeAll();
    sectionPanels.clear();
    visibleTasksById = TaskFilterHelper.mapTasksById(tasks);
    if (selectedTaskId != null && !visibleTasksById.containsKey(selectedTaskId)) {
      selectedTaskId = null;
    }
    Map<String, Project> projectsById = TaskFilterHelper.mapProjectsById(projects);
    Map<String, List<Task>> grouped = TaskFilterHelper.groupTasksByCategory(tasks, categories);
    CategorySectionPanel.SectionCallbacks callbacks =
        new CategorySectionPanel.SectionCallbacks(
            this::toggleCategoryCollapse,
            this::selectTask,
            this::openEditTaskDialog,
            this::completeTaskDirect);
    for (Category category : categories) {
      List<Task> catTasks = grouped.getOrDefault(category.id(), List.of());
      if (catTasks.isEmpty()) {
        continue;
      }
      boolean collapsed = settings.collapsedCategoryIds().contains(category.id());
      CategorySectionPanel panel =
          new CategorySectionPanel(
              category, catTasks, projectsById, collapsed, selectedTaskId, callbacks);
      sectionPanels.add(panel);
      sectionsContainer.add(panel);
    }
    if (sectionPanels.isEmpty()) {
      sectionsContainer.add(MainFrameChrome.buildEmptyState(this::openNewTaskDialog));
    }
    sectionsContainer.revalidate();
    sectionsContainer.repaint();
  }

  private void toggleCategoryCollapse(Category category) {
    Set<String> next = new HashSet<>(settings.collapsedCategoryIds());
    if (!next.remove(category.id())) {
      next.add(category.id());
    }
    persistSettings(settings.darkMode(), next);
    refreshAll();
  }

  private void selectTask(Task task) {
    setSelectedTaskId(task.id().equals(selectedTaskId) ? null : task.id());
  }

  private void setSelectedTaskId(String taskId) {
    selectedTaskId = taskId;
    for (CategorySectionPanel panel : sectionPanels) {
      panel.updateSelection(selectedTaskId);
    }
    updateActionButtons();
  }

  private void openNewTaskDialog() {
    new TaskDialog(this, service, null, this::onLocalEdit).setVisible(true);
  }

  private void openEditTaskDialog(Task task) {
    setSelectedTaskId(task.id());
    new TaskDialog(this, service, task, this::onLocalEdit).setVisible(true);
  }

  private Task selectedTask() {
    return selectedTaskId == null ? null : visibleTasksById.get(selectedTaskId);
  }

  private void editSelectedTask() {
    Task selected = selectedTask();
    if (selected != null) {
      openEditTaskDialog(selected);
    }
  }

  private void completeSelectedTask() {
    Task selected = selectedTask();
    if (selected != null) {
      completeTaskDirect(selected);
    }
  }

  private void completeTaskDirect(Task task) {
    try {
      service.completeTask(task.id());
      onLocalEdit();
    } catch (IOException ex) {
      DialogSupport.showError(this, "Failed to complete task", ex);
    }
  }

  private void deleteSelectedTask() {
    Task selected = selectedTask();
    if (selected == null) {
      return;
    }
    int confirm =
        JOptionPane.showConfirmDialog(
            this,
            "Delete task '" + selected.title() + "' without logging completion?",
            "Confirm Delete",
            JOptionPane.YES_NO_OPTION);
    if (confirm != JOptionPane.YES_OPTION) {
      return;
    }
    try {
      service.deleteTask(selected.id());
      onLocalEdit();
    } catch (IOException ex) {
      DialogSupport.showError(this, "Failed to delete task", ex);
    }
  }

  private void performUndo() {
    if (!service.canUndo()) {
      return;
    }
    try {
      service.undoLastCompletion();
      onLocalEdit();
    } catch (IOException | IllegalStateException ex) {
      DialogSupport.showError(this, "Cannot undo last completion", ex);
    }
  }

  private void onFilterChanged() {
    if (!updatingFilters) {
      refreshAll();
    }
  }

  private void onLocalEdit() {
    refreshAll();
    syncController.scheduleDebouncedSync();
  }

  private void applyNewSettings(boolean darkMode) {
    persistSettings(darkMode, settings.collapsedCategoryIds());
    ThemeManager.applyTheme(darkMode);
    TaskRowSupport.applyContainerTheme(getContentPane(), sectionsContainer, statusBar);
    if (header != null) {
      header.applyThemeBackground();
    }
    refreshAll();
  }

  private void updateActionButtons() {
    boolean hasSelection = selectedTask() != null;
    completeButton.setEnabled(hasSelection);
    editButton.setEnabled(hasSelection);
    deleteButton.setEnabled(hasSelection);
    undoButton.setEnabled(service.canUndo());
    syncButton.setEnabled(syncController.isSyncEnabled());
  }

  private TaskFilter currentFilter() {
    return new TaskFilter(
        TaskFilterHelper.selectedFilterId(projectFilter),
        TaskFilterHelper.selectedFilterId(categoryFilter),
        upcomingCheck.isSelected());
  }

  private void persistSettings(boolean darkMode, Set<String> collapsedIds) {
    settings = new DesktopSettings(darkMode, getWidth(), getHeight(), getX(), getY(), collapsedIds);
    try {
      settingsStore.save(settings);
    } catch (IOException ex) {
      LOGGER.log(Level.WARNING, "Failed to save desktop settings", ex);
    }
  }

  private void shutdownAndExit() {
    persistSettings(settings.darkMode(), settings.collapsedCategoryIds());
    syncController.shutdown();
    instanceLock.close();
    dispose();
  }
}
