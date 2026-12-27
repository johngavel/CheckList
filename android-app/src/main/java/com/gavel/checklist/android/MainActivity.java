/*
 * Copyright (c) 2026 John J. Gavel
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
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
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
import com.gavel.checklist.android.sync.AndroidOAuthTokenProvider;
import com.gavel.checklist.android.sync.AndroidSyncController;
import com.gavel.checklist.android.sync.SyncStatusListener;
import com.gavel.checklist.android.ui.ChecklistSectionAdapter;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.android.ui.dialogs.CategoriesDialog;
import com.gavel.checklist.android.ui.dialogs.CompletedLogDialog;
import com.gavel.checklist.android.ui.dialogs.DialogUiSupport;
import com.gavel.checklist.android.ui.dialogs.HelpAboutDialog;
import com.gavel.checklist.android.ui.dialogs.NotesDialog;
import com.gavel.checklist.android.ui.dialogs.ProjectsDialog;
import com.gavel.checklist.android.ui.dialogs.RecurringTasksDialog;
import com.gavel.checklist.android.ui.dialogs.SettingsDialog;
import com.gavel.checklist.android.ui.dialogs.TaskEditorDialog;
import com.gavel.checklist.android.ui.dialogs.TemplatesDialog;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.TaskFilter;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.common.api.CommonStatusCodes;
import com.google.android.material.appbar.MaterialToolbar;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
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
    if (savedInstanceState != null) {
      restoreDialogDraft(savedInstanceState.getBundle(STATE_DIALOG_DRAFT));
    }
  }

  @Override
  protected void onStart() {
    super.onStart();
    if (syncController != null) {
      syncController.setListener(this);
      boolean syncIfEnabled = !suppressStartSyncOnce;
      suppressStartSyncOnce = false;
      syncController.onForegroundStart(syncIfEnabled);
      deliverPendingShareJoinOutcome();
    }
  }

  @Override
  protected void onStop() {
    if (syncController != null) {
      syncController.onForegroundStop();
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
    updateToolbarMenuState();
    return true;
  }

  @Override
  public boolean onOptionsItemSelected(@NonNull MenuItem item) {
    int id = item.getItemId();
    if (id == R.id.menu_undo) {
      performUndo();
      return true;
    } else if (id == R.id.menu_sync) {
      syncController.triggerSyncNow();
      return true;
    } else if (id == R.id.menu_notes) {
      NotesDialog.show(this, service, this::onLocalEdit);
      return true;
    } else if (id == R.id.menu_templates) {
      TemplatesDialog.show(this, service, this::onLocalEdit);
      return true;
    } else if (id == R.id.menu_recurring) {
      RecurringTasksDialog.show(this, service, this::onLocalEdit);
      return true;
    } else if (id == R.id.menu_projects) {
      ProjectsDialog.show(this, service, syncController, this::onLocalEdit);
      return true;
    } else if (id == R.id.menu_categories) {
      CategoriesDialog.show(this, service, this::onLocalEdit);
      return true;
    } else if (id == R.id.menu_completed_log) {
      CompletedLogDialog.show(this, service, this::requestSafExport);
      return true;
    } else if (id == R.id.menu_settings) {
      SettingsDialog.show(
          this,
          preferences,
          ChecklistApp.from(this).tokenProvider(),
          syncController,
          this::launchGoogleSignIn);
      return true;
    } else if (id == R.id.menu_about) {
      HelpAboutDialog.show(this, ChecklistApp.from(this).dataDir());
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  @Override
  public void onSyncStatusChanged(SyncBannerState state, String message) {
    syncStatusView.setText(message);
    int colorRes =
        switch (state) {
          case SYNCED -> R.color.sync_green;
          case SYNCING -> R.color.accent;
          case OFFLINE, AUTH_REQUIRED, SCHEMA_UPGRADE_REQUIRED -> R.color.sync_amber;
          case LOCAL_ONLY -> R.color.sync_gray;
        };
    if (syncDotView.getBackground() instanceof GradientDrawable dot) {
      dot.setColor(ContextCompat.getColor(this, colorRes));
    }
    updateToolbarMenuState();
  }

  @Override
  public void onDataUpdated() {
    refreshAll();
  }

  @Override
  public void onShareJoinOutcomeReady() {
    if (DialogUiSupport.isContextAlive(this)) {
      deliverPendingShareJoinOutcome();
    }
  }

  private void bindViews() {
    MaterialToolbar toolbar = findViewById(R.id.toolbar_main);
    setSupportActionBar(toolbar);
    if (getSupportActionBar() != null) {
      getSupportActionBar().setDisplayShowTitleEnabled(false);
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
    findViewById(R.id.fab_new_task)
        .setOnClickListener(
            ignored -> TaskEditorDialog.show(this, service, null, this::onLocalEdit));
    findViewById(R.id.button_empty_create)
        .setOnClickListener(
            ignored -> TaskEditorDialog.show(this, service, null, this::onLocalEdit));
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
            emptyToNull(lastSelectedProjectFilter),
            emptyToNull(lastSelectedCategoryFilter),
            upcomingCheck.isChecked());
    List<Task> tasks = service.listTasksFiltered(filter);
    Map<String, Project> projectMap = UiFormatters.mapProjectsById(projects);
    adapter.submitData(tasks, categories, projectMap, preferences.collapsedCategoryIds());
    boolean empty = adapter.getItemCount() == 0;
    recyclerView.setVisibility(empty ? View.GONE : View.VISIBLE);
    emptyStateView.setVisibility(empty ? View.VISIBLE : View.GONE);
    summaryView.setText(
        getResources().getQuantityString(R.plurals.task_count, tasks.size(), tasks.size()));
    updateToolbarMenuState();
  }

  private void populateFilterSpinners(List<Project> projects, List<Category> categories) {
    updatingFilters = true;
    try {
      String prevProj = DialogUiSupport.selectedChoiceId(projectSpinner);
      String prevCat = DialogUiSupport.selectedChoiceId(categorySpinner);

      List<UiFormatters.ComboChoice> projChoices = new ArrayList<>();
      projChoices.add(new UiFormatters.ComboChoice("", "All Projects"));
      for (Project p : projects) {
        String label = p.isShared() ? p.name() + " [Shared]" : p.name();
        projChoices.add(new UiFormatters.ComboChoice(p.id(), label));
      }
      bindChoices(projectSpinner, projChoices, prevProj);

      List<UiFormatters.ComboChoice> catChoices = new ArrayList<>();
      catChoices.add(new UiFormatters.ComboChoice("", "All Categories"));
      for (Category c : categories) {
        catChoices.add(new UiFormatters.ComboChoice(c.id(), c.name()));
      }
      bindChoices(categorySpinner, catChoices, prevCat);
    } finally {
      updatingFilters = false;
    }
  }

  private void bindChoices(Spinner spinner, List<UiFormatters.ComboChoice> choices, String prevId) {
    ArrayAdapter<UiFormatters.ComboChoice> arr =
        new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, choices);
    arr.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    spinner.setAdapter(arr);
    if (prevId != null) {
      for (int i = 0; i < choices.size(); i++) {
        if (prevId.equals(choices.get(i).id())) {
          spinner.setSelection(i);
          break;
        }
      }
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
    if (!service.canUndo()) {
      return;
    }
    try {
      service.undoLastCompletion();
      onLocalEdit();
    } catch (IOException | IllegalStateException ex) {
      DialogUiSupport.showError(this, "Cannot undo last completion", ex);
    }
  }

  private void onLocalEdit() {
    refreshAll();
    syncController.scheduleDebouncedSync();
  }

  private void updateToolbarMenuState() {
    if (toolbarMenu == null || service == null) {
      return;
    }
    MenuItem undo = toolbarMenu.findItem(R.id.menu_undo);
    if (undo != null) {
      undo.setEnabled(service.canUndo());
    }
    MenuItem sync = toolbarMenu.findItem(R.id.menu_sync);
    if (sync != null && syncController != null) {
      sync.setEnabled(syncController.isSyncEnabled() && !syncController.isSyncInFlight());
    }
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
    if (uri == null || payload == null) {
      return;
    }
    try (OutputStream out = getContentResolver().openOutputStream(uri)) {
      if (out != null) {
        out.write(payload.getBytes(StandardCharsets.UTF_8));
        Toast.makeText(this, "Export saved", Toast.LENGTH_SHORT).show();
      }
    } catch (IOException ex) {
      DialogUiSupport.showError(this, "Failed to export log", ex);
    }
  }

  private void launchGoogleSignIn() {
    this.suppressStartSyncOnce = true;
    var signInClient = AndroidOAuthTokenProvider.buildSignInClient(this);
    if (syncController != null && syncController.isSyncEnabled()) {
      signInClient
          .signOut()
          .addOnCompleteListener(
              ignored -> {
                if (DialogUiSupport.isContextAlive(this)) {
                  signInLauncher.launch(signInClient.getSignInIntent());
                } else {
                  this.suppressStartSyncOnce = false;
                }
              });
      return;
    }
    signInLauncher.launch(signInClient.getSignInIntent());
  }

  private void handleGoogleSignInResult(ActivityResult result) {
    this.suppressStartSyncOnce = false;
    Intent data = result.getData();
    if (result.getResultCode() == RESULT_CANCELED || data == null) {
      return;
    }
    try {
      GoogleSignInAccount account =
          GoogleSignIn.getSignedInAccountFromIntent(data).getResult(ApiException.class);
      ChecklistApp.from(this).tokenProvider().recordConnectedAccount(account);
      syncController.enableDriveSync();
    } catch (ApiException ex) {
      int code = ex.getStatusCode();
      if (code == GoogleSignInStatusCodes.SIGN_IN_CANCELLED || code == CommonStatusCodes.CANCELED) {
        return;
      }
      DialogUiSupport.showError(this, "Google Sign-In failed (" + code + ")", ex);
    }
  }

  private void deliverPendingShareJoinOutcome() {
    var outcome = syncController.consumePendingShareJoinOutcome();
    if (outcome == null) {
      return;
    }
    DialogUiSupport.dismissAll(this);
    if (outcome.errorMessage() != null) {
      DialogUiSupport.showError(
          this,
          (outcome.isShare() ? "Could not share project: " : "Could not join shared project: ")
              + outcome.errorMessage(),
          null);
      return;
    }
    if (outcome.isShare() && outcome.shareResult() != null) {
      ProjectsDialog.showShareResult(
          this, service, syncController, outcome.shareResult(), this::onLocalEdit);
    } else if (!outcome.isShare() && outcome.joinedProject() != null) {
      refreshAll();
      Toast.makeText(this, "Joined '" + outcome.joinedProject().name() + "'", Toast.LENGTH_SHORT)
          .show();
      ProjectsDialog.show(this, service, syncController, this::onLocalEdit);
    }
  }

  private void restoreDialogDraft(Bundle draft) {
    if (draft == null) {
      return;
    }
    String kind = draft.getString("kind", "");
    switch (kind) {
      case "task_editor" -> TaskEditorDialog.showFromDraft(this, service, draft, this::onLocalEdit);
      case "projects" ->
          ProjectsDialog.showFromDraft(this, service, syncController, draft, this::onLocalEdit);
      case "notes" -> NotesDialog.showFromDraft(this, service, draft, this::onLocalEdit);
      case "categories" -> CategoriesDialog.showFromDraft(this, service, draft, this::onLocalEdit);
      case "recurring" ->
          RecurringTasksDialog.showFromDraft(this, service, draft, this::onLocalEdit);
      case "templates" -> TemplatesDialog.showFromDraft(this, service, draft, this::onLocalEdit);
      case "settings" ->
          SettingsDialog.show(
              this,
              preferences,
              ChecklistApp.from(this).tokenProvider(),
              syncController,
              this::launchGoogleSignIn);
      case "completed_log" -> CompletedLogDialog.show(this, service, this::requestSafExport);
      case "help_about" -> HelpAboutDialog.show(this, ChecklistApp.from(this).dataDir());
      default -> {
        // Ignore unknown draft keys.
      }
    }
  }

  private static String nonNullFilter(String value) {
    return value == null ? "" : value;
  }

  private static String emptyToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }
}
