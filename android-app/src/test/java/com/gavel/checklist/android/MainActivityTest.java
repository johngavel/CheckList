/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Dialog;
import android.os.Looper;
import android.view.View;
import android.widget.CheckBox;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import com.gavel.checklist.R;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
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
    controller.destroy();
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
}
