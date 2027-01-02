/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import com.gavel.checklist.android.MainActivity;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.service.ChecklistService;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

/**
 * Headless XML-to-PNG layout mockup generator using Robolectric Native Graphics (Skia).
 *
 * <p>Renders the XML layouts and populated {@link MainActivity} states at 1080x2400 (xxhdpi phone)
 * into {@code android-app/build/mockups/} for quick visual preview in VS Code without KVM or an
 * Android emulator.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w360dp-h800dp-xxhdpi")
public class UiMockupTest {

  private static final int PHONE_WIDTH_PX = 1080;
  private static final int PHONE_HEIGHT_PX = 2400;
  private static final int PNG_QUALITY = 100;

  @Test
  public void renderXmlLayoutMockups() throws IOException {
    Context themedContext =
        new ContextThemeWrapper(
            RuntimeEnvironment.getApplication(), R.style.Theme_CascadeChecklist);
    LayoutInflater inflater = LayoutInflater.from(themedContext);
    int backgroundColor = ContextCompat.getColor(themedContext, R.color.canvas_bg);

    View mainXml = inflater.inflate(R.layout.activity_main, null, false);
    assertValidPng(renderFixedPhonePng(mainXml, backgroundColor, "activity_main.png"));

    View headerXml = inflater.inflate(R.layout.item_category_header, null, false);
    ((TextView) headerXml.findViewById(R.id.text_category_title)).setText("High Priority");
    ((TextView) headerXml.findViewById(R.id.text_category_count)).setText("3 tasks");
    assertValidPng(renderWrappedWidthPng(headerXml, backgroundColor, "item_category_header.png"));

    View rowXml = inflater.inflate(R.layout.item_task_row, null, false);
    TextView dueView = rowXml.findViewById(R.id.text_task_due);
    dueView.setText("01/05/2027");
    dueView.setBackgroundResource(R.drawable.bg_pill);
    dueView.setTextColor(ContextCompat.getColor(themedContext, R.color.soon_fg));
    TextView projView = rowXml.findViewById(R.id.text_task_project);
    projView.setText("Release");
    ((TextView) rowXml.findViewById(R.id.text_task_title))
        .setText("Verify signed Android APK and desktop DEB package");
    assertValidPng(renderWrappedWidthPng(rowXml, backgroundColor, "item_task_row.png"));
  }

  @Test
  public void renderMainActivityEmptyStateMockup() throws IOException {
    ActivityController<MainActivity> controller =
        Robolectric.buildActivity(MainActivity.class).create().start().resume().visible();
    try {
      MainActivity activity = controller.get();
      View contentRoot = activity.findViewById(android.R.id.content);
      int backgroundColor = ContextCompat.getColor(activity, R.color.canvas_bg);

      Path pngPath = renderFixedPhonePng(contentRoot, backgroundColor, "main_empty_state.png");
      assertValidPng(pngPath);
    } finally {
      controller.pause().stop().destroy();
    }
  }

  @Test
  public void renderMainActivityPopulatedTasksMockup() throws IOException {
    ActivityController<MainActivity> controller =
        Robolectric.buildActivity(MainActivity.class).create().start().resume().visible();
    try {
      MainActivity activity = controller.get();
      seedPreviewTasks(ChecklistApp.from(activity).service());
      activity.refreshAll();
      ShadowLooper.idleMainLooper();

      View contentRoot = activity.findViewById(android.R.id.content);
      int backgroundColor = ContextCompat.getColor(activity, R.color.canvas_bg);

      Path pngPath = renderFixedPhonePng(contentRoot, backgroundColor, "main_populated_tasks.png");
      assertValidPng(pngPath);
    } finally {
      controller.pause().stop().destroy();
    }
  }

  @Test
  @Config(sdk = 34, qualifiers = "w360dp-h800dp-night-xxhdpi")
  public void renderDarkModePopulatedTasksMockup() throws IOException {
    AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
    ActivityController<MainActivity> controller =
        Robolectric.buildActivity(MainActivity.class).create().start().resume().visible();
    try {
      MainActivity activity = controller.get();
      seedPreviewTasks(ChecklistApp.from(activity).service());
      activity.refreshAll();
      ShadowLooper.idleMainLooper();

      View contentRoot = activity.findViewById(android.R.id.content);
      int backgroundColor = ContextCompat.getColor(activity, R.color.canvas_bg);

      Path pngPath =
          renderFixedPhonePng(contentRoot, backgroundColor, "main_populated_tasks_dark.png");
      assertValidPng(pngPath);
    } finally {
      controller.pause().stop().destroy();
      AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }
  }

  private static void seedPreviewTasks(ChecklistService service) throws IOException {
    Project general = service.listProjects().get(0);
    Project release = service.createProject("Release");
    Project home = service.createProject("Home");
    List<Category> categories = service.listCategories();
    Category firstCat = categories.get(0);
    Category secondCat = categories.size() > 1 ? categories.get(1) : firstCat;
    LocalDate today = LocalDate.now();

    service.createTask(
        "Submit final changelog & release notes", release.id(), firstCat.id(), today.minusDays(2));
    service.createTask(
        "Review Google Drive sync conflict flow", release.id(), firstCat.id(), today);
    service.createTask(
        "Prepare weekend equipment checklist", home.id(), firstCat.id(), today.plusDays(3));
    service.createTask(
        "Archive completed Q4 notes", general.id(), secondCat.id(), today.plusDays(14));
    service.createTask("Brainstorm recurring templates", general.id(), secondCat.id(), null);
  }

  static Path renderFixedPhonePng(View view, int backgroundColor, String fileName)
      throws IOException {
    ShadowLooper.idleMainLooper();
    int widthSpec = View.MeasureSpec.makeMeasureSpec(PHONE_WIDTH_PX, View.MeasureSpec.EXACTLY);
    int heightSpec = View.MeasureSpec.makeMeasureSpec(PHONE_HEIGHT_PX, View.MeasureSpec.EXACTLY);
    view.measure(widthSpec, heightSpec);
    view.layout(0, 0, PHONE_WIDTH_PX, PHONE_HEIGHT_PX);
    ShadowLooper.idleMainLooper();
    return drawAndWritePng(view, PHONE_WIDTH_PX, PHONE_HEIGHT_PX, backgroundColor, fileName);
  }

  private static Path renderWrappedWidthPng(View view, int backgroundColor, String fileName)
      throws IOException {
    ShadowLooper.idleMainLooper();
    int widthSpec = View.MeasureSpec.makeMeasureSpec(PHONE_WIDTH_PX, View.MeasureSpec.EXACTLY);
    int heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
    view.measure(widthSpec, heightSpec);
    int measuredHeight = Math.max(1, view.getMeasuredHeight());
    view.layout(0, 0, PHONE_WIDTH_PX, measuredHeight);
    ShadowLooper.idleMainLooper();
    return drawAndWritePng(view, PHONE_WIDTH_PX, measuredHeight, backgroundColor, fileName);
  }

  private static Path drawAndWritePng(
      View view, int widthPx, int heightPx, int backgroundColor, String fileName)
      throws IOException {
    Path mockupDir = resolveMockupDir();
    Files.createDirectories(mockupDir);
    Path outFile = mockupDir.resolve(fileName);

    Bitmap bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888);
    try {
      Canvas canvas = new Canvas(bitmap);
      canvas.drawColor(backgroundColor);
      view.draw(canvas);
      assertEquals(widthPx, bitmap.getWidth());
      assertEquals(heightPx, bitmap.getHeight());
      try (OutputStream out = Files.newOutputStream(outFile)) {
        assertTrue(
            "Failed to compress PNG: " + fileName,
            bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, out));
      }
    } finally {
      bitmap.recycle();
    }
    return outFile;
  }

  private static Path resolveMockupDir() {
    Path cwd = Paths.get("").toAbsolutePath().normalize();
    Path nestedAndroidApp = cwd.resolve("android-app");
    if (Files.isDirectory(nestedAndroidApp)) {
      return nestedAndroidApp.resolve("build").resolve("mockups");
    }
    return cwd.resolve("build").resolve("mockups");
  }

  static void assertValidPng(Path pngPath) throws IOException {
    assertTrue("Expected PNG file to exist: " + pngPath, Files.isRegularFile(pngPath));
    byte[] bytes = Files.readAllBytes(pngPath);
    assertTrue("Expected non-empty PNG file: " + pngPath, bytes.length > 100);
    assertEquals((byte) 0x89, bytes[0]);
    assertEquals((byte) 'P', bytes[1]);
    assertEquals((byte) 'N', bytes[2]);
    assertEquals((byte) 'G', bytes[3]);
  }

  @Test
  public void renderRecurringTasksScreenMockup() throws IOException {
    var app = ChecklistApp.from(RuntimeEnvironment.getApplication());
    ChecklistService service = app.service();
    Project proj = service.listProjects().get(0);
    List<Category> cats = service.listCategories();
    service.createRecurringTask(
        new com.gavel.checklist.core.service.RecurringTaskInput(
            "Review sprint backlog",
            proj.id(),
            cats.get(0).id(),
            LocalDate.now(),
            com.gavel.checklist.core.model.RecurrenceFrequency.WEEKLY,
            null));
    var controller =
        Robolectric.buildActivity(
                com.gavel.checklist.android.ui.screens.RecurringTasksActivity.class)
            .create()
            .start()
            .resume()
            .visible();
    try {
      var activity = controller.get();
      View contentRoot = activity.findViewById(android.R.id.content);
      int backgroundColor = ContextCompat.getColor(activity, R.color.canvas_bg);
      assertValidPng(renderFixedPhonePng(contentRoot, backgroundColor, "recurring_screen.png"));
    } finally {
      controller.pause().stop().destroy();
    }
  }
}
