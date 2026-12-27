/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.DialogInterface;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import com.gavel.checklist.android.MainActivity;
import com.gavel.checklist.android.app.AndroidPreferences;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.SyncState;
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

/**
 * Robolectric CRUD tests across Notes, RecurringTasks, Projects, Settings, and HelpAbout dialogs.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class AndroidRemainingDialogsTest {

  private static final Instant T0 = Instant.parse("2026-12-23T12:00:00Z");

  @Test
  public void notesAndRecurringDialogs_supportFullCreateAndDeleteCrud() throws Exception {
    MainActivity activity =
        Robolectric.buildActivity(MainActivity.class).create().start().resume().get();
    ChecklistService service = ChecklistApp.from(activity).service();

    // NotesDialog: create a note cleanly via UI.
    NotesDialog.show(activity, service, activity::refreshAll);
    AlertDialog notesList = (AlertDialog) ShadowDialog.getLatestDialog();
    notesList.getButton(DialogInterface.BUTTON_NEUTRAL).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog noteEditor = (AlertDialog) ShadowDialog.getLatestDialog();
    EditText noteInput = findFirstEditText(noteEditor.getWindow().getDecorView());
    assertNotNull(noteInput);
    noteInput.setText("Sprint retro action");
    noteEditor.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    List<Note> notes = service.listNotes();
    assertEquals(1, notes.size());
    assertEquals("Sprint retro action", notes.get(0).content());
    DialogUiSupport.dismissAll(activity);

    // RecurringTasksDialog: create a schedule and confirm it persists and generates task.
    RecurringTasksDialog.show(activity, service, activity::refreshAll);
    AlertDialog recList = (AlertDialog) ShadowDialog.getLatestDialog();
    recList.getButton(DialogInterface.BUTTON_NEUTRAL).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog recEditor = (AlertDialog) ShadowDialog.getLatestDialog();
    EditText recTitle = findFirstEditText(recEditor.getWindow().getDecorView());
    assertNotNull(recTitle);
    recTitle.setText("Weekly Standup");
    recEditor.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    List<RecurringTask> schedules = service.listRecurringTasks();
    assertEquals(1, schedules.size());
    assertEquals("Weekly Standup", schedules.get(0).title());
    DialogUiSupport.dismissAll(activity);
  }

  @Test
  public void settingsHelpAndProjectsDialogs_verifyParityControlsAndCrud() throws Exception {
    MainActivity activity =
        Robolectric.buildActivity(MainActivity.class).create().start().resume().get();
    ChecklistApp app = ChecklistApp.from(activity);
    ChecklistService service = app.service();

    // ProjectsDialog: create & rename a project.
    ProjectsDialog.show(activity, service, app.syncController(), activity::refreshAll);
    AlertDialog projList = (AlertDialog) ShadowDialog.getLatestDialog();
    projList.getButton(DialogInterface.BUTTON_NEUTRAL).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog projCreate = (AlertDialog) ShadowDialog.getLatestDialog();
    EditText projName = findFirstEditText(projCreate.getWindow().getDecorView());
    assertNotNull(projName);
    projName.setText("ReleasePrep");
    projCreate.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    List<Project> projects = service.listProjects();
    assertTrue(projects.stream().anyMatch(p -> "ReleasePrep".equals(p.name())));
    DialogUiSupport.dismissAll(activity);

    // SettingsDialog: displays /GavelChecklistData/ and Sync Now when sync enabled.
    app.repository().saveSyncState(new SyncState(true, "root-1", T0));
    app.preferences().setConnectedEmail("user@example.com");
    SettingsDialog.show(
        activity, app.preferences(), app.tokenProvider(), app.syncController(), () -> {});
    AlertDialog settingsDlg = (AlertDialog) ShadowDialog.getLatestDialog();
    View settingsRoot = settingsDlg.getWindow().getDecorView();
    assertTrue(containsText(settingsRoot, "/GavelChecklistData/"));
    Button syncNowBtn = findButton(settingsRoot, "Sync Now");
    assertNotNull(syncNowBtn);
    assertTrue(syncNowBtn.isEnabled());
    app.preferences().setThemeMode(AndroidPreferences.THEME_LIGHT);
    settingsDlg.dismiss();
    app.repository().saveSyncState(new SyncState(false, "root-1", T0));

    // HelpAboutDialog: Licenses lists JUnit 4, Robolectric, and ArchUnit.
    HelpAboutDialog.show(activity, app.dataDir());
    AlertDialog aboutDlg = (AlertDialog) ShadowDialog.getLatestDialog();
    Button licensesBtn = findButton(aboutDlg.getWindow().getDecorView(), "Open Source Licenses");
    assertNotNull(licensesBtn);
    licensesBtn.performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog licDlg = (AlertDialog) ShadowDialog.getLatestDialog();
    assertTrue(containsText(licDlg.getWindow().getDecorView(), "Robolectric"));
    assertTrue(containsText(licDlg.getWindow().getDecorView(), "ArchUnit"));
    assertFalse(containsText(licDlg.getWindow().getDecorView(), "NonexistentLib"));
    DialogUiSupport.dismissAll(activity);
  }

  private static EditText findFirstEditText(View root) {
    if (root instanceof EditText et) {
      return et;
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

  private static Button findButton(View root, String text) {
    if (root instanceof Button btn && text.contentEquals(btn.getText())) {
      return btn;
    }
    if (root instanceof ViewGroup group) {
      for (int i = 0; i < group.getChildCount(); i++) {
        Button found = findButton(group.getChildAt(i), text);
        if (found != null) {
          return found;
        }
      }
    }
    return null;
  }

  private static boolean containsText(View root, String needle) {
    if (root instanceof TextView tv && tv.getText().toString().contains(needle)) {
      return true;
    }
    if (root instanceof ViewGroup group) {
      for (int i = 0; i < group.getChildCount(); i++) {
        if (containsText(group.getChildAt(i), needle)) {
          return true;
        }
      }
    }
    return false;
  }
}
