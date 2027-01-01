/*
 * Copyright (c) 2026-2027 John J. Gavel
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

/** Filtering, formatting, and form-building helpers for {@link NotesDialog}. */
/** Filter, formatting, and form helpers for {@link NotesDialog}. */
public final class NotesDialogSupport {

  public static final String FILTER_NONE = "__none__";
  private static final int NOTE_LINES = 4;

  private NotesDialogSupport() {}

  record EditorRequest(
      Context context,
      String initialContent,
      String initialProjectId,
      String initialCategoryId,
      List<Project> projects,
      List<Category> categories) {}

  record EditorViews(
      LinearLayout form, EditText contentField, Spinner projectSpinner, Spinner categorySpinner) {}

  static EditorViews buildEditorViews(EditorRequest req) {
    Context context = req.context;
    EditText contentField = new EditText(context);
    contentField.setMinLines(NOTE_LINES);
    contentField.setHint("Write short note (max 500 characters)");
    contentField.setFilters(
        new InputFilter[] {new InputFilter.LengthFilter(ChecklistConstants.MAX_NOTE_LENGTH)});
    if (req.initialContent != null) {
      contentField.setText(req.initialContent);
    }
    TextView counterView = attachCounter(context, contentField);
    Spinner projectSpinner =
        DialogUiSupport.buildSpinner(
            context, optionalProjects(req.projects), nullToEmpty(req.initialProjectId));
    Spinner categorySpinner =
        DialogUiSupport.buildSpinner(
            context, optionalCategories(req.categories), nullToEmpty(req.initialCategoryId));
    wireScopeSpinners(projectSpinner, categorySpinner);

    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    DialogUiSupport.addLabeledField(context, form, "Content", contentField);
    form.addView(counterView);
    DialogUiSupport.addLabeledField(context, form, "Project (optional)", projectSpinner);
    DialogUiSupport.addLabeledField(context, form, "Category (requires Project)", categorySpinner);
    return new EditorViews(form, contentField, projectSpinner, categorySpinner);
  }

  private static TextView attachCounter(Context context, EditText contentField) {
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
    return counterView;
  }

  private static void wireScopeSpinners(Spinner projectSpinner, Spinner categorySpinner) {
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
  }

  static Bundle buildNoteDraft(Note existing, EditorViews views) {
    Bundle b = DialogUiSupport.kindBundle("notes");
    b.putString("noteContent", views.contentField.getText().toString());
    b.putString("noteProjId", nullToEmpty(DialogUiSupport.selectedChoiceId(views.projectSpinner)));
    b.putString("noteCatId", nullToEmpty(DialogUiSupport.selectedChoiceId(views.categorySpinner)));
    if (existing != null) {
      b.putString("noteId", existing.id());
    }
    return b;
  }

  static boolean saveNote(
      Context context, ChecklistService service, Note existing, EditorViews views) {
    String proj = emptyToNull(DialogUiSupport.selectedChoiceId(views.projectSpinner));
    String cat =
        proj == null ? null : emptyToNull(DialogUiSupport.selectedChoiceId(views.categorySpinner));
    try {
      if (existing == null) {
        service.createNote(views.contentField.getText().toString(), proj, cat);
      } else {
        service.updateNote(existing.id(), views.contentField.getText().toString(), proj, cat);
      }
      return true;
    } catch (IllegalArgumentException | IOException ex) {
      DialogUiSupport.showError(context, "Could not save note", ex);
      return false;
    }
  }

  public static List<Note> filterNotes(List<Note> notes, String projFilter, String catFilter) {
    List<Note> out = new ArrayList<>();
    for (Note n : notes) {
      if (matchesFilter(n.projectId(), projFilter) && matchesFilter(n.categoryId(), catFilter)) {
        out.add(n);
      }
    }
    return out;
  }

  private static boolean matchesFilter(String value, String filter) {
    if (filter == null) {
      return true;
    }
    return FILTER_NONE.equals(filter) ? value == null : filter.equals(value);
  }

  static String formatNoteRow(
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

  static String buildTitle(
      String pId, String cId, Map<String, Project> projects, Map<String, Category> categories) {
    if (pId == null && cId == null) {
      return "Notes (All)";
    }
    String p =
        pId == null
            ? "All"
            : (FILTER_NONE.equals(pId)
                ? "Stand-alone"
                : (projects.containsKey(pId) ? projects.get(pId).name() : "Project"));
    String c =
        cId == null
            ? "All"
            : (FILTER_NONE.equals(cId)
                ? "None"
                : (categories.containsKey(cId) ? categories.get(cId).name() : "Category"));
    return "Notes: " + p + " / " + c;
  }

  static Spinner buildFilterSpinner(
      Context context, List<UiFormatters.ComboChoice> choices, String currentId) {
    return DialogUiSupport.buildSpinner(context, choices, nullToEmpty(currentId));
  }

  public static List<UiFormatters.ComboChoice> filterProjectChoices(List<Project> projects) {
    List<UiFormatters.ComboChoice> choices = new ArrayList<>();
    choices.add(new UiFormatters.ComboChoice("", "All Projects"));
    choices.add(new UiFormatters.ComboChoice(FILTER_NONE, "None (Stand-alone)"));
    for (Project p : projects) {
      String label = p.isShared() ? p.name() + " [Shared]" : p.name();
      choices.add(new UiFormatters.ComboChoice(p.id(), label));
    }
    return choices;
  }

  public static List<UiFormatters.ComboChoice> filterCategoryChoices(List<Category> categories) {
    List<UiFormatters.ComboChoice> choices = new ArrayList<>();
    choices.add(new UiFormatters.ComboChoice("", "All Categories"));
    choices.add(new UiFormatters.ComboChoice(FILTER_NONE, "None"));
    for (Category c : categories) {
      choices.add(new UiFormatters.ComboChoice(c.id(), c.name()));
    }
    return choices;
  }

  static MaterialAlertDialogBuilder filterDialogBuilder(
      Context context, LinearLayout form, Runnable onCancel, Runnable onApply) {
    return new MaterialAlertDialogBuilder(context)
        .setTitle("Filter Notes")
        .setView(DialogUiSupport.wrapInScroll(context, form))
        .setNegativeButton("Cancel", (ignored, w) -> onCancel.run())
        .setPositiveButton("Apply", (ignored, w) -> onApply.run());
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

  private static String nullToEmpty(String value) {
    return value == null ? "" : value;
  }

  private static String emptyToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }
}
