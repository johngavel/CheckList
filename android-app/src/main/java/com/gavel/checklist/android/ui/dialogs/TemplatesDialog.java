/*
 * Copyright (c) 2026 John J. Gavel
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
import android.widget.Toast;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.storage.JsonStore;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Dialog managing reusable Task Templates, items, and Apply Template with Project override. */
public final class TemplatesDialog {

  private static final int ITEM_ROW_PAD_DP = 10;

  private record TemplateDraft(TaskTemplate existing, String name, List<TemplateItem> items) {}

  private TemplatesDialog() {}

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
      TaskTemplate t = templates.get(i);
      int count = t.items().size();
      rows[i] = t.name() + " (" + count + (count == 1 ? " item)" : " items)");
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
      builder.setMessage("No templates yet. Tap + New Template to create a reusable checklist.");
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
    TaskTemplate existing = null;
    String tplId = draft.getString("tplId");
    if (tplId != null) {
      try {
        existing =
            service.listTemplates().stream()
                .filter(t -> t.id().equals(tplId))
                .findFirst()
                .orElse(null);
      } catch (IOException ignored) {
        existing = null;
      }
    }
    List<TemplateItem> items = new ArrayList<>();
    String itemsJson = draft.getString("tplItemsJson");
    if (itemsJson != null && !itemsJson.isBlank()) {
      try {
        items.addAll(new JsonStore().parseListJson(itemsJson, TemplateItem.class));
      } catch (IOException ignored) {
        // Fallback to empty items if draft payload invalid.
      }
    }
    showTemplateEditor(
        context,
        service,
        new TemplateDraft(existing, draft.getString("tplName", ""), items),
        onDataChanged);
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
                (ignored, which) -> {
                  if (which == 0) {
                    showApplyDialog(context, service, tpl, onDataChanged);
                  } else if (which == 1) {
                    showTemplateEditor(
                        context,
                        service,
                        new TemplateDraft(tpl, tpl.name(), new ArrayList<>(tpl.items())),
                        onDataChanged);
                  } else {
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
                })
            .setNegativeButton("Back", (ignored, w) -> show(context, service, onDataChanged)),
        () -> show(context, service, onDataChanged),
        () -> DialogUiSupport.kindBundle("templates"));
  }

  private static void showApplyDialog(
      Context context, ChecklistService service, TaskTemplate tpl, Runnable onDataChanged) {
    List<Project> projects;
    try {
      projects = service.listProjects();
    } catch (IOException ex) {
      DialogUiSupport.showError(context, "Failed to load projects", ex);
      return;
    }
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    List<UiFormatters.ComboChoice> choices = new ArrayList<>();
    choices.add(new UiFormatters.ComboChoice("", "Keep item default projects"));
    for (Project p : projects) {
      choices.add(new UiFormatters.ComboChoice(p.id(), p.name()));
    }
    Spinner overrideSpinner = DialogUiSupport.buildSpinner(context, choices, "");
    DialogUiSupport.addLabeledField(context, form, "Override Project (optional)", overrideSpinner);

    DialogUiSupport.showManaged(
        context,
        new MaterialAlertDialogBuilder(context)
            .setTitle("Apply '" + tpl.name() + "'")
            .setView(DialogUiSupport.wrapInScroll(context, form))
            .setNegativeButton("Cancel", (ignored, w) -> show(context, service, onDataChanged))
            .setPositiveButton(
                "Apply",
                (ignored, w) -> {
                  String raw = DialogUiSupport.selectedChoiceId(overrideSpinner);
                  String overrideId = raw == null || raw.isBlank() ? null : raw;
                  try {
                    int created = service.applyTemplate(tpl.id(), overrideId).size();
                    Toast.makeText(
                            context,
                            "Created " + created + (created == 1 ? " task" : " tasks"),
                            Toast.LENGTH_SHORT)
                        .show();
                    onDataChanged.run();
                  } catch (IllegalArgumentException | IOException ex) {
                    DialogUiSupport.showError(
                        context,
                        "Failed to apply template",
                        ex,
                        () -> show(context, service, onDataChanged));
                  }
                }),
        () -> show(context, service, onDataChanged),
        () -> DialogUiSupport.kindBundle("templates"));
  }

  private static void showTemplateEditor(
      Context context, ChecklistService service, TemplateDraft draft, Runnable onDataChanged) {
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText nameField = DialogUiSupport.singleLineInput(context, "Template name", draft.name());
    DialogUiSupport.addLabeledField(context, form, "Template Name", nameField);

    MaterialAlertDialogBuilder builder =
        new MaterialAlertDialogBuilder(context)
            .setTitle(draft.existing() == null ? "New Template" : "Edit Template")
            .setNegativeButton("Cancel", (ignored, w) -> show(context, service, onDataChanged))
            .setNeutralButton(
                "+ Add Item",
                (ignored, w) ->
                    showItemEditor(
                        context,
                        service,
                        new TemplateDraft(
                            draft.existing(), nameField.getText().toString(), draft.items()),
                        -1,
                        onDataChanged))
            .setPositiveButton("Save", null);

    var dialog = builder.create();
    dialog.setOnCancelListener(ignored -> show(context, service, onDataChanged));
    addDraftItemRows(context, form, service, draft, nameField, dialog, onDataChanged);
    dialog.setView(DialogUiSupport.wrapInScroll(context, form));
    if (!DialogUiSupport.trackAndShow(
        context, dialog, () -> buildTemplateDraftBundle(draft, nameField.getText().toString()))) {
      return;
    }
    dialog
        .getButton(DialogInterface.BUTTON_POSITIVE)
        .setOnClickListener(
            ignored -> {
              if (saveTemplate(
                  context, service, draft, nameField.getText().toString(), onDataChanged)) {
                dialog.dismiss();
              }
            });
  }

  private static void addDraftItemRows(
      Context context,
      LinearLayout form,
      ChecklistService service,
      TemplateDraft draft,
      EditText nameField,
      androidx.appcompat.app.AlertDialog hostDialog,
      Runnable onDataChanged) {
    TextView header = new TextView(context);
    header.setText(
        draft.items().isEmpty()
            ? "No items yet. Tap + Add Item first."
            : "Items (tap an item to edit or delete):");
    int pad = DialogUiSupport.dp(context, ITEM_ROW_PAD_DP);
    header.setPadding(0, pad, 0, pad / 2);
    form.addView(header);

    for (int i = 0; i < draft.items().size(); i++) {
      final int idx = i;
      TemplateItem item = draft.items().get(i);
      LinearLayout itemRow = new LinearLayout(context);
      itemRow.setOrientation(LinearLayout.HORIZONTAL);
      itemRow.setGravity(Gravity.CENTER_VERTICAL);

      TextView rowText = new TextView(context);
      rowText.setText(formatItemRow(i, item));
      rowText.setPadding(0, pad / 2, pad / 2, pad / 2);
      rowText.setLayoutParams(
          new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
      rowText.setOnClickListener(
          ignored -> {
            hostDialog.dismiss();
            showItemEditor(
                context,
                service,
                new TemplateDraft(draft.existing(), nameField.getText().toString(), draft.items()),
                idx,
                onDataChanged);
          });
      itemRow.addView(rowText);
      itemRow.addView(
          reorderButton(
              context,
              "↑",
              idx > 0,
              () ->
                  moveDraftItem(
                      context, service, draft, nameField, hostDialog, idx, -1, onDataChanged)));
      itemRow.addView(
          reorderButton(
              context,
              "↓",
              idx + 1 < draft.items().size(),
              () ->
                  moveDraftItem(
                      context, service, draft, nameField, hostDialog, idx, 1, onDataChanged)));
      form.addView(itemRow);
    }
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
      Context context,
      ChecklistService service,
      TemplateDraft draft,
      EditText nameField,
      androidx.appcompat.app.AlertDialog hostDialog,
      int idx,
      int delta,
      Runnable onDataChanged) {
    int target = idx + delta;
    if (target < 0 || target >= draft.items().size()) {
      return;
    }
    TemplateItem moved = draft.items().remove(idx);
    draft.items().add(target, moved);
    hostDialog.dismiss();
    showTemplateEditor(
        context,
        service,
        new TemplateDraft(draft.existing(), nameField.getText().toString(), draft.items()),
        onDataChanged);
  }

  private static String formatItemRow(int index, TemplateItem item) {
    String offset = item.dueOffsetDays() == null ? "no due date" : "+" + item.dueOffsetDays() + "d";
    return (index + 1) + ". " + item.title() + " (" + offset + ")";
  }

  private static boolean saveTemplate(
      Context context,
      ChecklistService service,
      TemplateDraft draft,
      String name,
      Runnable onDataChanged) {
    try {
      if (draft.existing() == null) {
        service.createTemplate(name, draft.items());
      } else {
        service.updateTemplate(draft.existing().id(), name, draft.items());
      }
      onDataChanged.run();
      show(context, service, onDataChanged);
      return true;
    } catch (IllegalArgumentException | IOException ex) {
      DialogUiSupport.showError(context, "Could not save template", ex);
      return false;
    }
  }

  private static void showItemEditor(
      Context context,
      ChecklistService service,
      TemplateDraft draft,
      int editIndex,
      Runnable onDataChanged) {
    List<Project> projects;
    List<Category> categories;
    try {
      projects = service.listProjects();
      categories = service.listCategories();
    } catch (IOException ex) {
      DialogUiSupport.showError(context, "Failed to load metadata", ex);
      return;
    }
    TemplateItem editing = editIndex >= 0 ? draft.items().get(editIndex) : null;
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText titleField =
        DialogUiSupport.singleLineInput(
            context, "Task item title", editing == null ? "" : editing.title());
    Spinner projSpinner =
        DialogUiSupport.buildSpinner(
            context, projectChoices(projects), editing == null ? null : editing.projectId());
    Spinner catSpinner =
        DialogUiSupport.buildSpinner(
            context, categoryChoices(categories), editing == null ? null : editing.categoryId());
    EditText offsetField = new EditText(context);
    offsetField.setHint("Optional days offset (e.g. 0 or 7)");
    offsetField.setInputType(InputType.TYPE_CLASS_NUMBER);
    if (editing != null && editing.dueOffsetDays() != null) {
      offsetField.setText(String.format(Locale.ROOT, "%d", editing.dueOffsetDays()));
    }

    DialogUiSupport.addLabeledField(context, form, "Item Title", titleField);
    DialogUiSupport.addLabeledField(context, form, "Project", projSpinner);
    DialogUiSupport.addLabeledField(context, form, "Category", catSpinner);
    DialogUiSupport.addLabeledField(context, form, "Due Offset Days", offsetField);

    MaterialAlertDialogBuilder builder =
        new MaterialAlertDialogBuilder(context)
            .setTitle(editing == null ? "Add Template Item" : "Edit Template Item")
            .setView(DialogUiSupport.wrapInScroll(context, form))
            .setNegativeButton(
                "Cancel",
                (ignored, w) -> showTemplateEditor(context, service, draft, onDataChanged))
            .setPositiveButton(editing == null ? "Add" : "Save", null);
    if (editing != null) {
      builder.setNeutralButton(
          "Delete",
          (ignored, w) -> {
            draft.items().remove(editIndex);
            showTemplateEditor(context, service, draft, onDataChanged);
          });
    }
    var dialog =
        DialogUiSupport.showManaged(
            context,
            builder,
            () -> showTemplateEditor(context, service, draft, onDataChanged),
            () -> buildTemplateDraftBundle(draft, draft.name()));
    if (dialog == null) {
      return;
    }
    dialog
        .getButton(DialogInterface.BUTTON_POSITIVE)
        .setOnClickListener(
            ignored -> {
              if (trySaveDraftItem(
                  context,
                  titleField,
                  projSpinner,
                  catSpinner,
                  offsetField,
                  draft.items(),
                  editIndex)) {
                dialog.dismiss();
                showTemplateEditor(context, service, draft, onDataChanged);
              }
            });
  }

  private static Bundle buildTemplateDraftBundle(TemplateDraft draft, String currentName) {
    Bundle b = DialogUiSupport.kindBundle("templates");
    if (draft.existing() != null) {
      b.putString("tplId", draft.existing().id());
    }
    b.putString("tplName", currentName == null ? "" : currentName);
    b.putString("tplItemsJson", new JsonStore().toListJson(draft.items(), TemplateItem.class));
    return b;
  }

  private static boolean trySaveDraftItem(
      Context context,
      EditText titleField,
      Spinner projSpinner,
      Spinner catSpinner,
      EditText offsetField,
      List<TemplateItem> draftItems,
      int editIndex) {
    try {
      String offStr = offsetField.getText().toString().trim();
      Integer offset = null;
      if (!offStr.isEmpty()) {
        try {
          offset = Integer.parseInt(offStr);
        } catch (NumberFormatException ex) {
          throw new IllegalArgumentException("Due Offset Days must be a non-negative integer", ex);
        }
      }
      TemplateItem item =
          new TemplateItem(
              titleField.getText().toString(),
              DialogUiSupport.selectedChoiceId(projSpinner),
              DialogUiSupport.selectedChoiceId(catSpinner),
              offset);
      if (editIndex >= 0) {
        draftItems.set(editIndex, item);
      } else {
        draftItems.add(item);
      }
      return true;
    } catch (IllegalArgumentException ex) {
      DialogUiSupport.showError(context, "Invalid template item", ex);
      return false;
    }
  }

  private static List<UiFormatters.ComboChoice> projectChoices(List<Project> projects) {
    List<UiFormatters.ComboChoice> list = new ArrayList<>();
    for (Project p : projects) {
      list.add(new UiFormatters.ComboChoice(p.id(), p.name()));
    }
    return list;
  }

  private static List<UiFormatters.ComboChoice> categoryChoices(List<Category> categories) {
    List<UiFormatters.ComboChoice> list = new ArrayList<>();
    for (Category c : categories) {
      list.add(new UiFormatters.ComboChoice(c.id(), c.name()));
    }
    return list;
  }
}
