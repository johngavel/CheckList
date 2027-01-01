/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.Context;
import android.os.Bundle;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.WaterfallValidator;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Dialog managing global Categories, Sort Order, Waterfall Insert/Reorder/Detach, and Chains view.
 */
public final class CategoriesDialog {

  private static final int ACTION_EDIT = 0;
  private static final int ACTION_INSERT_BEFORE = 1;
  private static final int ACTION_INSERT_AFTER = 2;
  private static final int ACTION_MOVE_EARLIER = 3;
  private static final int ACTION_MOVE_LATER = 4;
  private static final int ACTION_DETACH = 5;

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
                (ignored, w) ->
                    CategoriesDialogSupport.showCreateOrEdit(
                        new CategoriesDialogSupport.EditParams(
                            context, service, null, categories, null, onDataChanged)))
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
          CategoriesDialogSupport.promptInsert(
              new CategoriesDialogSupport.InsertParams(
                  context,
                  service,
                  anchor,
                  draft.getBoolean("insertBefore", false),
                  draft.getString("insertName", ""),
                  onDataChanged));
          return;
        }
      }
      if (draft.containsKey("catName")) {
        String catId = draft.getString("catId");
        Category existing =
            catId == null
                ? null
                : categories.stream().filter(c -> c.id().equals(catId)).findFirst().orElse(null);
        CategoriesDialogSupport.showCreateOrEdit(
            new CategoriesDialogSupport.EditParams(
                context, service, existing, categories, draft, onDataChanged));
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
                    dispatchAction(
                        new ActionRequest(
                            context, service, cat, allCategories, which, onDataChanged)))
            .setNegativeButton("Back", (ignored, w) -> show(context, service, onDataChanged)),
        () -> show(context, service, onDataChanged),
        () -> DialogUiSupport.kindBundle("categories"));
  }

  private record ActionRequest(
      Context context,
      ChecklistService service,
      Category cat,
      List<Category> allCategories,
      int which,
      Runnable onDataChanged) {}

  private static void dispatchAction(ActionRequest req) {
    try {
      switch (req.which) {
        case ACTION_EDIT ->
            CategoriesDialogSupport.showCreateOrEdit(
                new CategoriesDialogSupport.EditParams(
                    req.context, req.service, req.cat, req.allCategories, null, req.onDataChanged));
        case ACTION_INSERT_BEFORE ->
            CategoriesDialogSupport.promptInsert(
                new CategoriesDialogSupport.InsertParams(
                    req.context, req.service, req.cat, true, "", req.onDataChanged));
        case ACTION_INSERT_AFTER ->
            CategoriesDialogSupport.promptInsert(
                new CategoriesDialogSupport.InsertParams(
                    req.context, req.service, req.cat, false, "", req.onDataChanged));
        case ACTION_MOVE_EARLIER -> {
          req.service.moveCategoryEarlier(req.cat.id());
          req.onDataChanged.run();
          show(req.context, req.service, req.onDataChanged);
        }
        case ACTION_MOVE_LATER -> {
          req.service.moveCategoryLater(req.cat.id());
          req.onDataChanged.run();
          show(req.context, req.service, req.onDataChanged);
        }
        case ACTION_DETACH -> {
          req.service.detachCategory(req.cat.id());
          req.onDataChanged.run();
          show(req.context, req.service, req.onDataChanged);
        }
        default -> confirmDeleteCategory(req);
      }
    } catch (IllegalArgumentException | IllegalStateException | IOException ex) {
      DialogUiSupport.showError(
          req.context,
          "Waterfall update failed",
          ex,
          () -> show(req.context, req.service, req.onDataChanged));
    }
  }

  private static void confirmDeleteCategory(ActionRequest req) {
    DialogUiSupport.confirmDelete(
        req.context,
        "Delete Category",
        "Delete category '" + req.cat.name() + "'?",
        () -> {
          try {
            req.service.deleteCategory(req.cat.id());
            req.onDataChanged.run();
            show(req.context, req.service, req.onDataChanged);
          } catch (IllegalArgumentException | IllegalStateException | IOException ex) {
            DialogUiSupport.showError(
                req.context,
                "Cannot delete category",
                ex,
                () -> show(req.context, req.service, req.onDataChanged));
          }
        },
        () -> show(req.context, req.service, req.onDataChanged));
  }
}
