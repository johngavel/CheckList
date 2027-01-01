/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.DialogInterface;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.Spinner;
import androidx.appcompat.app.AlertDialog;
import com.gavel.checklist.android.MainActivity;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.core.model.CompletedLogEntry;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.SeedData;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

/** Pass-4 Robolectric UI regression tests for BUG-AND-29, 30, 31, 34, and 35. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class AndroidPass4Test {

  private static final Instant T2025 = Instant.parse("2025-06-15T12:00:00Z");
  private static final Instant T2026 = Instant.parse("2026-06-15T12:00:00Z");

  @Test
  public void notesActionsAndHelpAbout_renderReachableButtonsWithoutMessageListConflict()
      throws Exception {
    MainActivity activity =
        Robolectric.buildActivity(MainActivity.class).create().start().resume().get();
    ChecklistApp app = ChecklistApp.from(activity);
    ChecklistService svc = app.service();
    Note note = svc.createNote("Tap to edit or delete", null, null);

    NotesDialog.show(activity, svc, activity::refreshAll);
    AlertDialog listDlg = (AlertDialog) ShadowDialog.getLatestDialog();
    listDlg.getListView().performItemClick(null, 0, 0);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog actionDlg = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(actionDlg.getButton(DialogInterface.BUTTON_POSITIVE));
    assertNotNull(actionDlg.getButton(DialogInterface.BUTTON_NEUTRAL));
    assertEquals("Edit", actionDlg.getButton(DialogInterface.BUTTON_POSITIVE).getText().toString());
    assertEquals(
        "Delete", actionDlg.getButton(DialogInterface.BUTTON_NEUTRAL).getText().toString());
    actionDlg.getButton(DialogInterface.BUTTON_NEUTRAL).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog confirmDlg = (AlertDialog) ShadowDialog.getLatestDialog();
    confirmDlg.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    assertTrue(svc.listNotes().stream().noneMatch(n -> n.id().equals(note.id())));
    DialogUiSupport.dismissAll(activity);

    HelpAboutDialog.show(activity, app.dataDir());
    AlertDialog helpDlg = (AlertDialog) ShadowDialog.getLatestDialog();
    List<Button> buttons = collectViews(helpDlg.getWindow().getDecorView(), Button.class);
    assertTrue(buttons.stream().anyMatch(b -> "Quick Help".contentEquals(b.getText())));
    assertTrue(buttons.stream().anyMatch(b -> "Diagnostic Log".contentEquals(b.getText())));
    DialogUiSupport.dismissAll(activity);
  }

  @Test
  public void notesEditorAndTemplateItemEditor_preserveDraftSelectionsAcrossRotation()
      throws Exception {
    assertNotesScopeSurvivesRotation();
    assertTemplateItemEditorPreservesParentDraftOnRotation();
  }

  private static void assertNotesScopeSurvivesRotation() throws Exception {
    var noteCtrl = Robolectric.buildActivity(MainActivity.class).create().start().resume();
    MainActivity act = noteCtrl.get();
    ChecklistService svc = ChecklistApp.from(act).service();
    Project work = svc.createProject("DraftProj");
    NotesDialog.show(act, svc, act::refreshAll);
    ((AlertDialog) ShadowDialog.getLatestDialog())
        .getButton(DialogInterface.BUTTON_NEUTRAL)
        .performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog editor = (AlertDialog) ShadowDialog.getLatestDialog();
    collectViews(editor.getWindow().getDecorView(), EditText.class).get(0).setText("Keep scope");
    collectViews(editor.getWindow().getDecorView(), Spinner.class).get(0).setSelection(1);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    Bundle state = new Bundle();
    noteCtrl.saveInstanceState(state).pause().stop().destroy();

    var recreated = Robolectric.buildActivity(MainActivity.class).create(state).start().resume();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog restored = (AlertDialog) ShadowDialog.getLatestDialog();
    List<Spinner> restoredSpinners =
        collectViews(restored.getWindow().getDecorView(), Spinner.class);
    assertEquals(work.id(), DialogUiSupport.selectedChoiceId(restoredSpinners.get(0)));
    recreated.destroy();
  }

  private static void assertTemplateItemEditorPreservesParentDraftOnRotation() {
    var tplCtrl = Robolectric.buildActivity(MainActivity.class).create().start().resume();
    MainActivity act = tplCtrl.get();
    TemplatesDialog.show(act, ChecklistApp.from(act).service(), act::refreshAll);
    ((AlertDialog) ShadowDialog.getLatestDialog())
        .getButton(DialogInterface.BUTTON_NEUTRAL)
        .performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog tplEd = (AlertDialog) ShadowDialog.getLatestDialog();
    collectViews(tplEd.getWindow().getDecorView(), EditText.class).get(0).setText("SurviveItemRot");
    tplEd.getButton(DialogInterface.BUTTON_NEUTRAL).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    Bundle tplState = new Bundle();
    tplCtrl.saveInstanceState(tplState).pause().stop().destroy();

    var tplRec = Robolectric.buildActivity(MainActivity.class).create(tplState).start().resume();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog restoredTpl = (AlertDialog) ShadowDialog.getLatestDialog();
    assertEquals(
        "SurviveItemRot",
        collectViews(restoredTpl.getWindow().getDecorView(), EditText.class)
            .get(0)
            .getText()
            .toString());
    tplRec.destroy();
  }

  @Test
  public void completedLogYearSwitch_reReadsEffectiveProjectSelectionAfterSpinnerRebuild()
      throws Exception {
    MainActivity activity =
        Robolectric.buildActivity(MainActivity.class).create().start().resume().get();
    ChecklistApp app = ChecklistApp.from(activity);
    seedCompletedLogs(app);

    CompletedLogDialog.show(activity, app.service(), (f, m, c) -> {});
    AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
    List<Spinner> spinners = collectViews(dialog.getWindow().getDecorView(), Spinner.class);
    Spinner yearSpinner = spinners.get(0);
    Spinner projSpinner = spinners.get(1);
    yearSpinner.setSelection(1);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    projSpinner.setSelection(projSpinner.getCount() - 1);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    yearSpinner.setSelection(0);
    Shadows.shadowOf(Looper.getMainLooper()).idle();

    ListView listView = collectViews(dialog.getWindow().getDecorView(), ListView.class).get(0);
    assertEquals(1, listView.getAdapter().getCount());
    assertTrue(dialog.getButton(DialogInterface.BUTTON_NEUTRAL).isEnabled());
    dialog.dismiss();
  }

  private static void seedCompletedLogs(ChecklistApp app) throws Exception {
    app.repository()
        .saveCompletedLog(
            2025,
            List.of(
                new CompletedLogEntry(
                    "e25",
                    "t25",
                    "Old Task",
                    "p-deleted-old",
                    "Archived",
                    SeedData.HIGH_PRIORITY_ID,
                    "High Priority",
                    T2025,
                    T2025,
                    false)),
            T2025);
    app.repository()
        .saveCompletedLog(
            2026,
            List.of(
                new CompletedLogEntry(
                    "e26",
                    "t26",
                    "Current Task",
                    SeedData.GENERAL_PROJECT_ID,
                    "General",
                    SeedData.HIGH_PRIORITY_ID,
                    "High Priority",
                    T2026,
                    T2026,
                    false)),
            T2026);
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
