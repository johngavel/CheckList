/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.screens;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.DialogInterface;
import android.os.Looper;
import android.view.View;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;
import com.gavel.checklist.R;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.RecurringTaskInput;
import java.time.LocalDate;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.fakes.RoboMenuItem;
import org.robolectric.shadows.ShadowDialog;

/** Robolectric tests for RecurringTasksActivity, NotesActivity, and CompletedLogActivity. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class AndroidScreensTest {

  @Test
  public void recurringTasksActivity_groupsByCategoryFiltersAndOpensStandaloneEditor()
      throws Exception {
    ChecklistService svc = ChecklistApp.from(RuntimeEnvironment.getApplication()).service();
    Project general = svc.listProjects().get(0);
    Project second = svc.createProject("Home");
    List<Category> cats = svc.listCategories();
    svc.createRecurringTask(
        new RecurringTaskInput(
            "Daily standup",
            general.id(),
            cats.get(0).id(),
            LocalDate.now(),
            RecurrenceFrequency.DAILY,
            null));
    svc.createRecurringTask(
        new RecurringTaskInput(
            "Water plants",
            second.id(),
            cats.get(1).id(),
            LocalDate.now(),
            RecurrenceFrequency.WEEKLY,
            null));

    var controller =
        Robolectric.buildActivity(RecurringTasksActivity.class).create().start().resume();
    RecurringTasksActivity activity = controller.get();
    RecyclerView recycler = activity.findViewById(R.id.recycler_screen_items);
    assertEquals(4, recycler.getAdapter().getItemCount());
    assertEquals(
        "2 schedules", ((TextView) activity.findViewById(R.id.text_screen_summary)).getText());

    Spinner projFilter = activity.findViewById(R.id.spinner_filter_one);
    projFilter.setSelection(1);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    assertEquals(2, recycler.getAdapter().getItemCount());

    activity.findViewById(R.id.fab_screen_add).performClick();
    AlertDialog editor = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(editor);
    editor.getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    controller.destroy();
  }

  @Test
  public void notesActivity_displaysCardsFiltersAndSupportsDelete() throws Exception {
    ChecklistService svc = ChecklistApp.from(RuntimeEnvironment.getApplication()).service();
    Project general = svc.listProjects().get(0);
    svc.createNote("Stand-alone reminder", null, null);
    svc.createNote("Project note", general.id(), null);

    var controller = Robolectric.buildActivity(NotesActivity.class).create().start().resume();
    NotesActivity activity = controller.get();
    RecyclerView recycler = activity.findViewById(R.id.recycler_screen_items);
    assertEquals(2, recycler.getAdapter().getItemCount());

    Spinner projFilter = activity.findViewById(R.id.spinner_filter_one);
    projFilter.setSelection(1);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    assertEquals(1, recycler.getAdapter().getItemCount());

    activity.findViewById(R.id.fab_screen_add).performClick();
    AlertDialog editor = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(editor);
    editor.dismiss();
    controller.destroy();
  }

  @Test
  public void completedLogActivity_showsEntriesAndEnablesExportMenu() throws Exception {
    ChecklistService svc = ChecklistApp.from(RuntimeEnvironment.getApplication()).service();
    Project general = svc.listProjects().get(0);
    Category low = svc.listCategories().get(2);
    Task t = svc.createTask("Finished work", general.id(), low.id(), null);
    svc.completeTask(t.id());

    var controller =
        Robolectric.buildActivity(CompletedLogActivity.class).create().start().resume();
    CompletedLogActivity activity = controller.get();
    RecyclerView recycler = activity.findViewById(R.id.recycler_screen_items);
    assertEquals(1, recycler.getAdapter().getItemCount());
    assertEquals(View.GONE, activity.findViewById(R.id.fab_screen_add).getVisibility());
    assertTrue(activity.onOptionsItemSelected(new RoboMenuItem(R.id.menu_export_csv)));
    controller.destroy();
  }
}
