/*
 * Copyright (c) 2026-2027 John J. Gavel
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
import com.gavel.checklist.android.ui.UiFormatters;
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

  private static final String STATE_SELECTED_YEAR = "completed_log_selected_year";
  private static final String STATE_SELECTED_PROJECT = "completed_log_selected_project";
  private static final String STATE_EXPORT_JSON = "completed_log_export_json";
  private static final String STATE_EXPORT_YEAR = "completed_log_export_year";
  private static final String STATE_EXPORT_PROJECT = "completed_log_export_project";

  private record ExportRequest(boolean json, int year, String projectId) {}

  private Spinner yearSpinner;
  private Spinner projectSpinner;
  private CompletedLogAdapter adapter;
  private boolean updatingFilters;
  private String lastQueryKey;
  private int loadedYear = -1;
  private List<CompletedLogEntry> loadedYearEntries = List.of();
  private List<CompletedLogEntry> currentFiltered = List.of();
  private String restoredYearId;
  private String restoredProjectId;
  private ExportRequest pendingExport;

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
      this.restoredYearId = savedInstanceState.getString(STATE_SELECTED_YEAR);
      this.restoredProjectId = savedInstanceState.getString(STATE_SELECTED_PROJECT);
      int exportYear = savedInstanceState.getInt(STATE_EXPORT_YEAR, -1);
      if (exportYear > 0) {
        this.pendingExport =
            new ExportRequest(
                savedInstanceState.getBoolean(STATE_EXPORT_JSON, false),
                exportYear,
                savedInstanceState.getString(STATE_EXPORT_PROJECT, ""));
      }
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
    String year = DialogUiSupport.selectedChoiceId(yearSpinner);
    if (year != null) {
      outState.putString(STATE_SELECTED_YEAR, year);
    }
    String proj = DialogUiSupport.selectedChoiceId(projectSpinner);
    if (proj != null) {
      outState.putString(STATE_SELECTED_PROJECT, proj);
    }
    if (pendingExport != null) {
      outState.putBoolean(STATE_EXPORT_JSON, pendingExport.json());
      outState.putInt(STATE_EXPORT_YEAR, pendingExport.year());
      outState.putString(STATE_EXPORT_PROJECT, pendingExport.projectId());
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
              loadForSelectedYear(false);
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
    this.lastQueryKey = null;
    this.loadedYear = -1;
    try {
      List<Integer> years = new ArrayList<>(service().listCompletedLogYears());
      if (years.isEmpty()) {
        years.add(LocalDate.now().getYear());
      }
      List<UiFormatters.ComboChoice> yearChoices = new ArrayList<>();
      for (int y : years) {
        yearChoices.add(new UiFormatters.ComboChoice(String.valueOf(y), String.valueOf(y)));
      }
      String selectedYear =
          restoredYearId != null ? restoredYearId : DialogUiSupport.selectedChoiceId(yearSpinner);
      this.restoredYearId = null;
      updatingFilters = true;
      try {
        bindSpinnerChoices(yearSpinner, yearChoices, selectedYear);
      } finally {
        updatingFilters = false;
      }
      loadForSelectedYear(true);
    } catch (IOException ex) {
      DialogUiSupport.showError(this, "Failed to load completed log years", ex);
    }
  }

  private void loadForSelectedYear(boolean forceReload) {
    int year = resolveSelectedYear();
    String requestedProj =
        nonNull(
            restoredProjectId != null
                ? restoredProjectId
                : DialogUiSupport.selectedChoiceId(projectSpinner));
    if (!forceReload && (year + ":" + requestedProj).equals(lastQueryKey)) {
      return;
    }
    try {
      if (forceReload || year != loadedYear) {
        reloadYearEntries(year, requestedProj);
      }
      String normalizedProj = nonNull(DialogUiSupport.selectedChoiceId(projectSpinner));
      this.lastQueryKey = year + ":" + normalizedProj;
      this.currentFiltered = filterByProject(loadedYearEntries, normalizedProj);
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

  private void reloadYearEntries(int year, String requestedProj) throws IOException {
    List<CompletedLogEntry> yearEntries = service().listCompletedLogs(year);
    List<Project> activeProjects = service().listProjects();
    this.loadedYear = year;
    this.loadedYearEntries = yearEntries;
    updatingFilters = true;
    try {
      bindSpinnerChoices(
          projectSpinner, buildProjectChoices(activeProjects, yearEntries), requestedProj);
    } finally {
      updatingFilters = false;
    }
    this.restoredProjectId = null;
  }

  public static List<UiFormatters.ComboChoice> buildProjectChoices(
      List<Project> activeProjects, List<CompletedLogEntry> entries) {
    java.util.Map<String, String> byId = new java.util.LinkedHashMap<>();
    for (Project p : activeProjects) {
      String label = p.isShared() ? p.name() + " [Shared]" : p.name();
      byId.put(p.id(), label);
    }
    for (CompletedLogEntry e : entries) {
      if (e.projectId() != null && !e.projectId().isBlank()) {
        byId.putIfAbsent(e.projectId(), e.projectName());
      }
    }
    List<UiFormatters.ComboChoice> choices = new ArrayList<>();
    choices.add(new UiFormatters.ComboChoice("", "All Projects"));
    for (var item : byId.entrySet()) {
      choices.add(new UiFormatters.ComboChoice(item.getKey(), item.getValue()));
    }
    return choices;
  }

  private static String nonNull(String value) {
    return value == null ? "" : value;
  }

  private int resolveSelectedYear() {
    String yearRaw = DialogUiSupport.selectedChoiceId(yearSpinner);
    return yearRaw == null || yearRaw.isBlank()
        ? LocalDate.now().getYear()
        : Integer.parseInt(yearRaw);
  }

  private static List<CompletedLogEntry> filterByProject(
      List<CompletedLogEntry> entries, String projectId) {
    if (projectId == null || projectId.isEmpty()) {
      return new ArrayList<>(entries);
    }
    return entries.stream()
        .filter(e -> projectId.equals(e.projectId()))
        .collect(Collectors.toList());
  }

  private void triggerExport(boolean json) {
    if (currentFiltered.isEmpty()) {
      return;
    }
    int year = resolveSelectedYear();
    String projId = DialogUiSupport.selectedChoiceId(projectSpinner);
    this.pendingExport = new ExportRequest(json, year, projId == null ? "" : projId);
    String name = "completed-" + year + (json ? ".json" : ".csv");
    if (json) {
      exportJsonLauncher.launch(name);
    } else {
      exportCsvLauncher.launch(name);
    }
  }

  private void writeExport(android.net.Uri uri) {
    ExportRequest req = pendingExport;
    this.pendingExport = null;
    if (req == null || uri == null) {
      return;
    }
    try {
      List<CompletedLogEntry> entries =
          req.year() == loadedYear ? loadedYearEntries : service().listCompletedLogs(req.year());
      List<CompletedLogEntry> filtered = filterByProject(entries, req.projectId());
      String payload = req.json() ? LogExporter.toJson(filtered) : LogExporter.toCsv(filtered);
      try (java.io.OutputStream out = getContentResolver().openOutputStream(uri)) {
        if (out != null) {
          out.write(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8));
          android.widget.Toast.makeText(this, "Export saved", android.widget.Toast.LENGTH_SHORT)
              .show();
        }
      }
    } catch (IOException ex) {
      DialogUiSupport.showError(this, "Failed to export completed log", ex);
    }
  }
}
