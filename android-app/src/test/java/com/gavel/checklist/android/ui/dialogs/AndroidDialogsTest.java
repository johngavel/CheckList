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
import android.os.Looper;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Spinner;
import androidx.appcompat.app.AlertDialog;
import com.gavel.checklist.android.MainActivity;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.CompletedLogEntry;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.service.ChecklistService;
import java.time.Instant;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

/** Robolectric regression tests for Android dialog fixes BUG-AND-02 and BUG-AND-07..11. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class AndroidDialogsTest {

  private static final Instant T0 = Instant.parse("2026-12-23T12:00:00Z");

  @Test
  public void taskEditorDelete_keepsEditorOpenUntilConfirmed_andDestroyDismissesTrackedDialogs()
      throws Exception {
    var controller = Robolectric.buildActivity(MainActivity.class).create().start().resume();
    MainActivity activity = controller.get();
    ChecklistService service = ChecklistApp.from(activity).service();
    Project proj = service.listProjects().get(0);
    String catId = service.listCategories().get(0).id();
    Task task = service.createTask("Keep if cancelled", proj.id(), catId, null);

    TaskEditorDialog.show(activity, service, task, activity::refreshAll);
    AlertDialog editor = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(editor);

    editor.getButton(DialogInterface.BUTTON_NEUTRAL).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    assertTrue("Editor must remain open during delete confirmation", editor.isShowing());

    AlertDialog confirm = (AlertDialog) ShadowDialog.getLatestDialog();
    confirm.getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    assertTrue("Editor must still be open after Cancel", editor.isShowing());
    assertEquals(1, service.listTasks().size());

    // Destroy activity cleanly dismisses tracked dialog and ignores late showError safely.
    controller.destroy();
    assertFalse(editor.isShowing());
    DialogUiSupport.showError(activity, "Should not throw on destroyed activity", null);
  }

  @Test
  public void taskEditorShowForNew_usesFilterFallbackThenRemembersLastCreatedInSession()
      throws Exception {
    MainActivity activity =
        Robolectric.buildActivity(MainActivity.class).create().start().resume().get();
    ChecklistService service = ChecklistApp.from(activity).service();
    Project proj = service.createProject("Errands");
    Category cat = service.listCategories().get(1);

    TaskEditorDialog.showForNew(activity, service, proj.id(), cat.id(), activity::refreshAll);
    AlertDialog first = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(first);
    List<Spinner> firstSpinners = collectSpinners(first.getWindow().getDecorView());
    assertEquals(
        proj.id(),
        ((com.gavel.checklist.android.ui.UiFormatters.ComboChoice)
                firstSpinners.get(0).getSelectedItem())
            .id());
    assertEquals(
        cat.id(),
        ((com.gavel.checklist.android.ui.UiFormatters.ComboChoice)
                firstSpinners.get(1).getSelectedItem())
            .id());
    first.dismiss();

    service.createTask("Milk", proj.id(), cat.id(), null);
    TaskEditorDialog.showForNew(activity, service, null, null, activity::refreshAll);
    AlertDialog second = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(second);
    List<Spinner> secondSpinners = collectSpinners(second.getWindow().getDecorView());
    assertEquals(
        proj.id(),
        ((com.gavel.checklist.android.ui.UiFormatters.ComboChoice)
                secondSpinners.get(0).getSelectedItem())
            .id());
    assertEquals(
        cat.id(),
        ((com.gavel.checklist.android.ui.UiFormatters.ComboChoice)
                secondSpinners.get(1).getSelectedItem())
            .id());
    second.dismiss();
  }

  private static List<Spinner> collectSpinners(android.view.View root) {
    List<Spinner> out = new java.util.ArrayList<>();
    if (root instanceof Spinner s) {
      out.add(s);
    } else if (root instanceof android.view.ViewGroup group) {
      for (int i = 0; i < group.getChildCount(); i++) {
        out.addAll(collectSpinners(group.getChildAt(i)));
      }
    }
    return out;
  }

  @Test
  public void templatesApplyInvalid_completedLogEmptyAndHistorical_categoriesSignedInput()
      throws Exception {
    MainActivity activity =
        Robolectric.buildActivity(MainActivity.class).create().start().resume().get();
    ChecklistService service = ChecklistApp.from(activity).service();

    assertInvalidTemplateApplyShowsError(activity, service);
    assertCompletedLogEmptyAndHistoricalProjects(activity, service);
    assertCategoriesSignedSortOrderAndProjectsShareGuard(activity, service);
  }

  private static void assertInvalidTemplateApplyShowsError(
      MainActivity activity, ChecklistService service) throws Exception {
    String catId = service.listCategories().get(0).id();
    TaskTemplate brokenTpl =
        new TaskTemplate(
            "tpl-bad",
            "Broken",
            List.of(new TemplateItem("Step 1", "missing-proj", catId, null)),
            T0,
            false);
    ChecklistApp.from(activity).repository().saveTemplates(List.of(brokenTpl), T0);
    TemplatesDialog.show(activity, service, activity::refreshAll);
    ((AlertDialog) ShadowDialog.getLatestDialog()).getListView().performItemClick(null, 0, 0);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    ((AlertDialog) ShadowDialog.getLatestDialog()).getListView().performItemClick(null, 0, 0);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    ((AlertDialog) ShadowDialog.getLatestDialog())
        .getButton(DialogInterface.BUTTON_POSITIVE)
        .performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    assertEquals(0, service.listTasks().size());
    DialogUiSupport.dismissAll(activity);
  }

  private static void assertCompletedLogEmptyAndHistoricalProjects(
      MainActivity activity, ChecklistService service) throws Exception {
    CompletedLogDialog.show(activity, service, (n, m, c) -> {});
    AlertDialog logDialog = (AlertDialog) ShadowDialog.getLatestDialog();
    assertFalse(logDialog.getButton(DialogInterface.BUTTON_NEUTRAL).isEnabled());
    assertFalse(logDialog.getButton(DialogInterface.BUTTON_NEGATIVE).isEnabled());
    logDialog.dismiss();

    Project active = service.listProjects().get(0);
    CompletedLogEntry oldEntry =
        new CompletedLogEntry(
            "e1", "t1", "Done", "old-proj", "Archived", "c1", "High", T0, T0, false);
    List<UiFormatters.ComboChoice> mergedChoices =
        CompletedLogDialog.buildProjectChoices(List.of(active), List.of(oldEntry));
    assertTrue(mergedChoices.stream().anyMatch(c -> "old-proj".equals(c.id())));
  }

  private static void assertCategoriesSignedSortOrderAndProjectsShareGuard(
      MainActivity activity, ChecklistService service) throws Exception {
    CategoriesDialog.show(activity, service, activity::refreshAll);
    ((AlertDialog) ShadowDialog.getLatestDialog())
        .getButton(DialogInterface.BUTTON_NEUTRAL)
        .performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog catEditor = (AlertDialog) ShadowDialog.getLatestDialog();
    EditText orderField = findSecondEditText(catEditor.getWindow().getDecorView());
    assertNotNull(orderField);
    assertTrue((orderField.getInputType() & InputType.TYPE_NUMBER_FLAG_SIGNED) != 0);
    catEditor.dismiss();

    service.createProject("WorkShare");
    ProjectsDialog.show(
        activity, service, ChecklistApp.from(activity).syncController(), activity::refreshAll);
    ((AlertDialog) ShadowDialog.getLatestDialog()).getListView().performItemClick(null, 1, 1);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    ((AlertDialog) ShadowDialog.getLatestDialog()).getListView().performItemClick(null, 1, 1);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog sharePrompt = (AlertDialog) ShadowDialog.getLatestDialog();
    sharePrompt.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    assertTrue("Share prompt must remain open when sync is disconnected", sharePrompt.isShowing());
    DialogUiSupport.dismissAll(activity);
  }

  private static EditText findSecondEditText(View root) {
    int[] count = {0};
    return findNthEditText(root, 1, count);
  }

  private static EditText findNthEditText(View root, int targetIndex, int[] count) {
    if (root instanceof EditText et) {
      if (count[0] == targetIndex) {
        return et;
      }
      count[0]++;
    }
    if (root instanceof ViewGroup group) {
      for (int i = 0; i < group.getChildCount(); i++) {
        EditText found = findNthEditText(group.getChildAt(i), targetIndex, count);
        if (found != null) {
          return found;
        }
      }
    }
    return null;
  }
}
