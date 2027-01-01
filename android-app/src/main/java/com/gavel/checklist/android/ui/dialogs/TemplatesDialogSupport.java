/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.Context;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.JsonStore;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

/** Draft-item, apply, and item-editor helpers for {@link TemplatesDialog}. */
public final class TemplatesDialogSupport {

  private static final int ITEM_ROW_PAD_DP = 10;

  private TemplatesDialogSupport() {}

  record TemplateContext(
      Context context,
      ChecklistService service,
      TemplatesDialog.TemplateDraft draft,
      Runnable onDataChanged,
      Runnable onItemDone) {
    TemplateContext(
        Context context,
        ChecklistService service,
        TemplatesDialog.TemplateDraft draft,
        Runnable onDataChanged) {
      this(context, service, draft, onDataChanged, null);
    }

    void reopenList() {
      TemplatesDialog.show(context, service, onDataChanged);
    }

    void reopenEditor() {
      if (onItemDone != null) {
        onItemDone.run();
      } else {
        TemplatesDialog.showTemplateEditor(context, service, draft, onDataChanged);
      }
    }
  }

  public static void showStandaloneApplyDialog(
      Context context, ChecklistService service, TaskTemplate tpl, Runnable onDataChanged) {
    TemplatesApplySupport.showApplyDialog(context, service, tpl, onDataChanged, false);
  }

  public static void showStandaloneItemEditor(
      Context context,
      ChecklistService service,
      List<TemplateItem> items,
      int editIndex,
      Runnable onItemsChanged) {
    showItemEditor(
        new TemplateContext(
            context,
            service,
            new TemplatesDialog.TemplateDraft(null, "", items),
            onItemsChanged,
            onItemsChanged),
        editIndex);
  }

  static void showApplyDialog(
      Context context, ChecklistService service, TaskTemplate tpl, Runnable onDataChanged) {
    TemplatesApplySupport.showApplyDialog(context, service, tpl, onDataChanged, true);
  }

  static void addDraftItemRows(
      TemplateContext ctx, LinearLayout form, EditText nameField, AlertDialog hostDialog) {
    TextView header = new TextView(ctx.context);
    header.setText(
        ctx.draft.items().isEmpty()
            ? "No items yet. Tap + Add Item first."
            : "Items (tap an item to edit or delete):");
    int pad = DialogUiSupport.dp(ctx.context, ITEM_ROW_PAD_DP);
    header.setPadding(0, pad, 0, pad / 2);
    form.addView(header);

    for (int i = 0; i < ctx.draft.items().size(); i++) {
      form.addView(buildItemRow(ctx, nameField, hostDialog, i, pad));
    }
  }

