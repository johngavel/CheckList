/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.Context;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.WaterfallValidator;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Dialog managing global Categories, Sort Order, Waterfall Insert/Reorder/Detach, and Chains view.
 */
public final class CategoriesDialog {

  private CategoriesDialog() {}

  public static void show(Context context, ChecklistService service, Runnable onDataChanged) {
    List<Category> categories;
    try {
      categories = service.listCategories();
    } catch (IOException ex) {
      DialogUiSupport.showError(context, "Failed to load categories", ex);
      return;
    }

    Map<String, Category> byId = UiFormatters.mapCategoriesById(categories);
    String[] rows = new String[categories.size()];
    for (int i = 0; i < categories.size(); i++) {
      Category c = categories.get(i);
      Category next = c.nextCategoryId() == null ? null : byId.get(c.nextCategoryId());
      rows[i] = c.sortOrder() + ". " + c.name() + (next == null ? "" : "  ->  " + next.name());
    }

    new MaterialAlertDialogBuilder(context)
        .setTitle("Categories & Waterfall")
        .setItems(
            rows,
            (ignored, idx) ->
                showCategoryActions(
                    context, service, categories.get(idx), categories, onDataChanged))
        .setPositiveButton("Close", null)
        .setNeutralButton(
            "+ New",
            (ignored, w) -> showCreateOrEdit(context, service, null, categories, onDataChanged))
        .setNegativeButton(
            "Progression",
            (ignored, w) -> showWaterfallChains(context, service, categories, onDataChanged))
        .show();
  }

  private static void showWaterfallChains(
      Context context,
      ChecklistService service,
      List<Category> categories,
      Runnable onDataChanged) {
    List<List<Category>> chains = WaterfallValidator.buildChains(categories);
    StringBuilder sb = new StringBuilder();
    if (chains.isEmpty()) {
      sb.append("No categories configured.");
    } else {
      for (List<Category> chain : chains) {
        for (int i = 0; i < chain.size(); i++) {
          if (i > 0) {
            sb.append(" -> ");
          }
          sb.append(chain.get(i).name());
        }
        sb.append('\n');
      }
    }
    new MaterialAlertDialogBuilder(context)
        .setTitle("Waterfall Progression")
        .setMessage(sb.toString().trim())
        .setPositiveButton("Back", (ignored, w) -> show(context, service, onDataChanged))
        .show();
  }

  private static void showCategoryActions(
      Context context,
      ChecklistService service,
      Category cat,
      List<Category> allCategories,
      Runnable onDataChanged) {
    String[] actions = {
      "Edit Name / Order / Next Link",
      "Insert New Category Before",
      "Insert New Category After",
      "Move Earlier in Waterfall",
      "Move Later in Waterfall",
      "Detach from Waterfall",
      "Delete Category"
    };
    new MaterialAlertDialogBuilder(context)
        .setTitle(cat.name())
        .setItems(
            actions,
            (ignored, which) ->
                dispatchAction(context, service, cat, allCategories, which, onDataChanged))
        .setNegativeButton("Back", (ignored, w) -> show(context, service, onDataChanged))
        .show();
  }

  private static void dispatchAction(
      Context context,
      ChecklistService service,
      Category cat,
      List<Category> allCategories,
      int which,
      Runnable onDataChanged) {
    try {
      switch (which) {
        case 0 -> showCreateOrEdit(context, service, cat, allCategories, onDataChanged);
        case 1 -> promptInsert(context, service, cat, true, onDataChanged);
        case 2 -> promptInsert(context, service, cat, false, onDataChanged);
        case 3 -> {
          service.moveCategoryEarlier(cat.id());
          onDataChanged.run();
          show(context, service, onDataChanged);
        }
        case 4 -> {
          service.moveCategoryLater(cat.id());
          onDataChanged.run();
          show(context, service, onDataChanged);
        }
        case 5 -> {
          service.detachCategory(cat.id());
          onDataChanged.run();
          show(context, service, onDataChanged);
        }
        default ->
            DialogUiSupport.confirmDelete(
                context,
                "Delete Category",
                "Delete category '" + cat.name() + "'?",
                () -> {
                  try {
                    service.deleteCategory(cat.id());
                    onDataChanged.run();
                    show(context, service, onDataChanged);
                  } catch (IllegalArgumentException | IllegalStateException | IOException ex) {
                    DialogUiSupport.showError(context, "Cannot delete category", ex);
                  }
                });
      }
    } catch (IllegalArgumentException | IllegalStateException | IOException ex) {
      DialogUiSupport.showError(context, "Waterfall update failed", ex);
    }
  }

