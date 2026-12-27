/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.Context;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.service.ChecklistService;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Modal dialog for creating, editing, or deleting a Task with quick Today/+7d/Clear due cues. */
public final class TaskEditorDialog {

  private TaskEditorDialog() {}

  /** Shows the Add/Edit Task dialog and invokes {@code onSaved} after persistence. */
  public static void show(
      Context context, ChecklistService service, Task existing, Runnable onSaved) {
    showWithDraft(context, service, existing, null, onSaved);
  }

  /** Restores the Add/Edit Task dialog from a saved draft Bundle after rotation. */
  public static void showFromDraft(
      Context context, ChecklistService service, Bundle draft, Runnable onSaved) {
    String taskId = draft == null ? null : draft.getString("taskId");
    Task existing = null;
    if (taskId != null) {
      try {
        existing =
            service.listTasks().stream()
                .filter(t -> t.id().equals(taskId))
                .findFirst()
                .orElse(null);
      } catch (IOException ignored) {
        existing = null;
      }
    }
    showWithDraft(context, service, existing, draft, onSaved);
  }

  private static void showWithDraft(
      Context context, ChecklistService service, Task existing, Bundle draft, Runnable onSaved) {
    List<Project> projects;
    List<Category> categories;
    try {
      projects = service.listProjects();
      categories = service.listCategories();
    } catch (IOException ex) {
      DialogUiSupport.showError(context, "Failed to load projects or categories", ex);
      return;
    }

    String initTitle =
        draft != null ? draft.getString("title", "") : (existing == null ? "" : existing.title());
    String initProjId =
        draft != null
            ? draft.getString("projectId")
            : (existing == null ? null : existing.projectId());
    String initCatId =
        draft != null
            ? draft.getString("categoryId")
            : (existing == null ? null : existing.categoryId());
    String initDue =
        draft != null
            ? draft.getString("dueDate", "")
            : (existing != null && existing.dueDate() != null
                ? UiFormatters.formatUsDate(existing.dueDate())
                : "");

    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText titleField = DialogUiSupport.singleLineInput(context, "Task title", initTitle);
    Spinner projectSpinner =
        DialogUiSupport.buildSpinner(context, projectChoices(projects), initProjId);
    Spinner categorySpinner =
        DialogUiSupport.buildSpinner(context, categoryChoices(categories), initCatId);
    EditText dueField = new EditText(context);
    if (!initDue.isEmpty()) {
      dueField.setText(initDue);
    }

    DialogUiSupport.addLabeledField(context, form, "Title", titleField);
    DialogUiSupport.addLabeledField(context, form, "Project", projectSpinner);
    DialogUiSupport.addLabeledField(context, form, "Category", categorySpinner);
    DialogUiSupport.addLabeledField(
        context,
        form,
        "Due Date (optional)",
        DialogUiSupport.buildDateRow(context, dueField, true));

    MaterialAlertDialogBuilder builder =
        new MaterialAlertDialogBuilder(context)
            .setTitle(existing == null ? "New Task" : "Edit Task")
            .setView(DialogUiSupport.wrapInScroll(context, form))
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", null);

    if (existing != null) {
      builder.setNeutralButton("Delete", null);
    }

    Task capturedExisting = existing;
    var dialog =
        DialogUiSupport.showManaged(
            context,
            builder,
            null,
            () -> {
              Bundle b = DialogUiSupport.kindBundle("task_editor");
              if (capturedExisting != null) {
                b.putString("taskId", capturedExisting.id());
              }
              b.putString("title", titleField.getText().toString());
              b.putString("projectId", DialogUiSupport.selectedChoiceId(projectSpinner));
              b.putString("categoryId", DialogUiSupport.selectedChoiceId(categorySpinner));
              b.putString("dueDate", dueField.getText().toString());
              return b;
            });
    if (dialog == null) {
      return;
    }
    if (existing != null) {
      var deleteBtn = dialog.getButton(android.content.DialogInterface.BUTTON_NEUTRAL);
      if (deleteBtn != null) {
        deleteBtn.setOnClickListener(
            ignored ->
                DialogUiSupport.confirmDelete(
                    context,
                    "Delete Task",
                    "Delete task '" + capturedExisting.title() + "' without logging completion?",
                    () -> {
                      if (deleteTask(context, service, capturedExisting.id(), onSaved)) {
                        dialog.dismiss();
                      }
                    }));
      }
    }
    dialog
        .getButton(android.content.DialogInterface.BUTTON_POSITIVE)
        .setOnClickListener(
            ignored -> {
              if (saveTask(
                  context,
                  service,
                  capturedExisting,
                  titleField.getText().toString(),
                  DialogUiSupport.selectedChoiceId(projectSpinner),
                  DialogUiSupport.selectedChoiceId(categorySpinner),
                  dueField.getText().toString(),
                  onSaved)) {
                dialog.dismiss();
              }
            });
  }

  private static boolean saveTask(
      Context context,
      ChecklistService service,
      Task existing,
      String title,
      String projectId,
      String categoryId,
      String dueText,
      Runnable onSaved) {
    try {
      LocalDate dueDate = UiFormatters.parseUsDate(dueText);
      if (existing == null) {
        service.createTask(title, projectId, categoryId, dueDate);
      } else {
        service.updateTask(existing.id(), title, projectId, categoryId, dueDate);
      }
      onSaved.run();
      return true;
    } catch (IllegalArgumentException | IOException ex) {
      DialogUiSupport.showError(context, "Could not save task", ex);
      return false;
    }
  }

  private static boolean deleteTask(
      Context context, ChecklistService service, String taskId, Runnable onSaved) {
    try {
      service.deleteTask(taskId);
      onSaved.run();
      return true;
    } catch (IllegalArgumentException | IOException ex) {
      DialogUiSupport.showError(context, "Failed to delete task", ex);
      onSaved.run();
      return false;
    }
  }

  private static List<UiFormatters.ComboChoice> projectChoices(List<Project> projects) {
    List<UiFormatters.ComboChoice> choices = new ArrayList<>();
    for (Project project : projects) {
      choices.add(new UiFormatters.ComboChoice(project.id(), project.name()));
    }
    return choices;
  }

  private static List<UiFormatters.ComboChoice> categoryChoices(List<Category> categories) {
    List<UiFormatters.ComboChoice> choices = new ArrayList<>();
    for (Category category : categories) {
      choices.add(new UiFormatters.ComboChoice(category.id(), category.name()));
    }
    return choices;
  }
}