  private static LinearLayout buildItemRow(
      TemplateContext ctx, EditText nameField, AlertDialog hostDialog, int idx, int pad) {
    TemplateItem item = ctx.draft.items().get(idx);
    LinearLayout itemRow = new LinearLayout(ctx.context);
    itemRow.setOrientation(LinearLayout.HORIZONTAL);
    itemRow.setGravity(Gravity.CENTER_VERTICAL);

    TextView rowText = new TextView(ctx.context);
    rowText.setText(formatItemRow(idx, item));
    rowText.setPadding(0, pad / 2, pad / 2, pad / 2);
    rowText.setLayoutParams(
        new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
    rowText.setOnClickListener(
        ignored -> {
          hostDialog.dismiss();
          showItemEditor(withUpdatedName(ctx, nameField), idx);
        });
    itemRow.addView(rowText);
    itemRow.addView(
        reorderButton(
            ctx.context,
            "↑",
            idx > 0,
            () -> moveDraftItem(withUpdatedName(ctx, nameField), hostDialog, idx, -1)));
    itemRow.addView(
        reorderButton(
            ctx.context,
            "↓",
            idx < ctx.draft.items().size() - 1,
            () -> moveDraftItem(withUpdatedName(ctx, nameField), hostDialog, idx, 1)));
    return itemRow;
  }

  private static TemplateContext withUpdatedName(TemplateContext ctx, EditText nameField) {
    return new TemplateContext(
        ctx.context,
        ctx.service,
        new TemplatesDialog.TemplateDraft(
            ctx.draft.existing(), nameField.getText().toString(), ctx.draft.items()),
        ctx.onDataChanged);
  }

  private static Button reorderButton(
      Context context, String label, boolean enabled, Runnable action) {
    Button btn = new Button(context, null, android.R.attr.borderlessButtonStyle);
    btn.setText(label);
    btn.setEnabled(enabled);
    btn.setOnClickListener(ignored -> action.run());
    return btn;
  }

  private static void moveDraftItem(
      TemplateContext ctx, AlertDialog hostDialog, int idx, int delta) {
    int target = idx + delta;
    if (target < 0 || target >= ctx.draft.items().size()) {
      return;
    }
    TemplateItem moved = ctx.draft.items().remove(idx);
    ctx.draft.items().add(target, moved);
    hostDialog.dismiss();
    ctx.reopenEditor();
  }

  private static String formatItemRow(int index, TemplateItem item) {
    String offset = item.dueOffsetDays() == null ? "no due date" : "+" + item.dueOffsetDays() + "d";
    return (index + 1) + ". " + item.title() + " (" + offset + ")";
  }

  static boolean saveTemplate(
      Context context,
      ChecklistService service,
      TemplatesDialog.TemplateDraft draft,
      String name,
      Runnable onDataChanged) {
    try {
      if (draft.existing() == null) {
        service.createTemplate(name, draft.items());
      } else {
        service.updateTemplate(draft.existing().id(), name, draft.items());
      }
      onDataChanged.run();
      TemplatesDialog.show(context, service, onDataChanged);
      return true;
    } catch (IllegalArgumentException | IOException ex) {
      DialogUiSupport.showError(context, "Could not save template", ex);
      return false;
    }
  }

  static Bundle buildTemplateDraftBundle(TemplatesDialog.TemplateDraft draft, String currentName) {
    Bundle b = DialogUiSupport.kindBundle("templates");
    if (draft.existing() != null) {
      b.putString("tplId", draft.existing().id());
    }
    b.putString("tplName", currentName == null ? "" : currentName);
    b.putString("tplItemsJson", new JsonStore().toListJson(draft.items(), TemplateItem.class));
    return b;
  }

  private record InitialItem(String title, String projectId, String categoryId, Integer offset) {}

  public static void showStandaloneItemEditorFromDraft(
      Context context,
      ChecklistService service,
      List<TemplateItem> draftItems,
      Bundle draft,
      Runnable onItemsChanged) {
    TemplatesDialog.TemplateDraft tplDraft =
        new TemplatesDialog.TemplateDraft(null, "", draftItems);
    int editIndex = draft.getInt("itemEditIndex", -1);
    Integer offset = draft.containsKey("itemOffset") ? draft.getInt("itemOffset") : null;
    InitialItem initial =
        new InitialItem(
            draft.getString("itemTitle", ""),
            draft.getString("itemProjectId", ""),
            draft.getString("itemCategoryId", ""),
            offset);
    showItemEditorWithInitial(
        new TemplateContext(context, service, tplDraft, () -> {}, onItemsChanged),
        editIndex,
        initial,
        editIndex >= 0);
  }

  static void showItemEditor(TemplateContext ctx, int editIndex) {
    TemplateItem editing = editIndex >= 0 ? ctx.draft.items().get(editIndex) : null;
    InitialItem initial =
        editing == null
            ? new InitialItem("", null, null, null)
            : new InitialItem(
                editing.title(),
                editing.projectId(),
                editing.categoryId(),
                editing.dueOffsetDays());
    showItemEditorWithInitial(ctx, editIndex, initial, editing != null);
  }

  private static void showItemEditorWithInitial(
      TemplateContext ctx, int editIndex, InitialItem initial, boolean isExisting) {
    List<Project> projects;
    List<Category> categories;
    try {
      projects = ctx.service.listProjects();
      categories = ctx.service.listCategories();
    } catch (IOException ex) {
      DialogUiSupport.showError(ctx.context, "Failed to load metadata", ex);
      return;
    }
    ItemEditorViews views = buildItemEditorViews(ctx.context, initial, projects, categories);
    MaterialAlertDialogBuilder builder =
        new MaterialAlertDialogBuilder(ctx.context)
            .setTitle(isExisting ? "Edit Template Item" : "Add Template Item")
            .setView(DialogUiSupport.wrapInScroll(ctx.context, views.form))
            .setNegativeButton("Cancel", (ignored, w) -> ctx.reopenEditor())
            .setPositiveButton(isExisting ? "Save" : "Add", null);
    if (isExisting && editIndex >= 0 && editIndex < ctx.draft.items().size()) {
      builder.setNeutralButton(
          "Delete",
          (ignored, w) -> {
            ctx.draft.items().remove(editIndex);
            ctx.reopenEditor();
          });
    }
    var dialog =
        DialogUiSupport.showManaged(
            ctx.context,
            builder,
            ctx::reopenEditor,
            () -> buildItemDraftBundle(ctx.draft, editIndex, views));
    if (dialog != null) {
      wireItemSave(dialog, ctx, views, editIndex);
    }
  }

  private static Bundle buildItemDraftBundle(
      TemplatesDialog.TemplateDraft draft, int editIndex, ItemEditorViews views) {
    Bundle b = buildTemplateDraftBundle(draft, draft.name());
    b.putString("dialogKind", "template_item_editor");
    b.putInt("itemEditIndex", editIndex);
    b.putString("itemTitle", views.titleField.getText().toString());
    b.putString("itemProjectId", DialogUiSupport.selectedChoiceId(views.projSpinner));
    b.putString("itemCategoryId", DialogUiSupport.selectedChoiceId(views.catSpinner));
    String rawOffset = views.offsetField.getText().toString().trim();
    if (!rawOffset.isEmpty()) {
      try {
        b.putInt("itemOffset", Integer.parseInt(rawOffset));
      } catch (NumberFormatException ignored) {
        // Ignore partial non-numeric input during rotation draft capture.
      }
    }
    return b;
  }

  private record ItemEditorViews(
      LinearLayout form,
      EditText titleField,
      Spinner projSpinner,
      Spinner catSpinner,
      EditText offsetField) {}

  private static ItemEditorViews buildItemEditorViews(
      Context context, InitialItem editing, List<Project> projects, List<Category> categories) {
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText titleField =
        DialogUiSupport.singleLineInput(context, "Task item title", editing.title());
    Spinner projSpinner =
        DialogUiSupport.buildSpinner(
            context, UiFormatters.projectChoices(projects), editing.projectId());
    Spinner catSpinner =
        DialogUiSupport.buildSpinner(
            context, UiFormatters.categoryChoices(categories), editing.categoryId());
    EditText offsetField = new EditText(context);
    offsetField.setHint("Optional days offset (e.g. 0 or 7)");
    offsetField.setInputType(InputType.TYPE_CLASS_NUMBER);
    if (editing.offset() != null) {
      offsetField.setText(String.format(Locale.ROOT, "%d", editing.offset()));
    }
    DialogUiSupport.addLabeledField(context, form, "Item Title", titleField);
    DialogUiSupport.addLabeledField(context, form, "Project", projSpinner);
    DialogUiSupport.addLabeledField(context, form, "Category", catSpinner);
    DialogUiSupport.addLabeledField(context, form, "Due Offset Days", offsetField);
    return new ItemEditorViews(form, titleField, projSpinner, catSpinner, offsetField);
  }

  private static void wireItemSave(
      AlertDialog dialog, TemplateContext ctx, ItemEditorViews views, int editIndex) {
    dialog
        .getButton(DialogInterface.BUTTON_POSITIVE)
        .setOnClickListener(
            ignored -> {
              if (trySaveDraftItem(ctx, views, editIndex)) {
                dialog.dismiss();
                ctx.reopenEditor();
              }
            });
  }

  private static boolean trySaveDraftItem(
      TemplateContext ctx, ItemEditorViews views, int editIndex) {
    Integer dueOffset;
    String rawOffset = views.offsetField.getText().toString().trim();
    try {
      dueOffset = rawOffset.isEmpty() ? null : Integer.parseInt(rawOffset);
    } catch (NumberFormatException ex) {
      DialogUiSupport.showError(ctx.context, "Due offset must be a whole number >= 0", null);
      return false;
    }
    try {
      TemplateItem item =
          new TemplateItem(
              views.titleField.getText().toString(),
              DialogUiSupport.selectedChoiceId(views.projSpinner),
              DialogUiSupport.selectedChoiceId(views.catSpinner),
              dueOffset);
      if (editIndex >= 0) {
        ctx.draft.items().set(editIndex, item);
      } else {
        ctx.draft.items().add(item);
      }
      return true;
    } catch (IllegalArgumentException ex) {
      DialogUiSupport.showError(ctx.context, "Invalid template item", ex);
      return false;
    }
  }
}
