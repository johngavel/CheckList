/*
 * Copyright (c) 2026 John J. Gavel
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
    // Categories editor rotation draft
    var catCtrl = Robolectric.buildActivity(MainActivity.class).create().start().resume();
    MainActivity act1 = catCtrl.get();
    CategoriesDialog.show(act1, ChecklistApp.from(act1).service(), act1::refreshAll);
    AlertDialog catList = (AlertDialog) ShadowDialog.getLatestDialog();
    catList.getButton(DialogInterface.BUTTON_NEUTRAL).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog catEditor = (AlertDialog) ShadowDialog.getLatestDialog();
    collectViews(catEditor.getWindow().getDecorView(), EditText.class).get(0).setText("RotateCat");
    Bundle catState = new Bundle();
    catCtrl.saveInstanceState(catState).pause().stop().destroy();

    var catRecreated =
        Robolectric.buildActivity(MainActivity.class).create(catState).start().resume();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog restoredCat = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(restoredCat);
    assertEquals(
        "RotateCat",
        collectViews(restoredCat.getWindow().getDecorView(), EditText.class)
            .get(0)
            .getText()
            .toString());
    catRecreated.destroy();

    // Templates editor rotation draft
    var tplCtrl = Robolectric.buildActivity(MainActivity.class).create().start().resume();
    MainActivity act2 = tplCtrl.get();
    TemplatesDialog.show(act2, ChecklistApp.from(act2).service(), act2::refreshAll);
    AlertDialog tplList = (AlertDialog) ShadowDialog.getLatestDialog();
    tplList.getButton(DialogInterface.BUTTON_NEUTRAL).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog tplEditor = (AlertDialog) ShadowDialog.getLatestDialog();
    collectViews(tplEditor.getWindow().getDecorView(), EditText.class).get(0).setText("RotateTpl");
    Bundle tplState = new Bundle();
    tplCtrl.saveInstanceState(tplState).pause().stop().destroy();

    var tplRecreated =
        Robolectric.buildActivity(MainActivity.class).create(tplState).start().resume();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog restoredTpl = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(restoredTpl);
    assertEquals(
        "RotateTpl",
        collectViews(restoredTpl.getWindow().getDecorView(), EditText.class)
            .get(0)
            .getText()
            .toString());
    tplRecreated.destroy();
  }

  @Test
  public void recurringAndSharePromptDrafts_surviveActivityRotation() throws Exception {
    // Recurring task editor rotation draft
    var recCtrl = Robolectric.buildActivity(MainActivity.class).create().start().resume();
    MainActivity act1 = recCtrl.get();
    RecurringTasksDialog.show(act1, ChecklistApp.from(act1).service(), act1::refreshAll);
    AlertDialog recList = (AlertDialog) ShadowDialog.getLatestDialog();
    recList.getButton(DialogInterface.BUTTON_NEUTRAL).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog recEditor = (AlertDialog) ShadowDialog.getLatestDialog();
    collectViews(recEditor.getWindow().getDecorView(), EditText.class).get(0).setText("RotateRec");
    Bundle recState = new Bundle();
    recCtrl.saveInstanceState(recState).pause().stop().destroy();

    var recRecreated =
        Robolectric.buildActivity(MainActivity.class).create(recState).start().resume();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog restoredRec = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(restoredRec);
    assertEquals(
        "RotateRec",
        collectViews(restoredRec.getWindow().getDecorView(), EditText.class)
            .get(0)
            .getText()
            .toString());
    recRecreated.destroy();

    // ProjectsDialog share prompt rotation draft
    var projCtrl = Robolectric.buildActivity(MainActivity.class).create().start().resume();
    MainActivity act2 = projCtrl.get();
    ChecklistService svc = ChecklistApp.from(act2).service();
    Project team = svc.createProject("ShareRotateProj");
    Bundle initialShare = new Bundle();
    initialShare.putString("dialogKind", "projects");
    initialShare.putString("shareProjectId", team.id());
    initialShare.putString("shareEmail", "alice@example.com");
    ProjectsDialog.showFromDraft(
        act2, svc, ChecklistApp.from(act2).syncController(), initialShare, act2::refreshAll);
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
