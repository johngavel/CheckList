/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.Toast;
import com.gavel.checklist.R;
import com.gavel.checklist.android.app.AndroidPreferences;
import com.gavel.checklist.android.sync.AndroidSyncController;
import com.gavel.checklist.android.sync.SyncStatusListener.SyncBannerState;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.android.ui.dialogs.DialogUiSupport;
import com.gavel.checklist.android.ui.dialogs.ProjectsDialogSupport;
import com.gavel.checklist.android.ui.dialogs.TaskEditorDialog;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Routes MainActivity toolbar menu actions and restores rotated dialog drafts. */
public final class MainActivityDialogRouter {

  private static final int ICON_ALPHA_ENABLED = 255;
  private static final int ICON_ALPHA_DISABLED = 97;
  private static final int SYNC_SPINNER_DP = 24;

  private final Context context;
  private final ChecklistService service;
  private final AndroidSyncController syncController;
  private final Runnable onLocalEdit;
  private final Runnable onUndo;

  record Callbacks(Runnable onLocalEdit, Runnable onUndo) {}

  MainActivityDialogRouter(
      Context context,
      ChecklistService service,
      AndroidPreferences ignoredPreferences,
      AndroidSyncController syncController,
      Callbacks callbacks) {
    this.context = context;
    this.service = service;
    this.syncController = syncController;
    this.onLocalEdit = callbacks.onLocalEdit();
    this.onUndo = callbacks.onUndo();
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
    if ("task_editor".equals(kind)) {
      TaskEditorDialog.showFromDraft(context, service, draft, onLocalEdit);
    } else if ("projects".equals(kind) && draft.containsKey("shareResultFolderId")) {
      ProjectsDialogSupport.showStandaloneShareResult(
          context,
          draft.getString("shareResultName", ""),
          draft.getString("shareResultFolderId", ""),
          draft.getString("shareResultUrl", ""));
    }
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
      Menu toolbarMenu,
      ChecklistService service,
      AndroidSyncController syncController,
      Context context) {
    if (toolbarMenu == null || service == null) {
      return;
    }
    setMenuItemEnabled(toolbarMenu.findItem(R.id.menu_undo), service.canUndo());
    updateSyncMenuItem(toolbarMenu.findItem(R.id.menu_sync), syncController, context);
  }

  private static void setMenuItemEnabled(MenuItem item, boolean enabled) {
    if (item == null) {
      return;
    }
    item.setEnabled(enabled);
    if (item.getIcon() != null) {
      item.getIcon().mutate().setAlpha(enabled ? ICON_ALPHA_ENABLED : ICON_ALPHA_DISABLED);
    }
  }

  private static void updateSyncMenuItem(
      MenuItem sync, AndroidSyncController syncController, Context context) {
    if (sync == null || syncController == null) {
      return;
    }
    boolean syncing = syncController.isSyncInFlight();
    setMenuItemEnabled(sync, syncController.isSyncEnabled() && !syncing);
    if (syncing && context != null) {
      android.widget.ProgressBar spinner = new android.widget.ProgressBar(context);
      int sizePx = Math.round(SYNC_SPINNER_DP * context.getResources().getDisplayMetrics().density);
      spinner.setLayoutParams(new android.view.ViewGroup.LayoutParams(sizePx, sizePx));
      spinner.setIndeterminate(true);
      sync.setActionView(spinner);
    } else {
      sync.setActionView(null);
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
