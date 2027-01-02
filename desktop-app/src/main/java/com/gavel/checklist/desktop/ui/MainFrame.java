/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui;

import com.gavel.checklist.core.BuildInfo;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.TaskFilter;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.desktop.app.DesktopSettings;
import com.gavel.checklist.desktop.app.DesktopSettingsStore;
import com.gavel.checklist.desktop.app.SingleInstanceLock;
import com.gavel.checklist.desktop.sync.DesktopOAuthTokenProvider;
import com.gavel.checklist.desktop.sync.DesktopSyncController;
import com.gavel.checklist.desktop.sync.SyncStatusListener;
import com.gavel.checklist.desktop.theme.ThemeManager;
import com.gavel.checklist.desktop.ui.dialogs.DialogSupport;
import com.gavel.checklist.desktop.ui.dialogs.ProjectsDialog;
import com.gavel.checklist.desktop.ui.dialogs.RecurringTasksDialog;
import com.gavel.checklist.desktop.ui.dialogs.SettingsDialog;
import com.gavel.checklist.desktop.ui.dialogs.TaskDialog;
import java.awt.BorderLayout;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

/** Primary Swing window displaying responsive category cards and management controls. */
public final class MainFrame extends JFrame implements SyncStatusListener {

  private static final int CANVAS_PAD = 12;

  private final Path dataDir;
  private final ChecklistService service;
  private final DesktopSyncController syncController;
  private final DesktopSettingsStore settingsStore;
  private final SingleInstanceLock instanceLock;
  private DesktopSettings settings;

  private final JButton undoButton = new JButton("Undo");
  private final JButton syncButton = new JButton("Sync");
  private final JProgressBar syncProgressBar = new JProgressBar();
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
  private JPanel topHeader;
  private JPanel statusBar;
  private JScrollPane canvasScrollPane;
  private SyncBannerState currentSyncState = SyncBannerState.LOCAL_ONLY;
  private Map<String, Task> visibleTasksById = Map.of();
  private String selectedTaskId;
  private int lastProjectColWidth = TaskRowSupport.PROJECT_COL_WIDTH_WIDE;
  private boolean updatingFilters;
  private boolean exiting;

  /** Creates and wires the main window and starts background sync/midnight timers. */
  public MainFrame(
      Path dataDir,
      ChecklistService service,
      LocalRepository repository,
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
    currentSyncState = state;
    MainFrameChrome.applySyncBanner(
        syncProgressBar,
        new MainFrameChrome.ToolbarWidgets(undoButton, syncButton, syncStatusLabel),
        state,
        message,
        syncController.isSyncEnabled());
  }

  @Override
  public void onDataUpdated() {
    refreshAll();
  }

  private void configureWindow() {
    MainFrameChrome.configureWindow(
        this,
        settings,
        this::shutdownAndExit,
        () -> {
          header.updateWidth(getWidth());
          topHeader.revalidate();
          if (TaskRowSupport.projectColWidthFor(getWidth()) != lastProjectColWidth) {
            refreshBoard(false, canvasScrollPane.getVerticalScrollBar().getValue());
          }
        });
  }

