/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Dialog;
import android.content.DialogInterface;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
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
  public void mainActivity_opensAllDialogsAndFabWithoutError() {
    MainActivity activity = Robolectric.buildActivity(MainActivity.class).create().start().get();
    activity.findViewById(R.id.fab_new_task).performClick();
    Dialog fabDialog = ShadowDialog.getLatestDialog();
    assertNotNull(fabDialog);
    fabDialog.dismiss();

    int[] menuIds = {
      R.id.menu_notes,
      R.id.menu_templates,
      R.id.menu_recurring,
      R.id.menu_projects,
      R.id.menu_categories,
      R.id.menu_completed_log,
      R.id.menu_settings,
      R.id.menu_about
    };
    for (int id : menuIds) {
      assertTrue(activity.onOptionsItemSelected(new RoboMenuItem(id)));
      Dialog dialog = ShadowDialog.getLatestDialog();
      assertNotNull(dialog);
      dialog.dismiss();
    }
  }

  @Test
  public void templatesDialog_newTemplateAddItemAndSave_succeedsWithoutCrash() throws IOException {
    MainActivity activity = Robolectric.buildActivity(MainActivity.class).create().start().get();
    assertTrue(activity.onOptionsItemSelected(new RoboMenuItem(R.id.menu_templates)));

    AlertDialog listDialog = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(listDialog);
    clickDialogButton(listDialog, DialogInterface.BUTTON_NEUTRAL);

    AlertDialog editorDialog = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(editorDialog);
    EditText nameField = findFirstEditText(editorDialog.getWindow().getDecorView());
    assertNotNull(nameField);
    nameField.setText("Morning Routine");

    clickDialogButton(editorDialog, DialogInterface.BUTTON_NEGATIVE);

    AlertDialog addItemDialog = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(addItemDialog);
    EditText itemTitleField = findFirstEditText(addItemDialog.getWindow().getDecorView());
    assertNotNull(itemTitleField);
    itemTitleField.setText("Review inbox");
    clickDialogButton(addItemDialog, DialogInterface.BUTTON_POSITIVE);

    AlertDialog reopenedEditor = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(reopenedEditor);
    EditText reopenedName = findFirstEditText(reopenedEditor.getWindow().getDecorView());
    assertNotNull(reopenedName);
    assertEquals("Morning Routine", reopenedName.getText().toString());

    clickDialogButton(reopenedEditor, DialogInterface.BUTTON_POSITIVE);
    ShadowDialog.getLatestDialog().dismiss();

    ChecklistService service = ChecklistApp.from(activity).service();
    List<TaskTemplate> templates = service.listTemplates();
    assertEquals(1, templates.size());
    assertEquals("Morning Routine", templates.get(0).name());
    assertEquals(1, templates.get(0).items().size());
    assertEquals("Review inbox", templates.get(0).items().get(0).title());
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
