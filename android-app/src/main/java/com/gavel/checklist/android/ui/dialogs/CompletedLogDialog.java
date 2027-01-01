/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.Context;
import android.content.DialogInterface;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import com.gavel.checklist.R;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.core.model.CompletedLogEntry;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.LogExporter;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Dialog displaying the yearly Completed Log with Year + Project filters and CSV/JSON export. */
public final class CompletedLogDialog {

  private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("MM/dd/yyyy HH:mm");

  /** Callback bridging selected export payload to Storage Access Framework file creation. */
  public interface ExportCallback {
    void onExportRequested(String fileName, String mimeType, String content);
  }

  private CompletedLogDialog() {}

  public static void show(
      Context context, ChecklistService service, ExportCallback exportCallback) {
    List<Integer> years;
    List<Project> activeProjects;
    try {
      years = new ArrayList<>(service.listCompletedLogYears());
      if (years.isEmpty()) {
        years.add(LocalDate.now().getYear());
      }
      activeProjects = service.listProjects();
    } catch (IOException ex) {
      DialogUiSupport.showError(context, "Failed to load completed log metadata", ex);
      return;
    }

    LinearLayout root = DialogUiSupport.makeFormContainer(context);
    Spinner yearSpinner = DialogUiSupport.buildSpinner(context, yearChoices(years), null);
    Spinner projSpinner =
        DialogUiSupport.buildSpinner(context, buildProjectChoices(activeProjects, List.of()), "");
    TextView emptyHint = new TextView(context);
    emptyHint.setText(R.string.log_empty_filter);
    ListView listView = buildLogListView(context);
    addLogViews(root, yearSpinner, projSpinner, emptyHint, listView);

    AlertDialog dialog = showCompletedLogDialog(context, root);
    if (dialog == null) {
      return;
    }
    LogDialogState state =
        new LogDialogState(
            context,
            service,
            activeProjects,
            yearSpinner,
            projSpinner,
            emptyHint,
            listView,
            dialog.getButton(DialogInterface.BUTTON_NEUTRAL),
            dialog.getButton(DialogInterface.BUTTON_NEGATIVE));
    wireLogListeners(dialog, state, exportCallback);
  }

  private static void addLogViews(
      LinearLayout root,
      Spinner yearSpinner,
      Spinner projSpinner,
      TextView emptyHint,
      ListView listView) {
    Context context = root.getContext();
    DialogUiSupport.addLabeledField(context, root, "Year", yearSpinner);
    DialogUiSupport.addLabeledField(context, root, "Project", projSpinner);
    root.addView(emptyHint);
    root.addView(listView);
  }

  private static AlertDialog showCompletedLogDialog(Context context, LinearLayout root) {
    return DialogUiSupport.showManaged(
        context,
        new MaterialAlertDialogBuilder(context)
            .setTitle("Completed Log")
            .setView(root)
            .setPositiveButton("Close", null)
            .setNeutralButton("Export CSV", null)
            .setNegativeButton("Export JSON", null),
        null,
        () -> DialogUiSupport.kindBundle("completed_log"));
  }

  private static List<UiFormatters.ComboChoice> yearChoices(List<Integer> years) {
    List<UiFormatters.ComboChoice> choices = new ArrayList<>();
    for (int y : years) {
      choices.add(new UiFormatters.ComboChoice(String.valueOf(y), String.valueOf(y)));
    }
    return choices;
  }

  private static ListView buildLogListView(Context context) {
    ListView listView = new ListView(context);
    listView.setNestedScrollingEnabled(true);
    listView.setLayoutParams(
        new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
    return listView;
  }

  private static void wireLogListeners(
      AlertDialog dialog, LogDialogState state, ExportCallback exportCallback) {
    AdapterView.OnItemSelectedListener onSelect =
        new AdapterView.OnItemSelectedListener() {
          @Override
          public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
            if (!state.refreshingProjects) {
              reloadLogs(state);
            }
          }

          @Override
          public void onNothingSelected(AdapterView<?> parent) {}
        };
    state.yearSpinner.setOnItemSelectedListener(onSelect);
    state.projSpinner.setOnItemSelectedListener(onSelect);
    reloadLogs(state);
    state.csvBtn.setOnClickListener(ignored -> exportLogs(dialog, state, exportCallback, true));
    state.jsonBtn.setOnClickListener(ignored -> exportLogs(dialog, state, exportCallback, false));
  }

