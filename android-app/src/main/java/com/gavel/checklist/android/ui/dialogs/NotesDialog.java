/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.Context;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.Spinner;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.service.ChecklistService;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Dialog managing Notes with Stand-alone / Project / Category scoping and 500-char limit. */
public final class NotesDialog {

  private NotesDialog() {}

  public static void show(Context context, ChecklistService service, Runnable onDataChanged) {
    showList(context, service, null, null, onDataChanged);
  }

  public static void showFromDraft(
      Context context, ChecklistService service, Bundle draft, Runnable onDataChanged) {
    if (draft == null || !draft.containsKey("noteContent")) {
      show(context, service, onDataChanged);
      return;
    }
    String noteId = draft.getString("noteId");
    Note existing = findNoteSafe(service, noteId);
    showEditorWithDraft(
        new EditorParams(
            context,
            service,
            existing,
            draft.getString("noteContent", ""),
            draft.getString("noteProjId", ""),
            draft.getString("noteCatId", ""),
            () -> show(context, service, onDataChanged),
            onDataChanged));
  }

  private static Note findNoteSafe(ChecklistService service, String noteId) {
    if (noteId == null) {
      return null;
    }
    try {
      return service.listNotes().stream()
          .filter(n -> n.id().equals(noteId))
          .findFirst()
          .orElse(null);
    } catch (IOException ignored) {
      return null;
    }
  }

  private static void showList(
      Context context,
      ChecklistService service,
      String filterProjectId,
      String filterCategoryId,
      Runnable onDataChanged) {
    List<Note> allNotes;
    List<Project> projects;
    List<Category> categories;
    try {
      allNotes = service.listNotes();
      projects = service.listProjects();
      categories = service.listCategories();
    } catch (IOException ex) {
      DialogUiSupport.showError(context, "Failed to load notes", ex);
      return;
    }
    Map<String, Project> projectMap = UiFormatters.mapProjectsById(projects);
    Map<String, Category> categoryMap = UiFormatters.mapCategoriesById(categories);
    Runnable reopen =
        () -> showList(context, service, filterProjectId, filterCategoryId, onDataChanged);
    MaterialAlertDialogBuilder builder =
        buildListDialog(
            new ListDialogParams(
                context,
                service,
                NotesDialogSupport.buildTitle(
                    filterProjectId, filterCategoryId, projectMap, categoryMap),
                NotesDialogSupport.filterNotes(allNotes, filterProjectId, filterCategoryId),
                projectMap,
                categoryMap,
                reopen,
                () ->
                    showFilterDialog(
                        new FilterParams(
                            context,
                            service,
                            projects,
                            categories,
                            filterProjectId,
                            filterCategoryId,
                            onDataChanged)),
                onDataChanged));
    DialogUiSupport.showManaged(context, builder, null, () -> DialogUiSupport.kindBundle("notes"));
  }

  private record ListDialogParams(
      Context context,
      ChecklistService service,
      String title,
      List<Note> filtered,
      Map<String, Project> projectMap,
      Map<String, Category> categoryMap,
      Runnable reopen,
      Runnable onFilter,
      Runnable onDataChanged) {}

  private static MaterialAlertDialogBuilder buildListDialog(ListDialogParams params) {
    String[] rows = new String[params.filtered.size()];
    for (int i = 0; i < params.filtered.size(); i++) {
      rows[i] =
          NotesDialogSupport.formatNoteRow(
              params.filtered.get(i), params.projectMap, params.categoryMap);
    }
    MaterialAlertDialogBuilder builder =
        new MaterialAlertDialogBuilder(params.context)
            .setTitle(params.title)
            .setPositiveButton("Close", null)
            .setNeutralButton(
                "+ Add Note",
                (ignored, w) ->
                    showEditor(
                        params.context, params.service, null, params.reopen, params.onDataChanged))
            .setNegativeButton("Filter", (ignored, w) -> params.onFilter.run());
    if (rows.length == 0) {
      builder.setMessage("No notes match the current filter. Tap + Add Note to create one.");
    } else {
      builder.setItems(
          rows,
          (ignored, index) ->
              showNoteActions(
                  params.context,
                  params.service,
                  params.filtered.get(index),
                  params.reopen,
                  params.onDataChanged));
    }
    return builder;
  }

