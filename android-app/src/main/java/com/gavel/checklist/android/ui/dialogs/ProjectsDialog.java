/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.Context;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;
import com.gavel.checklist.android.sync.AndroidSyncController;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.sync.ShareProjectResult;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.util.List;

/** Dialog managing Projects (list, add, rename, share, join, leave, guarded delete). */
public final class ProjectsDialog {

  private ProjectsDialog() {}

  public static void show(Context context, ChecklistService service, Runnable onDataChanged) {
    show(context, service, null, onDataChanged);
  }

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
    String[] names = new String[projects.size()];
    for (int i = 0; i < projects.size(); i++) {
      Project p = projects.get(i);
      names[i] = p.isShared() ? p.name() + " [Shared]" : p.name();
    }
    MaterialAlertDialogBuilder builder =
        new MaterialAlertDialogBuilder(context)
            .setTitle("Projects")
            .setItems(
                names,
                (ignored, index) ->
                    showProjectActions(
                        context, service, syncController, projects.get(index), onDataChanged))
            .setPositiveButton("Close", null)
            .setNeutralButton(
                "+ New Project",
                (ignored, w) -> showEditor(context, service, syncController, null, onDataChanged));
    if (syncController != null) {
      builder.setNegativeButton(
          "Join Shared",
          (ignored, w) -> showJoinPrompt(context, service, syncController, onDataChanged));
    }
    builder.show();
  }

  private static void showProjectActions(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      Project project,
      Runnable onDataChanged) {
    String[] options =
        project.isShared()
            ? new String[] {"Rename Project", "Share / Invite", "Leave Shared Project"}
            : new String[] {"Rename Project", "Share Project", "Delete Project"};
    new MaterialAlertDialogBuilder(context)
        .setTitle(project.isShared() ? project.name() + " [Shared]" : project.name())
        .setItems(
            options,
            (ignored, which) -> {
              if (which == 0) {
                showEditor(context, service, syncController, project, onDataChanged);
              } else if (which == 1) {
                showSharePrompt(context, service, syncController, project, onDataChanged);
              } else if (project.isShared()) {
                confirmLeave(context, service, syncController, project, onDataChanged);
              } else {
                confirmDelete(context, service, syncController, project, onDataChanged);
              }
            })
        .setNegativeButton(
            "Back", (ignored, w) -> show(context, service, syncController, onDataChanged))
        .show();
  }

  private static void confirmDelete(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      Project project,
      Runnable onDataChanged) {
    DialogUiSupport.confirmDelete(
        context,
        "Delete Project",
        "Delete project '" + project.name() + "'?",
        () -> {
          try {
            service.deleteProject(project.id());
            onDataChanged.run();
            show(context, service, syncController, onDataChanged);
          } catch (IllegalArgumentException | IllegalStateException | IOException ex) {
            DialogUiSupport.showError(context, "Cannot delete project", ex);
          }
        });
  }

  private static void confirmLeave(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      Project project,
      Runnable onDataChanged) {
    new MaterialAlertDialogBuilder(context)
        .setTitle("Leave Shared Project")
        .setMessage(
            "Leave '"
                + project.name()
                + "'? Your local copy will be removed, while the owner's Drive folder stays intact.")
        .setNegativeButton(
            "Cancel", (ignored, w) -> show(context, service, syncController, onDataChanged))
        .setPositiveButton(
            "Leave",
            (ignored, w) -> {
              try {
                service.leaveSharedProject(project.id());
                onDataChanged.run();
                show(context, service, syncController, onDataChanged);
              } catch (IllegalArgumentException | IllegalStateException | IOException ex) {
                DialogUiSupport.showError(context, "Cannot leave shared project", ex);
              }
            })
        .show();
  }

  private static void showSharePrompt(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      Project project,
      Runnable onDataChanged) {
    if (syncController == null) {
      DialogUiSupport.showError(context, "Sync controller unavailable", null);
      return;
    }
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText emailField =
        DialogUiSupport.singleLineInput(context, "Optional collaborator email", "");
    emailField.setInputType(
        InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
    DialogUiSupport.addLabeledField(
        context, form, "Collaborator Google Email (optional)", emailField);
    new MaterialAlertDialogBuilder(context)
        .setTitle("Share '" + project.name() + "'")
        .setView(form)
        .setNegativeButton(
            "Cancel", (ignored, w) -> show(context, service, syncController, onDataChanged))
        .setPositiveButton(
            "Share",
            (ignored, w) -> {
              Toast.makeText(context, "Sharing project...", Toast.LENGTH_SHORT).show();
              syncController.shareProject(
                  project.id(),
                  emailField.getText().toString().trim(),
                  result ->
                      showShareResult(context, service, syncController, result, onDataChanged),
                  err ->
                      DialogUiSupport.showError(context, "Could not share project: " + err, null));
            })
        .show();
  }

  private static void showShareResult(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      ShareProjectResult result,
      Runnable onDataChanged) {
    onDataChanged.run();
    String msg = "Folder ID: " + result.folderId() + "\n\nShare Link:\n" + result.shareUrl();
    new MaterialAlertDialogBuilder(context)
        .setTitle("Shared: " + result.project().name())
        .setMessage(msg)
        .setPositiveButton(
            "Done", (ignored, w) -> show(context, service, syncController, onDataChanged))
        .setNeutralButton(
            "Copy Link",
            (ignored, w) -> DialogUiSupport.copyText(context, "Share Link", result.shareUrl()))
        .setNegativeButton(
            "Copy ID",
            (ignored, w) -> DialogUiSupport.copyText(context, "Folder ID", result.folderId()))
        .show();
  }

  private static void showJoinPrompt(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      Runnable onDataChanged) {
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText input =
        DialogUiSupport.singleLineInput(context, "https://drive.google.com/drive/folders/...", "");
    DialogUiSupport.addLabeledField(context, form, "Shared Drive Folder Link or ID", input);
    new MaterialAlertDialogBuilder(context)
        .setTitle("Join Shared Project")
        .setView(form)
        .setNegativeButton(
            "Cancel", (ignored, w) -> show(context, service, syncController, onDataChanged))
        .setPositiveButton(
            "Join",
            (ignored, w) -> {
              Toast.makeText(context, "Joining shared project...", Toast.LENGTH_SHORT).show();
              syncController.joinSharedProject(
                  input.getText().toString().trim(),
                  joined -> {
                    onDataChanged.run();
                    Toast.makeText(context, "Joined '" + joined.name() + "'", Toast.LENGTH_SHORT)
                        .show();
                    show(context, service, syncController, onDataChanged);
                  },
                  err ->
                      DialogUiSupport.showError(
                          context, "Could not join shared project: " + err, null));
            })
        .show();
  }

  private static void showEditor(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      Project existing,
      Runnable onDataChanged) {
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText input =
        DialogUiSupport.singleLineInput(
            context, "Project name", existing == null ? "" : existing.name());
    DialogUiSupport.addLabeledField(context, form, "Project Name", input);
    new MaterialAlertDialogBuilder(context)
        .setTitle(existing == null ? "New Project" : "Rename Project")
        .setView(form)
        .setNegativeButton(
            "Cancel", (ignored, w) -> show(context, service, syncController, onDataChanged))
        .setPositiveButton(
            "Save",
            (ignored, w) -> {
              try {
                if (existing == null) {
                  service.createProject(input.getText().toString());
                } else {
                  service.renameProject(existing.id(), input.getText().toString());
                }
                onDataChanged.run();
                show(context, service, syncController, onDataChanged);
              } catch (IllegalArgumentException | IOException ex) {
                DialogUiSupport.showError(context, "Could not save project", ex);
              }
            })
        .show();
  }
}
