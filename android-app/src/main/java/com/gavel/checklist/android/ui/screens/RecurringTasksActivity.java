/*
 * Copyright (c) 2026 John J. Gavel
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
import com.gavel.checklist.android.ui.dialogs.RecurringTasksDialog;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurringTask;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Full-screen Recurring Tasks screen grouped into Category cards with Project/Category filters. */
public final class RecurringTasksActivity extends BaseScreenActivity {

  private final Set<String> collapsedIds = new HashSet<>();
  private Spinner projectSpinner;
  private Spinner categorySpinner;
  private RecurringSectionAdapter adapter;
  private boolean updatingFilters;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    initScreenServices(R.layout.activity_list_screen, getString(R.string.action_recurring));
    setupFilters();
    setupRecycler();
    findViewById(R.id.fab_screen_add).setOnClickListener(ignored -> openEditor(null));
    findViewById(R.id.button_empty_create).setOnClickListener(ignored -> openEditor(null));
    refreshContent();
    Bundle draft = savedDialogDraft(savedInstanceState);
    if (draft != null && draft.containsKey("recTitle")) {
      RecurringTasksDialog.showStandaloneFromDraft(this, service(), draft, this::onLocalEdit);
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
    this.adapter =
        new RecurringSectionAdapter(
            new RecurringSectionAdapter.Callbacks() {
              @Override
              public void onToggleCollapse(Category category) {
                if (!collapsedIds.add(category.id())) {
                  collapsedIds.remove(category.id());
                }
                applyFilterAndBind();
              }

              @Override
              public void onEditSchedule(RecurringTask schedule) {
                openEditor(schedule);
              }

              @Override
              public void onDeleteSchedule(RecurringTask schedule) {
                confirmDelete(schedule);
              }
            });
    recycler.setAdapter(adapter);
  }

  @Override
  protected void refreshContent() {
    try {
      List<Project> projects = service().listProjects();
      List<Category> categories = service().listCategories();
      populateFilters(projects, categories);
      applyFilterAndBind();
    } catch (IOException ex) {
      DialogUiSupport.showError(this, "Failed to load recurring tasks", ex);
    }
  }

  private void populateFilters(List<Project> projects, List<Category> categories) {
    updatingFilters = true;
    try {
      String prevProj = DialogUiSupport.selectedChoiceId(projectSpinner);
      String prevCat = DialogUiSupport.selectedChoiceId(categorySpinner);
      List<UiFormatters.ComboChoice> projChoices = new ArrayList<>();
      projChoices.add(new UiFormatters.ComboChoice("", "All Projects"));
      for (Project p : projects) {
        projChoices.add(new UiFormatters.ComboChoice(p.id(), p.name()));
      }
      bindSpinnerChoices(projectSpinner, projChoices, prevProj);

      List<UiFormatters.ComboChoice> catChoices = new ArrayList<>();
      catChoices.add(new UiFormatters.ComboChoice("", "All Categories"));
      for (Category c : categories) {
        catChoices.add(new UiFormatters.ComboChoice(c.id(), c.name()));
      }
      bindSpinnerChoices(categorySpinner, catChoices, prevCat);
    } finally {
      updatingFilters = false;
    }
  }

  private void applyFilterAndBind() {
    try {
      String projId = DialogUiSupport.selectedChoiceId(projectSpinner);
      String catId = DialogUiSupport.selectedChoiceId(categorySpinner);
      List<RecurringTask> all = service().listRecurringTasks();
      List<RecurringTask> filtered =
          all.stream()
              .filter(r -> projId == null || projId.isEmpty() || projId.equals(r.projectId()))
              .filter(r -> catId == null || catId.isEmpty() || catId.equals(r.categoryId()))
              .collect(Collectors.toList());
      List<Category> categories = service().listCategories();
      Map<String, Project> projectMap = UiFormatters.mapProjectsById(service().listProjects());
      adapter.submitData(filtered, categories, projectMap, collapsedIds);
      String summary = filtered.size() == 1 ? "1 schedule" : filtered.size() + " schedules";
      updateEmptyAndSummary(
          filtered.isEmpty(),
          R.string.recurring_empty_title,
          R.string.recurring_empty_subtitle,
          summary);
    } catch (IOException ex) {
      DialogUiSupport.showError(this, "Failed to filter recurring tasks", ex);
    }
  }

  private void openEditor(RecurringTask existing) {
    RecurringTasksDialog.showStandaloneEditor(this, service(), existing, this::onLocalEdit);
  }

  private void confirmDelete(RecurringTask schedule) {
    DialogUiSupport.confirmDelete(
        this,
        "Delete Recurring Schedule",
        "Delete recurring schedule '" + schedule.title() + "'?",
        () -> {
          try {
            service().deleteRecurringTask(schedule.id());
            onLocalEdit();
          } catch (IllegalArgumentException | IOException ex) {
            DialogUiSupport.showError(this, "Delete failed", ex);
          }
        },
        null);
  }
}
