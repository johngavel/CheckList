/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.Context;
import android.widget.EditText;
import android.widget.LinearLayout;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.service.ChecklistService;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.util.List;

/** Dialog managing Projects (list, add, rename, guarded delete). */
public final class ProjectsDialog {

  private ProjectsDialog() {}

  public static void show(Context context, ChecklistService service, Runnable onDataChanged) {
    List<Project> projects;
    try {
      projects = service.listProjects();
    } catch (IOException ex) {
      DialogUiSupport.showError(context, "Failed to load projects", ex);
      return;
    }
    String[] names = new String[projects.size()];
    for (int i = 0; i < projects.size(); i++) {
      names[i] = projects.get(i).name();
    }
    new MaterialAlertDialogBuilder(context)
        .setTitle("Projects")
        .setItems(
            names,
            (ignored, index) ->
                showProjectActions(context, service, projects.get(index), onDataChanged))
        .setPositiveButton("Close", null)
        .setNeutralButton(
            "+ New Project", (ignored, w) -> showEditor(context, service, null, onDataChanged))
        .show();
  }

  private static void showProjectActions(
      Context context, ChecklistService service, Project project, Runnable onDataChanged) {
    String[] options = {"Rename Project", "Delete Project"};
    new MaterialAlertDialogBuilder(context)
        .setTitle(project.name())
        .setItems(
            options,
            (ignored, which) -> {
              if (which == 0) {
                showEditor(context, service, project, onDataChanged);
              } else {
                DialogUiSupport.confirmDelete(
                    context,
                    "Delete Project",
                    "Delete project '" + project.name() + "'?",
                    () -> {
                      try {
                        service.deleteProject(project.id());
                        onDataChanged.run();
                        show(context, service, onDataChanged);
                      } catch (IllegalArgumentException | IllegalStateException | IOException ex) {
                        DialogUiSupport.showError(context, "Cannot delete project", ex);
                      }
                    });
              }
            })
        .setNegativeButton("Back", (ignored, w) -> show(context, service, onDataChanged))
        .show();
  }

  private static void showEditor(
      Context context, ChecklistService service, Project existing, Runnable onDataChanged) {
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText input =
        DialogUiSupport.singleLineInput(
            context, "Project name", existing == null ? "" : existing.name());
    DialogUiSupport.addLabeledField(context, form, "Project Name", input);
    new MaterialAlertDialogBuilder(context)
        .setTitle(existing == null ? "New Project" : "Rename Project")
        .setView(form)
        .setNegativeButton("Cancel", (ignored, w) -> show(context, service, onDataChanged))
        .setPositiveButton(
            "Save",
            (ignored, w) -> {
              try {
                if (existing == null) {
                  service.createProject(input.getText().toString());
                } else {
                  service.renameProject(existing.id(), input.getText().toString());
                }
                onDataChanged.run();
                show(context, service, onDataChanged);
              } catch (IllegalArgumentException | IOException ex) {
                DialogUiSupport.showError(context, "Could not save project", ex);
              }
            })
        .show();
  }
}
