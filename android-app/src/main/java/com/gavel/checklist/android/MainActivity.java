/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.CheckBox;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.gavel.checklist.R;
import com.gavel.checklist.android.app.AndroidPreferences;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.android.sync.AndroidSyncController;
import com.gavel.checklist.android.sync.SyncStatusListener;
import com.gavel.checklist.android.ui.ChecklistSectionAdapter;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.android.ui.dialogs.DialogUiSupport;
import com.gavel.checklist.android.ui.dialogs.TaskEditorDialog;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.TaskFilter;
import com.google.android.material.appbar.MaterialToolbar;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Primary Android screen mirroring Desktop filters, Category cards, pills, and sync controls. */
@SuppressWarnings("deprecation")
public final class MainActivity extends AppCompatActivity implements SyncStatusListener {

  private static final String STATE_EXPORT_PAYLOAD = "pending_export_payload";
  private static final String STATE_DIALOG_DRAFT = "active_dialog_draft";

  private ChecklistService service;
  private AndroidPreferences preferences;
  private AndroidSyncController syncController;
  private ChecklistSectionAdapter adapter;

  private Spinner projectSpinner;
  private Spinner categorySpinner;
  private CheckBox upcomingCheck;
  private RecyclerView recyclerView;
  private View emptyStateView;
  private TextView summaryView;
  private TextView syncStatusView;
  private View syncDotView;
  private boolean updatingFilters;
  private boolean suppressStartSyncOnce;
  private String lastSelectedProjectFilter = "";
  private String lastSelectedCategoryFilter = "";
  private String pendingExportPayload;
  private boolean skipNextStartRefresh;
  private Menu toolbarMenu;

  private final ActivityResultLauncher<Intent> signInLauncher =
      registerForActivityResult(
          new ActivityResultContracts.StartActivityForResult(), this::handleGoogleSignInResult);

  private final ActivityResultLauncher<String> exportCsvLauncher =
      registerForActivityResult(
          new ActivityResultContracts.CreateDocument("text/csv"), this::writeExportUri);

