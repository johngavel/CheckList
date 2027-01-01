/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.Context;
import android.content.DialogInterface;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import androidx.appcompat.app.AlertDialog;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.JsonStore;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Dialog managing Task Templates (create, edit, add/edit/reorder/delete items, apply, delete). */
public final class TemplatesDialog {

  private TemplatesDialog() {}

  record TemplateDraft(TaskTemplate existing, String name, List<TemplateItem> items) {}

  public static void show(Context context, ChecklistService service, Runnable onDataChanged) {
    List<TaskTemplate> templates;
    try {
      templates = service.listTemplates();
    } catch (IOException ex) {
      DialogUiSupport.showError(context, "Failed to load templates", ex);
      return;
    }

    String[] rows = new String[templates.size()];
    for (int i = 0; i < templates.size(); i++) {
      TaskTemplate tpl = templates.get(i);
      rows[i] = tpl.name() + " (" + tpl.items().size() + " items)";
    }

    MaterialAlertDialogBuilder builder =
        new MaterialAlertDialogBuilder(context)
            .setTitle("Task Templates")
            .setPositiveButton("Close", null)
            .setNeutralButton(
                "+ New Template",
                (ignored, w) ->
                    showTemplateEditor(
                        context,
                        service,
                        new TemplateDraft(null, "", new ArrayList<>()),
                        onDataChanged));
    if (rows.length == 0) {
      builder.setMessage("No templates yet. Tap + New Template to create reusable task sets.");
    } else {
      builder.setItems(
          rows,
          (ignored, idx) ->
              showTemplateActions(context, service, templates.get(idx), onDataChanged));
    }
    DialogUiSupport.showManaged(
        context, builder, null, () -> DialogUiSupport.kindBundle("templates"));
  }

  public static void showFromDraft(
      Context context, ChecklistService service, Bundle draft, Runnable onDataChanged) {
    if (draft == null || !draft.containsKey("tplName")) {
      show(context, service, onDataChanged);
      return;
    }
    TaskTemplate existing = findTemplateSafe(service, draft.getString("tplId"));
    List<TemplateItem> items = parseDraftItems(draft.getString("tplItemsJson"));
    showTemplateEditor(
        context,
        service,
        new TemplateDraft(existing, draft.getString("tplName", ""), items),
        onDataChanged);
  }

  private static TaskTemplate findTemplateSafe(ChecklistService service, String tplId) {
    if (tplId == null) {
      return null;
    }
    try {
      return service.listTemplates().stream()
          .filter(t -> t.id().equals(tplId))
          .findFirst()
          .orElse(null);
    } catch (IOException ignored) {
      return null;
    }
  }

  private static List<TemplateItem> parseDraftItems(String itemsJson) {
    List<TemplateItem> items = new ArrayList<>();
    if (itemsJson == null || itemsJson.isBlank()) {
      return items;
    }
    try {
      items.addAll(new JsonStore().parseListJson(itemsJson, TemplateItem.class));
    } catch (IOException ignored) {
      // Fallback to empty items if draft payload invalid.
    }
    return items;
  }

  private static void showTemplateActions(
      Context context, ChecklistService service, TaskTemplate tpl, Runnable onDataChanged) {
    String[] actions = {"Apply Template", "Edit Template & Items", "Delete Template"};
    DialogUiSupport.showManaged(
        context,
        new MaterialAlertDialogBuilder(context)
            .setTitle(tpl.name())
            .setItems(
                actions,
                (ignored, which) ->
                    dispatchTemplateAction(context, service, tpl, which, onDataChanged))
            .setNegativeButton("Back", (ignored, w) -> show(context, service, onDataChanged)),
        () -> show(context, service, onDataChanged),
        () -> DialogUiSupport.kindBundle("templates"));
  }

  private static void dispatchTemplateAction(
      Context context,
      ChecklistService service,
      TaskTemplate tpl,
      int which,
      Runnable onDataChanged) {
    if (which == 0) {
      TemplatesDialogSupport.showApplyDialog(context, service, tpl, onDataChanged);
    } else if (which == 1) {
      showTemplateEditor(
          context,
          service,
          new TemplateDraft(tpl, tpl.name(), new ArrayList<>(tpl.items())),
          onDataChanged);
    } else {
      confirmDeleteTemplate(context, service, tpl, onDataChanged);
    }
  }

  private static void confirmDeleteTemplate(
      Context context, ChecklistService service, TaskTemplate tpl, Runnable onDataChanged) {
    DialogUiSupport.confirmDelete(
        context,
        "Delete Template",
        "Delete template '" + tpl.name() + "'?",
        () -> {
          try {
            service.deleteTemplate(tpl.id());
            onDataChanged.run();
            show(context, service, onDataChanged);
          } catch (IllegalArgumentException | IOException ex) {
            DialogUiSupport.showError(
                context,
                "Failed to delete template",
                ex,
                () -> show(context, service, onDataChanged));
          }
        },
        () -> show(context, service, onDataChanged));
  }

  static void showTemplateEditor(
      Context context, ChecklistService service, TemplateDraft draft, Runnable onDataChanged) {
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText nameField = DialogUiSupport.singleLineInput(context, "Template name", draft.name());
    DialogUiSupport.addLabeledField(context, form, "Template Name", nameField);
    TemplatesDialogSupport.TemplateContext ctx =
        new TemplatesDialogSupport.TemplateContext(context, service, draft, onDataChanged);
    AlertDialog dialog = buildTemplateEditorBuilder(ctx, nameField).create();
    dialog.setOnCancelListener(ignored -> show(context, service, onDataChanged));
    TemplatesDialogSupport.addDraftItemRows(ctx, form, nameField, dialog);
    dialog.setView(DialogUiSupport.wrapInScroll(context, form));
    if (!DialogUiSupport.trackAndShow(
        context,
        dialog,
        () ->
            TemplatesDialogSupport.buildTemplateDraftBundle(
                draft, nameField.getText().toString()))) {
      return;
    }
    dialog
        .getButton(DialogInterface.BUTTON_POSITIVE)
        .setOnClickListener(
            ignored -> {
              if (TemplatesDialogSupport.saveTemplate(
                  context, service, draft, nameField.getText().toString(), onDataChanged)) {
                dialog.dismiss();
              }
            });
  }

  private static MaterialAlertDialogBuilder buildTemplateEditorBuilder(
      TemplatesDialogSupport.TemplateContext ctx, EditText nameField) {
    return new MaterialAlertDialogBuilder(ctx.context())
        .setTitle(ctx.draft().existing() == null ? "New Template" : "Edit Template")
        .setNegativeButton(
            "Cancel", (ignored, w) -> show(ctx.context(), ctx.service(), ctx.onDataChanged()))
        .setNeutralButton(
            "+ Add Item",
            (ignored, w) ->
                TemplatesDialogSupport.showItemEditor(
                    new TemplatesDialogSupport.TemplateContext(
                        ctx.context(),
                        ctx.service(),
                        new TemplateDraft(
                            ctx.draft().existing(),
                            nameField.getText().toString(),
                            ctx.draft().items()),
                        ctx.onDataChanged()),
                    -1))
        .setPositiveButton("Save", null);
  }
}
