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
import android.widget.EditText;
import android.widget.Spinner;
import androidx.appcompat.app.AlertDialog;
import com.gavel.checklist.android.MainActivity;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.service.ChecklistService;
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

    assertTrue(
        com.gavel.checklist.android.ui.screens.HelpAboutActivity.quickHelpText()
            .contains("Unshare (Keep Private Copy)"));
  }

  @Test
  public void notesEditor_preservesDraftSelectionsAcrossRotation() throws Exception {
    assertNotesScopeSurvivesRotation();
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
