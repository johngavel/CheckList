/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.DialogInterface;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import com.gavel.checklist.R;
import com.gavel.checklist.android.MainActivity;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.android.sync.SyncStatusListener.SyncBannerState;
import com.gavel.checklist.android.ui.dialogs.CompletedLogDialog;
import com.gavel.checklist.android.ui.dialogs.NotesDialog;
import com.gavel.checklist.android.ui.dialogs.SettingsDialog;
import com.gavel.checklist.android.ui.dialogs.TaskEditorDialog;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.service.ChecklistService;
import com.google.android.material.chip.ChipGroup;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

/** Pass-2 Robolectric UI tests covering rotation draft recovery, back reopen, and MainActivity. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class AndroidUiPass2Test {

  @Test
  public void taskEditorUnsavedDraft_survivesActivityRotationAndRecreate() throws Exception {
    var controller = Robolectric.buildActivity(MainActivity.class).create().start().resume();
    MainActivity original = controller.get();
    ChecklistService service = ChecklistApp.from(original).service();
    TaskEditorDialog.show(original, service, null, original::refreshAll);
    AlertDialog editor = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(editor);

    List<EditText> inputs = collectViews(editor.getWindow().getDecorView(), EditText.class);
    inputs.get(0).setText("Rotate Unsaved Title");
    inputs.get(1).setText("12/31/2026");

    Bundle savedState = new Bundle();
    controller.saveInstanceState(savedState).pause().stop().destroy();

    var recreatedController =
        Robolectric.buildActivity(MainActivity.class).create(savedState).start().resume();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog restored = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull("Expected TaskEditorDialog to reopen after rotation", restored);
    assertTrue(restored.isShowing());
    List<EditText> restoredInputs =
        collectViews(restored.getWindow().getDecorView(), EditText.class);
    assertEquals("Rotate Unsaved Title", restoredInputs.get(0).getText().toString());
    assertEquals("12/31/2026", restoredInputs.get(1).getText().toString());
    recreatedController.destroy();
  }

  @Test
  public void subDialogCancelReopensParent_completedLogHasNoNestedScroll_settingsUsesChipGroup()
      throws Exception {
    MainActivity activity =
        Robolectric.buildActivity(MainActivity.class).create().start().resume().get();
    ChecklistApp app = ChecklistApp.from(activity);
    ChecklistService service = app.service();

    // BUG-AND-21: System Back / cancel on Add Note sub-dialog reopens Notes list.
    NotesDialog.show(activity, service, activity::refreshAll);
    AlertDialog notesList = (AlertDialog) ShadowDialog.getLatestDialog();
    notesList.getButton(DialogInterface.BUTTON_NEUTRAL).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog addNote = (AlertDialog) ShadowDialog.getLatestDialog();
    addNote.cancel();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog reopenedNotes = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(reopenedNotes);
    assertTrue(reopenedNotes.isShowing());
    reopenedNotes.dismiss();

    // BUG-AND-17: Settings Drive action buttons live in wrapping ChipGroup.
    SettingsDialog.show(
        activity, app.preferences(), app.tokenProvider(), app.syncController(), () -> {});
    AlertDialog settingsDialog = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(settingsDialog);
    assertTrue(!collectViews(settingsDialog.getWindow().getDecorView(), ChipGroup.class).isEmpty());
    settingsDialog.dismiss();

    // BUG-AND-22: CompletedLogDialog does not wrap ListView inside a ScrollView.
    CompletedLogDialog.show(activity, service, (f, m, c) -> {});
    AlertDialog logDialog = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(logDialog);
    ListView listView = collectViews(logDialog.getWindow().getDecorView(), ListView.class).get(0);
    boolean wrappedInScroll = false;
    for (Object cur = listView.getParent(); cur instanceof View v; cur = v.getParent()) {
      if (v instanceof ScrollView) {
        wrappedInScroll = true;
        break;
      }
    }
    assertTrue(!wrappedInScroll);
    logDialog.dismiss();
  }

  @Test
  public void mainActivity_filtersByCategoryAndUpdatesSyncStatusBanner() throws Exception {
    MainActivity activity =
        Robolectric.buildActivity(MainActivity.class).create().start().resume().get();
    ChecklistService service = ChecklistApp.from(activity).service();
    Project proj = service.listProjects().get(0);
    String catHigh = service.listCategories().get(0).id();
    String catLow = service.listCategories().get(2).id();
    service.createTask("First", proj.id(), catHigh, null);
    service.createTask("Second", proj.id(), catLow, null);
    activity.refreshAll();

    Spinner catSpinner = activity.findViewById(R.id.spinner_category_filter);
    catSpinner.setSelection(1);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    TextView summary = activity.findViewById(R.id.text_task_summary);
    assertTrue(summary.getText().toString().contains("1"));

    activity.onSyncStatusChanged(SyncBannerState.AUTH_REQUIRED, "Auth Required");
    TextView syncStatus = activity.findViewById(R.id.text_sync_status);
    assertEquals("Auth Required", syncStatus.getText().toString());
  }

  private static <T extends View> List<T> collectViews(View root, Class<T> target) {
    List<T> out = new ArrayList<>();
    if (target.isInstance(root)) {
      out.add(target.cast(root));
    }
    if (root instanceof ViewGroup group) {
      for (int i = 0; i < group.getChildCount(); i++) {
        out.addAll(collectViews(group.getChildAt(i), target));
      }
    }
    return out;
  }
}
