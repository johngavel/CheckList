/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import com.gavel.checklist.R;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.service.ChecklistService;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Notes manager supporting stand-alone, project-only, and project+category 500-char notes. */
public final class NotesDialog {

  private static final int NOTE_LINES = 4;
  private static final String FILTER_NONE = "__NONE__";

  private NotesDialog() {}

  public static void show(Context context, ChecklistService service, Runnable onDataChanged) {
    showList(context, service, null, null, onDataChanged);
  }

  public static void showFromDraft(
      Context context, ChecklistService service, Bundle draft, Runnable onDataChanged) {
    if (draft != null && draft.containsKey("noteContent")) {
      String noteId = draft.getString("noteId");
      Note existing = null;
      if (noteId != null) {
        try {
          existing =
              service.listNotes().stream()
                  .filter(n -> n.id().equals(noteId))
                  .findFirst()
                  .orElse(null);
        } catch (IOException ignored) {
          existing = null;
        }
      }
      showEditorWithDraft(
          context,
          service,
          existing,
          draft.getString("noteContent", ""),
          draft.getString("noteProjId", ""),
          draft.getString("noteCatId", ""),
          () -> show(context, service, onDataChanged),
          onDataChanged);
      return;
    }
    show(context, service, onDataChanged);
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
    List<Note> filtered = filterNotes(allNotes, filterProjectId, filterCategoryId);
    String[] rows = new String[filtered.size()];
    for (int i = 0; i < filtered.size(); i++) {
      rows[i] = formatNoteRow(filtered.get(i), projectMap, categoryMap);
    }

    String title = buildTitle(filterProjectId, filterCategoryId, projectMap, categoryMap);
    MaterialAlertDialogBuilder builder =
        new MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setPositiveButton("Close", null)
            .setNeutralButton(
                "+ Add Note",
                (ignored, w) ->
                    showEditor(
                        context,
                        service,
                        null,
                        () ->
                            showList(
                                context, service, filterProjectId, filterCategoryId, onDataChanged),
                        onDataChanged))
            .setNegativeButton(
                "Filter",
                (ignored, w) ->
                    showFilterDialog(
                        context,
                        service,
                        projects,
                        categories,
                        filterProjectId,
                        filterCategoryId,
                        onDataChanged));

    if (rows.length == 0) {
      builder.setMessage("No notes match the current filter. Tap + Add Note to create one.");
    } else {
      builder.setItems(
          rows,
          (ignored, index) ->
              showNoteActions(
                  context,
                  service,
                  filtered.get(index),
                  () ->
                      showList(context, service, filterProjectId, filterCategoryId, onDataChanged),
                  onDataChanged));
    }
    DialogUiSupport.showManaged(context, builder, null, () -> DialogUiSupport.kindBundle("notes"));
  }

