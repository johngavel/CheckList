/*
 * Copyright (c) 2026-2027 John J. Gavel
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
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;

/** Share, join, delete, leave, and rename dialog helpers for ProjectsActivity. */
public final class ProjectsDialogSupport {

  private ProjectsDialogSupport() {}

  public record DialogContext(
      Context context,
      ChecklistService service,
      AndroidSyncController syncController,
      Runnable onDataChanged,
      boolean reopen) {
    DialogContext(
        Context context,
        ChecklistService service,
        AndroidSyncController syncController,
        Runnable onDataChanged) {
      this(context, service, syncController, onDataChanged, true);
    }

    public static DialogContext standalone(
        Context context,
        ChecklistService service,
        AndroidSyncController syncController,
        Runnable onDataChanged) {
      return new DialogContext(context, service, syncController, onDataChanged, false);
    }

    void reopenList() {
      // Full-screen ProjectsActivity refreshes via onDataChanged.
    }
  }

  public static void confirmDelete(DialogContext ctx, Project project) {
    DialogUiSupport.confirmDelete(
        ctx.context,
        "Delete Project",
        "Delete project '" + project.name() + "'?",
        () -> {
          try {
            ctx.service.deleteProject(project.id());
            ctx.onDataChanged.run();
            ctx.reopenList();
          } catch (IllegalArgumentException | IllegalStateException | IOException ex) {
            DialogUiSupport.showError(ctx.context, "Cannot delete project", ex, ctx::reopenList);
          }
        },
        ctx::reopenList);
  }

  private static final java.util.concurrent.atomic.AtomicBoolean LEAVE_IN_PROGRESS =
      new java.util.concurrent.atomic.AtomicBoolean(false);

  public static void confirmLeave(DialogContext ctx, Project project) {
    DialogUiSupport.showManaged(
        ctx.context,
        new MaterialAlertDialogBuilder(ctx.context)
            .setTitle("Leave Shared Project")
            .setMessage(
                "Leave or unshare '"
                    + project.name()
                    + "'?\n\n• Unshare (Keep Private Copy): keeps your local items privately.\n"
                    + "• Leave & Remove Locally: removes this shared project from this device.")
            .setNegativeButton("Cancel", (ignored, w) -> ctx.reopenList())
            .setNeutralButton(
                "Leave & Remove Locally", (ignored, w) -> executeLeave(ctx, project, false))
            .setPositiveButton(
                "Unshare (Keep Private Copy)", (ignored, w) -> executeLeave(ctx, project, true)),
        ctx::reopenList,
        () -> DialogUiSupport.kindBundle("projects"));
  }

  private static void executeLeave(DialogContext ctx, Project project, boolean keepPrivateCopy) {
    if (!LEAVE_IN_PROGRESS.compareAndSet(false, true)) {
      return;
    }
    if (ctx.syncController == null) {
      executeLocalLeave(ctx, project, keepPrivateCopy);
      return;
    }
    ctx.syncController.leaveSharedProject(
        project.id(),
        keepPrivateCopy,
        ownerNotified -> onRemoteLeaveSuccess(ctx, ownerNotified),
        err -> {
          LEAVE_IN_PROGRESS.set(false);
          if (DialogUiSupport.isContextAlive(ctx.context)) {
            DialogUiSupport.showError(
                ctx.context, "Cannot leave shared project: " + err, null, ctx::reopenList);
          }
        });
  }

  private static void onRemoteLeaveSuccess(DialogContext ctx, boolean ownerNotified) {
    LEAVE_IN_PROGRESS.set(false);
    if (!DialogUiSupport.isContextAlive(ctx.context)) {
      return;
    }
    if (!ownerNotified && ctx.syncController.isSyncEnabled()) {
      android.widget.Toast.makeText(
              ctx.context,
              "Saved locally; collaborators will update when online.",
              android.widget.Toast.LENGTH_SHORT)
          .show();
    }
    ctx.onDataChanged.run();
    ctx.reopenList();
  }

  private static void executeLocalLeave(
      DialogContext ctx, Project project, boolean keepPrivateCopy) {
    try {
      if (keepPrivateCopy) {
        ctx.service.unshareSharedProjectToPrivate(project.id());
      } else {
        ctx.service.leaveSharedProject(project.id());
      }
      ctx.onDataChanged.run();
      ctx.reopenList();
    } catch (IllegalArgumentException | IllegalStateException | IOException ex) {
      DialogUiSupport.showError(ctx.context, "Cannot leave shared project", ex, ctx::reopenList);
    } finally {
      LEAVE_IN_PROGRESS.set(false);
    }
  }

