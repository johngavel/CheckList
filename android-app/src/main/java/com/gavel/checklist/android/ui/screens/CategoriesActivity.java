/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.screens;

import android.os.Bundle;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.gavel.checklist.R;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.android.ui.dialogs.CategoriesDialogSupport;
import com.gavel.checklist.android.ui.dialogs.DialogUiSupport;
import com.gavel.checklist.core.model.Category;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.util.List;

/** Full-screen Categories &amp; Waterfall screen with live chains and inline category actions. */
public final class CategoriesActivity extends BaseScreenActivity {

  private CategoriesCardAdapter adapter;
  private List<Category> currentCategories = List.of();

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    initScreenServices(R.layout.activity_list_screen, getString(R.string.action_categories));
    setupRecycler();
    findViewById(R.id.fab_screen_add).setOnClickListener(ignored -> openEditor(null));
    findViewById(R.id.button_empty_create).setOnClickListener(ignored -> openEditor(null));
    refreshContent();
    Bundle draft = savedDialogDraft(savedInstanceState);
    if (draft != null) {
      CategoriesDialogSupport.showStandaloneFromDraft(this, service(), draft, this::onLocalEdit);
    }
  }

  private void setupRecycler() {
    RecyclerView recycler = findViewById(R.id.recycler_screen_items);
    recycler.setLayoutManager(new LinearLayoutManager(this));
    this.adapter =
        new CategoriesCardAdapter(
            new CategoriesCardAdapter.Callbacks() {
              @Override
              public void onEdit(Category category) {
                openEditor(category);
              }

              @Override
              public void onMoveEarlier(Category category) {
                runAction(
                    () -> service().moveCategoryEarlier(category.id()), "Move earlier failed");
              }

              @Override
              public void onMoveLater(Category category) {
                runAction(() -> service().moveCategoryLater(category.id()), "Move later failed");
              }

              @Override
              public void onInsert(Category category) {
                promptInsertDirection(category);
              }

              @Override
              public void onDetach(Category category) {
                runAction(() -> service().detachCategory(category.id()), "Detach failed");
              }

              @Override
              public void onDelete(Category category) {
                confirmDelete(category);
              }
            });
    recycler.setAdapter(adapter);
  }

  @Override
  protected void refreshContent() {
    try {
      this.currentCategories = service().listCategories();
      adapter.submitData(currentCategories, UiFormatters.mapCategoriesById(currentCategories));
      String summary =
          currentCategories.size() == 1 ? "1 category" : currentCategories.size() + " categories";
      updateEmptyAndSummary(
          currentCategories.isEmpty(), R.string.categories_empty_title, 0, summary);
    } catch (IOException ex) {
      DialogUiSupport.showError(this, "Failed to load categories", ex);
    }
  }

  private void openEditor(Category existing) {
    CategoriesDialogSupport.showStandaloneEditor(
        this, service(), existing, currentCategories, this::onLocalEdit);
  }

  private void promptInsertDirection(Category anchor) {
    DialogUiSupport.showManaged(
        this,
        new MaterialAlertDialogBuilder(this)
            .setTitle("Insert Relative to '" + anchor.name() + "'")
            .setItems(
                new String[] {"Insert Before", "Insert After"},
                (ignored, which) ->
                    CategoriesDialogSupport.showStandaloneInsert(
                        this, service(), anchor, which == 0, this::onLocalEdit))
            .setNegativeButton("Cancel", null),
        null,
        () -> DialogUiSupport.kindBundle("categories"));
  }

  private void confirmDelete(Category category) {
    DialogUiSupport.confirmDelete(
        this,
        "Delete Category",
        "Delete category '" + category.name() + "'?",
        () -> runAction(() -> service().deleteCategory(category.id()), "Cannot delete category"),
        null);
  }

  @FunctionalInterface
  private interface IoAction {
    void run() throws IOException;
  }

  private void runAction(IoAction action, String errorTitle) {
    try {
      action.run();
      onLocalEdit();
    } catch (IllegalArgumentException | IllegalStateException | IOException ex) {
      DialogUiSupport.showError(this, errorTitle, ex);
    }
  }
}
