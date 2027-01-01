/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.screens;

import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.gavel.checklist.R;
import com.gavel.checklist.android.sync.SyncStatusListener;
import com.gavel.checklist.android.ui.dialogs.DialogUiSupport;
import com.gavel.checklist.android.ui.dialogs.ProjectsDialogSupport;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.sync.ShareProjectResult;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.util.List;

/** Full-screen Projects screen with [Shared] badges, Share/Join/Leave, and live sync outcomes. */
public final class ProjectsActivity extends BaseScreenActivity implements SyncStatusListener {

  private ProjectsCardAdapter adapter;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    initScreenServices(R.layout.activity_list_screen, getString(R.string.action_projects));
    setupRecycler();
    findViewById(R.id.fab_screen_add).setOnClickListener(ignored -> openEditor(null));
    findViewById(R.id.button_empty_create).setOnClickListener(ignored -> openEditor(null));
    refreshContent();
    restoreDraftIfAny(savedDialogDraft(savedInstanceState));
  }

  @Override
  protected void onStart() {
    super.onStart();
    if (syncController() != null) {
      syncController().setListener(this);
      deliverPendingOutcome();
    }
    refreshContent();
  }

  @Override
  protected void onStop() {
    if (syncController() != null) {
      syncController().setListener(null);
    }
    super.onStop();
  }

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.menu_projects, menu);
    MenuItem join = menu.findItem(R.id.menu_join_shared);
    if (join != null) {
      join.setEnabled(syncController() != null && syncController().isSyncEnabled());
    }
    return true;
  }

  @Override
  public boolean onOptionsItemSelected(@NonNull MenuItem item) {
    if (item.getItemId() == R.id.menu_join_shared) {
      ProjectsDialogSupport.showJoinWithInitial(dialogCtx(), "");
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  private void setupRecycler() {
    RecyclerView recycler = findViewById(R.id.recycler_screen_items);
    recycler.setLayoutManager(new LinearLayoutManager(this));
    this.adapter =
        new ProjectsCardAdapter(
            new ProjectsCardAdapter.Callbacks() {
              @Override
              public void onRename(Project project) {
                openEditor(project);
              }

              @Override
              public void onShare(Project project) {
                ProjectsDialogSupport.showSharePromptWithInitial(dialogCtx(), project, "");
              }

              @Override
              public void onLeave(Project project) {
                ProjectsDialogSupport.confirmLeave(dialogCtx(), project);
              }

              @Override
              public void onDelete(Project project) {
                ProjectsDialogSupport.confirmDelete(dialogCtx(), project);
              }
            });
    recycler.setAdapter(adapter);
  }

  @Override
  protected void refreshContent() {
    try {
      List<Project> projects = service().listProjects();
      adapter.submitData(projects);
      String summary = projects.size() == 1 ? "1 project" : projects.size() + " projects";
      updateEmptyAndSummary(projects.isEmpty(), R.string.projects_empty_title, 0, summary);
      invalidateOptionsMenu();
    } catch (IOException ex) {
      DialogUiSupport.showError(this, "Failed to load projects", ex);
    }
  }

  private void openEditor(Project existing) {
    ProjectsDialogSupport.showEditorWithDraft(
        dialogCtx(), existing, existing == null ? "" : existing.name());
  }

  private ProjectsDialogSupport.DialogContext dialogCtx() {
    return ProjectsDialogSupport.DialogContext.standalone(
        this, service(), syncController(), this::onLocalEdit);
  }

  private void restoreDraftIfAny(Bundle draft) {
    if (draft == null) {
      return;
    }
    if (draft.containsKey("shareProjectId")) {
      Project target = findProjectSafe(draft.getString("shareProjectId"));
      if (target != null) {
        ProjectsDialogSupport.showSharePromptWithInitial(
            dialogCtx(), target, draft.getString("shareEmail", ""));
      }
    } else if (draft.containsKey("joinInput")) {
      ProjectsDialogSupport.showJoinWithInitial(dialogCtx(), draft.getString("joinInput", ""));
    } else if (draft.containsKey("projName")) {
      Project existing = findProjectSafe(draft.getString("projId"));
      ProjectsDialogSupport.showEditorWithDraft(
          dialogCtx(), existing, draft.getString("projName", ""));
    }
  }

  private Project findProjectSafe(String id) {
    if (id == null) {
      return null;
    }
    try {
      return service().listProjects().stream()
          .filter(p -> p.id().equals(id))
          .findFirst()
          .orElse(null);
    } catch (IOException ignored) {
      return null;
    }
  }

  @Override
  public void onSyncStatusChanged(SyncBannerState state, String message) {
    invalidateOptionsMenu();
  }

  @Override
  public void onDataUpdated() {
    refreshContent();
  }

  @Override
  public void onShareJoinOutcomeReady() {
    if (DialogUiSupport.isContextAlive(this)) {
      deliverPendingOutcome();
    }
  }

  private void deliverPendingOutcome() {
    if (syncController() == null) {
      return;
    }
    var outcome = syncController().consumePendingShareJoinOutcome();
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
      showShareResultDialog(outcome.shareResult());
    } else if (!outcome.isShare() && outcome.joinedProject() != null) {
      refreshContent();
      Toast.makeText(this, "Joined '" + outcome.joinedProject().name() + "'", Toast.LENGTH_SHORT)
          .show();
    }
  }

  private void showShareResultDialog(ShareProjectResult result) {
    String msg = "Folder ID: " + result.folderId() + "\n\nShare Link:\n" + result.shareUrl();
    AlertDialog dialog =
        DialogUiSupport.showManaged(
            this,
            new MaterialAlertDialogBuilder(this)
                .setTitle("Shared: " + result.project().name())
                .setMessage(msg)
                .setPositiveButton("Done", null)
                .setNeutralButton("Copy Link", null)
                .setNegativeButton("Copy ID", null),
            null,
            () -> DialogUiSupport.kindBundle("projects"));
    if (dialog == null) {
      return;
    }
    dialog
        .getButton(AlertDialog.BUTTON_NEUTRAL)
        .setOnClickListener(
            ignored -> DialogUiSupport.copyText(this, "Share Link", result.shareUrl()));
    dialog
        .getButton(AlertDialog.BUTTON_NEGATIVE)
        .setOnClickListener(
            ignored -> DialogUiSupport.copyText(this, "Folder ID", result.folderId()));
  }
}
