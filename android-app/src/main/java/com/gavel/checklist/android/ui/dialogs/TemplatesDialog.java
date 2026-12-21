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
import android.widget.Toast;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.service.ChecklistService;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Dialog managing reusable Task Templates, items, and Apply Template with Project override. */
public final class TemplatesDialog {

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
                    showTemplateEditor(context, service, null, new ArrayList<>(), onDataChanged));
    if (rows.length == 0) {
      builder.setMessage("No templates yet. Tap + New Template to create a reusable checklist.");
    } else {
      builder.setItems(
          rows,
          (ignored, idx) ->
              showTemplateActions(context, service, templates.get(idx), onDataChanged));
    }
    builder.show();
  }

  private static void showTemplateActions(
      Context context, ChecklistService service, TaskTemplate tpl, Runnable onDataChanged) {
    String[] actions = {"Apply Template", "Edit Template & Items", "Delete Template"};
    new MaterialAlertDialogBuilder(context)
        .setTitle(tpl.name())
        .setItems(
            actions,
            (ignored, which) -> {
              if (which == 0) {
                showApplyDialog(context, service, tpl, onDataChanged);
              } else if (which == 1) {
                showTemplateEditor(
                    context, service, tpl, new ArrayList<>(tpl.items()), onDataChanged);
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
                      } catch (IOException ex) {
                        DialogUiSupport.showError(context, "Failed to delete template", ex);
                      }
                    });
              }
            })
        .setNegativeButton("Back", (ignored, w) -> show(context, service, onDataChanged))
        .show();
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

    new MaterialAlertDialogBuilder(context)
        .setTitle("Apply '" + tpl.name() + "'")
        .setView(form)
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
              } catch (IOException ex) {
                DialogUiSupport.showError(context, "Failed to apply template", ex);
              }
            })
        .show();
  }

  private static void showTemplateEditor(
      Context context,
      ChecklistService service,
      TaskTemplate existing,
      List<TemplateItem> draftItems,
      Runnable onDataChanged) {
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText nameField =
        DialogUiSupport.singleLineInput(
            context, "Template name", existing == null ? "" : existing.name());
    DialogUiSupport.addLabeledField(context, form, "Template Name", nameField);

    StringBuilder summary = new StringBuilder();
    for (int i = 0; i < draftItems.size(); i++) {
      TemplateItem item = draftItems.get(i);
      String offset =
          item.dueOffsetDays() == null ? "no due date" : "+" + item.dueOffsetDays() + "d";
      summary
          .append(i + 1)
          .append(". ")
          .append(item.title())
          .append(" (")
          .append(offset)
          .append(")\n");
    }
    String msg =
        summary.length() == 0 ? "No items yet. Tap + Add Item first." : summary.toString().trim();

    MaterialAlertDialogBuilder builder =
        new MaterialAlertDialogBuilder(context)
            .setTitle(existing == null ? "New Template" : "Edit Template")
            .setMessage(msg)
            .setView(form)
            .setNegativeButton(
                "+ Add Item",
                (ignored, w) ->
                    showAddItemDialog(
                        context,
                        service,
                        existing == null
                            ? new TaskTemplate(
                                java.util.UUID.randomUUID().toString(),
                                nameField.getText().toString().isBlank()
                                    ? "Draft"
                                    : nameField.getText().toString(),
                                draftItems.isEmpty() ? List.of() : draftItems,
                                java.time.Instant.now(),
                                false)
                            : existing,
                        nameField.getText().toString(),
                        draftItems,
                        onDataChanged))
            .setPositiveButton("Save", null);

    if (!draftItems.isEmpty()) {
      builder.setNeutralButton(
          "Remove Last",
          (ignored, w) -> {
            draftItems.remove(draftItems.size() - 1);
            showTemplateEditor(context, service, existing, draftItems, onDataChanged);
          });
    }
    var dialog = builder.create();
    dialog.show();
    dialog
        .getButton(android.content.DialogInterface.BUTTON_POSITIVE)
        .setOnClickListener(
            ignored -> {
              try {
                if (existing == null) {
                  service.createTemplate(nameField.getText().toString(), draftItems);
                } else {
                  service.updateTemplate(existing.id(), nameField.getText().toString(), draftItems);
                }
                dialog.dismiss();
                onDataChanged.run();
                show(context, service, onDataChanged);
              } catch (IllegalArgumentException | IOException ex) {
                DialogUiSupport.showError(context, "Could not save template", ex);
              }
            });
  }

  private static void showAddItemDialog(
      Context context,
      ChecklistService service,
      TaskTemplate draftExisting,
      String currentName,
      List<TemplateItem> draftItems,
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
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText titleField = DialogUiSupport.singleLineInput(context, "Task item title", "");
    Spinner projSpinner = DialogUiSupport.buildSpinner(context, projectChoices(projects), null);
    Spinner catSpinner = DialogUiSupport.buildSpinner(context, categoryChoices(categories), null);
    EditText offsetField = new EditText(context);
    offsetField.setHint("Optional days offset (e.g. 0 or 7)");
    offsetField.setInputType(InputType.TYPE_CLASS_NUMBER);

    DialogUiSupport.addLabeledField(context, form, "Item Title", titleField);
    DialogUiSupport.addLabeledField(context, form, "Project", projSpinner);
    DialogUiSupport.addLabeledField(context, form, "Category", catSpinner);
    DialogUiSupport.addLabeledField(context, form, "Due Offset Days", offsetField);

    TaskTemplate reopenExisting =
        draftExisting != null && existingInRepo(service, draftExisting.id())
            ? new TaskTemplate(
                draftExisting.id(),
                currentName.isBlank() ? draftExisting.name() : currentName,
                draftExisting.items(),
                draftExisting.updatedAt(),
                false)
            : null;

    new MaterialAlertDialogBuilder(context)
        .setTitle("Add Template Item")
        .setView(DialogUiSupport.wrapInScroll(context, form))
        .setNegativeButton(
            "Cancel",
            (ignored, w) ->
                showTemplateEditor(context, service, reopenExisting, draftItems, onDataChanged))
        .setPositiveButton(
            "Add",
            (ignored, w) -> {
              try {
                String offStr = offsetField.getText().toString().trim();
                Integer offset = offStr.isEmpty() ? null : Integer.parseInt(offStr);
                draftItems.add(
                    new TemplateItem(
                        titleField.getText().toString(),
                        DialogUiSupport.selectedChoiceId(projSpinner),
                        DialogUiSupport.selectedChoiceId(catSpinner),
                        offset));
                showTemplateEditor(context, service, reopenExisting, draftItems, onDataChanged);
              } catch (IllegalArgumentException ex) {
                DialogUiSupport.showError(context, "Invalid template item", ex);
              }
            })
        .show();
  }

  private static boolean existingInRepo(ChecklistService service, String id) {
    try {
      for (TaskTemplate t : service.listTemplates()) {
        if (t.id().equals(id)) {
          return true;
        }
      }
    } catch (IOException ignored) {
      return false;
    }
    return false;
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
