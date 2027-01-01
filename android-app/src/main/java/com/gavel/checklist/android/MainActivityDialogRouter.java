/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.Toast;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import com.gavel.checklist.R;
import com.gavel.checklist.android.app.AndroidPreferences;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.android.sync.AndroidOAuthTokenProvider;
import com.gavel.checklist.android.sync.AndroidSyncController;
import com.gavel.checklist.android.sync.SyncStatusListener.SyncBannerState;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.android.ui.dialogs.CategoriesDialog;
import com.gavel.checklist.android.ui.dialogs.CompletedLogDialog;
import com.gavel.checklist.android.ui.dialogs.DialogUiSupport;
import com.gavel.checklist.android.ui.dialogs.HelpAboutDialog;
import com.gavel.checklist.android.ui.dialogs.NotesDialog;
import com.gavel.checklist.android.ui.dialogs.ProjectsDialog;
import com.gavel.checklist.android.ui.dialogs.ProjectsDialogSupport;
import com.gavel.checklist.android.ui.dialogs.RecurringTasksDialog;
import com.gavel.checklist.android.ui.dialogs.SettingsDialog;
import com.gavel.checklist.android.ui.dialogs.TaskEditorDialog;
import com.gavel.checklist.android.ui.dialogs.TemplatesDialog;
import com.gavel.checklist.android.ui.screens.CategoriesActivity;
import com.gavel.checklist.android.ui.screens.CompletedLogActivity;
import com.gavel.checklist.android.ui.screens.HelpAboutActivity;
import com.gavel.checklist.android.ui.screens.NotesActivity;
import com.gavel.checklist.android.ui.screens.ProjectsActivity;
import com.gavel.checklist.android.ui.screens.RecurringTasksActivity;
import com.gavel.checklist.android.ui.screens.SettingsActivity;
import com.gavel.checklist.android.ui.screens.TemplatesActivity;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.service.ChecklistService;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.common.api.CommonStatusCodes;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Routes MainActivity toolbar menu actions and restores rotated dialog drafts. */
public final class MainActivityDialogRouter {

  private final Context context;
  private final ChecklistService service;
  private final AndroidPreferences preferences;
  private final AndroidSyncController syncController;
  private final Runnable onLocalEdit;
  private final Runnable onUndo;
  private final Runnable onSignIn;
  private final CompletedLogDialog.ExportCallback onExport;

  record Callbacks(
      Runnable onLocalEdit,
      Runnable onUndo,
      Runnable onSignIn,
      CompletedLogDialog.ExportCallback onExport) {}

  MainActivityDialogRouter(
      Context context,
      ChecklistService service,
      AndroidPreferences preferences,
      AndroidSyncController syncController,
      Callbacks callbacks) {
    this.context = context;
    this.service = service;
    this.preferences = preferences;
    this.syncController = syncController;
    this.onLocalEdit = callbacks.onLocalEdit();
    this.onUndo = callbacks.onUndo();
    this.onSignIn = callbacks.onSignIn();
    this.onExport = callbacks.onExport();
  }

  boolean handleMenuItem(int itemId) {
    Map<Integer, Runnable> handlers =
        Map.of(
            R.id.menu_undo,
            onUndo,
            R.id.menu_sync,
            syncController::triggerSyncNow,
            R.id.menu_notes,
            () -> openScreen(NotesActivity.class),
            R.id.menu_templates,
            () -> openScreen(TemplatesActivity.class),
            R.id.menu_recurring,
            () -> openScreen(RecurringTasksActivity.class),
            R.id.menu_projects,
            () -> openScreen(ProjectsActivity.class),
            R.id.menu_categories,
            () -> openScreen(CategoriesActivity.class),
            R.id.menu_completed_log,
            () -> openScreen(CompletedLogActivity.class),
            R.id.menu_settings,
            () -> openScreen(SettingsActivity.class),
            R.id.menu_about,
            () -> openScreen(HelpAboutActivity.class));
    Runnable action = handlers.get(itemId);
    if (action == null) {
      return false;
    }
    action.run();
    return true;
  }

  private void openScreen(Class<?> activityClass) {
    context.startActivity(new Intent(context, activityClass));
  }

  void restoreDraft(Bundle draft) {
    if (draft == null) {
      return;
    }
    String kind = draft.getString("kind", "");
    Map<String, Runnable> restorers =
        Map.of(
            "task_editor",
            () -> TaskEditorDialog.showFromDraft(context, service, draft, onLocalEdit),
            "projects",
            () ->
                ProjectsDialog.showFromDraft(context, service, syncController, draft, onLocalEdit),
            "notes",
            () -> NotesDialog.showFromDraft(context, service, draft, onLocalEdit),
            "categories",
            () -> CategoriesDialog.showFromDraft(context, service, draft, onLocalEdit),
            "recurring",
            () -> RecurringTasksDialog.showFromDraft(context, service, draft, onLocalEdit),
            "templates",
            () -> TemplatesDialog.showFromDraft(context, service, draft, onLocalEdit),
            "settings",
            this::showSettings,
            "completed_log",
            () -> CompletedLogDialog.show(context, service, onExport),
            "help_about",
            () -> HelpAboutDialog.show(context, ChecklistApp.from(context).dataDir()));
    Runnable restorer = restorers.get(kind);
    if (restorer != null) {
      restorer.run();
    }
  }

