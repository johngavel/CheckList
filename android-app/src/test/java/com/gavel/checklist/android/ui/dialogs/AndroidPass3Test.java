/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import android.content.DialogInterface;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import androidx.appcompat.app.AlertDialog;
import com.gavel.checklist.android.MainActivity;
import com.gavel.checklist.android.app.ChecklistApp;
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

/** Pass-3 Robolectric UI regression tests for BUG-AND-25, BUG-AND-26, and BUG-AND-28. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class AndroidPass3Test {

  private static final Instant T0 = Instant.parse("2026-12-23T12:00:00Z");

  @Test
  public void categoriesAndRecurringDrafts_surviveActivityRotation() throws Exception {
    assertEditorDraftSurvivesRotation(
        act ->
            CategoriesDialogSupport.showStandaloneEditor(
                act, ChecklistApp.from(act).service(), null, java.util.List.of(), act::refreshAll),
        "RotateCat");
    assertEditorDraftSurvivesRotation(
        act -> RecurringTasksDialog.show(act, ChecklistApp.from(act).service(), act::refreshAll),
        "RotateRec");
  }

  private static void assertEditorDraftSurvivesRotation(
      java.util.function.Consumer<MainActivity> opener, String inputText) {
    var ctrl = Robolectric.buildActivity(MainActivity.class).create().start().resume();
    MainActivity act = ctrl.get();
    opener.accept(act);
    AlertDialog listDlg = (AlertDialog) ShadowDialog.getLatestDialog();
    listDlg.getButton(DialogInterface.BUTTON_NEUTRAL).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog editor = (AlertDialog) ShadowDialog.getLatestDialog();
    collectViews(editor.getWindow().getDecorView(), EditText.class).get(0).setText(inputText);
    Bundle state = new Bundle();
    ctrl.saveInstanceState(state).pause().stop().destroy();

    var recreated = Robolectric.buildActivity(MainActivity.class).create(state).start().resume();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog restored = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(restored);
    assertEquals(
        inputText,
        collectViews(restored.getWindow().getDecorView(), EditText.class)
            .get(0)
            .getText()
            .toString());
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