  public static void showSharePromptWithInitial(
      DialogContext ctx, Project project, String initialEmail) {
    if (ctx.syncController == null) {
      DialogUiSupport.showError(ctx.context, "Sync controller unavailable", null);
      return;
    }
    LinearLayout form = DialogUiSupport.makeFormContainer(ctx.context);
    EditText emailField =
        DialogUiSupport.singleLineInput(ctx.context, "Optional collaborator email", initialEmail);
    emailField.setInputType(
        InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
    DialogUiSupport.addLabeledField(
        ctx.context, form, "Collaborator Google Email (optional)", emailField);
    AlertDialog dialog =
        DialogUiSupport.showManaged(
            ctx.context,
            new MaterialAlertDialogBuilder(ctx.context)
                .setTitle("Share '" + project.name() + "'")
                .setView(DialogUiSupport.wrapInScroll(ctx.context, form))
                .setNegativeButton("Cancel", (ignored, w) -> ctx.reopenList())
                .setPositiveButton("Share", null),
            ctx::reopenList,
            () -> shareDraft(project, emailField));
    if (dialog != null) {
      wireShareAction(ctx, dialog, project, emailField);
    }
  }

  private static Bundle shareDraft(Project project, EditText emailField) {
    Bundle b = DialogUiSupport.kindBundle("projects");
    b.putString("shareProjectId", project.id());
    b.putString("shareEmail", emailField.getText().toString());
    return b;
  }

  private static void wireShareAction(
      DialogContext ctx, AlertDialog dialog, Project project, EditText emailField) {
    Button shareBtn = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
    Button cancelBtn = dialog.getButton(DialogInterface.BUTTON_NEGATIVE);
    BusyControls controls = new BusyControls(dialog, shareBtn, cancelBtn);
    if (ctx.syncController.isShareOrJoinInFlight()) {
      setBusyState(controls, "Sharing...", true);
    }
    shareBtn.setOnClickListener(
        ignored -> {
          if (!ctx.syncController.isSyncEnabled()) {
            DialogUiSupport.showError(
                ctx.context, "Connect Google Drive in Settings before sharing.", null);
            return;
          }
          setBusyState(controls, "Sharing...", true);
          ctx.syncController.shareProject(
              project.id(),
              emailField.getText().toString().trim(),
              result -> handleShareSuccess(ctx, dialog, result),
              err -> handleActionError(ctx, controls, "Share", "share", err));
        });
  }

  private static void handleShareSuccess(
      DialogContext ctx,
      AlertDialog dialog,
      com.gavel.checklist.core.sync.ShareProjectResult result) {
    if (!DialogUiSupport.isContextAlive(ctx.context)) {
      return;
    }
    ctx.syncController.clearPendingShareJoinOutcome();
    if (dialog.isShowing()) {
      dialog.dismiss();
    }
    ctx.onDataChanged.run();
    showStandaloneShareResult(ctx.context, result);
  }

  public static void showStandaloneShareResult(
      Context context, com.gavel.checklist.core.sync.ShareProjectResult result) {
    showStandaloneShareResult(
        context, result.project().name(), result.folderId(), result.shareUrl());
  }

  public static void showStandaloneShareResult(
      Context context, String projectName, String folderId, String shareUrl) {
    String msg = "Folder ID: " + folderId + "\n\nShare Link:\n" + shareUrl;
    AlertDialog dialog =
        DialogUiSupport.showManaged(
            context,
            new MaterialAlertDialogBuilder(context)
                .setTitle("Shared: " + projectName)
                .setMessage(msg)
                .setPositiveButton("Done", null)
                .setNeutralButton("Copy Link", null)
                .setNegativeButton("Copy ID", null),
            null,
            () -> {
              Bundle b = DialogUiSupport.kindBundle("projects");
              b.putString("shareResultName", projectName);
              b.putString("shareResultFolderId", folderId);
              b.putString("shareResultUrl", shareUrl);
              return b;
            });
    if (dialog == null) {
      return;
    }
    dialog
        .getButton(DialogInterface.BUTTON_NEUTRAL)
        .setOnClickListener(ignored -> DialogUiSupport.copyText(context, "Share Link", shareUrl));
    dialog
        .getButton(DialogInterface.BUTTON_NEGATIVE)
        .setOnClickListener(ignored -> DialogUiSupport.copyText(context, "Folder ID", folderId));
  }

  public static void showJoinWithInitial(DialogContext ctx, String initialLinkOrId) {
    LinearLayout form = DialogUiSupport.makeFormContainer(ctx.context);
    EditText input =
        DialogUiSupport.singleLineInput(
            ctx.context, "https://drive.google.com/drive/folders/...", initialLinkOrId);
    DialogUiSupport.addLabeledField(ctx.context, form, "Shared Drive Folder Link or ID", input);
    AlertDialog dialog =
        DialogUiSupport.showManaged(
            ctx.context,
            new MaterialAlertDialogBuilder(ctx.context)
                .setTitle("Join Shared Project")
                .setView(DialogUiSupport.wrapInScroll(ctx.context, form))
                .setNegativeButton("Cancel", (ignored, w) -> ctx.reopenList())
                .setPositiveButton("Join", null),
            ctx::reopenList,
            () -> joinDraft(input));
    if (dialog != null) {
      wireJoinAction(ctx, dialog, input);
    }
  }

  private static Bundle joinDraft(EditText input) {
    Bundle b = DialogUiSupport.kindBundle("projects");
    b.putString("joinInput", input.getText().toString());
    return b;
  }

  private static void wireJoinAction(DialogContext ctx, AlertDialog dialog, EditText input) {
    Button joinBtn = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
    Button cancelBtn = dialog.getButton(DialogInterface.BUTTON_NEGATIVE);
    BusyControls controls = new BusyControls(dialog, joinBtn, cancelBtn);
    if (ctx.syncController != null && ctx.syncController.isShareOrJoinInFlight()) {
      setBusyState(controls, "Joining...", true);
    }
    joinBtn.setOnClickListener(
        ignored -> {
          if (ctx.syncController == null || !ctx.syncController.isSyncEnabled()) {
            DialogUiSupport.showError(
                ctx.context,
                "Connect Google Drive in Settings before joining a shared project.",
                null);
            return;
          }
          String linkOrId = input.getText().toString().trim();
          if (linkOrId.isEmpty()) {
            DialogUiSupport.showError(ctx.context, "Paste a shared Drive folder link or ID.", null);
            return;
          }
          setBusyState(controls, "Joining...", true);
          ctx.syncController.joinSharedProject(
              linkOrId,
              joined -> handleJoinSuccess(ctx, dialog, joined),
              err -> handleActionError(ctx, controls, "Join", "join shared", err));
        });
  }

  private static void handleJoinSuccess(DialogContext ctx, AlertDialog dialog, Project joined) {
    if (!DialogUiSupport.isContextAlive(ctx.context)) {
      return;
    }
    ctx.syncController.clearPendingShareJoinOutcome();
    if (dialog.isShowing()) {
      dialog.dismiss();
    }
    ctx.onDataChanged.run();
    Toast.makeText(ctx.context, "Joined '" + joined.name() + "'", Toast.LENGTH_SHORT).show();
    ctx.reopenList();
  }

  private record BusyControls(AlertDialog dialog, Button actionBtn, Button cancelBtn) {}

  private static void handleActionError(
      DialogContext ctx, BusyControls controls, String resetLabel, String verb, String err) {
    if (!DialogUiSupport.isContextAlive(ctx.context)) {
      return;
    }
    ctx.syncController.clearPendingShareJoinOutcome();
    setBusyState(controls, resetLabel, false);
    DialogUiSupport.showError(ctx.context, "Could not " + verb + " project: " + err, null);
  }

  private static void setBusyState(BusyControls controls, String label, boolean busy) {
    controls.actionBtn.setText(label);
    controls.actionBtn.setEnabled(!busy);
    if (controls.cancelBtn != null) {
      controls.cancelBtn.setEnabled(!busy);
    }
    controls.dialog.setCancelable(!busy);
  }

  public static void showEditorWithDraft(DialogContext ctx, Project existing, String initialName) {
    LinearLayout form = DialogUiSupport.makeFormContainer(ctx.context);
    EditText input = DialogUiSupport.singleLineInput(ctx.context, "Project name", initialName);
    DialogUiSupport.addLabeledField(ctx.context, form, "Project Name", input);
    AlertDialog dialog =
        DialogUiSupport.showManaged(
            ctx.context,
            new MaterialAlertDialogBuilder(ctx.context)
                .setTitle(existing == null ? "New Project" : "Rename Project")
                .setView(DialogUiSupport.wrapInScroll(ctx.context, form))
                .setNegativeButton("Cancel", (ignored, w) -> ctx.reopenList())
                .setPositiveButton("Save", null),
            ctx::reopenList,
            () -> editorDraft(existing, input));
    if (dialog == null) {
      return;
    }
    dialog
        .getButton(DialogInterface.BUTTON_POSITIVE)
        .setOnClickListener(
            ignored -> {
              if (saveProject(ctx, existing, input.getText().toString())) {
                dialog.dismiss();
                ctx.onDataChanged.run();
                ctx.reopenList();
              }
            });
  }

  private static Bundle editorDraft(Project existing, EditText input) {
    Bundle b = DialogUiSupport.kindBundle("projects");
    b.putString("projName", input.getText().toString());
    if (existing != null) {
      b.putString("projId", existing.id());
    }
    return b;
  }

  private static boolean saveProject(DialogContext ctx, Project existing, String name) {
    try {
      if (existing == null) {
        ctx.service.createProject(name);
      } else {
        ctx.service.renameProject(existing.id(), name);
      }
      return true;
    } catch (IllegalArgumentException | IOException ex) {
      DialogUiSupport.showError(ctx.context, "Could not save project", ex);
      return false;
    }
  }
}
