/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.screens;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import com.gavel.checklist.R;
import com.gavel.checklist.android.app.AndroidPreferences;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.android.sync.AndroidSyncController;
import com.gavel.checklist.android.sync.SyncStatusListener;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.android.ui.dialogs.DialogUiSupport;
import com.gavel.checklist.core.service.ChecklistService;
import com.google.android.material.appbar.MaterialToolbar;
import java.util.List;

/** Base Activity for full-screen Android management views with Back navigation and sync hooks. */
abstract class BaseScreenActivity extends AppCompatActivity implements SyncStatusListener {

  private static final String STATE_DIALOG_DRAFT = "screen_dialog_draft";

  private ChecklistService service;
  private AndroidPreferences preferences;
  private AndroidSyncController syncController;

  protected final void initScreenServices(int layoutRes, String title) {
    setContentView(layoutRes);
    ChecklistApp app = ChecklistApp.from(this);
    this.service = app.service();
    this.preferences = app.preferences();
    this.syncController = app.syncController();
    MaterialToolbar toolbar = findViewById(R.id.toolbar_screen);
    if (toolbar != null) {
      toolbar.setTitle(title);
      setSupportActionBar(toolbar);
      toolbar.setNavigationOnClickListener(ignored -> finish());
    }
    androidx.appcompat.app.ActionBar actionBar = getSupportActionBar();
    if (actionBar != null) {
      actionBar.setDisplayHomeAsUpEnabled(true);
    }
  }

  @Override
  public boolean onSupportNavigateUp() {
    finish();
    return true;
  }

  @Override
  protected void onSaveInstanceState(@NonNull Bundle outState) {
    super.onSaveInstanceState(outState);
    Bundle draft = DialogUiSupport.captureTopDraft(this);
    if (draft != null) {
      outState.putBundle(STATE_DIALOG_DRAFT, draft);
    }
  }

  protected final Bundle savedDialogDraft(Bundle savedInstanceState) {
    return savedInstanceState == null ? null : savedInstanceState.getBundle(STATE_DIALOG_DRAFT);
  }

  @Override
  protected void onStart() {
    super.onStart();
    if (syncController != null) {
      syncController.setSecondaryListener(this);
      syncController.onActivityStart(false, false);
    }
  }

  @Override
  protected void onStop() {
    if (syncController != null) {
      syncController.setSecondaryListener(null);
      syncController.onActivityStop();
    }
    super.onStop();
  }

  @Override
  public void onSyncStatusChanged(SyncBannerState state, String message) {}

  @Override
  public void onDataUpdated() {
    refreshContent();
  }

  @Override
  protected void onDestroy() {
    DialogUiSupport.dismissAll(this);
    super.onDestroy();
  }

  protected final ChecklistService service() {
    return service;
  }

  protected final AndroidPreferences preferences() {
    return preferences;
  }

  protected final AndroidSyncController syncController() {
    return syncController;
  }

  protected final void onLocalEdit() {
    refreshContent();
    if (syncController != null) {
      syncController.markSecondaryEdit();
      syncController.scheduleDebouncedSync();
    }
  }

  protected abstract void refreshContent();

  protected final void bindSpinnerChoices(
      Spinner spinner, List<UiFormatters.ComboChoice> choices, String prevId) {
    ArrayAdapter<UiFormatters.ComboChoice> arr =
        new ArrayAdapter<>(this, R.layout.spinner_filter_item, choices);
    arr.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    spinner.setAdapter(arr);
    if (prevId != null) {
      for (int i = 0; i < choices.size(); i++) {
        if (prevId.equals(choices.get(i).id())) {
          spinner.setSelection(i);
          break;
        }
      }
    }
  }

  protected final void updateEmptyAndSummary(
      boolean empty, int emptyTitleRes, int emptySubtitleRes, String summaryText) {
    setVisibilityIfPresent(R.id.recycler_screen_items, empty ? View.GONE : View.VISIBLE);
    setVisibilityIfPresent(R.id.empty_state_container, empty ? View.VISIBLE : View.GONE);
    setTextIfPresent(R.id.text_empty_title, emptyTitleRes);
    setTextIfPresent(R.id.text_empty_subtitle, emptySubtitleRes);
    TextView summary = findViewById(R.id.text_screen_summary);
    if (summary != null) {
      summary.setText(summaryText);
    }
  }

  private void setVisibilityIfPresent(int viewId, int visibility) {
    View view = findViewById(viewId);
    if (view != null) {
      view.setVisibility(visibility);
    }
  }

  private void setTextIfPresent(int viewId, int textRes) {
    TextView tv = findViewById(viewId);
    if (tv != null) {
      if (textRes == 0) {
        tv.setVisibility(View.GONE);
      } else {
        tv.setVisibility(View.VISIBLE);
        tv.setText(textRes);
      }
    }
  }
}
