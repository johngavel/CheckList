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
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Insert and create/edit form helpers for {@link CategoriesDialog}. */
final class CategoriesDialogSupport {

  private CategoriesDialogSupport() {}

  record InsertParams(
      Context context,
      ChecklistService service,
      Category anchor,
      boolean before,
      String initialName,
      Runnable onDataChanged) {}

  record EditParams(
      Context context,
      ChecklistService service,
      Category existing,
      List<Category> categories,
      Bundle draft,
      Runnable onDataChanged) {}

  record EditViews(
      LinearLayout form, EditText nameField, EditText orderField, Spinner nextSpinner) {}

  private record EditInitials(String name, String order, String nextId) {}

  static void promptInsert(InsertParams params) {
    LinearLayout form = DialogUiSupport.makeFormContainer(params.context);
    EditText nameInput =
        DialogUiSupport.singleLineInput(params.context, "New category name", params.initialName);
    DialogUiSupport.addLabeledField(
        params.context,
        form,
        (params.before ? "Insert Before '" : "Insert After '") + params.anchor.name() + "'",
        nameInput);
    var dialog =
        DialogUiSupport.showManaged(
            params.context,
            new MaterialAlertDialogBuilder(params.context)
                .setTitle(params.before ? "Insert Before" : "Insert After")
                .setView(DialogUiSupport.wrapInScroll(params.context, form))
                .setNegativeButton(
                    "Cancel",
                    (ignored, w) ->
                        CategoriesDialog.show(params.context, params.service, params.onDataChanged))
                .setPositiveButton("Insert", null),
            () -> CategoriesDialog.show(params.context, params.service, params.onDataChanged),
            () -> insertDraftBundle(params.anchor, params.before, nameInput.getText().toString()));
    if (dialog == null) {
      return;
    }
    dialog
        .getButton(android.content.DialogInterface.BUTTON_POSITIVE)
        .setOnClickListener(
            ignored -> {
              if (executeInsert(params, nameInput.getText().toString())) {
                dialog.dismiss();
                params.onDataChanged.run();
                CategoriesDialog.show(params.context, params.service, params.onDataChanged);
              }
            });
  }

  private static Bundle insertDraftBundle(Category anchor, boolean before, String name) {
    Bundle b = DialogUiSupport.kindBundle("categories");
    b.putString("insertAnchorId", anchor.id());
    b.putBoolean("insertBefore", before);
    b.putString("insertName", name);
    return b;
  }

  private static boolean executeInsert(InsertParams params, String name) {
    try {
      if (params.before) {
        params.service.insertCategoryBefore(params.anchor.id(), name);
      } else {
        params.service.insertCategoryAfter(params.anchor.id(), name);
      }
      return true;
    } catch (IllegalArgumentException | IOException ex) {
      DialogUiSupport.showError(params.context, "Insert failed", ex);
      return false;
    }
  }

  static void showCreateOrEdit(EditParams params) {
    EditViews views = buildEditViews(params);
    var dialog =
        DialogUiSupport.showManaged(
            params.context,
            new MaterialAlertDialogBuilder(params.context)
                .setTitle(params.existing == null ? "New Category" : "Edit Category")
                .setView(DialogUiSupport.wrapInScroll(params.context, views.form))
                .setNegativeButton(
                    "Cancel",
                    (ignored, w) ->
                        CategoriesDialog.show(params.context, params.service, params.onDataChanged))
                .setPositiveButton("Save", null),
            () -> CategoriesDialog.show(params.context, params.service, params.onDataChanged),
            () -> buildCategoryDraft(params.existing, views));
    if (dialog == null) {
      return;
    }
    dialog
        .getButton(android.content.DialogInterface.BUTTON_POSITIVE)
        .setOnClickListener(
            ignored -> {
              if (saveCategory(params, views)) {
                dialog.dismiss();
                params.onDataChanged.run();
                CategoriesDialog.show(params.context, params.service, params.onDataChanged);
              }
            });
  }

  private static EditInitials resolveEditInitials(EditParams params) {
    Category existing = params.existing;
    Bundle draft = params.draft;
    int defaultOrder = existing == null ? params.categories.size() + 1 : existing.sortOrder();
    if (draft != null) {
      return new EditInitials(
          draft.getString("catName", ""),
          draft.getString("catOrder", String.valueOf(defaultOrder)),
          draft.getString("catNextId", ""));
    }
    String nextId =
        existing == null || existing.nextCategoryId() == null ? "" : existing.nextCategoryId();
    return new EditInitials(
        existing == null ? "" : existing.name(), String.valueOf(defaultOrder), nextId);
  }

  private static EditViews buildEditViews(EditParams params) {
    EditInitials init = resolveEditInitials(params);
    EditText nameField = DialogUiSupport.singleLineInput(params.context, "Name", init.name);
    EditText orderField = new EditText(params.context);
    orderField.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
    orderField.setText(init.order);

    List<UiFormatters.ComboChoice> nextChoices = new ArrayList<>();
    nextChoices.add(new UiFormatters.ComboChoice("", "None (Final Stage)"));
    for (Category c : params.categories) {
      if (params.existing == null || !c.id().equals(params.existing.id())) {
        nextChoices.add(
            new UiFormatters.ComboChoice(c.id(), c.name() + " (" + c.sortOrder() + ")"));
      }
    }
    Spinner nextSpinner = DialogUiSupport.buildSpinner(params.context, nextChoices, init.nextId);

    LinearLayout form = DialogUiSupport.makeFormContainer(params.context);
    DialogUiSupport.addLabeledField(params.context, form, "Name", nameField);
    DialogUiSupport.addLabeledField(params.context, form, "Sort Order", orderField);
    DialogUiSupport.addLabeledField(params.context, form, "Next Waterfall Category", nextSpinner);
    return new EditViews(form, nameField, orderField, nextSpinner);
  }

  private static Bundle buildCategoryDraft(Category existing, EditViews views) {
    Bundle b = DialogUiSupport.kindBundle("categories");
    if (existing != null) {
      b.putString("catId", existing.id());
    }
    b.putString("catName", views.nameField.getText().toString());
    b.putString("catOrder", views.orderField.getText().toString());
    b.putString("catNextId", DialogUiSupport.selectedChoiceId(views.nextSpinner));
    return b;
  }

  private static boolean saveCategory(EditParams params, EditViews views) {
    int sortOrder;
    try {
      sortOrder = Integer.parseInt(views.orderField.getText().toString().trim());
    } catch (NumberFormatException ex) {
      DialogUiSupport.showError(params.context, "Sort order must be a valid integer.", null);
      return false;
    }
    try {
      String nextRaw = DialogUiSupport.selectedChoiceId(views.nextSpinner);
      String nextId = nextRaw == null || nextRaw.isBlank() ? null : nextRaw;
      String name = views.nameField.getText().toString();
      if (params.existing == null) {
        params.service.createCategory(name, sortOrder, nextId);
      } else {
        params.service.updateCategory(params.existing.id(), name, sortOrder, nextId);
      }
      return true;
    } catch (IllegalArgumentException | IOException ex) {
      DialogUiSupport.showError(params.context, "Could not save category", ex);
      return false;
    }
  }
}