  private final ActivityResultLauncher<String> exportJsonLauncher =
      registerForActivityResult(
          new ActivityResultContracts.CreateDocument("application/json"), this::writeExportUri);

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_main);
    if (savedInstanceState != null) {
      this.pendingExportPayload = savedInstanceState.getString(STATE_EXPORT_PAYLOAD);
      this.suppressStartSyncOnce = true;
    }
    ChecklistApp app = ChecklistApp.from(this);
    this.service = app.service();
    this.preferences = app.preferences();
    this.syncController = app.syncController();

    bindViews();
    setupRecycler();
    setupListeners();
    refreshAll();
    this.skipNextStartRefresh = true;
    if (savedInstanceState != null) {
      dialogRouter().restoreDraft(savedInstanceState.getBundle(STATE_DIALOG_DRAFT));
    }
  }

  @Override
  protected void onStart() {
    super.onStart();
    if (skipNextStartRefresh) {
      skipNextStartRefresh = false;
    } else {
      refreshAll();
    }
    if (syncController != null) {
      syncController.setListener(this);
      boolean syncIfColdStart = !suppressStartSyncOnce;
      suppressStartSyncOnce = false;
      syncController.onActivityStart(true, syncIfColdStart);
      dialogRouter().deliverPendingShareJoinOutcome(this::refreshAll);
    }
  }

  @Override
  protected void onStop() {
    if (syncController != null) {
      syncController.onActivityStop();
      syncController.setListener(null);
    }
    super.onStop();
  }

  @Override
  protected void onSaveInstanceState(@NonNull Bundle outState) {
    super.onSaveInstanceState(outState);
    if (pendingExportPayload != null) {
      outState.putString(STATE_EXPORT_PAYLOAD, pendingExportPayload);
    }
    Bundle dialogDraft = DialogUiSupport.captureTopDraft(this);
    if (dialogDraft != null) {
      outState.putBundle(STATE_DIALOG_DRAFT, dialogDraft);
    }
  }

  @Override
  protected void onDestroy() {
    DialogUiSupport.dismissAll(this);
    if (syncController != null) {
      syncController.setListener(null);
    }
    super.onDestroy();
  }

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.main_menu, menu);
    this.toolbarMenu = menu;
    MainActivityDialogRouter.updateToolbarMenuState(toolbarMenu, service, syncController);
    return true;
  }

  @Override
  public boolean onOptionsItemSelected(@NonNull MenuItem item) {
    if (dialogRouter().handleMenuItem(item.getItemId())) {
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  @Override
  public void onSyncStatusChanged(SyncBannerState state, String message) {
    syncStatusView.setText(message);
    if (syncDotView.getBackground() instanceof GradientDrawable dot) {
      dot.setColor(ContextCompat.getColor(this, MainActivityDialogRouter.syncDotColorRes(state)));
    }
    MainActivityDialogRouter.updateToolbarMenuState(toolbarMenu, service, syncController);
  }

  @Override
  public void onDataUpdated() {
    refreshAll();
  }

  @Override
  public void onShareJoinOutcomeReady() {
    if (DialogUiSupport.isContextAlive(this)) {
      dialogRouter().deliverPendingShareJoinOutcome(this::refreshAll);
    }
  }

  private void bindViews() {
    MaterialToolbar toolbar = findViewById(R.id.toolbar_main);
    setSupportActionBar(toolbar);
    androidx.appcompat.app.ActionBar actionBar = getSupportActionBar();
    if (actionBar != null) {
      actionBar.setDisplayShowTitleEnabled(false);
    }
    projectSpinner = findViewById(R.id.spinner_project_filter);
    categorySpinner = findViewById(R.id.spinner_category_filter);
    upcomingCheck = findViewById(R.id.check_upcoming_only);
    recyclerView = findViewById(R.id.recycler_tasks);
    emptyStateView = findViewById(R.id.empty_state_container);
    summaryView = findViewById(R.id.text_task_summary);
    syncStatusView = findViewById(R.id.text_sync_status);
    syncDotView = findViewById(R.id.view_sync_dot);
  }

  private void setupRecycler() {
    recyclerView.setLayoutManager(new LinearLayoutManager(this));
    adapter =
        new ChecklistSectionAdapter(
            new ChecklistSectionAdapter.RowCallbacks(
                this::toggleCategoryCollapse,
                this::completeTaskDirect,
                task -> TaskEditorDialog.show(this, service, task, this::onLocalEdit),
                this::confirmDeleteTask));
    recyclerView.setAdapter(adapter);
  }

  private void setupListeners() {
    AdapterView.OnItemSelectedListener filterListener =
        new AdapterView.OnItemSelectedListener() {
          @Override
          public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
            if (updatingFilters) {
              return;
            }
            String nextProj = nonNullFilter(DialogUiSupport.selectedChoiceId(projectSpinner));
            String nextCat = nonNullFilter(DialogUiSupport.selectedChoiceId(categorySpinner));
            if (!Objects.equals(nextProj, lastSelectedProjectFilter)
                || !Objects.equals(nextCat, lastSelectedCategoryFilter)) {
              refreshTasksOnly();
            }
          }

          @Override
          public void onNothingSelected(AdapterView<?> parent) {}
        };
    projectSpinner.setOnItemSelectedListener(filterListener);
    categorySpinner.setOnItemSelectedListener(filterListener);
    upcomingCheck.setOnCheckedChangeListener(
        (ignored, checked) -> {
          if (!updatingFilters) {
            refreshTasksOnly();
          }
        });
    findViewById(R.id.fab_new_task).setOnClickListener(ignored -> openNewTaskDialog());
    findViewById(R.id.button_empty_create).setOnClickListener(ignored -> openNewTaskDialog());
  }

  private void openNewTaskDialog() {
    String p = lastSelectedProjectFilter;
    String c = lastSelectedCategoryFilter;
    TaskEditorDialog.showForNew(
        this,
        service,
        p == null || p.isBlank() ? null : p,
        c == null || c.isBlank() ? null : c,
        this::onLocalEdit);
  }

  public void refreshAll() {
    try {
      List<Project> projects = service.listProjects();
      List<Category> categories = service.listCategories();
      populateFilterSpinners(projects, categories);
      refreshWithMetadata(projects, categories);
    } catch (IOException ex) {
      DialogUiSupport.showError(this, "Failed to load checklist data", ex);
    }
  }

  private void refreshTasksOnly() {
    try {
      refreshWithMetadata(service.listProjects(), service.listCategories());
    } catch (IOException ex) {
      DialogUiSupport.showError(this, "Failed to filter tasks", ex);
    }
  }

  private void refreshWithMetadata(List<Project> projects, List<Category> categories)
      throws IOException {
    lastSelectedProjectFilter = nonNullFilter(DialogUiSupport.selectedChoiceId(projectSpinner));
    lastSelectedCategoryFilter = nonNullFilter(DialogUiSupport.selectedChoiceId(categorySpinner));
    TaskFilter filter =
        new TaskFilter(
            lastSelectedProjectFilter.isBlank() ? null : lastSelectedProjectFilter,
            lastSelectedCategoryFilter.isBlank() ? null : lastSelectedCategoryFilter,
            upcomingCheck.isChecked());
    List<Task> tasks = service.listTasksFiltered(filter);
    Map<String, Project> projectMap = UiFormatters.mapProjectsById(projects);
    adapter.submitData(tasks, categories, projectMap, preferences.collapsedCategoryIds());
    boolean empty = adapter.getItemCount() == 0;
    recyclerView.setVisibility(empty ? View.GONE : View.VISIBLE);
    emptyStateView.setVisibility(empty ? View.VISIBLE : View.GONE);
    summaryView.setText(
        getResources().getQuantityString(R.plurals.task_count, tasks.size(), tasks.size()));
    MainActivityDialogRouter.updateToolbarMenuState(toolbarMenu, service, syncController);
  }

  private void populateFilterSpinners(List<Project> projects, List<Category> categories) {
    updatingFilters = true;
    try {
      MainActivityDialogRouter.populateFilterSpinners(
          this, projectSpinner, categorySpinner, projects, categories);
    } finally {
      updatingFilters = false;
    }
  }

  private void toggleCategoryCollapse(Category category) {
    preferences.toggleCategoryCollapsed(category.id());
    refreshAll();
  }

  private void completeTaskDirect(Task task) {
    try {
      service.completeTask(task.id());
      onLocalEdit();
    } catch (IllegalArgumentException | IOException ex) {
      DialogUiSupport.showError(this, "Failed to complete task", ex);
      refreshAll();
    }
  }

  private void confirmDeleteTask(Task task) {
    DialogUiSupport.confirmDelete(
        this,
        "Delete Task",
        "Delete task '" + task.title() + "' without logging completion?",
        () -> {
          try {
            service.deleteTask(task.id());
            onLocalEdit();
          } catch (IllegalArgumentException | IOException ex) {
            DialogUiSupport.showError(this, "Failed to delete task", ex);
            refreshAll();
          }
        });
  }

  private void performUndo() {
    if (service.canUndo()) {
      try {
        service.undoLastCompletion();
        onLocalEdit();
      } catch (IOException | IllegalStateException ex) {
        DialogUiSupport.showError(this, "Cannot undo last completion", ex);
      }
    }
  }

  private void onLocalEdit() {
    refreshAll();
    syncController.scheduleDebouncedSync();
  }

  void requestSafExport(String fileName, String mimeType, String payload) {
    this.pendingExportPayload = payload;
    this.suppressStartSyncOnce = true;
    if ("application/json".equals(mimeType)) {
      exportJsonLauncher.launch(fileName);
    } else {
      exportCsvLauncher.launch(fileName);
    }
  }

  void writeExportUri(Uri uri) {
    String payload = pendingExportPayload;
    pendingExportPayload = null;
    MainActivityDialogRouter.writeExportUri(this, uri, payload);
  }

  private void launchGoogleSignIn() {
    this.suppressStartSyncOnce = true;
    MainActivityDialogRouter.launchGoogleSignIn(
        this, syncController, signInLauncher, () -> this.suppressStartSyncOnce = false);
  }

  private void handleGoogleSignInResult(ActivityResult result) {
    this.suppressStartSyncOnce = false;
    MainActivityDialogRouter.handleGoogleSignInResult(this, syncController, result);
  }

  private MainActivityDialogRouter dialogRouter() {
    var callbacks =
        new MainActivityDialogRouter.Callbacks(
            this::onLocalEdit, this::performUndo, this::launchGoogleSignIn, this::requestSafExport);
    return new MainActivityDialogRouter(this, service, preferences, syncController, callbacks);
  }

  private static String nonNullFilter(String value) {
    return value == null ? "" : value;
  }
}
