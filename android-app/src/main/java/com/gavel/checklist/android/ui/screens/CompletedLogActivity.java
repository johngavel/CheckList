/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.screens;

import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.gavel.checklist.R;
import com.gavel.checklist.android.MainActivityDialogRouter;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.android.ui.dialogs.CompletedLogDialog;
import com.gavel.checklist.android.ui.dialogs.DialogUiSupport;
import com.gavel.checklist.core.model.CompletedLogEntry;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.service.LogExporter;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** Full-screen Completed Log screen with Year/Project filters and CSV/JSON SAF export. */
public final class CompletedLogActivity extends BaseScreenActivity {

  private static final String STATE_EXPORT_PAYLOAD = "completed_log_export_payload";

  private Spinner yearSpinner;
  private Spinner projectSpinner;
  private CompletedLogAdapter adapter;
  private boolean updatingFilters;
  private List<CompletedLogEntry> currentFiltered = List.of();
  private String pendingExportPayload;

  private final ActivityResultLauncher<String> exportCsvLauncher =
      registerForActivityResult(
          new ActivityResultContracts.CreateDocument("text/csv"), this::writeExport);

  private final ActivityResultLauncher<String> exportJsonLauncher =
      registerForActivityResult(
          new ActivityResultContracts.CreateDocument("application/json"), this::writeExport);

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    if (savedInstanceState != null) {
      this.pendingExportPayload = savedInstanceState.getString(STATE_EXPORT_PAYLOAD);
    }
    initScreenServices(R.layout.activity_list_screen, getString(R.string.action_completed_log));
    findViewById(R.id.fab_screen_add).setVisibility(View.GONE);
    findViewById(R.id.button_empty_create).setVisibility(View.GONE);
    setupFilters();
    setupRecycler();
    refreshContent();
  }

  @Override
  protected void onSaveInstanceState(@NonNull Bundle outState) {
    super.onSaveInstanceState(outState);
    if (pendingExportPayload != null) {
      outState.putString(STATE_EXPORT_PAYLOAD, pendingExportPayload);
    }
  }

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.menu_completed_log, menu);
    boolean hasEntries = !currentFiltered.isEmpty();
    MenuItem csv = menu.findItem(R.id.menu_export_csv);
    MenuItem json = menu.findItem(R.id.menu_export_json);
    if (csv != null) {
      csv.setEnabled(hasEntries);
    }
    if (json != null) {
      json.setEnabled(hasEntries);
    }
    return true;
  }

  @Override
  public boolean onOptionsItemSelected(@NonNull MenuItem item) {
    if (item.getItemId() == R.id.menu_export_csv) {
      triggerExport(false);
      return true;
    }
    if (item.getItemId() == R.id.menu_export_json) {
      triggerExport(true);
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  private void setupFilters() {
    findViewById(R.id.container_screen_filters).setVisibility(View.VISIBLE);
    findViewById(R.id.divider_filters).setVisibility(View.VISIBLE);
    ((TextView) findViewById(R.id.label_filter_one)).setText(R.string.filter_year);
    ((TextView) findViewById(R.id.label_filter_two)).setText(R.string.filter_project);
    this.yearSpinner = findViewById(R.id.spinner_filter_one);
    this.projectSpinner = findViewById(R.id.spinner_filter_two);
    AdapterView.OnItemSelectedListener listener =
        new AdapterView.OnItemSelectedListener() {
          @Override
          public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
            if (!updatingFilters) {
              loadForSelectedYear();
            }
          }

          @Override
          public void onNothingSelected(AdapterView<?> parent) {}
        };
    yearSpinner.setOnItemSelectedListener(listener);
    projectSpinner.setOnItemSelectedListener(listener);
  }

  private void setupRecycler() {
    RecyclerView recycler = findViewById(R.id.recycler_screen_items);
    recycler.setLayoutManager(new LinearLayoutManager(this));
    this.adapter = new CompletedLogAdapter();
    recycler.setAdapter(adapter);
  }

  @Override
  protected void refreshContent() {
    try {
      List<Integer> years = new ArrayList<>(service().listCompletedLogYears());
      if (years.isEmpty()) {
        years.add(LocalDate.now().getYear());
      }
      List<UiFormatters.ComboChoice> yearChoices = new ArrayList<>();
      for (int y : years) {
        yearChoices.add(new UiFormatters.ComboChoice(String.valueOf(y), String.valueOf(y)));
      }
      updatingFilters = true;
      try {
        bindSpinnerChoices(yearSpinner, yearChoices, DialogUiSupport.selectedChoiceId(yearSpinner));
      } finally {
        updatingFilters = false;
      }
      loadForSelectedYear();
    } catch (IOException ex) {
      DialogUiSupport.showError(this, "Failed to load completed log years", ex);
    }
  }

  private void loadForSelectedYear() {
    String yearRaw = DialogUiSupport.selectedChoiceId(yearSpinner);
    int year =
        yearRaw == null || yearRaw.isBlank()
            ? LocalDate.now().getYear()
            : Integer.parseInt(yearRaw);
    try {
      List<CompletedLogEntry> yearEntries = service().listCompletedLogs(year);
      List<Project> activeProjects = service().listProjects();
      updatingFilters = true;
      try {
        bindSpinnerChoices(
            projectSpinner,
            CompletedLogDialog.buildProjectChoices(activeProjects, yearEntries),
            DialogUiSupport.selectedChoiceId(projectSpinner));
      } finally {
        updatingFilters = false;
      }
      String projId = DialogUiSupport.selectedChoiceId(projectSpinner);
      this.currentFiltered =
          yearEntries.stream()
              .filter(e -> projId == null || projId.isEmpty() || projId.equals(e.projectId()))
              .collect(Collectors.toList());
      adapter.submitData(currentFiltered);
      String summary =
          currentFiltered.size() == 1 ? "1 entry" : currentFiltered.size() + " entries";
      updateEmptyAndSummary(
          currentFiltered.isEmpty(), R.string.log_empty_title, R.string.log_empty_filter, summary);
      invalidateOptionsMenu();
    } catch (IOException ex) {
      DialogUiSupport.showError(this, "Failed to load completed log", ex);
    }
  }

  private void triggerExport(boolean json) {
    if (currentFiltered.isEmpty()) {
      return;
    }
    String year = DialogUiSupport.selectedChoiceId(yearSpinner);
    String name = "completed-" + year + (json ? ".json" : ".csv");
    this.pendingExportPayload =
        json ? LogExporter.toJson(currentFiltered) : LogExporter.toCsv(currentFiltered);
    if (json) {
      exportJsonLauncher.launch(name);
    } else {
      exportCsvLauncher.launch(name);
    }
  }

  private void writeExport(android.net.Uri uri) {
    String payload = pendingExportPayload;
    this.pendingExportPayload = null;
    MainActivityDialogRouter.writeExportUri(this, uri, payload);
  }
}
