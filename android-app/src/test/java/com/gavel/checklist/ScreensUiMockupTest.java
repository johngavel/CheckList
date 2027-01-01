/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist;

import static org.junit.Assert.assertNotNull;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import androidx.core.content.ContextCompat;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.android.ui.screens.CategoriesActivity;
import com.gavel.checklist.android.ui.screens.CompletedLogActivity;
import com.gavel.checklist.android.ui.screens.HelpAboutActivity;
import com.gavel.checklist.android.ui.screens.NotesActivity;
import com.gavel.checklist.android.ui.screens.ProjectsActivity;
import com.gavel.checklist.android.ui.screens.SettingsActivity;
import com.gavel.checklist.android.ui.screens.TemplateDetailActivity;
import com.gavel.checklist.android.ui.screens.TemplatesActivity;
import com.gavel.checklist.android.ui.screens.TextViewerActivity;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.service.ChecklistService;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

/**
 * Headless XML-to-PNG mockup generator for all secondary Android full-screen Activities using
 * Robolectric Native Graphics (Skia).
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w360dp-h800dp-xxhdpi")
public class ScreensUiMockupTest {

  @Test
  public void renderNotesAndCompletedLogMockups() throws IOException {
    ChecklistService service = ChecklistApp.from(RuntimeEnvironment.getApplication()).service();
    Project general = service.listProjects().get(0);
    Project release = service.createProject("Release");
    Project home = service.createProject("Home");
    List<Category> cats = service.listCategories();
    Category high = cats.get(0);
    Category finalCat = cats.get(cats.size() - 1);

    service.createNote("Confirm Android APK signature before tagging", release.id(), high.id());
    service.createNote("Order replacement furnace filters before winter", home.id(), null);
    service.createNote("Review backup rotation weekly", null, null);
    renderActivityMockup(NotesActivity.class, "notes_screen.png");

    LocalDate today = LocalDate.now();
    Task t1 = service.createTask("Publish v0.1.8 changelog", release.id(), finalCat.id(), today);
    Task t2 = service.createTask("Verify desktop DEB install", home.id(), finalCat.id(), today);
    Task t3 = service.createTask("Archive Q4 notes", general.id(), finalCat.id(), null);
    service.completeTask(t1.id());
    service.completeTask(t2.id());
    service.completeTask(t3.id());
    renderActivityMockup(CompletedLogActivity.class, "completed_log_screen.png");
  }

  @Test
  public void renderTemplatesAndDetailMockups() throws IOException {
    ChecklistService service = ChecklistApp.from(RuntimeEnvironment.getApplication()).service();
    Project release = service.createProject("Release");
    Project home = service.createProject("Home");
    List<Category> cats = service.listCategories();
    Category high = cats.get(0);
    Category medium = cats.size() > 1 ? cats.get(1) : high;

    TaskTemplate releaseTpl =
        service.createTemplate(
            "Release Checklist",
            List.of(
                new TemplateItem("Run ./ci.sh verification", release.id(), high.id(), 0),
                new TemplateItem("Draft release notes", release.id(), medium.id(), 1),
                new TemplateItem("Tag & publish release", release.id(), high.id(), 2)));
    service.createTemplate(
        "Weekend Prep",
        List.of(
            new TemplateItem("Check weather forecast", home.id(), high.id(), 0),
            new TemplateItem("Pack gear", home.id(), medium.id(), 1)));
    renderActivityMockup(TemplatesActivity.class, "templates_screen.png");

    Intent detailIntent =
        new Intent(RuntimeEnvironment.getApplication(), TemplateDetailActivity.class);
    detailIntent.putExtra(TemplateDetailActivity.EXTRA_TEMPLATE_ID, releaseTpl.id());
    renderActivityMockup(TemplateDetailActivity.class, detailIntent, "template_detail_screen.png");
  }

  @Test
  public void renderCategoriesAndProjectsMockups() throws IOException {
    ChecklistApp app = ChecklistApp.from(RuntimeEnvironment.getApplication());
    ChecklistService service = app.service();
    renderActivityMockup(CategoriesActivity.class, "categories_screen.png");

    service.createProject("Release");
    service.createProject("Home");
    List<Project> allProjects = new ArrayList<>(app.repository().loadProjects());
    allProjects.add(
        new Project(
            UUID.randomUUID().toString(),
            "Family Groceries",
            "shared-folder-demo",
            Instant.now(),
            false));
    app.repository().saveProjects(allProjects, Instant.now());
    renderActivityMockup(ProjectsActivity.class, "projects_screen.png");
  }

  @Test
  public void renderSettingsHelpAndTextViewerMockups() throws IOException {
    renderActivityMockup(SettingsActivity.class, "settings_screen.png");

    Intent viewerIntent;
    ActivityController<HelpAboutActivity> aboutCtrl =
        Robolectric.buildActivity(HelpAboutActivity.class).create().start().resume().visible();
    try {
      HelpAboutActivity about = aboutCtrl.get();
      ShadowLooper.idleMainLooper();
      View contentRoot = about.findViewById(android.R.id.content);
      int bg = ContextCompat.getColor(about, R.color.canvas_bg);
      Path pngPath = UiMockupTest.renderFixedPhonePng(contentRoot, bg, "help_about_screen.png");
      UiMockupTest.assertValidPng(pngPath);
      about.findViewById(R.id.button_about_quick_help).performClick();
      viewerIntent = Shadows.shadowOf(about).getNextStartedActivity();
      assertNotNull(viewerIntent);
    } finally {
      aboutCtrl.pause().stop().destroy();
    }
    renderActivityMockup(TextViewerActivity.class, viewerIntent, "text_viewer_screen.png");
  }

  private static <T extends Activity> void renderActivityMockup(
      Class<T> activityClass, String fileName) throws IOException {
    renderActivityMockup(activityClass, null, fileName);
  }

  private static <T extends Activity> void renderActivityMockup(
      Class<T> activityClass, Intent intent, String fileName) throws IOException {
    ActivityController<T> controller =
        (intent == null
                ? Robolectric.buildActivity(activityClass)
                : Robolectric.buildActivity(activityClass, intent))
            .create()
            .start()
            .resume()
            .visible();
    try {
      T activity = controller.get();
      ShadowLooper.idleMainLooper();
      View contentRoot = activity.findViewById(android.R.id.content);
      int backgroundColor = ContextCompat.getColor(activity, R.color.canvas_bg);
      Path pngPath = UiMockupTest.renderFixedPhonePng(contentRoot, backgroundColor, fileName);
      UiMockupTest.assertValidPng(pngPath);
    } finally {
      controller.pause().stop().destroy();
    }
  }
}