  private static void reloadLogs(LogDialogState state) {
    String yearStr = DialogUiSupport.selectedChoiceId(state.yearSpinner);
    String projectId = DialogUiSupport.selectedChoiceId(state.projSpinner);
    String queryKey = yearStr + ":" + projectId;
    if (queryKey.equals(state.lastQueryKey)) {
      return;
    }
    try {
      List<CompletedLogEntry> all = state.service.listCompletedLogs(Integer.parseInt(yearStr));
      refreshProjectSpinner(state, all, projectId);
      String effectiveProjectId = DialogUiSupport.selectedChoiceId(state.projSpinner);
      state.lastQueryKey = yearStr + ":" + effectiveProjectId;
      applyFilteredEntries(state, all, effectiveProjectId);
    } catch (IOException ex) {
      DialogUiSupport.showError(state.context, "Failed to read yearly log", ex);
    }
  }

  private static void applyFilteredEntries(
      LogDialogState state, List<CompletedLogEntry> all, String projectId) {
    state.currentFiltered.clear();
    List<String> lines = new ArrayList<>();
    for (CompletedLogEntry e : all) {
      if (projectId == null || projectId.isBlank() || projectId.equals(e.projectId())) {
        state.currentFiltered.add(e);
        String ts = TS_FMT.format(e.completedAt().atZone(ZoneId.systemDefault()));
        lines.add(e.taskTitle() + "\n" + ts + " | " + e.categoryName() + " | " + e.projectName());
      }
    }
    state.emptyHint.setVisibility(lines.isEmpty() ? View.VISIBLE : View.GONE);
    state.listView.setAdapter(
        new ArrayAdapter<>(state.context, android.R.layout.simple_list_item_1, lines));
    boolean hasEntries = !state.currentFiltered.isEmpty();
    state.csvBtn.setEnabled(hasEntries);
    state.jsonBtn.setEnabled(hasEntries);
  }

  private static void exportLogs(
      AlertDialog dialog, LogDialogState state, ExportCallback callback, boolean csv) {
    if (state.currentFiltered.isEmpty()) {
      return;
    }
    dialog.dismiss();
    String year = DialogUiSupport.selectedChoiceId(state.yearSpinner);
    String ext = csv ? "csv" : "json";
    String mime = csv ? "text/csv" : "application/json";
    String payload =
        csv ? LogExporter.toCsv(state.currentFiltered) : LogExporter.toJson(state.currentFiltered);
    callback.onExportRequested("completed-" + year + "." + ext, mime, payload);
  }

  private static void refreshProjectSpinner(
      LogDialogState state, List<CompletedLogEntry> entries, String selectedId) {
    List<UiFormatters.ComboChoice> updated = buildProjectChoices(state.activeProjects, entries);
    state.refreshingProjects = true;
    try {
      ArrayAdapter<UiFormatters.ComboChoice> adapter =
          new ArrayAdapter<>(state.context, android.R.layout.simple_spinner_item, updated);
      adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
      state.projSpinner.setAdapter(adapter);
      selectMatchingChoice(state.projSpinner, updated, selectedId);
    } finally {
      state.refreshingProjects = false;
    }
  }

  private static void selectMatchingChoice(
      Spinner spinner, List<UiFormatters.ComboChoice> choices, String selectedId) {
    if (selectedId == null) {
      return;
    }
    for (int i = 0; i < choices.size(); i++) {
      if (selectedId.equals(choices.get(i).id())) {
        spinner.setSelection(i, false);
        break;
      }
    }
  }

  private static final class LogDialogState {
    final Context context;
    final ChecklistService service;
    final List<Project> activeProjects;
    final Spinner yearSpinner;
    final Spinner projSpinner;
    final TextView emptyHint;
    final ListView listView;
    final Button csvBtn;
    final Button jsonBtn;
    final List<CompletedLogEntry> currentFiltered = new ArrayList<>();
    String lastQueryKey;
    boolean refreshingProjects;

    LogDialogState(
        Context context,
        ChecklistService service,
        List<Project> activeProjects,
        Spinner yearSpinner,
        Spinner projSpinner,
        TextView emptyHint,
        ListView listView,
        Button csvBtn,
        Button jsonBtn) {
      this.context = context;
      this.service = service;
      this.activeProjects = activeProjects;
      this.yearSpinner = yearSpinner;
      this.projSpinner = projSpinner;
      this.emptyHint = emptyHint;
      this.listView = listView;
      this.csvBtn = csvBtn;
      this.jsonBtn = jsonBtn;
    }
  }

  public static List<UiFormatters.ComboChoice> buildProjectChoices(
      List<Project> activeProjects, List<CompletedLogEntry> entries) {
    Map<String, String> byId = new LinkedHashMap<>();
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
    for (Map.Entry<String, String> item : byId.entrySet()) {
      choices.add(new UiFormatters.ComboChoice(item.getKey(), item.getValue()));
    }
    return choices;
  }
}
