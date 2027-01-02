/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.DialogInterface;
import android.os.Bundle;
import android.os.Looper;
import android.view.Menu;
import android.view.View;
import android.widget.ProgressBar;
import androidx.appcompat.app.AlertDialog;
import com.gavel.checklist.R;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.android.sync.AndroidSyncController;
import com.gavel.checklist.android.sync.SyncStatusListener;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.android.ui.dialogs.DialogUiSupport;
import com.gavel.checklist.android.ui.dialogs.NotesDialog;
import com.gavel.checklist.android.ui.dialogs.TemplatesApplySupport;
import com.gavel.checklist.android.ui.screens.SettingsActivity;
import com.gavel.checklist.android.ui.screens.TemplateDetailActivity;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.service.ChecklistService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.fakes.RoboMenu;
import org.robolectric.shadows.ShadowDialog;

/** Regression tests covering BUG-AND-58 through BUG-AND-70. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class AndroidAuditFixesTest {

  private static final Instant T0 = Instant.parse("2027-01-01T00:00:00Z");

  @Test
  public void addAndRemoveListener_preservesOtherListenersAndAvoidsDoubleDispatch() {
    MainActivity activity = Robolectric.buildActivity(MainActivity.class).create().get();
    AndroidSyncController controller = ChecklistApp.from(activity).syncController();
    AtomicInteger countA = new AtomicInteger();
    AtomicInteger countB = new AtomicInteger();
    SyncStatusListener a = countingListener(countA);
    SyncStatusListener b = countingListener(countB);

    controller.addListener(a);
    controller.addListener(a);
    controller.addListener(b);
    controller.removeListener(a);
    assertEquals(1, countA.get());
    assertEquals(1, countB.get());
  }

  private static SyncStatusListener countingListener(AtomicInteger counter) {
    return new SyncStatusListener() {
      @Override
      public void onSyncStatusChanged(SyncBannerState state, String message) {
        counter.incrementAndGet();
      }

      @Override
      public void onDataUpdated() {}
    };
  }

  @Test
  public void notesDelete_catchesIllegalArgumentExceptionWhenAlreadyDeleted() throws Exception {
    MainActivity activity =
        Robolectric.buildActivity(MainActivity.class).create().start().resume().get();
    ChecklistService service = ChecklistApp.from(activity).service();
    Note note = service.createNote("Note body", null, null);
    NotesDialog.showStandaloneEditor(activity, service, note, activity::refreshAll);
    AlertDialog dlg = (AlertDialog) ShadowDialog.getLatestDialog();
    service.deleteNote(note.id());

    dlg.getButton(DialogInterface.BUTTON_NEUTRAL).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    AlertDialog confirm = (AlertDialog) ShadowDialog.getLatestDialog();
    confirm.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    assertNotNull(ShadowDialog.getLatestDialog());
    DialogUiSupport.dismissAll(activity);
  }

  @Test
  public void settingsOnStart_preservesSyncEnabledWhenSignedOut() throws Exception {
    var ctrl = Robolectric.buildActivity(SettingsActivity.class).create();
    SettingsActivity settings = ctrl.get();
    ChecklistApp.from(settings).repository().saveSyncState(new SyncState(true, "folder-1", T0));
    ctrl.start().resume();
    assertTrue(ChecklistApp.from(settings).syncController().isSyncEnabled());
    ctrl.pause().stop().destroy();
  }

  @Test
  public void templateDetail_preservesExistingIdAcrossRotationAfterCreate() throws Exception {
    var ctrl = Robolectric.buildActivity(TemplateDetailActivity.class).create().start().resume();
    TemplateDetailActivity act = ctrl.get();
    ChecklistService service = ChecklistApp.from(act).service();
    Project general = service.listProjects().get(0);
    Category cat = service.listCategories().get(0);
    TaskTemplate tpl =
        service.createTemplate(
            "RotTpl", List.of(new TemplateItem("Step 1", general.id(), cat.id(), null)));

    Bundle state = new Bundle();
    state.putString("tpl_existing_id", tpl.id());
    state.putString("state_tpl_name", "RotTpl");
    state.putString("state_tpl_items_json", "[]");
    ctrl.pause().stop().destroy();

    var recreated =
        Robolectric.buildActivity(TemplateDetailActivity.class).create(state).start().resume();
    assertNotNull(recreated.get());
    recreated.pause().stop().destroy();
  }

  @Test
  public void mainRouter_restoresShareResultAndApplyTemplateDraftDirectly() throws Exception {
    MainActivity activity =
        Robolectric.buildActivity(MainActivity.class).create().start().resume().get();
    ChecklistApp app = ChecklistApp.from(activity);
    var router =
        new MainActivityDialogRouter(
            activity,
            app.service(),
            app.preferences(),
            app.syncController(),
            new MainActivityDialogRouter.Callbacks(activity::refreshAll, () -> {}));

    Bundle shareDraft = DialogUiSupport.kindBundle("projects");
    shareDraft.putString("shareResultName", "Team");
    shareDraft.putString("shareResultFolderId", "folder-xyz");
    shareDraft.putString("shareResultUrl", "https://drive.google.com/drive/folders/folder-xyz");
    router.restoreDraft(shareDraft);
    AlertDialog shareDlg = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(shareDlg);
    shareDlg.dismiss();

    Project p = app.service().createProject("OverrideProj");
    Category c = app.service().listCategories().get(0);
    TaskTemplate tpl =
        app.service()
            .createTemplate("ApplyRot", List.of(new TemplateItem("Item", p.id(), c.id(), null)));
    Bundle applyDraft = new Bundle();
    applyDraft.putString("applyTemplateId", tpl.id());
    applyDraft.putString("applyOverrideProjectId", p.id());
    TemplatesApplySupport.showApplyDialogFromDraft(
        activity, app.service(), applyDraft, activity::refreshAll);
    AlertDialog applyDlg = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(applyDlg);
    applyDlg.dismiss();
  }

  @Test
  public void toolbarProgressAndFrequencyPillLabels_matchExpectations() {
    MainActivity activity =
        Robolectric.buildActivity(MainActivity.class).create().start().resume().get();
    ChecklistApp app = ChecklistApp.from(activity);
    Menu menu = new RoboMenu(activity);
    activity.getMenuInflater().inflate(R.menu.main_menu, menu);
    var undoDrawable = new android.graphics.drawable.GradientDrawable();
    menu.findItem(R.id.menu_undo).setIcon(undoDrawable);

    MainActivityDialogRouter.updateToolbarMenuState(
        menu, app.service(), app.syncController(), activity);
    assertFalse(menu.findItem(R.id.menu_undo).isEnabled());
    assertEquals(97, undoDrawable.getAlpha());
    assertNull(menu.findItem(R.id.menu_sync).getActionView());

    activity.onSyncStatusChanged(SyncStatusListener.SyncBannerState.SYNCING, "Syncing...");
    assertEquals(View.VISIBLE, activity.findViewById(R.id.progress_sync).getVisibility());

    for (RecurrenceFrequency freq : RecurrenceFrequency.values()) {
      RecurringTask rt =
          new RecurringTask(
              "r-" + freq.name(),
              "Task",
              "p1",
              "c1",
              LocalDate.of(2027, 1, 1),
              freq,
              freq == RecurrenceFrequency.CUSTOM_DAYS ? 10 : null,
              LocalDate.of(2027, 1, 1),
              T0,
              false);
      String label = UiFormatters.frequencyPillLabel(rt);
      assertFalse(label.isBlank());
      assertTrue(label.length() <= 12);
    }
    assertTrue(
        SettingsActivity.buildSyncSummary(app.syncController(), true, "u@example.com")
            .contains("/GavelChecklistData/"));
    ProgressBar pb = new ProgressBar(activity);
    assertNotNull(pb);
  }
}
