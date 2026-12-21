/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Dialog;
import android.view.View;
import android.widget.CheckBox;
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

    activity.refreshAll();
    assertEquals(View.GONE, emptyState.getVisibility());
    assertEquals(View.VISIBLE, recycler.getVisibility());
    TextView summary = activity.findViewById(R.id.text_task_summary);
    assertEquals("2 tasks", summary.getText().toString());

    CheckBox upcoming = activity.findViewById(R.id.check_upcoming_only);
    upcoming.setChecked(true);
    assertEquals("1 task", summary.getText().toString());
    upcoming.setChecked(false);
    assertEquals("2 tasks", summary.getText().toString());

    service.completeTask(urgent.id());
    activity.refreshAll();
    assertEquals("1 task", summary.getText().toString());
    assertTrue(service.canUndo());

    activity.onOptionsItemSelected(new RoboMenuItem(R.id.menu_undo));
    assertEquals("2 tasks", summary.getText().toString());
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
}
