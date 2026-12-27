/*
 * Copyright (c) 2026 John J. Gavel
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
    List<UiFormatters.ComboChoice> yearChoices = new ArrayList<>();
    for (int y : years) {
      yearChoices.add(new UiFormatters.ComboChoice(String.valueOf(y), String.valueOf(y)));
    }
    Spinner yearSpinner = DialogUiSupport.buildSpinner(context, yearChoices, null);
    Spinner projSpinner =
        DialogUiSupport.buildSpinner(context, buildProjectChoices(activeProjects, List.of()), "");
    TextView emptyHint = new TextView(context);
    emptyHint.setText(R.string.log_empty_filter);
    ListView listView = new ListView(context);
    listView.setNestedScrollingEnabled(true);
    listView.setLayoutParams(
        new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

    DialogUiSupport.addLabeledField(context, root, "Year", yearSpinner);
    DialogUiSupport.addLabeledField(context, root, "Project", projSpinner);
    root.addView(emptyHint);
    root.addView(listView);

    AlertDialog dialog =
        DialogUiSupport.showManaged(
            context,
            new MaterialAlertDialogBuilder(context)
                .setTitle("Completed Log")
                .setView(root)
                .setPositiveButton("Close", null)
                .setNeutralButton("Export CSV", null)
                .setNegativeButton("Export JSON", null),
            null,
            () -> DialogUiSupport.kindBundle("completed_log"));
    if (dialog == null) {
      return;
    }

    Button csvBtn = dialog.getButton(DialogInterface.BUTTON_NEUTRAL);
    Button jsonBtn = dialog.getButton(DialogInterface.BUTTON_NEGATIVE);
    List<CompletedLogEntry> currentFiltered = new ArrayList<>();
    String[] lastQueryKey = {null};
    boolean[] refreshingProjects = {false};

    Runnable reload =
        () -> {
          String yearStr = DialogUiSupport.selectedChoiceId(yearSpinner);
          String projectId = DialogUiSupport.selectedChoiceId(projSpinner);
          String queryKey = yearStr + ":" + projectId;
          if (queryKey.equals(lastQueryKey[0])) {
            return;
          }
          int year = Integer.parseInt(yearStr);
          try {
            List<CompletedLogEntry> all = service.listCompletedLogs(year);
            refreshProjectSpinner(
                context, projSpinner, activeProjects, all, projectId, refreshingProjects);
            String effectiveProjectId = DialogUiSupport.selectedChoiceId(projSpinner);
            lastQueryKey[0] = yearStr + ":" + effectiveProjectId;
            currentFiltered.clear();
            List<String> lines = new ArrayList<>();
            for (CompletedLogEntry e : all) {
              if (effectiveProjectId == null
                  || effectiveProjectId.isBlank()
                  || effectiveProjectId.equals(e.projectId())) {
                currentFiltered.add(e);
                String ts = TS_FMT.format(e.completedAt().atZone(ZoneId.systemDefault()));
                lines.add(
                    e.taskTitle() + "\n" + ts + " | " + e.categoryName() + " | " + e.projectName());
              }
            }
            emptyHint.setVisibility(lines.isEmpty() ? View.VISIBLE : View.GONE);
            listView.setAdapter(
                new ArrayAdapter<>(context, android.R.layout.simple_list_item_1, lines));
            boolean hasEntries = !currentFiltered.isEmpty();
            csvBtn.setEnabled(hasEntries);
            jsonBtn.setEnabled(hasEntries);
          } catch (IOException ex) {
            DialogUiSupport.showError(context, "Failed to read yearly log", ex);
          }
        };

    AdapterView.OnItemSelectedListener onSelect =
        new AdapterView.OnItemSelectedListener() {
          @Override
          public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
            if (!refreshingProjects[0]) {
              reload.run();
            }
          }

          @Override
          public void onNothingSelected(AdapterView<?> parent) {}
        };
    yearSpinner.setOnItemSelectedListener(onSelect);
    projSpinner.setOnItemSelectedListener(onSelect);
    reload.run();

    csvBtn.setOnClickListener(
        ignored -> {
          if (currentFiltered.isEmpty()) {
            return;
          }
          dialog.dismiss();
          String year = DialogUiSupport.selectedChoiceId(yearSpinner);
          exportCallback.onExportRequested(
              "completed-" + year + ".csv", "text/csv", LogExporter.toCsv(currentFiltered));
        });
    jsonBtn.setOnClickListener(
        ignored -> {
          if (currentFiltered.isEmpty()) {
            return;
          }
          dialog.dismiss();
          String year = DialogUiSupport.selectedChoiceId(yearSpinner);
          exportCallback.onExportRequested(
              "completed-" + year + ".json",
              "application/json",
              LogExporter.toJson(currentFiltered));
        });
  }

  private static void refreshProjectSpinner(
      Context context,
      Spinner projSpinner,
      List<Project> activeProjects,
      List<CompletedLogEntry> entries,
      String selectedId,
      boolean[] refreshingProjects) {
    List<UiFormatters.ComboChoice> updated = buildProjectChoices(activeProjects, entries);
    refreshingProjects[0] = true;
    try {
      ArrayAdapter<UiFormatters.ComboChoice> adapter =
          new ArrayAdapter<>(context, android.R.layout.simple_spinner_item, updated);
      adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
      projSpinner.setAdapter(adapter);
      if (selectedId != null) {
        for (int i = 0; i < updated.size(); i++) {
          if (selectedId.equals(updated.get(i).id())) {
            projSpinner.setSelection(i, false);
            break;
          }
        }
      }
    } finally {
      refreshingProjects[0] = false;
    }
  }

  static List<UiFormatters.ComboChoice> buildProjectChoices(
      List<Project> activeProjects, List<CompletedLogEntry> entries) {
    Map<String, String> byId = new LinkedHashMap<>();
    for (Project p : activeProjects) {
      byId.put(p.id(), p.name());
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