  private void buildLayout() {
    JPanel root = new JPanel(new BorderLayout());
    root.setBackground(ThemeManager.canvasBackground());
    topHeader = buildTopHeader();
    root.add(topHeader, BorderLayout.NORTH);

    canvasScrollPane =
        WrapLayout.createBoardScrollPane(
            sectionsContainer, CANVAS_PAD, () -> setSelectedTaskId(null));
    root.add(canvasScrollPane, BorderLayout.CENTER);
    statusBar =
        MainFrameChrome.buildStatusBar(summaryLabel, syncButton, syncStatusLabel, syncProgressBar);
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
            this::openRecurringDialog,
            () ->
                new ProjectsDialog(this, service, syncController, this::onLocalEdit)
                    .setVisible(true),
            () ->
                new SettingsDialog(this, dataDir, syncController, this::applyNewSettings)
                    .setVisible(true));
    MainFrameChrome.ToolbarWidgets widgets =
        new MainFrameChrome.ToolbarWidgets(undoButton, syncButton, syncStatusLabel);
    header = MainFrameChrome.buildHeader(this, dataDir, service, widgets, callbacks);
    top.add(header.panel(), BorderLayout.NORTH);
    top.add(
        TaskFilterHelper.buildFilterBar(
            new TaskFilterHelper.FilterWidgets(
                projectFilter,
                categoryFilter,
                upcomingCheck,
                completeButton,
                editButton,
                deleteButton),
            filterCallbacks()),
        BorderLayout.SOUTH);
    return top;
  }

  private TaskFilterHelper.FilterCallbacks filterCallbacks() {
    return new TaskFilterHelper.FilterCallbacks(
        () -> {
          if (!updatingFilters) {
            refreshAll();
          }
        },
        () -> {
          Task t = selectedTask();
          if (t != null) {
            runTaskMutation("Failed to complete task", () -> service.completeTask(t.id()));
          }
        },
        this::editSelectedTask,
        this::deleteSelectedTask);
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

  private void editSelectedTask() {
    Task t = selectedTask();
    if (t != null) {
      openEditTaskDialog(t);
    }
  }

  private void refreshAll() {
    refreshBoard(true, -1);
  }

  private void refreshBoard(boolean rebuildFilters, int restoreScrollY) {
    try {
      List<Project> projects = service.listProjects();
      List<Category> categories = service.listCategories();
      if (rebuildFilters) {
        updatingFilters = true;
        try {
          TaskFilterHelper.populateFilterDropdowns(
              projectFilter, categoryFilter, projects, categories);
        } finally {
          updatingFilters = false;
        }
      }
      TaskFilter filter =
          new TaskFilter(
              TaskFilterHelper.selectedFilterId(projectFilter),
              TaskFilterHelper.selectedFilterId(categoryFilter),
              upcomingCheck.isSelected());
      List<Task> tasks = service.listTasksFiltered(filter);
      rebuildSections(tasks, projects, categories);
      summaryLabel.setText(tasks.size() + (tasks.size() == 1 ? " task" : " tasks"));
      updateActionButtons();
      if (restoreScrollY >= 0) {
        SwingUtilities.invokeLater(
            () -> canvasScrollPane.getVerticalScrollBar().setValue(restoreScrollY));
      }
    } catch (IOException ex) {
      DialogSupport.showError(this, "Failed to load checklist data", ex);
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
    CategorySectionPanel.SectionCallbacks callbacks =
        new CategorySectionPanel.SectionCallbacks(
            cat -> toggleCategoryCollapse(cat.id()),
            this::selectTask,
            this::openEditTaskDialog,
            task ->
                runTaskMutation("Failed to complete task", () -> service.completeTask(task.id())));
    int projectColWidth = TaskRowSupport.projectColWidthFor(getWidth());
    this.lastProjectColWidth = projectColWidth;
    for (TaskFilterHelper.CategoryGroup group :
        TaskFilterHelper.buildCategoryGroups(tasks, categories)) {
      boolean collapsed = settings.collapsedCategoryIds().contains(group.category().id());
      CategorySectionPanel panel =
          new CategorySectionPanel(
              group.category(),
              group.tasks(),
              projectsById,
              collapsed,
              selectedTaskId,
              projectColWidth,
              callbacks);
      sectionPanels.add(panel);
      sectionsContainer.add(panel);
    }
    if (sectionPanels.isEmpty()) {
      sectionsContainer.add(TaskRowSupport.buildEmptyState(this::openNewTaskDialog));
    }
    sectionsContainer.revalidate();
    sectionsContainer.repaint();
  }

  private void toggleCategoryCollapse(String categoryId) {
    Set<String> next = new HashSet<>(settings.collapsedCategoryIds());
    if (!next.remove(categoryId)) {
      next.add(categoryId);
    }
    persistSettings(settings.darkMode(), next);
    refreshBoard(false, canvasScrollPane.getVerticalScrollBar().getValue());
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
    var defaults =
        new TaskDialog.TaskDefaults(
            TaskFilterHelper.selectedFilterId(projectFilter),
            TaskFilterHelper.selectedFilterId(categoryFilter));
    new TaskDialog(this, service, null, defaults, this::onLocalEdit).setVisible(true);
  }

  private void openEditTaskDialog(Task task) {
    setSelectedTaskId(task.id());
    new TaskDialog(this, service, task, this::onLocalEdit).setVisible(true);
  }

  private Task selectedTask() {
    return selectedTaskId == null ? null : visibleTasksById.get(selectedTaskId);
  }

  private void openRecurringDialog() {
    new RecurringTasksDialog(
            this,
            service,
            this::onLocalEdit,
            settings.collapsedCategoryIds(),
            this::toggleCategoryCollapse)
        .setVisible(true);
  }

  private void deleteSelectedTask() {
    Task selected = selectedTask();
    if (selected != null && DialogSupport.confirmDelete(this, "task '" + selected.title() + "'")) {
      runTaskMutation("Failed to delete task", () -> service.deleteTask(selected.id()));
    }
  }

  private void performUndo() {
    if (service.canUndo()) {
      runTaskMutation("Cannot undo last completion", service::undoLastCompletion);
    }
  }

  private void runTaskMutation(String errorTitle, TaskRowSupport.ThrowingIoAction action) {
    TaskRowSupport.runIoAction(this, errorTitle, action, this::onLocalEdit, this::refreshAll);
  }

  private void onLocalEdit() {
    refreshAll();
    syncController.scheduleDebouncedSync();
  }

  private void applyNewSettings(boolean darkMode) {
    persistSettings(darkMode, settings.collapsedCategoryIds());
    TaskRowSupport.applyWindowTheme(
        darkMode,
        new TaskRowSupport.ThemeTargets(
            getContentPane(), sectionsContainer, statusBar, summaryLabel, header));
    refreshAll();
  }

  private void updateActionButtons() {
    boolean hasSelection = selectedTask() != null;
    completeButton.setEnabled(hasSelection);
    editButton.setEnabled(hasSelection);
    deleteButton.setEnabled(hasSelection);
    undoButton.setEnabled(service.canUndo());
    syncButton.setEnabled(
        currentSyncState != SyncBannerState.SYNCING && syncController.isSyncEnabled());
  }

  private void persistSettings(boolean darkMode, Set<String> collapsedIds) {
    settings = new DesktopSettings(darkMode, getWidth(), getHeight(), getX(), getY(), collapsedIds);
    TaskRowSupport.saveSettingsQuietly(settingsStore, settings);
  }

  private void shutdownAndExit() {
    if (exiting) {
      return;
    }
    exiting = true;
    persistSettings(settings.darkMode(), settings.collapsedCategoryIds());
    TaskRowSupport.shutdownWindowAsync(this, syncController, instanceLock);
  }
}
