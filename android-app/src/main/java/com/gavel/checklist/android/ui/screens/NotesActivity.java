/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.screens;

import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.gavel.checklist.R;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.android.ui.dialogs.DialogUiSupport;
import com.gavel.checklist.android.ui.dialogs.NotesDialog;
import com.gavel.checklist.android.ui.dialogs.NotesDialogSupport;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Full-screen Notes screen with inline Project/Category/Stand-alone filters and card list. */
public final class NotesActivity extends BaseScreenActivity {

  private Spinner projectSpinner;
  private Spinner categorySpinner;
  private NotesCardAdapter adapter;
  private boolean updatingFilters;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    initScreenServices(R.layout.activity_list_screen, getString(R.string.action_notes));
    setupFilters();
    setupRecycler();
    findViewById(R.id.fab_screen_add).setOnClickListener(ignored -> openEditor(null));
    findViewById(R.id.button_empty_create).setOnClickListener(ignored -> openEditor(null));
    refreshContent();
    Bundle draft = savedDialogDraft(savedInstanceState);
    if (draft != null && draft.containsKey("noteContent")) {
      NotesDialog.showStandaloneFromDraft(this, service(), draft, this::onLocalEdit);
    }
  }

  private void setupFilters() {
    findViewById(R.id.container_screen_filters).setVisibility(View.VISIBLE);
    findViewById(R.id.divider_filters).setVisibility(View.VISIBLE);
    ((TextView) findViewById(R.id.label_filter_one)).setText(R.string.filter_project);
    ((TextView) findViewById(R.id.label_filter_two)).setText(R.string.filter_category);
    this.projectSpinner = findViewById(R.id.spinner_filter_one);
    this.categorySpinner = findViewById(R.id.spinner_filter_two);
    AdapterView.OnItemSelectedListener listener =
        new AdapterView.OnItemSelectedListener() {
          @Override
          public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
            if (!updatingFilters) {
              applyFilterAndBind();
            }
          }

          @Override
          public void onNothingSelected(AdapterView<?> parent) {}
        };
    projectSpinner.setOnItemSelectedListener(listener);
    categorySpinner.setOnItemSelectedListener(listener);
  }

  private void setupRecycler() {
    RecyclerView recycler = findViewById(R.id.recycler_screen_items);
    recycler.setLayoutManager(new LinearLayoutManager(this));
    this.adapter = new NotesCardAdapter(this::openEditor, this::confirmDelete);
    recycler.setAdapter(adapter);
  }

  @Override
  protected void refreshContent() {
    try {
      List<Project> projects = service().listProjects();
      List<Category> categories = service().listCategories();
      updatingFilters = true;
      try {
        bindSpinnerChoices(
            projectSpinner,
            NotesDialogSupport.filterProjectChoices(projects),
            DialogUiSupport.selectedChoiceId(projectSpinner));
        bindSpinnerChoices(
            categorySpinner,
            NotesDialogSupport.filterCategoryChoices(categories),
            DialogUiSupport.selectedChoiceId(categorySpinner));
      } finally {
        updatingFilters = false;
      }
      applyFilterAndBind();
    } catch (IOException ex) {
      DialogUiSupport.showError(this, "Failed to load notes", ex);
    }
  }

  private void applyFilterAndBind() {
    try {
      String projId = emptyToNull(DialogUiSupport.selectedChoiceId(projectSpinner));
      String catId = emptyToNull(DialogUiSupport.selectedChoiceId(categorySpinner));
      List<Note> filtered = NotesDialogSupport.filterNotes(service().listNotes(), projId, catId);
      Map<String, Project> projectMap = UiFormatters.mapProjectsById(service().listProjects());
      Map<String, Category> categoryMap =
          UiFormatters.mapCategoriesById(service().listCategories());
      adapter.submitData(filtered, projectMap, categoryMap);
      String summary = filtered.size() == 1 ? "1 note" : filtered.size() + " notes";
      updateEmptyAndSummary(
          filtered.isEmpty(), R.string.notes_empty_title, R.string.notes_empty_subtitle, summary);
    } catch (IOException ex) {
      DialogUiSupport.showError(this, "Failed to filter notes", ex);
    }
  }

  private void openEditor(Note existing) {
    NotesDialog.showStandaloneEditor(this, service(), existing, this::onLocalEdit);
  }

  private void confirmDelete(Note note) {
    DialogUiSupport.confirmDelete(
        this,
        "Delete Note",
        "Delete this note?",
        () -> {
          try {
            service().deleteNote(note.id());
            onLocalEdit();
          } catch (IllegalArgumentException | IOException ex) {
            DialogUiSupport.showError(this, "Failed to delete note", ex);
          }
        },
        null);
  }

  private static String emptyToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }
}
