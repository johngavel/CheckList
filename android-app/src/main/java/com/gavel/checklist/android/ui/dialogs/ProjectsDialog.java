/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.Context;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import com.gavel.checklist.android.sync.AndroidSyncController;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.SeedData;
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
    DialogUiSupport.showManaged(
        context, builder, null, () -> DialogUiSupport.kindBundle("projects"));
  }

  public static void showShareResult(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      ShareProjectResult result,
      Runnable onDataChanged) {
    onDataChanged.run();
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
    if (draft != null && draft.containsKey("shareProjectId")) {
      String shareProjId = draft.getString("shareProjectId");
      try {
        Project target =
            service.listProjects().stream()
                .filter(p -> p.id().equals(shareProjId))
                .findFirst()
                .orElse(null);
        if (target != null) {
          showSharePromptWithInitial(
              context,
              service,
              syncController,
              target,
              draft.getString("shareEmail", ""),
              onDataChanged);
          return;
        }
      } catch (IOException ignored) {
        // Fallback to list.
      }
    }
    if (draft != null && draft.containsKey("joinInput")) {
      showJoinWithInitial(
          context, service, syncController, draft.getString("joinInput", ""), onDataChanged);
      return;
    }
    if (draft != null && draft.containsKey("projName")) {
      String projId = draft.getString("projId");
      Project existing = null;
      if (projId != null) {
        try {
          existing =
              service.listProjects().stream()
                  .filter(p -> p.id().equals(projId))
                  .findFirst()
                  .orElse(null);
        } catch (IOException ignored) {
          existing = null;
        }
      }
      showEditorWithDraft(
          context,
          service,
          syncController,
          existing,
          draft.getString("projName", ""),
          onDataChanged);
      return;
    }
    show(context, service, syncController, onDataChanged);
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

  private static void showProjectActions(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      Project project,
      Runnable onDataChanged) {
    String[] options = actionOptionsFor(project);
    boolean isGeneral = SeedData.GENERAL_PROJECT_ID.equals(project.id());
    DialogUiSupport.showManaged(
        context,
        new MaterialAlertDialogBuilder(context)
            .setTitle(project.isShared() ? project.name() + " [Shared]" : project.name())
            .setItems(
                options,
                (ignored, which) -> {
                  if (which == 0) {
                    showEditor(context, service, syncController, project, onDataChanged);
                  } else if (isGeneral) {
                    confirmDelete(context, service, syncController, project, onDataChanged);
                  } else if (which == 1) {
                    showSharePrompt(context, service, syncController, project, onDataChanged);
                  } else if (project.isShared()) {
                    confirmLeave(context, service, syncController, project, onDataChanged);
                  } else {
                    confirmDelete(context, service, syncController, project, onDataChanged);
                  }
                })
            .setNegativeButton(
                "Back", (ignored, w) -> show(context, service, syncController, onDataChanged)),
        () -> show(context, service, syncController, onDataChanged),
        () -> DialogUiSupport.kindBundle("projects"));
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
            DialogUiSupport.showError(
                context,
                "Cannot delete project",
                ex,
                () -> show(context, service, syncController, onDataChanged));
          }
        },
        () -> show(context, service, syncController, onDataChanged));
  }

  private static void confirmLeave(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      Project project,
      Runnable onDataChanged) {
    DialogUiSupport.showManaged(
        context,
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
                    DialogUiSupport.showError(
                        context,
                        "Cannot leave shared project",
                        ex,
                        () -> show(context, service, syncController, onDataChanged));
                  }
                }),
        () -> show(context, service, syncController, onDataChanged),
        () -> DialogUiSupport.kindBundle("projects"));
  }

  private static void showSharePrompt(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      Project project,
      Runnable onDataChanged) {
    showSharePromptWithInitial(context, service, syncController, project, "", onDataChanged);
  }

  private static void showSharePromptWithInitial(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      Project project,
      String initialEmail,
      Runnable onDataChanged) {
    if (syncController == null) {
      DialogUiSupport.showError(context, "Sync controller unavailable", null);
      return;
    }
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText emailField =
        DialogUiSupport.singleLineInput(context, "Optional collaborator email", initialEmail);
    emailField.setInputType(
        InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
    DialogUiSupport.addLabeledField(
        context, form, "Collaborator Google Email (optional)", emailField);
    AlertDialog dialog =
        DialogUiSupport.showManaged(
            context,
            new MaterialAlertDialogBuilder(context)
                .setTitle("Share '" + project.name() + "'")
                .setView(DialogUiSupport.wrapInScroll(context, form))
                .setNegativeButton(
                    "Cancel", (ignored, w) -> show(context, service, syncController, onDataChanged))
                .setPositiveButton("Share", null),
            () -> show(context, service, syncController, onDataChanged),
            () -> {
              Bundle b = DialogUiSupport.kindBundle("projects");
              b.putString("shareProjectId", project.id());
              b.putString("shareEmail", emailField.getText().toString());
              return b;
            });
    if (dialog == null) {
      return;
    }
    Button shareBtn = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
    Button cancelBtn = dialog.getButton(DialogInterface.BUTTON_NEGATIVE);
    if (syncController.isShareOrJoinInFlight()) {
      setBusyState(dialog, shareBtn, cancelBtn, "Sharing...", true);
    }
    shareBtn.setOnClickListener(
        ignored -> {
          if (!syncController.isSyncEnabled()) {
            DialogUiSupport.showError(
                context, "Connect Google Drive in Settings before sharing.", null);
            return;
          }
          setBusyState(dialog, shareBtn, cancelBtn, "Sharing...", true);
          syncController.shareProject(
              project.id(),
              emailField.getText().toString().trim(),
              result -> {
                if (!DialogUiSupport.isContextAlive(context)) {
                  return;
                }
                syncController.clearPendingShareJoinOutcome();
                if (dialog.isShowing()) {
                  dialog.dismiss();
                }
                showShareResult(context, service, syncController, result, onDataChanged);
              },
              err -> {
                if (!DialogUiSupport.isContextAlive(context)) {
                  return;
                }
                syncController.clearPendingShareJoinOutcome();
                setBusyState(dialog, shareBtn, cancelBtn, "Share", false);
                DialogUiSupport.showError(context, "Could not share project: " + err, null);
              });
        });
  }

  private static void showJoinPrompt(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      Runnable onDataChanged) {
    showJoinWithInitial(context, service, syncController, "", onDataChanged);
  }

  private static void showJoinWithInitial(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      String initialLinkOrId,
      Runnable onDataChanged) {
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText input =
        DialogUiSupport.singleLineInput(
            context, "https://drive.google.com/drive/folders/...", initialLinkOrId);
    DialogUiSupport.addLabeledField(context, form, "Shared Drive Folder Link or ID", input);
    AlertDialog dialog =
        DialogUiSupport.showManaged(
            context,
            new MaterialAlertDialogBuilder(context)
                .setTitle("Join Shared Project")
                .setView(DialogUiSupport.wrapInScroll(context, form))
                .setNegativeButton(
                    "Cancel", (ignored, w) -> show(context, service, syncController, onDataChanged))
                .setPositiveButton("Join", null),
            () -> show(context, service, syncController, onDataChanged),
            () -> {
              Bundle b = DialogUiSupport.kindBundle("projects");
              b.putString("joinInput", input.getText().toString());
              return b;
            });
    if (dialog == null) {
      return;
    }
    Button joinBtn = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
    Button cancelBtn = dialog.getButton(DialogInterface.BUTTON_NEGATIVE);
    if (syncController.isShareOrJoinInFlight()) {
      setBusyState(dialog, joinBtn, cancelBtn, "Joining...", true);
    }
    joinBtn.setOnClickListener(
        ignored -> {
          if (!syncController.isSyncEnabled()) {
            DialogUiSupport.showError(
                context, "Connect Google Drive in Settings before joining a shared project.", null);
            return;
          }
          String linkOrId = input.getText().toString().trim();
          if (linkOrId.isEmpty()) {
            DialogUiSupport.showError(context, "Paste a shared Drive folder link or ID.", null);
            return;
          }
          setBusyState(dialog, joinBtn, cancelBtn, "Joining...", true);
          syncController.joinSharedProject(
              linkOrId,
              joined -> {
                if (!DialogUiSupport.isContextAlive(context)) {
                  return;
                }
                syncController.clearPendingShareJoinOutcome();
                if (dialog.isShowing()) {
                  dialog.dismiss();
                }
                onDataChanged.run();
                Toast.makeText(context, "Joined '" + joined.name() + "'", Toast.LENGTH_SHORT)
                    .show();
                show(context, service, syncController, onDataChanged);
              },
              err -> {
                if (!DialogUiSupport.isContextAlive(context)) {
                  return;
                }
                syncController.clearPendingShareJoinOutcome();
                setBusyState(dialog, joinBtn, cancelBtn, "Join", false);
                DialogUiSupport.showError(context, "Could not join shared project: " + err, null);
              });
        });
  }

  private static void setBusyState(
      AlertDialog dialog, Button actionBtn, Button cancelBtn, String label, boolean busy) {
    actionBtn.setText(label);
    actionBtn.setEnabled(!busy);
    if (cancelBtn != null) {
      cancelBtn.setEnabled(!busy);
    }
    dialog.setCancelable(!busy);
  }

  private static void showEditor(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      Project existing,
      Runnable onDataChanged) {
    showEditorWithDraft(
        context,
        service,
        syncController,
        existing,
        existing == null ? "" : existing.name(),
        onDataChanged);
  }

  private static void showEditorWithDraft(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      Project existing,
      String initialName,
      Runnable onDataChanged) {
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText input = DialogUiSupport.singleLineInput(context, "Project name", initialName);
    DialogUiSupport.addLabeledField(context, form, "Project Name", input);
    AlertDialog dialog =
        DialogUiSupport.showManaged(
            context,
            new MaterialAlertDialogBuilder(context)
                .setTitle(existing == null ? "New Project" : "Rename Project")
                .setView(DialogUiSupport.wrapInScroll(context, form))
                .setNegativeButton(
                    "Cancel", (ignored, w) -> show(context, service, syncController, onDataChanged))
                .setPositiveButton("Save", null),
            () -> show(context, service, syncController, onDataChanged),
            () -> {
              Bundle b = DialogUiSupport.kindBundle("projects");
              b.putString("projName", input.getText().toString());
              if (existing != null) {
                b.putString("projId", existing.id());
              }
              return b;
            });
    if (dialog == null) {
      return;
    }
    dialog
        .getButton(DialogInterface.BUTTON_POSITIVE)
        .setOnClickListener(
            ignored -> {
              try {
                if (existing == null) {
                  service.createProject(input.getText().toString());
                } else {
                  service.renameProject(existing.id(), input.getText().toString());
                }
                dialog.dismiss();
                onDataChanged.run();
                show(context, service, syncController, onDataChanged);
              } catch (IllegalArgumentException | IOException ex) {
                DialogUiSupport.showError(context, "Could not save project", ex);
              }
            });
  }
}