  private record FilterParams(
      Context context,
      ChecklistService service,
      List<Project> projects,
      List<Category> categories,
      String currentProjectId,
      String currentCategoryId,
      Runnable onDataChanged) {}

  private static void showFilterDialog(FilterParams params) {
    LinearLayout form = DialogUiSupport.makeFormContainer(params.context);
    Spinner projSpinner =
        NotesDialogSupport.buildFilterSpinner(
            params.context,
            NotesDialogSupport.filterProjectChoices(params.projects),
            params.currentProjectId);
    Spinner catSpinner =
        NotesDialogSupport.buildFilterSpinner(
            params.context,
            NotesDialogSupport.filterCategoryChoices(params.categories),
            params.currentCategoryId);
    DialogUiSupport.addLabeledField(params.context, form, "Project", projSpinner);
    DialogUiSupport.addLabeledField(params.context, form, "Category", catSpinner);
    Runnable reopen =
        () ->
            showList(
                params.context,
                params.service,
                params.currentProjectId,
                params.currentCategoryId,
                params.onDataChanged);
    Runnable apply =
        () -> {
          String p = DialogUiSupport.selectedChoiceId(projSpinner);
          String c = DialogUiSupport.selectedChoiceId(catSpinner);
          showList(
              params.context,
              params.service,
              p != null && p.isEmpty() ? null : p,
              c != null && c.isEmpty() ? null : c,
              params.onDataChanged);
        };
    DialogUiSupport.showManaged(
        params.context,
        NotesDialogSupport.filterDialogBuilder(params.context, form, reopen, apply),
        reopen,
        () -> DialogUiSupport.kindBundle("notes"));
  }

  private static void showNoteActions(
      Context context,
      ChecklistService service,
      Note note,
      Runnable reopenList,
      Runnable onDataChanged) {
    DialogUiSupport.showManaged(
        context,
        new MaterialAlertDialogBuilder(context)
            .setTitle("Note Action")
            .setMessage(note.content())
            .setPositiveButton(
                "Edit",
                (ignored, w) -> showEditor(context, service, note, reopenList, onDataChanged))
            .setNeutralButton(
                "Delete",
                (ignored, w) ->
                    DialogUiSupport.confirmDelete(
                        context,
                        "Delete Note",
                        "Delete this note permanently?",
                        () -> deleteNote(context, service, note, reopenList, onDataChanged),
                        reopenList))
            .setNegativeButton("Back", (ignored, w) -> reopenList.run()),
        reopenList,
        () -> DialogUiSupport.kindBundle("notes"));
  }

  private static void deleteNote(
      Context context,
      ChecklistService service,
      Note note,
      Runnable reopenList,
      Runnable onDataChanged) {
    try {
      service.deleteNote(note.id());
      onDataChanged.run();
      reopenList.run();
    } catch (IllegalArgumentException | IOException ex) {
      DialogUiSupport.showError(context, "Failed to delete note", ex, reopenList);
    }
  }

  public static void showStandaloneEditor(
      Context context, ChecklistService service, Note existing, Runnable onDataChanged) {
    showEditor(context, service, existing, () -> {}, onDataChanged);
  }

