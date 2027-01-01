/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.DialogInterface;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import androidx.appcompat.app.AlertDialog;
import com.gavel.checklist.android.MainActivity;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.SeedData;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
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
  public void projectsDialog_omitsShareOnGeneral_andCompletedLogUsesWeightedHeight()
      throws Exception {
    Project general = new Project(SeedData.GENERAL_PROJECT_ID, "General", null, T0, false);
    Project custom = new Project("p-team", "Team", null, T0, false);
    assertFalse(Arrays.asList(ProjectsDialog.actionOptionsFor(general)).contains("Share Project"));
    assertTrue(Arrays.asList(ProjectsDialog.actionOptionsFor(custom)).contains("Share Project"));

    MainActivity activity =
        Robolectric.buildActivity(MainActivity.class).create().start().resume().get();
    ChecklistService service = ChecklistApp.from(activity).service();
    CompletedLogDialog.show(activity, service, (f, m, c) -> {});
    AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(dialog);
    ListView listView = collectViews(dialog.getWindow().getDecorView(), ListView.class).get(0);
    LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) listView.getLayoutParams();
    assertEquals(LinearLayout.LayoutParams.WRAP_CONTENT, lp.height);
    assertEquals(1f, lp.weight, 0.01f);
    dialog.dismiss();
  }

  @Test
  public void categoriesRecurringAndTemplatesDrafts_surviveActivityRotation() throws Exception {
    assertEditorDraftSurvivesRotation(
        act -> CategoriesDialog.show(act, ChecklistApp.from(act).service(), act::refreshAll),
        "RotateCat");
    assertEditorDraftSurvivesRotation(
        act -> TemplatesDialog.show(act, ChecklistApp.from(act).service(), act::refreshAll),
        "RotateTpl");
  }

  @Test
  public void recurringAndSharePromptDrafts_surviveActivityRotation() throws Exception {
    assertEditorDraftSurvivesRotation(
        act -> RecurringTasksDialog.show(act, ChecklistApp.from(act).service(), act::refreshAll),
        "RotateRec");

    var projCtrl = Robolectric.buildActivity(MainActivity.class).create().start().resume();
    MainActivity act = projCtrl.get();
    ChecklistService svc = ChecklistApp.from(act).service();
    Project team = svc.createProject("ShareRotateProj");
    Bundle initialShare = new Bundle();
    initialShare.putString("dialogKind", "projects");
    initialShare.putString("shareProjectId", team.id());
    initialShare.putString("shareEmail", "alice@example.com");
    ProjectsDialog.showFromDraft(
        act, svc, ChecklistApp.from(act).syncController(), initialShare, act::refreshAll);
    AlertDialog shareDialog = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(shareDialog);
    collectViews(shareDialog.getWindow().getDecorView(), EditText.class)
        .get(0)
        .setText("bob@example.com");
    Bundle shareState = new Bundle();
    projCtrl.saveInstanceState(shareState).pause().stop().destroy();

    var projRecreated =
        Robolectric.buildActivity(MainActivity.class).create(shareState).start().resume();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog restoredShare = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(restoredShare);
    assertEquals(
        "bob@example.com",
        collectViews(restoredShare.getWindow().getDecorView(), EditText.class)
            .get(0)
            .getText()
            .toString());
    projRecreated.destroy();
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
