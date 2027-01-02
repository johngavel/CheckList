/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.screens;

import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.gavel.checklist.R;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.android.ui.dialogs.DialogUiSupport;
import com.gavel.checklist.android.ui.dialogs.TemplatesDialogSupport;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.storage.JsonStore;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Full-screen template editor allowing template naming and item add/edit/reorder/delete. */
public final class TemplateDetailActivity extends BaseScreenActivity {

  public static final String EXTRA_TEMPLATE_ID = "extra_template_id";
  private static final String STATE_TPL_NAME = "state_tpl_name";
  private static final String STATE_TPL_ITEMS_JSON = "state_tpl_items_json";
  private static final String STATE_EXISTING_TEMPLATE_ID = "tpl_existing_id";

  private EditText nameField;
  private TemplateItemsAdapter adapter;
  private TaskTemplate existing;
  private final List<TemplateItem> draftItems = new ArrayList<>();

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    String tplId = getIntent().getStringExtra(EXTRA_TEMPLATE_ID);
    initScreenServices(
        R.layout.activity_template_detail, tplId == null ? "New Template" : "Edit Template");
    MaterialToolbar toolbar = findViewById(R.id.toolbar_screen);
    if (toolbar != null) {
      toolbar.setNavigationOnClickListener(ignored -> handleBackNavigation());
    }
    getOnBackPressedDispatcher()
        .addCallback(
            this,
            new OnBackPressedCallback(true) {
              @Override
              public void handleOnBackPressed() {
                handleBackNavigation();
              }
            });
    this.nameField = findViewById(R.id.edit_template_name);
    setupRecycler();
    loadInitialTemplate(tplId, savedInstanceState);
    findViewById(R.id.fab_add_template_item).setOnClickListener(ignored -> openItemEditor(-1));
    refreshContent();
    restoreDraftIfAny(savedDialogDraft(savedInstanceState));
  }

  @Override
  public boolean onSupportNavigateUp() {
    handleBackNavigation();
    return true;
  }

  private void setupRecycler() {
    RecyclerView recycler = findViewById(R.id.recycler_template_items);
    recycler.setLayoutManager(new LinearLayoutManager(this));
    this.adapter =
        new TemplateItemsAdapter(
            new TemplateItemsAdapter.Callbacks() {
              @Override
              public void onEditItem(int index) {
                openItemEditor(index);
              }

              @Override
              public void onMoveItem(int index, int delta) {
                int target = index + delta;
                if (target >= 0 && target < draftItems.size()) {
                  Collections.swap(draftItems, index, target);
                  refreshContent();
                }
              }
            });
    recycler.setAdapter(adapter);
  }

  private void loadInitialTemplate(String tplId, Bundle savedState) {
    String effectiveId =
        tplId != null
            ? tplId
            : (savedState != null ? savedState.getString(STATE_EXISTING_TEMPLATE_ID) : null);
    if (effectiveId != null) {
      try {
        this.existing =
            service().listTemplates().stream()
                .filter(t -> t.id().equals(effectiveId))
                .findFirst()
                .orElse(null);
      } catch (IOException ex) {
        DialogUiSupport.showError(this, "Failed to load template", ex);
      }
    }
    if (savedState != null && savedState.containsKey(STATE_TPL_NAME)) {
      nameField.setText(savedState.getString(STATE_TPL_NAME, ""));
      String json = savedState.getString(STATE_TPL_ITEMS_JSON, "[]");
      draftItems.clear();
      try {
        draftItems.addAll(new JsonStore().parseListJson(json, TemplateItem.class));
      } catch (IOException ex) {
        DialogUiSupport.showError(this, "Failed to restore template draft", ex);
      }
    } else if (existing != null) {
      nameField.setText(existing.name());
      draftItems.clear();
      draftItems.addAll(existing.items());
    }
  }

  @Override
  protected void onSaveInstanceState(@NonNull Bundle outState) {
    super.onSaveInstanceState(outState);
    if (existing != null) {
      outState.putString(STATE_EXISTING_TEMPLATE_ID, existing.id());
    }
    outState.putString(STATE_TPL_NAME, nameField.getText().toString());
    outState.putString(
        STATE_TPL_ITEMS_JSON, new JsonStore().toListJson(draftItems, TemplateItem.class));
  }

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.menu_template_detail, menu);
    MenuItem apply = menu.findItem(R.id.menu_template_apply);
    if (apply != null) {
      apply.setVisible(existing != null || !draftItems.isEmpty());
    }
    return true;
  }

  @Override
  public boolean onOptionsItemSelected(@NonNull MenuItem item) {
    if (item.getItemId() == R.id.menu_template_save) {
      saveTemplate(true);
      return true;
    }
    if (item.getItemId() == R.id.menu_template_apply) {
      applyTemplate();
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  @Override
  protected void refreshContent() {
    try {
      adapter.submitData(
          draftItems,
          UiFormatters.mapProjectsById(service().listProjects()),
          UiFormatters.mapCategoriesById(service().listCategories()));
      boolean empty = draftItems.isEmpty();
      findViewById(R.id.recycler_template_items).setVisibility(empty ? View.GONE : View.VISIBLE);
      findViewById(R.id.empty_state_container).setVisibility(empty ? View.VISIBLE : View.GONE);
      invalidateOptionsMenu();
    } catch (IOException ex) {
      DialogUiSupport.showError(this, "Failed to load template metadata", ex);
    }
  }

  private void openItemEditor(int index) {
    TemplatesDialogSupport.showStandaloneItemEditor(
        this, service(), draftItems, index, this::refreshContent);
  }

  private void restoreDraftIfAny(Bundle draft) {
    if (draft == null) {
      return;
    }
    if ("template_item_editor".equals(draft.getString("dialogKind"))) {
      TemplatesDialogSupport.showStandaloneItemEditorFromDraft(
          this, service(), draftItems, draft, this::refreshContent);
    } else if ("template_apply".equals(draft.getString("dialogKind"))) {
      com.gavel.checklist.android.ui.dialogs.TemplatesApplySupport.showApplyDialogFromDraft(
          this, service(), draft, this::onLocalEdit);
    }
  }

  private boolean hasUnsavedChanges() {
    String currentName = nameField.getText().toString().trim();
    if (existing == null) {
      return !currentName.isEmpty() || !draftItems.isEmpty();
    }
    return !existing.name().equals(currentName) || !existing.items().equals(draftItems);
  }

  private void handleBackNavigation() {
    if (!hasUnsavedChanges()) {
      finish();
      return;
    }
    DialogUiSupport.showManaged(
        this,
        new MaterialAlertDialogBuilder(this)
            .setTitle("Discard Changes?")
            .setMessage("You have unsaved template changes. Discard them?")
            .setNegativeButton("Keep Editing", null)
            .setPositiveButton("Discard", (ignored, w) -> finish()),
        null,
        null);
  }

  private void applyTemplate() {
    TaskTemplate target =
        (existing == null || hasUnsavedChanges()) ? saveTemplate(false) : existing;
    if (target != null) {
      TemplatesDialogSupport.showStandaloneApplyDialog(this, service(), target, this::onLocalEdit);
    }
  }

  private TaskTemplate saveTemplate(boolean finishAfterSave) {
    try {
      String name = nameField.getText().toString();
      TaskTemplate saved =
          existing == null
              ? service().createTemplate(name, draftItems)
              : service().updateTemplate(existing.id(), name, draftItems);
      this.existing = saved;
      if (syncController() != null) {
        syncController().markSecondaryEdit();
        syncController().scheduleDebouncedSync();
      }
      if (finishAfterSave) {
        finish();
      }
      return saved;
    } catch (IllegalArgumentException | IOException ex) {
      DialogUiSupport.showError(this, "Could not save template", ex);
      return null;
    }
  }
}