  public static void showStandaloneFromDraft(
      Context context, ChecklistService service, Bundle draft, Runnable onDataChanged) {
    if (draft == null || !draft.containsKey("noteContent")) {
      return;
    }
    String noteId = draft.getString("noteId");
    Note existing = findNoteSafe(service, noteId);
    if (noteId != null && existing == null) {
      android.widget.Toast.makeText(context, "Note was deleted", android.widget.Toast.LENGTH_SHORT)
          .show();
      return;
    }
    showEditorWithDraft(
        new EditorParams(
            context,
            service,
            existing,
            draft.getString("noteContent", ""),
            draft.getString("noteProjId", ""),
            draft.getString("noteCatId", ""),
            () -> {},
            onDataChanged));
  }

  private static void showEditor(
      Context context,
      ChecklistService service,
      Note existing,
      Runnable reopenList,
      Runnable onDataChanged) {
    showEditorWithDraft(
        new EditorParams(
            context,
            service,
            existing,
            existing == null ? "" : existing.content(),
            existing == null || existing.projectId() == null ? "" : existing.projectId(),
            existing == null || existing.categoryId() == null ? "" : existing.categoryId(),
            reopenList,
            onDataChanged));
  }

  private record EditorParams(
      Context context,
      ChecklistService service,
      Note existing,
      String initialContent,
      String initialProjectId,
      String initialCategoryId,
      Runnable reopenList,
      Runnable onDataChanged) {}

  private static void showEditorWithDraft(EditorParams params) {
    List<Project> projects;
    List<Category> categories;
    try {
      projects = params.service.listProjects();
      categories = params.service.listCategories();
    } catch (IOException ex) {
      DialogUiSupport.showError(params.context, "Failed to load note metadata", ex);
      return;
    }
    NotesDialogSupport.EditorViews views =
        NotesDialogSupport.buildEditorViews(
            new NotesDialogSupport.EditorRequest(
                params.context,
                params.initialContent,
                params.initialProjectId,
                params.initialCategoryId,
                projects,
                categories));
    var dialog = showEditorDialog(params, views);
    if (dialog != null) {
      wireEditorSaveButton(dialog, params, views);
    }
  }

  private static androidx.appcompat.app.AlertDialog showEditorDialog(
      EditorParams params, NotesDialogSupport.EditorViews views) {
    MaterialAlertDialogBuilder builder =
        new MaterialAlertDialogBuilder(params.context)
            .setTitle(params.existing == null ? "Add Note" : "Edit Note")
            .setView(DialogUiSupport.wrapInScroll(params.context, views.form()))
            .setNegativeButton("Cancel", (ignored, w) -> params.reopenList.run())
            .setPositiveButton("Save", null);
    if (params.existing != null) {
      builder.setNeutralButton("Delete", null);
    }
    var dialog =
        DialogUiSupport.showManaged(
            params.context,
            builder,
            params.reopenList,
            () -> NotesDialogSupport.buildNoteDraft(params.existing, views));
    if (dialog != null && params.existing != null) {
      dialog
          .getButton(android.content.DialogInterface.BUTTON_NEUTRAL)
          .setOnClickListener(
              ignored ->
                  DialogUiSupport.confirmDelete(
                      params.context,
                      "Delete Note",
                      "Delete this note?",
                      () -> {
                        try {
                          params.service.deleteNote(params.existing.id());
                          dialog.dismiss();
                          params.onDataChanged.run();
                          params.reopenList.run();
                        } catch (IllegalArgumentException | IOException ex) {
                          DialogUiSupport.showError(params.context, "Failed to delete note", ex);
                          params.onDataChanged.run();
                        }
                      },
                      null));
    }
    return dialog;
  }

  private static void wireEditorSaveButton(
      androidx.appcompat.app.AlertDialog dialog,
      EditorParams params,
      NotesDialogSupport.EditorViews views) {
    dialog
        .getButton(android.content.DialogInterface.BUTTON_POSITIVE)
        .setOnClickListener(
            ignored -> {
              if (NotesDialogSupport.saveNote(
                  params.context, params.service, params.existing, views)) {
                dialog.dismiss();
                params.onDataChanged.run();
                params.reopenList.run();
              }
            });
  }
}
