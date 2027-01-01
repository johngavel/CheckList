/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.Context;
import android.content.DialogInterface;
import android.os.Bundle;
import androidx.appcompat.app.AlertDialog;
import com.gavel.checklist.android.sync.AndroidSyncController;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.SeedData;
import com.gavel.checklist.core.sync.ShareProjectResult;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.util.List;

/** Dialog managing Projects (create, rename, delete, share, join shared, leave shared). */
public final class ProjectsDialog {

  private ProjectsDialog() {}

  public static void show(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      Runnable onDataChanged) {
    List<Project> projects;
    try {
      projects = service.listProjects();
    } catch (IOException ex) {
      DialogUiSupport.showError(context, "Failed to load projects", ex);
      return;
    }
    ProjectsDialogSupport.DialogContext ctx =
        new ProjectsDialogSupport.DialogContext(context, service, syncController, onDataChanged);
    String[] rows = new String[projects.size()];
    for (int i = 0; i < projects.size(); i++) {
      Project p = projects.get(i);
      rows[i] = p.isShared() ? p.name() + " [Shared]" : p.name();
    }
    AlertDialog dialog =
        DialogUiSupport.showManaged(
            context,
            new MaterialAlertDialogBuilder(context)
                .setTitle("Projects")
                .setItems(rows, (ignored, idx) -> showProjectActions(ctx, projects.get(idx)))
                .setPositiveButton("Close", null)
                .setNeutralButton(
                    "+ New Project",
                    (ignored, w) -> ProjectsDialogSupport.showEditorWithDraft(ctx, null, ""))
                .setNegativeButton(
                    "Join Shared",
                    (ignored, w) -> ProjectsDialogSupport.showJoinWithInitial(ctx, "")),
            null,
            () -> DialogUiSupport.kindBundle("projects"));
    if (dialog != null) {
      dialog
          .getButton(DialogInterface.BUTTON_NEGATIVE)
          .setEnabled(syncController != null && syncController.isSyncEnabled());
    }
  }

  public static void showShareResult(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      ShareProjectResult result,
      Runnable onDataChanged) {
    String msg = "Folder ID: " + result.folderId() + "\n\nShare Link:\n" + result.shareUrl();
    AlertDialog dialog =
        DialogUiSupport.showManaged(
            context,
            new MaterialAlertDialogBuilder(context)
                .setTitle("Shared: " + result.project().name())
                .setMessage(msg)
                .setPositiveButton(
                    "Done", (ignored, w) -> show(context, service, syncController, onDataChanged))
                .setNeutralButton("Copy Link", null)
                .setNegativeButton("Copy ID", null),
            () -> show(context, service, syncController, onDataChanged),
            () -> DialogUiSupport.kindBundle("projects"));
    if (dialog == null) {
      return;
    }
    dialog
        .getButton(DialogInterface.BUTTON_NEUTRAL)
        .setOnClickListener(
            ignored -> DialogUiSupport.copyText(context, "Share Link", result.shareUrl()));
    dialog
        .getButton(DialogInterface.BUTTON_NEGATIVE)
        .setOnClickListener(
            ignored -> DialogUiSupport.copyText(context, "Folder ID", result.folderId()));
  }

  public static void showFromDraft(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      Bundle draft,
      Runnable onDataChanged) {
    ProjectsDialogSupport.DialogContext ctx =
        new ProjectsDialogSupport.DialogContext(context, service, syncController, onDataChanged);
    if (draft != null && restoreSubDialogFromDraft(ctx, draft)) {
      return;
    }
    show(context, service, syncController, onDataChanged);
  }

  private static boolean restoreSubDialogFromDraft(
      ProjectsDialogSupport.DialogContext ctx, Bundle draft) {
    if (draft.containsKey("shareProjectId")) {
      Project target = findProjectSafe(ctx.service(), draft.getString("shareProjectId"));
      if (target != null) {
        ProjectsDialogSupport.showSharePromptWithInitial(
            ctx, target, draft.getString("shareEmail", ""));
        return true;
      }
    }
    if (draft.containsKey("joinInput")) {
      ProjectsDialogSupport.showJoinWithInitial(ctx, draft.getString("joinInput", ""));
      return true;
    }
    if (draft.containsKey("projName")) {
      Project existing = findProjectSafe(ctx.service(), draft.getString("projId"));
      ProjectsDialogSupport.showEditorWithDraft(ctx, existing, draft.getString("projName", ""));
      return true;
    }
    return false;
  }

  private static Project findProjectSafe(ChecklistService service, String id) {
    if (id == null) {
      return null;
    }
    try {
      return service.listProjects().stream()
          .filter(p -> p.id().equals(id))
          .findFirst()
          .orElse(null);
    } catch (IOException ignored) {
      return null;
    }
  }

  static String[] actionOptionsFor(Project project) {
    if (project.isShared()) {
      return new String[] {"Rename Project", "Share / Invite", "Leave Shared Project"};
    }
    if (SeedData.GENERAL_PROJECT_ID.equals(project.id())) {
      return new String[] {"Rename Project", "Delete Project"};
    }
    return new String[] {"Rename Project", "Share Project", "Delete Project"};
  }

  private static void showProjectActions(ProjectsDialogSupport.DialogContext ctx, Project project) {
    String[] options = actionOptionsFor(project);
    boolean isGeneral = SeedData.GENERAL_PROJECT_ID.equals(project.id());
    DialogUiSupport.showManaged(
        ctx.context(),
        new MaterialAlertDialogBuilder(ctx.context())
            .setTitle(project.isShared() ? project.name() + " [Shared]" : project.name())
            .setItems(
                options, (ignored, which) -> dispatchProjectAction(ctx, project, isGeneral, which))
            .setNegativeButton("Back", (ignored, w) -> ctx.reopenList()),
        ctx::reopenList,
        () -> DialogUiSupport.kindBundle("projects"));
  }

  private static void dispatchProjectAction(
      ProjectsDialogSupport.DialogContext ctx, Project project, boolean isGeneral, int which) {
    if (which == 0) {
      ProjectsDialogSupport.showEditorWithDraft(ctx, project, project.name());
    } else if (isGeneral) {
      ProjectsDialogSupport.confirmDelete(ctx, project);
    } else if (which == 1) {
      ProjectsDialogSupport.showSharePromptWithInitial(ctx, project, "");
    } else if (project.isShared()) {
      ProjectsDialogSupport.confirmLeave(ctx, project);
    } else {
      ProjectsDialogSupport.confirmDelete(ctx, project);
    }
  }
}
