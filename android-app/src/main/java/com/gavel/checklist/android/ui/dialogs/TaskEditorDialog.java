/*
 * Copyright (c) 2026-2027 John J. Gavel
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

  private record EditorRequest(
      Context context,
      ChecklistService service,
      Task existing,
      String filterProjectId,
      String filterCategoryId,
      Bundle draft,
      Runnable onSaved) {}

  /** Shows the Add/Edit Task dialog and invokes {@code onSaved} after persistence. */
  public static void show(
      Context context, ChecklistService service, Task existing, Runnable onSaved) {
    showWithDraft(new EditorRequest(context, service, existing, null, null, null, onSaved));
  }

  /** Shows the Add Task dialog pre-selecting session/filter Project and Category defaults. */
  public static void showForNew(
      Context context,
      ChecklistService service,
      String filterProjectId,
      String filterCategoryId,
      Runnable onSaved) {
    showWithDraft(
        new EditorRequest(
            context, service, null, filterProjectId, filterCategoryId, null, onSaved));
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
      if (existing == null) {
        android.widget.Toast.makeText(
                context, "Task was deleted", android.widget.Toast.LENGTH_SHORT)
            .show();
        return;
      }
    }
    showWithDraft(new EditorRequest(context, service, existing, null, null, draft, onSaved));
  }

  private static void showWithDraft(EditorRequest req) {
    List<Project> projects;
    List<Category> categories;
    try {
      projects = req.service.listProjects();
      categories = req.service.listCategories();
    } catch (IOException ex) {
      DialogUiSupport.showError(req.context, "Failed to load projects or categories", ex);
      return;
    }
    TaskFormViews views = buildFormViews(req, projects, categories);
    MaterialAlertDialogBuilder builder =
        new MaterialAlertDialogBuilder(req.context)
            .setTitle(req.existing == null ? "New Task" : "Edit Task")
            .setView(DialogUiSupport.wrapInScroll(req.context, views.form))
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", null);
    if (req.existing != null) {
      builder.setNeutralButton("Delete", null);
    }
    var dialog =
        DialogUiSupport.showManaged(
            req.context, builder, null, () -> buildTaskDraft(req.existing, views));
    if (dialog == null) {
      return;
    }
    wireDeleteButton(dialog, req.context, req.service, req.existing, req.onSaved);
    wireSaveButton(dialog, saveAction(req.context, req.service, req.existing, views, req.onSaved));
  }

  private static java.util.function.BooleanSupplier saveAction(
      Context context,
      ChecklistService service,
      Task existing,
      TaskFormViews views,
      Runnable onSaved) {
    return () -> saveTask(context, service, existing, views, onSaved);
  }

  private static TaskFormViews buildFormViews(
      EditorRequest req, List<Project> projects, List<Category> categories) {
    Context context = req.context;
    Task existing = req.existing;
    Bundle draft = req.draft;
    String initTitle = draftString(draft, "title", existing == null ? "" : existing.title());
    String initProjId = resolveInitialProjectId(req, projects);
    String initCatId = resolveInitialCategoryId(req, categories);
    String fallbackDue =
        existing != null && existing.dueDate() != null
            ? UiFormatters.formatUsDate(existing.dueDate())
            : "";
    String initDue = draftString(draft, "dueDate", fallbackDue);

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
    return new TaskFormViews(form, titleField, projectSpinner, categorySpinner, dueField);
  }

  private static String resolveInitialProjectId(EditorRequest req, List<Project> projects) {
    if (req.draft != null) {
      return req.draft.getString("projectId");
    }
    if (req.existing != null) {
      return req.existing.projectId();
    }
    return req.service.resolveNewTaskProjectId(req.filterProjectId, projects);
  }

  private static String resolveInitialCategoryId(EditorRequest req, List<Category> categories) {
    if (req.draft != null) {
      return req.draft.getString("categoryId");
    }
    if (req.existing != null) {
      return req.existing.categoryId();
    }
    return req.service.resolveNewTaskCategoryId(req.filterCategoryId, categories);
  }

  private static String draftString(Bundle draft, String key, String fallback) {
    return draft != null ? draft.getString(key, "") : fallback;
  }

  private static Bundle buildTaskDraft(Task existing, TaskFormViews views) {
    Bundle b = DialogUiSupport.kindBundle("task_editor");
    if (existing != null) {
      b.putString("taskId", existing.id());
    }
    b.putString("title", views.titleField.getText().toString());
    b.putString("projectId", DialogUiSupport.selectedChoiceId(views.projectSpinner));
    b.putString("categoryId", DialogUiSupport.selectedChoiceId(views.categorySpinner));
    b.putString("dueDate", views.dueField.getText().toString());
    return b;
  }

  private static void wireDeleteButton(
      androidx.appcompat.app.AlertDialog dialog,
      Context context,
      ChecklistService service,
      Task existing,
      Runnable onSaved) {
    if (existing == null) {
      return;
    }
    var deleteBtn = dialog.getButton(android.content.DialogInterface.BUTTON_NEUTRAL);
    if (deleteBtn == null) {
      return;
    }
    deleteBtn.setOnClickListener(
        ignored ->
            DialogUiSupport.confirmDelete(
                context,
                "Delete Task",
                "Delete task '" + existing.title() + "' without logging completion?",
                () -> {
                  if (deleteTask(context, service, existing.id(), onSaved)) {
                    dialog.dismiss();
                  }
                }));
  }

  private static void wireSaveButton(
      androidx.appcompat.app.AlertDialog dialog,
      java.util.function.BooleanSupplier saveAndValidate) {
    dialog
        .getButton(android.content.DialogInterface.BUTTON_POSITIVE)
        .setOnClickListener(
            ignored -> {
              if (saveAndValidate.getAsBoolean()) {
                dialog.dismiss();
              }
            });
  }

  private static boolean saveTask(
      Context context,
      ChecklistService service,
      Task existing,
      TaskFormViews views,
      Runnable onSaved) {
    try {
      String title = views.titleField.getText().toString();
      String projectId = DialogUiSupport.selectedChoiceId(views.projectSpinner);
      String categoryId = DialogUiSupport.selectedChoiceId(views.categorySpinner);
      LocalDate dueDate = UiFormatters.parseUsDate(views.dueField.getText().toString());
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

  private record TaskFormViews(
      LinearLayout form,
      EditText titleField,
      Spinner projectSpinner,
      Spinner categorySpinner,
      EditText dueField) {}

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