  private static void promptInsert(
      Context context,
      ChecklistService service,
      Category anchor,
      boolean before,
      Runnable onDataChanged) {
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText nameInput = DialogUiSupport.singleLineInput(context, "New category name", "");
    DialogUiSupport.addLabeledField(
        context,
        form,
        (before ? "Insert Before '" : "Insert After '") + anchor.name() + "'",
        nameInput);
    new MaterialAlertDialogBuilder(context)
        .setTitle(before ? "Insert Before" : "Insert After")
        .setView(form)
        .setNegativeButton("Cancel", (ignored, w) -> show(context, service, onDataChanged))
        .setPositiveButton(
            "Insert",
            (ignored, w) -> {
              try {
                if (before) {
                  service.insertCategoryBefore(anchor.id(), nameInput.getText().toString());
                } else {
                  service.insertCategoryAfter(anchor.id(), nameInput.getText().toString());
                }
                onDataChanged.run();
                show(context, service, onDataChanged);
              } catch (IllegalArgumentException | IOException ex) {
                DialogUiSupport.showError(context, "Insert failed", ex);
              }
            })
        .show();
  }

  private static void showCreateOrEdit(
      Context context,
      ChecklistService service,
      Category existing,
      List<Category> categories,
      Runnable onDataChanged) {
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText nameField =
        DialogUiSupport.singleLineInput(context, "Name", existing == null ? "" : existing.name());
    EditText orderField = new EditText(context);
    orderField.setInputType(InputType.TYPE_CLASS_NUMBER);
    int defaultOrder = existing == null ? categories.size() + 1 : existing.sortOrder();
    orderField.setText(String.valueOf(defaultOrder));

    List<UiFormatters.ComboChoice> nextChoices = new ArrayList<>();
    nextChoices.add(new UiFormatters.ComboChoice("", "None (Final Stage)"));
    for (Category c : categories) {
      if (existing == null || !c.id().equals(existing.id())) {
        nextChoices.add(
            new UiFormatters.ComboChoice(c.id(), c.name() + " (" + c.sortOrder() + ")"));
      }
    }
    Spinner nextSpinner =
        DialogUiSupport.buildSpinner(
            context,
            nextChoices,
            existing == null || existing.nextCategoryId() == null ? "" : existing.nextCategoryId());

    DialogUiSupport.addLabeledField(context, form, "Name", nameField);
    DialogUiSupport.addLabeledField(context, form, "Sort Order", orderField);
    DialogUiSupport.addLabeledField(context, form, "Next Waterfall Category", nextSpinner);

    new MaterialAlertDialogBuilder(context)
        .setTitle(existing == null ? "New Category" : "Edit Category")
        .setView(DialogUiSupport.wrapInScroll(context, form))
        .setNegativeButton("Cancel", (ignored, w) -> show(context, service, onDataChanged))
        .setPositiveButton(
            "Save",
            (ignored, w) -> {
              try {
                int sortOrder = Integer.parseInt(orderField.getText().toString().trim());
                String nextRaw = DialogUiSupport.selectedChoiceId(nextSpinner);
                String nextId = nextRaw == null || nextRaw.isBlank() ? null : nextRaw;
                if (existing == null) {
                  service.createCategory(nameField.getText().toString(), sortOrder, nextId);
                } else {
                  if (!existing.name().equals(nameField.getText().toString().trim())) {
                    service.renameCategory(existing.id(), nameField.getText().toString());
                  }
                  service.updateCategoryWaterfall(existing.id(), sortOrder, nextId);
                }
                onDataChanged.run();
                show(context, service, onDataChanged);
              } catch (IllegalArgumentException | IOException ex) {
                DialogUiSupport.showError(context, "Could not save category", ex);
              }
            })
        .show();
  }
}
