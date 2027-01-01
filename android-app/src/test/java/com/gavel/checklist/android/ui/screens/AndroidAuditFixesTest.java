/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.screens;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.DialogInterface;
import android.view.View;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;
import com.gavel.checklist.R;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.android.app.DiagnosticLogManager;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.RecurringTaskInput;
import com.gavel.checklist.core.storage.SeedData;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

/** Robolectric regression tests for Phase-3 Android audit fixes (BUG-AND-47..57). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class AndroidAuditFixesTest {

  private static View itemViewAt(RecyclerView recycler, int position) {
    recycler.measure(
        View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY));
    recycler.layout(0, 0, 1080, 1920);
    RecyclerView.ViewHolder vh = recycler.findViewHolderForAdapterPosition(position);
    assertNotNull(vh);
    return vh.itemView;
  }

  @Test
  public void categoriesAdapter_showsDetachOnChainTailAndDisablesInvalidMoveButtons()
      throws Exception {
    ChecklistService svc = ChecklistApp.from(RuntimeEnvironment.getApplication()).service();
    List<Category> cats = svc.listCategories();
    svc.updateCategoryWaterfall(cats.get(0).id(), cats.get(0).sortOrder(), cats.get(1).id());
    svc.updateCategoryWaterfall(cats.get(1).id(), cats.get(1).sortOrder(), cats.get(2).id());

    var ctrl = Robolectric.buildActivity(CategoriesActivity.class).create().start().resume();
    RecyclerView recycler = ctrl.get().findViewById(R.id.recycler_screen_items);
    View headCard = itemViewAt(recycler, 1);
    assertFalse(headCard.findViewById(R.id.button_cat_up).isEnabled());
    assertTrue(headCard.findViewById(R.id.button_cat_down).isEnabled());
    assertEquals(View.VISIBLE, headCard.findViewById(R.id.button_cat_detach).getVisibility());

    View tailCard = itemViewAt(recycler, 3);
    assertTrue(tailCard.findViewById(R.id.button_cat_up).isEnabled());
    assertFalse(tailCard.findViewById(R.id.button_cat_down).isEnabled());
    assertEquals(View.VISIBLE, tailCard.findViewById(R.id.button_cat_detach).getVisibility());
    ctrl.destroy();
  }

  @Test
  public void projectsAdapter_allowsDeleteOnGeneralAndDisablesShareWhenSyncOff() {
    var ctrl = Robolectric.buildActivity(ProjectsActivity.class).create().start().resume();
    RecyclerView recycler = ctrl.get().findViewById(R.id.recycler_screen_items);
    View generalCard = itemViewAt(recycler, 0);
    assertEquals(
        View.VISIBLE, generalCard.findViewById(R.id.button_project_delete).getVisibility());
    assertFalse(generalCard.findViewById(R.id.button_project_share).isEnabled());
    ctrl.destroy();
  }

  @Test
  public void recurringActivity_usesSchedulePluralAndPersistsCollapseState() throws Exception {
    ChecklistApp app = ChecklistApp.from(RuntimeEnvironment.getApplication());
    ChecklistService svc = app.service();
    Category high = svc.listCategories().get(0);
    svc.createRecurringTask(
        new RecurringTaskInput(
            "Daily Check",
            SeedData.GENERAL_PROJECT_ID,
            high.id(),
            LocalDate.now(),
            RecurrenceFrequency.DAILY,
            null));

    var ctrl = Robolectric.buildActivity(RecurringTasksActivity.class).create().start().resume();
    RecyclerView recycler = ctrl.get().findViewById(R.id.recycler_screen_items);
    View header = itemViewAt(recycler, 0);
    TextView count = header.findViewById(R.id.text_category_count);
    assertTrue(count.getText().toString().contains("schedule"));
    header.performClick();
    assertTrue(app.preferences().collapsedCategoryIds().contains(high.id()));
    ctrl.destroy();
  }

  @Test
  public void notesEditDialog_offersDeleteButton() throws Exception {
    ChecklistService svc = ChecklistApp.from(RuntimeEnvironment.getApplication()).service();
    svc.createNote("Tap-to-delete note", null, null);
    var ctrl = Robolectric.buildActivity(NotesActivity.class).create().start().resume();
    RecyclerView recycler = ctrl.get().findViewById(R.id.recycler_screen_items);
    itemViewAt(recycler, 0).performClick();
    ShadowLooper.idleMainLooper();
    AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(dialog);
    assertEquals(View.VISIBLE, dialog.getButton(DialogInterface.BUTTON_NEUTRAL).getVisibility());
    dialog.dismiss();
    ctrl.destroy();
  }

  @Test
  public void diagnosticLogTail_capsLengthForBinderSafety() throws Exception {
    Path dir = RuntimeEnvironment.getApplication().getFilesDir().toPath().resolve("log-cap");
    Path logsDir = dir.resolve("logs");
    Files.createDirectories(logsDir);
    String longLine = "X".repeat(1000) + "\n";
    Files.write(
        logsDir.resolve("checklist.log"), longLine.repeat(60).getBytes(StandardCharsets.UTF_8));
    String tail = DiagnosticLogManager.readRecentLogTail(dir);
    assertTrue(tail.length() <= 33_000);
    assertTrue(tail.startsWith("... (truncated)"));
  }
}
