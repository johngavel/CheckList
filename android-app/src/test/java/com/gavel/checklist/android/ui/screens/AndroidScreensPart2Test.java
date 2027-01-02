/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.screens;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import com.gavel.checklist.R;
import com.gavel.checklist.android.app.AndroidPreferences;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.service.ChecklistService;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.fakes.RoboMenuItem;

/** Robolectric tests for Templates, Categories, Projects, Settings, HelpAbout, and TextViewer. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class AndroidScreensPart2Test {

  @Test
  public void templatesAndDetailActivity_displaysTemplatesAndSavesDraft() throws Exception {
    ChecklistService svc = ChecklistApp.from(RuntimeEnvironment.getApplication()).service();
    Project general = svc.listProjects().get(0);
    Category high = svc.listCategories().get(0);
    svc.createTemplate("Sprint", List.of(new TemplateItem("Kickoff", general.id(), high.id(), 0)));

    var listCtrl = Robolectric.buildActivity(TemplatesActivity.class).create().start().resume();
    RecyclerView recycler = listCtrl.get().findViewById(R.id.recycler_screen_items);
    assertEquals(1, recycler.getAdapter().getItemCount());
    listCtrl.get().findViewById(R.id.fab_screen_add).performClick();
    Intent detailIntent = Shadows.shadowOf(listCtrl.get()).getNextStartedActivity();
    assertEquals(
        TemplateDetailActivity.class.getName(), detailIntent.getComponent().getClassName());
    listCtrl.destroy();

    var detailCtrl =
        Robolectric.buildActivity(TemplateDetailActivity.class).create().start().resume();
    TemplateDetailActivity detail = detailCtrl.get();
    EditText nameField = detail.findViewById(R.id.edit_template_name);
    nameField.setText("Release Prep");
    addDraftItemToDetail(detail, "Tag release");
    assertTrue(detail.onOptionsItemSelected(new RoboMenuItem(R.id.menu_template_save)));
    assertEquals(2, svc.listTemplates().size());
    detailCtrl.destroy();
  }

  private static void addDraftItemToDetail(TemplateDetailActivity detail, String title) {
    detail.findViewById(R.id.fab_add_template_item).performClick();
    var addItemDialog =
        (androidx.appcompat.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
    assertNotNull(addItemDialog);
    EditText itemTitle = findFirstEditText(addItemDialog.getWindow().getDecorView());
    assertNotNull(itemTitle);
    itemTitle.setText(title);
    addItemDialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
  }

  private static EditText findFirstEditText(android.view.View root) {
    if (root instanceof EditText et) {
      return et;
    }
    if (root instanceof android.view.ViewGroup group) {
      for (int i = 0; i < group.getChildCount(); i++) {
        EditText found = findFirstEditText(group.getChildAt(i));
        if (found != null) {
          return found;
        }
      }
    }
    return null;
  }

  @Test
  public void categoriesAndProjectsActivities_renderCardsAndRespectGeneralGuard() {
    var catCtrl = Robolectric.buildActivity(CategoriesActivity.class).create().start().resume();
    RecyclerView catList = catCtrl.get().findViewById(R.id.recycler_screen_items);
    assertEquals(4, catList.getAdapter().getItemCount());
    catCtrl.destroy();

    var projCtrl = Robolectric.buildActivity(ProjectsActivity.class).create().start().resume();
    RecyclerView projList = projCtrl.get().findViewById(R.id.recycler_screen_items);
    assertEquals(1, projList.getAdapter().getItemCount());
    projCtrl.destroy();
  }

  @Test
  public void settingsHelpAboutAndTextViewerActivities_workEndToEnd() throws Exception {
    var settingsCtrl = Robolectric.buildActivity(SettingsActivity.class).create().start().resume();
    SettingsActivity settings = settingsCtrl.get();
    RadioGroup themeGroup = settings.findViewById(R.id.radio_theme_group);
    themeGroup.check(R.id.radio_theme_dark);
    assertEquals(
        AndroidPreferences.THEME_DARK, ChecklistApp.from(settings).preferences().themeMode());
    assertFalse(settings.findViewById(R.id.button_settings_disconnect).isEnabled());
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    settingsCtrl.destroy();

    var aboutCtrl = Robolectric.buildActivity(HelpAboutActivity.class).create().start().resume();
    aboutCtrl.get().findViewById(R.id.button_about_licenses).performClick();
    Intent viewerIntent = Shadows.shadowOf(aboutCtrl.get()).getNextStartedActivity();
    assertNotNull(viewerIntent);
    assertEquals(TextViewerActivity.class.getName(), viewerIntent.getComponent().getClassName());
    aboutCtrl.destroy();

    var viewerCtrl =
        Robolectric.buildActivity(TextViewerActivity.class, viewerIntent).create().start().resume();
    TextView body = viewerCtrl.get().findViewById(R.id.text_viewer_body);
    long deadline = System.currentTimeMillis() + 2000L;
    while ("Loading...".contentEquals(body.getText()) && System.currentTimeMillis() < deadline) {
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
      Thread.sleep(10L);
    }
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    assertTrue(body.getText().toString().contains("Apache"));
    assertTrue(viewerCtrl.get().onOptionsItemSelected(new RoboMenuItem(R.id.menu_viewer_copy)));
    viewerCtrl.destroy();
  }
}