  private static void showFilterDialog(
      Context context,
      ChecklistService service,
      List<Project> projects,
      List<Category> categories,
      String currentProjectId,
      String currentCategoryId,
      Runnable onDataChanged) {
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    List<UiFormatters.ComboChoice> projChoices = new ArrayList<>();
    projChoices.add(new UiFormatters.ComboChoice("", "All Projects"));
    projChoices.add(new UiFormatters.ComboChoice(FILTER_NONE, "None (Stand-alone)"));
    for (Project p : projects) {
      projChoices.add(new UiFormatters.ComboChoice(p.id(), p.name()));
    }
    List<UiFormatters.ComboChoice> catChoices = new ArrayList<>();
    catChoices.add(new UiFormatters.ComboChoice("", "All Categories"));
    catChoices.add(new UiFormatters.ComboChoice(FILTER_NONE, "None"));
    for (Category c : categories) {
      catChoices.add(new UiFormatters.ComboChoice(c.id(), c.name()));
    }
    Spinner projSpinner =
        DialogUiSupport.buildSpinner(context, projChoices, nullToEmpty(currentProjectId));
    Spinner catSpinner =
        DialogUiSupport.buildSpinner(context, catChoices, nullToEmpty(currentCategoryId));
    DialogUiSupport.addLabeledField(context, form, "Project", projSpinner);
    DialogUiSupport.addLabeledField(context, form, "Category", catSpinner);
    DialogUiSupport.showManaged(
        context,
        new MaterialAlertDialogBuilder(context)
            .setTitle("Filter Notes")
            .setView(DialogUiSupport.wrapInScroll(context, form))
            .setNegativeButton(
                "Cancel",
                (ignored, w) ->
                    showList(context, service, currentProjectId, currentCategoryId, onDataChanged))
            .setPositiveButton(
                "Apply",
                (ignored, w) -> {
                  String p = DialogUiSupport.selectedChoiceId(projSpinner);
                  String c = DialogUiSupport.selectedChoiceId(catSpinner);
                  showList(
                      context,
                      service,
                      p != null && p.isEmpty() ? null : p,
                      c != null && c.isEmpty() ? null : c,
                      onDataChanged);
                }),
        () -> showList(context, service, currentProjectId, currentCategoryId, onDataChanged),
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
                        () -> {
                          try {
                            service.deleteNote(note.id());
                            onDataChanged.run();
                            reopenList.run();
                          } catch (IllegalArgumentException | IOException ex) {
                            DialogUiSupport.showError(
                                context, "Failed to delete note", ex, reopenList);
                          }
                        },
                        reopenList))
            .setNegativeButton("Back", (ignored, w) -> reopenList.run()),
        reopenList,
        () -> DialogUiSupport.kindBundle("notes"));
  }

  private static void showEditor(
      Context context,
      ChecklistService service,
      Note existing,
      Runnable reopenList,
      Runnable onDataChanged) {
    showEditorWithDraft(
        context,
        service,
        existing,
        existing == null ? "" : existing.content(),
        existing == null ? "" : nullToEmpty(existing.projectId()),
        existing == null ? "" : nullToEmpty(existing.categoryId()),
        reopenList,
        onDataChanged);
  }

  private static void showEditorWithDraft(
      Context context,
      ChecklistService service,
      Note existing,
      String initialContent,
      String initialProjectId,
      String initialCategoryId,
      Runnable reopenList,
      Runnable onDataChanged) {
    List<Project> projects;
    List<Category> categories;
    try {
      projects = service.listProjects();
      categories = service.listCategories();
    } catch (IOException ex) {
      DialogUiSupport.showError(context, "Failed to load note metadata", ex);
      return;
    }
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText contentField = new EditText(context);
    contentField.setMinLines(NOTE_LINES);
    contentField.setHint("Write short note (max 500 characters)");
    contentField.setFilters(
        new InputFilter[] {new InputFilter.LengthFilter(ChecklistConstants.MAX_NOTE_LENGTH)});
    if (initialContent != null) {
      contentField.setText(initialContent);
    }
    TextView counterView = new TextView(context);
    counterView.setText(
        context.getString(
            R.string.note_char_count,
            contentField.getText().length(),
            ChecklistConstants.MAX_NOTE_LENGTH));
    contentField.addTextChangedListener(
        new TextWatcher() {
          @Override
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          @Override
          public void onTextChanged(CharSequence s, int start, int before, int count) {
            counterView.setText(
                context.getString(
                    R.string.note_char_count, s.length(), ChecklistConstants.MAX_NOTE_LENGTH));
          }

          @Override
          public void afterTextChanged(Editable s) {}
        });

    Spinner projectSpinner =
        DialogUiSupport.buildSpinner(
            context, optionalProjects(projects), nullToEmpty(initialProjectId));
    Spinner categorySpinner =
        DialogUiSupport.buildSpinner(
            context, optionalCategories(categories), nullToEmpty(initialCategoryId));
    categorySpinner.setEnabled(
        !nullToEmpty(DialogUiSupport.selectedChoiceId(projectSpinner)).isEmpty());
    projectSpinner.setOnItemSelectedListener(
        new AdapterView.OnItemSelectedListener() {
          @Override
          public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
            String sel = DialogUiSupport.selectedChoiceId(projectSpinner);
            boolean hasProj = sel != null && !sel.isEmpty();
            categorySpinner.setEnabled(hasProj);
            if (!hasProj) {
              categorySpinner.setSelection(0);
            }
          }

          @Override
          public void onNothingSelected(AdapterView<?> parent) {}
        });

    DialogUiSupport.addLabeledField(context, form, "Content", contentField);
    form.addView(counterView);
    DialogUiSupport.addLabeledField(context, form, "Project (optional)", projectSpinner);
    DialogUiSupport.addLabeledField(context, form, "Category (requires Project)", categorySpinner);

    var dialog =
        DialogUiSupport.showManaged(
            context,
            new MaterialAlertDialogBuilder(context)
                .setTitle(existing == null ? "Add Note" : "Edit Note")
                .setView(DialogUiSupport.wrapInScroll(context, form))
                .setNegativeButton("Cancel", (ignored, w) -> reopenList.run())
                .setPositiveButton("Save", null),
            reopenList,
            () -> {
              Bundle b = DialogUiSupport.kindBundle("notes");
              b.putString("noteContent", contentField.getText().toString());
              b.putString(
                  "noteProjId", nullToEmpty(DialogUiSupport.selectedChoiceId(projectSpinner)));
              b.putString(
                  "noteCatId", nullToEmpty(DialogUiSupport.selectedChoiceId(categorySpinner)));
              if (existing != null) {
                b.putString("noteId", existing.id());
              }
              return b;
            });
    if (dialog == null) {
      return;
    }
    dialog
        .getButton(android.content.DialogInterface.BUTTON_POSITIVE)
        .setOnClickListener(
            ignored -> {
              String proj = emptyToNull(DialogUiSupport.selectedChoiceId(projectSpinner));
              String cat =
                  proj == null
                      ? null
                      : emptyToNull(DialogUiSupport.selectedChoiceId(categorySpinner));
              try {
                if (existing == null) {
                  service.createNote(contentField.getText().toString(), proj, cat);
                } else {
                  service.updateNote(existing.id(), contentField.getText().toString(), proj, cat);
                }
                dialog.dismiss();
                onDataChanged.run();
                reopenList.run();
              } catch (IllegalArgumentException | IOException ex) {
                DialogUiSupport.showError(context, "Could not save note", ex);
              }
            });
  }

  private static List<Note> filterNotes(List<Note> notes, String projFilter, String catFilter) {
    List<Note> out = new ArrayList<>();
    for (Note n : notes) {
      if (projFilter != null) {
        if (FILTER_NONE.equals(projFilter) && n.projectId() != null) {
          continue;
        }
        if (!FILTER_NONE.equals(projFilter) && !projFilter.equals(n.projectId())) {
          continue;
        }
      }
      if (catFilter != null) {
        if (FILTER_NONE.equals(catFilter) && n.categoryId() != null) {
          continue;
        }
        if (!FILTER_NONE.equals(catFilter) && !catFilter.equals(n.categoryId())) {
          continue;
        }
      }
      out.add(n);
    }
    return out;
  }

  private static String formatNoteRow(
      Note n, Map<String, Project> projects, Map<String, Category> categories) {
    String scope;
    if (n.projectId() == null) {
      scope = "Stand-alone";
    } else {
      String pName =
          projects.containsKey(n.projectId()) ? projects.get(n.projectId()).name() : "Unknown";
      String cName =
          n.categoryId() != null && categories.containsKey(n.categoryId())
              ? " / " + categories.get(n.categoryId()).name()
              : "";
      scope = pName + cName;
    }
    return "[" + scope + "]\n" + n.content();
  }

  private static String buildTitle(
      String pId, String cId, Map<String, Project> projects, Map<String, Category> categories) {
    if (pId == null && cId == null) {
      return "Notes (All)";
    }
    String projLabel =
        pId == null
            ? "All Projects"
            : pId.equals(FILTER_NONE)
                ? "Stand-alone"
                : projects.containsKey(pId) ? projects.get(pId).name() : "Project";
    if (cId == null) {
      return "Notes (" + projLabel + ")";
    }
    String catLabel =
        cId.equals(FILTER_NONE)
            ? "No Category"
            : categories.containsKey(cId) ? categories.get(cId).name() : "Category";
    return "Notes (" + projLabel + " / " + catLabel + ")";
  }

  private static List<UiFormatters.ComboChoice> optionalProjects(List<Project> projects) {
    List<UiFormatters.ComboChoice> list = new ArrayList<>();
    list.add(new UiFormatters.ComboChoice("", "None (Stand-alone)"));
    for (Project p : projects) {
      list.add(new UiFormatters.ComboChoice(p.id(), p.name()));
    }
    return list;
  }

  private static List<UiFormatters.ComboChoice> optionalCategories(List<Category> categories) {
    List<UiFormatters.ComboChoice> list = new ArrayList<>();
    list.add(new UiFormatters.ComboChoice("", "None"));
    for (Category c : categories) {
      list.add(new UiFormatters.ComboChoice(c.id(), c.name()));
    }
    return list;
  }

  private static String nullToEmpty(String s) {
    return s == null ? "" : s;
  }

  private static String emptyToNull(String s) {
    return s == null || s.isBlank() ? null : s;
  }
}
