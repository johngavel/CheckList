/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Dialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;
import com.gavel.checklist.R;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.service.ChecklistService;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.fakes.RoboMenuItem;
import org.robolectric.shadows.ShadowDialog;

/** Robolectric UI and system tests exercising {@link MainActivity} and secondary dialogs. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MainActivityTest {

  @Test
  public void mainActivity_showsEmptyStateThenTasksAndSupportsCompletionAndUndo()
      throws IOException {
    MainActivity activity =
        Robolectric.buildActivity(MainActivity.class).create().start().resume().get();
    assertNotNull(activity);
    assertEquals("Cascade Checklist", activity.getString(R.string.app_name));

    View emptyState = activity.findViewById(R.id.empty_state_container);
    RecyclerView recycler = activity.findViewById(R.id.recycler_tasks);
    assertEquals(View.VISIBLE, emptyState.getVisibility());
    assertEquals(View.GONE, recycler.getVisibility());

    ChecklistService service = ChecklistApp.from(activity).service();
    Project proj = service.listProjects().get(0);
    List<Category> cats = service.listCategories();
    Task urgent = service.createTask("Today task", proj.id(), cats.get(0).id(), LocalDate.now());
    service.createTask("Later task", proj.id(), cats.get(0).id(), LocalDate.now().plusDays(20));
    service.createTask("Undated task", proj.id(), cats.get(0).id(), null);

    activity.refreshAll();
    assertEquals(View.GONE, emptyState.getVisibility());
    assertEquals(View.VISIBLE, recycler.getVisibility());
    TextView summary = activity.findViewById(R.id.text_task_summary);
    assertEquals("3 tasks", summary.getText().toString());

    CheckBox upcoming = activity.findViewById(R.id.check_upcoming_only);
    upcoming.setChecked(true);
    assertEquals("2 tasks", summary.getText().toString());
    upcoming.setChecked(false);
    assertEquals("3 tasks", summary.getText().toString());

    service.completeTask(urgent.id());
    activity.refreshAll();
    assertEquals("2 tasks", summary.getText().toString());
    assertTrue(service.canUndo());

    activity.onOptionsItemSelected(new RoboMenuItem(R.id.menu_undo));
    assertEquals("3 tasks", summary.getText().toString());
  }

  @Test
  public void mainActivity_filtersByProjectSavesExportStateAndCleansUpListener()
      throws IOException {
    var controller = Robolectric.buildActivity(MainActivity.class).create().start().resume();
    MainActivity activity = controller.get();
    ChecklistService service = ChecklistApp.from(activity).service();
    Project general = service.listProjects().get(0);
    Project second = service.createProject("Home");
    Category high = service.listCategories().get(0);
    service.createTask("Work task", general.id(), high.id(), null);
    service.createTask("Home task", second.id(), high.id(), null);
    activity.refreshAll();

    TextView summary = activity.findViewById(R.id.text_task_summary);
    assertEquals("2 tasks", summary.getText().toString());
    Spinner projSpinner = activity.findViewById(R.id.spinner_project_filter);
    projSpinner.setSelection(2);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    assertEquals("1 task", summary.getText().toString());

    activity.requestSafExport("log.csv", "text/csv", "a,b,c");
    Bundle pendingState = new Bundle();
    controller.saveInstanceState(pendingState);
    assertEquals("a,b,c", pendingState.getString("pending_export_payload"));

    activity.writeExportUri(null);
    Bundle clearedState = new Bundle();
    controller.saveInstanceState(clearedState).destroy();
    assertFalse(clearedState.containsKey("pending_export_payload"));
  }

  @Test
  public void mainActivity_opensAllDialogsAndFabWithoutError() {
    MainActivity activity = Robolectric.buildActivity(MainActivity.class).create().start().get();
    activity.findViewById(R.id.fab_new_task).performClick();
    Dialog fabDialog = ShadowDialog.getLatestDialog();
    assertNotNull(fabDialog);
    fabDialog.dismiss();

    java.util.Map<Integer, String> expectedScreens =
        java.util.Map.of(
            R.id.menu_notes, com.gavel.checklist.android.ui.screens.NotesActivity.class.getName(),
            R.id.menu_templates,
                com.gavel.checklist.android.ui.screens.TemplatesActivity.class.getName(),
            R.id.menu_recurring,
                com.gavel.checklist.android.ui.screens.RecurringTasksActivity.class.getName(),
            R.id.menu_projects,
                com.gavel.checklist.android.ui.screens.ProjectsActivity.class.getName(),
            R.id.menu_categories,
                com.gavel.checklist.android.ui.screens.CategoriesActivity.class.getName(),
            R.id.menu_completed_log,
                com.gavel.checklist.android.ui.screens.CompletedLogActivity.class.getName(),
            R.id.menu_settings,
                com.gavel.checklist.android.ui.screens.SettingsActivity.class.getName(),
            R.id.menu_about,
                com.gavel.checklist.android.ui.screens.HelpAboutActivity.class.getName());
    for (var entry : expectedScreens.entrySet()) {
      assertTrue(activity.onOptionsItemSelected(new RoboMenuItem(entry.getKey())));
      android.content.Intent started = Shadows.shadowOf(activity).getNextStartedActivity();
      assertNotNull(started);
      assertEquals(entry.getValue(), started.getComponent().getClassName());
    }
  }

  @Test
  public void templatesDialog_newTemplateAddReorderEditAndSave_succeedsWithoutCrash()
      throws IOException {
    MainActivity activity = Robolectric.buildActivity(MainActivity.class).create().start().get();
    com.gavel.checklist.android.ui.dialogs.TemplatesDialog.show(
        activity, ChecklistApp.from(activity).service(), activity::refreshAll);

    AlertDialog listDialog = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(listDialog);
    clickDialogButton(listDialog, DialogInterface.BUTTON_NEUTRAL);

    AlertDialog editorDialog = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(editorDialog);
    EditText nameField = findFirstEditText(editorDialog.getWindow().getDecorView());
    assertNotNull(nameField);
    nameField.setText("Morning Routine");

    clickDialogButton(editorDialog, DialogInterface.BUTTON_NEUTRAL);
    addDraftItem("Review inbox");

    AlertDialog reopenedEditor = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(reopenedEditor);
    clickDialogButton(reopenedEditor, DialogInterface.BUTTON_NEUTRAL);
    addDraftItem("Temp item");

    AlertDialog twoItemsEditor = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(twoItemsEditor);
    EditText reopenedName = findFirstEditText(twoItemsEditor.getWindow().getDecorView());
    assertNotNull(reopenedName);
    assertEquals("Morning Routine", reopenedName.getText().toString());
    reorderDeleteEditAndSaveTemplate(twoItemsEditor);
    ChecklistService service = ChecklistApp.from(activity).service();
    List<TaskTemplate> templates = service.listTemplates();
    assertEquals(1, templates.size());
    assertEquals("Morning Routine", templates.get(0).name());
    assertEquals(1, templates.get(0).items().size());
    assertEquals("Triage inbox", templates.get(0).items().get(0).title());
  }

  private void reorderDeleteEditAndSaveTemplate(AlertDialog twoItemsEditor) {
    clickButtonByText(twoItemsEditor.getWindow().getDecorView(), "↑");
    AlertDialog reorderedEditor = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(reorderedEditor);
    tapTextStartingWith(reorderedEditor.getWindow().getDecorView(), "1. Temp item");
    clickDialogButton((AlertDialog) ShadowDialog.getLatestDialog(), DialogInterface.BUTTON_NEUTRAL);
    AlertDialog remainingEditor = (AlertDialog) ShadowDialog.getLatestDialog();
    tapTextStartingWith(remainingEditor.getWindow().getDecorView(), "1. Review inbox");
    AlertDialog editItemDialog = (AlertDialog) ShadowDialog.getLatestDialog();
    EditText editTitleField = findFirstEditText(editItemDialog.getWindow().getDecorView());
    assertNotNull(editTitleField);
    assertEquals("Review inbox", editTitleField.getText().toString());
    editTitleField.setText("Triage inbox");
    clickDialogButton(editItemDialog, DialogInterface.BUTTON_POSITIVE);
    clickDialogButton(
        (AlertDialog) ShadowDialog.getLatestDialog(), DialogInterface.BUTTON_POSITIVE);
    ShadowDialog.getLatestDialog().dismiss();
  }

  private static void tapTextStartingWith(View root, String prefix) {
    TextView found = findTextStartingWith(root, prefix);
    assertNotNull(found);
    found.performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
  }

  private static TextView findTextStartingWith(View root, String prefix) {
    if (root instanceof TextView tv
        && !(root instanceof Button)
        && tv.getText().toString().startsWith(prefix)) {
      return tv;
    }
    if (root instanceof ViewGroup group) {
      for (int i = 0; i < group.getChildCount(); i++) {
        TextView found = findTextStartingWith(group.getChildAt(i), prefix);
        if (found != null) {
          return found;
        }
      }
    }
    return null;
  }

  private static void clickButtonByText(View root, String text) {
    Button found = findButtonByText(root, text);
    assertNotNull(found);
    found.performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
  }

  private static Button findButtonByText(View root, String text) {
    if (root instanceof Button btn && btn.isEnabled() && text.contentEquals(btn.getText())) {
      return btn;
    }
    if (root instanceof ViewGroup group) {
      for (int i = 0; i < group.getChildCount(); i++) {
        Button found = findButtonByText(group.getChildAt(i), text);
        if (found != null) {
          return found;
        }
      }
    }
    return null;
  }

  private static void addDraftItem(String title) {
    AlertDialog addItemDialog = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(addItemDialog);
    EditText itemTitleField = findFirstEditText(addItemDialog.getWindow().getDecorView());
    assertNotNull(itemTitleField);
    itemTitleField.setText(title);
    clickDialogButton(addItemDialog, DialogInterface.BUTTON_POSITIVE);
  }

  private static void clickDialogButton(AlertDialog dialog, int whichButton) {
    dialog.getButton(whichButton).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
  }

  private static EditText findFirstEditText(View root) {
    if (root instanceof EditText editText) {
      return editText;
    }
    if (root instanceof ViewGroup group) {
      for (int i = 0; i < group.getChildCount(); i++) {
        EditText found = findFirstEditText(group.getChildAt(i));
        if (found != null) {
          return found;
        }
      }
    }
    return null;
  }
}
