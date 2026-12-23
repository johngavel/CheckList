/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.Context;
import android.os.Bundle;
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

    DialogUiSupport.showManaged(
        context,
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
                (ignored, w) -> showWaterfallChains(context, service, categories, onDataChanged)),
        null,
        () -> DialogUiSupport.kindBundle("categories"));
  }

  public static void showFromDraft(
      Context context, ChecklistService service, Bundle draft, Runnable onDataChanged) {
    if (draft == null) {
      show(context, service, onDataChanged);
      return;
    }
    try {
      List<Category> categories = service.listCategories();
      if (draft.containsKey("insertAnchorId")) {
        String anchorId = draft.getString("insertAnchorId");
        Category anchor =
            categories.stream().filter(c -> c.id().equals(anchorId)).findFirst().orElse(null);
        if (anchor != null) {
          promptInsertWithInitial(
              context,
              service,
              anchor,
              draft.getBoolean("insertBefore", false),
              draft.getString("insertName", ""),
              onDataChanged);
          return;
        }
      }
      if (draft.containsKey("catName")) {
        String catId = draft.getString("catId");
        Category existing =
            catId == null
                ? null
                : categories.stream().filter(c -> c.id().equals(catId)).findFirst().orElse(null);
        showCreateOrEditWithDraft(context, service, existing, categories, draft, onDataChanged);
        return;
      }
    } catch (IOException ignored) {
      // Fallback to list.
    }
    show(context, service, onDataChanged);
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
    DialogUiSupport.showManaged(
        context,
        new MaterialAlertDialogBuilder(context)
            .setTitle("Waterfall Progression")
            .setMessage(sb.toString().trim())
            .setPositiveButton("Back", (ignored, w) -> show(context, service, onDataChanged)),
        () -> show(context, service, onDataChanged),
        () -> DialogUiSupport.kindBundle("categories"));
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
    DialogUiSupport.showManaged(
        context,
        new MaterialAlertDialogBuilder(context)
            .setTitle(cat.name())
            .setItems(
                actions,
                (ignored, which) ->
                    dispatchAction(context, service, cat, allCategories, which, onDataChanged))
            .setNegativeButton("Back", (ignored, w) -> show(context, service, onDataChanged)),
        () -> show(context, service, onDataChanged),
        () -> DialogUiSupport.kindBundle("categories"));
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
                    DialogUiSupport.showError(
                        context,
                        "Cannot delete category",
                        ex,
                        () -> show(context, service, onDataChanged));
                  }
                },
                () -> show(context, service, onDataChanged));
      }
    } catch (IllegalArgumentException | IllegalStateException | IOException ex) {
      DialogUiSupport.showError(
          context, "Waterfall update failed", ex, () -> show(context, service, onDataChanged));
    }
  }

  private static void promptInsert(
      Context context,
      ChecklistService service,
      Category anchor,
      boolean before,
      Runnable onDataChanged) {
    promptInsertWithInitial(context, service, anchor, before, "", onDataChanged);
  }

  private static void promptInsertWithInitial(
      Context context,
      ChecklistService service,
      Category anchor,
      boolean before,
      String initialName,
      Runnable onDataChanged) {
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText nameInput = DialogUiSupport.singleLineInput(context, "New category name", initialName);
    DialogUiSupport.addLabeledField(
        context,
        form,
        (before ? "Insert Before '" : "Insert After '") + anchor.name() + "'",
        nameInput);
    var dialog =
        DialogUiSupport.showManaged(
            context,
            new MaterialAlertDialogBuilder(context)
                .setTitle(before ? "Insert Before" : "Insert After")
                .setView(DialogUiSupport.wrapInScroll(context, form))
                .setNegativeButton("Cancel", (ignored, w) -> show(context, service, onDataChanged))
                .setPositiveButton("Insert", null),
            () -> show(context, service, onDataChanged),
            () -> {
              Bundle b = DialogUiSupport.kindBundle("categories");
              b.putString("insertAnchorId", anchor.id());
              b.putBoolean("insertBefore", before);
              b.putString("insertName", nameInput.getText().toString());
              return b;
            });
    if (dialog == null) {
      return;
    }
    dialog
        .getButton(android.content.DialogInterface.BUTTON_POSITIVE)
        .setOnClickListener(
            ignored -> {
              try {
                if (before) {
                  service.insertCategoryBefore(anchor.id(), nameInput.getText().toString());
                } else {
                  service.insertCategoryAfter(anchor.id(), nameInput.getText().toString());
                }
                dialog.dismiss();
                onDataChanged.run();
                show(context, service, onDataChanged);
              } catch (IllegalArgumentException | IOException ex) {
                DialogUiSupport.showError(context, "Insert failed", ex);
              }
            });
  }

  private static void showCreateOrEdit(
      Context context,
      ChecklistService service,
      Category existing,
      List<Category> categories,
      Runnable onDataChanged) {
    showCreateOrEditWithDraft(context, service, existing, categories, null, onDataChanged);
  }

  private static void showCreateOrEditWithDraft(
      Context context,
      ChecklistService service,
      Category existing,
      List<Category> categories,
      Bundle draft,
      Runnable onDataChanged) {
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    String initName =
        draft != null ? draft.getString("catName", "") : (existing == null ? "" : existing.name());
    int defaultOrder = existing == null ? categories.size() + 1 : existing.sortOrder();
    String initOrder =
        draft != null
            ? draft.getString("catOrder", String.valueOf(defaultOrder))
            : String.valueOf(defaultOrder);
    String initNext =
        draft != null
            ? draft.getString("catNextId", "")
            : (existing == null || existing.nextCategoryId() == null
                ? ""
                : existing.nextCategoryId());

    EditText nameField = DialogUiSupport.singleLineInput(context, "Name", initName);
    EditText orderField = new EditText(context);
    orderField.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
    orderField.setText(initOrder);

    List<UiFormatters.ComboChoice> nextChoices = new ArrayList<>();
    nextChoices.add(new UiFormatters.ComboChoice("", "None (Final Stage)"));
    for (Category c : categories) {
      if (existing == null || !c.id().equals(existing.id())) {
        nextChoices.add(
            new UiFormatters.ComboChoice(c.id(), c.name() + " (" + c.sortOrder() + ")"));
      }
    }
    Spinner nextSpinner = DialogUiSupport.buildSpinner(context, nextChoices, initNext);

    DialogUiSupport.addLabeledField(context, form, "Name", nameField);
    DialogUiSupport.addLabeledField(context, form, "Sort Order", orderField);
    DialogUiSupport.addLabeledField(context, form, "Next Waterfall Category", nextSpinner);

    var dialog =
        DialogUiSupport.showManaged(
            context,
            new MaterialAlertDialogBuilder(context)
                .setTitle(existing == null ? "New Category" : "Edit Category")
                .setView(DialogUiSupport.wrapInScroll(context, form))
                .setNegativeButton("Cancel", (ignored, w) -> show(context, service, onDataChanged))
                .setPositiveButton("Save", null),
            () -> show(context, service, onDataChanged),
            () -> {
              Bundle b = DialogUiSupport.kindBundle("categories");
              if (existing != null) {
                b.putString("catId", existing.id());
              }
              b.putString("catName", nameField.getText().toString());
              b.putString("catOrder", orderField.getText().toString());
              b.putString("catNextId", DialogUiSupport.selectedChoiceId(nextSpinner));
              return b;
            });
    if (dialog == null) {
      return;
    }
    dialog
        .getButton(android.content.DialogInterface.BUTTON_POSITIVE)
        .setOnClickListener(
            ignored -> {
              int sortOrder;
              try {
                sortOrder = Integer.parseInt(orderField.getText().toString().trim());
              } catch (NumberFormatException ex) {
                DialogUiSupport.showError(context, "Sort order must be a valid integer.", null);
                return;
              }
              try {
                String nextRaw = DialogUiSupport.selectedChoiceId(nextSpinner);
                String nextId = nextRaw == null || nextRaw.isBlank() ? null : nextRaw;
                if (existing == null) {
                  service.createCategory(nameField.getText().toString(), sortOrder, nextId);
                } else {
                  service.updateCategory(
                      existing.id(), nameField.getText().toString(), sortOrder, nextId);
                }
                dialog.dismiss();
                onDataChanged.run();
                show(context, service, onDataChanged);
              } catch (IllegalArgumentException | IOException ex) {
                DialogUiSupport.showError(context, "Could not save category", ex);
              }
            });
  }
}