  private void showSettings() {
    SettingsDialog.show(
        context, preferences, ChecklistApp.from(context).tokenProvider(), syncController, onSignIn);
  }

  static void populateFilterSpinners(
      Context context,
      Spinner projectSpinner,
      Spinner categorySpinner,
      List<Project> projects,
      List<Category> categories) {
    String prevProj = DialogUiSupport.selectedChoiceId(projectSpinner);
    String prevCat = DialogUiSupport.selectedChoiceId(categorySpinner);

    List<UiFormatters.ComboChoice> projChoices = new ArrayList<>();
    projChoices.add(new UiFormatters.ComboChoice("", "All Projects"));
    for (Project p : projects) {
      String label = p.isShared() ? p.name() + " [Shared]" : p.name();
      projChoices.add(new UiFormatters.ComboChoice(p.id(), label));
    }
    bindChoices(context, projectSpinner, projChoices, prevProj);

    List<UiFormatters.ComboChoice> catChoices = new ArrayList<>();
    catChoices.add(new UiFormatters.ComboChoice("", "All Categories"));
    for (Category c : categories) {
      catChoices.add(new UiFormatters.ComboChoice(c.id(), c.name()));
    }
    bindChoices(context, categorySpinner, catChoices, prevCat);
  }

  private static void bindChoices(
      Context context, Spinner spinner, List<UiFormatters.ComboChoice> choices, String prevId) {
    ArrayAdapter<UiFormatters.ComboChoice> arr =
        new ArrayAdapter<>(context, R.layout.spinner_filter_item, choices);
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

  public static int syncDotColorRes(SyncBannerState state) {
    return switch (state) {
      case SYNCED -> R.color.sync_green;
      case SYNCING -> R.color.accent;
      case OFFLINE, AUTH_REQUIRED, SCHEMA_UPGRADE_REQUIRED -> R.color.sync_amber;
      case LOCAL_ONLY -> R.color.sync_gray;
    };
  }

  static void updateToolbarMenuState(
      Menu toolbarMenu, ChecklistService service, AndroidSyncController syncController) {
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

  public static void writeExportUri(Context context, Uri uri, String payload) {
    if (uri == null || payload == null) {
      return;
    }
    try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
      if (out != null) {
        out.write(payload.getBytes(StandardCharsets.UTF_8));
        Toast.makeText(context, "Export saved", Toast.LENGTH_SHORT).show();
      }
    } catch (IOException ex) {
      DialogUiSupport.showError(context, "Failed to export log", ex);
    }
  }

  @SuppressWarnings("deprecation")
  public static void launchGoogleSignIn(
      Context context,
      AndroidSyncController syncController,
      ActivityResultLauncher<Intent> signInLauncher,
      Runnable onCancelled) {
    var signInClient = AndroidOAuthTokenProvider.buildSignInClient(context);
    if (syncController != null && syncController.isSyncEnabled()) {
      signInClient
          .signOut()
          .addOnCompleteListener(
              ignored -> {
                if (DialogUiSupport.isContextAlive(context)) {
                  signInLauncher.launch(signInClient.getSignInIntent());
                } else {
                  onCancelled.run();
                }
              });
      return;
    }
    signInLauncher.launch(signInClient.getSignInIntent());
  }

  @SuppressWarnings("deprecation")
  public static void handleGoogleSignInResult(
      Context context, AndroidSyncController syncController, ActivityResult result) {
    Intent data = result.getData();
    if (result.getResultCode() == Activity.RESULT_CANCELED || data == null) {
      reconcileCancelledSwitchSignIn(context, syncController);
      return;
    }
    try {
      GoogleSignInAccount account =
          GoogleSignIn.getSignedInAccountFromIntent(data).getResult(ApiException.class);
      ChecklistApp.from(context).tokenProvider().recordConnectedAccount(account);
      syncController.enableDriveSync();
    } catch (ApiException ex) {
      int code = ex.getStatusCode();
      if (code == GoogleSignInStatusCodes.SIGN_IN_CANCELLED || code == CommonStatusCodes.CANCELED) {
        reconcileCancelledSwitchSignIn(context, syncController);
        return;
      }
      DialogUiSupport.showError(context, "Google Sign-In failed (" + code + ")", ex);
    }
  }

  private static void reconcileCancelledSwitchSignIn(
      Context context, AndroidSyncController syncController) {
    if (syncController != null
        && syncController.isSyncEnabled()
        && !ChecklistApp.from(context).tokenProvider().isConfigured()) {
      syncController.disableDriveSync();
    }
  }

  void deliverPendingShareJoinOutcome(Runnable onRefresh) {
    var outcome = syncController.consumePendingShareJoinOutcome();
    if (outcome == null) {
      return;
    }
    DialogUiSupport.dismissAll(context);
    if (outcome.errorMessage() != null) {
      DialogUiSupport.showError(
          context,
          (outcome.isShare() ? "Could not share project: " : "Could not join shared project: ")
              + outcome.errorMessage(),
          null);
      return;
    }
    if (outcome.isShare() && outcome.shareResult() != null) {
      ProjectsDialogSupport.showStandaloneShareResult(context, outcome.shareResult());
    } else if (!outcome.isShare() && outcome.joinedProject() != null) {
      onRefresh.run();
      Toast.makeText(context, "Joined '" + outcome.joinedProject().name() + "'", Toast.LENGTH_SHORT)
          .show();
    }
  }
}
