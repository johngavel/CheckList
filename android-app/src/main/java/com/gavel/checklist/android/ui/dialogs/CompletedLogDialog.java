/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.Context;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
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
import java.util.List;

/** Dialog displaying the yearly Completed Log with Year + Project filters and CSV/JSON export. */
public final class CompletedLogDialog {

  private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("MM/dd/yyyy HH:mm");
  private static final int LIST_HEIGHT_DP = 320;

  /** Callback bridging selected export payload to Storage Access Framework file creation. */
  public interface ExportCallback {
    void onExportRequested(String fileName, String mimeType, String content);
  }

  private CompletedLogDialog() {}

  public static void show(
      Context context, ChecklistService service, ExportCallback exportCallback) {
    List<Integer> years;
    List<Project> projects;
    try {
      years = new ArrayList<>(service.listCompletedLogYears());
      if (years.isEmpty()) {
        years.add(LocalDate.now().getYear());
      }
      projects = service.listProjects();
    } catch (IOException ex) {
      DialogUiSupport.showError(context, "Failed to load completed log metadata", ex);
      return;
    }

    LinearLayout root = DialogUiSupport.makeFormContainer(context);
    List<UiFormatters.ComboChoice> yearChoices = new ArrayList<>();
    for (int y : years) {
      yearChoices.add(new UiFormatters.ComboChoice(String.valueOf(y), String.valueOf(y)));
    }
    List<UiFormatters.ComboChoice> projectChoices = new ArrayList<>();
    projectChoices.add(new UiFormatters.ComboChoice("", "All Projects"));
    for (Project p : projects) {
      projectChoices.add(new UiFormatters.ComboChoice(p.id(), p.name()));
    }

    Spinner yearSpinner = DialogUiSupport.buildSpinner(context, yearChoices, null);
    Spinner projSpinner = DialogUiSupport.buildSpinner(context, projectChoices, "");
    TextView emptyHint = new TextView(context);
    emptyHint.setText(R.string.log_empty_filter);
    ListView listView = new ListView(context);
    LinearLayout.LayoutParams lp =
        new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, DialogUiSupport.dp(context, LIST_HEIGHT_DP));
    listView.setLayoutParams(lp);
    List<CompletedLogEntry> currentFiltered = new ArrayList<>();

    Runnable reload =
        () -> {
          int year = Integer.parseInt(DialogUiSupport.selectedChoiceId(yearSpinner));
          String projectId = DialogUiSupport.selectedChoiceId(projSpinner);
          try {
            List<CompletedLogEntry> all = service.listCompletedLogs(year);
            currentFiltered.clear();
            List<String> lines = new ArrayList<>();
            for (CompletedLogEntry e : all) {
              if (projectId == null || projectId.isBlank() || projectId.equals(e.projectId())) {
                currentFiltered.add(e);
                String ts = TS_FMT.format(e.completedAt().atZone(ZoneId.systemDefault()));
                lines.add(
                    e.taskTitle() + "\n" + ts + " | " + e.categoryName() + " | " + e.projectName());
              }
            }
            emptyHint.setVisibility(lines.isEmpty() ? View.VISIBLE : View.GONE);
            listView.setAdapter(
                new ArrayAdapter<>(context, android.R.layout.simple_list_item_1, lines));
          } catch (IOException ex) {
            DialogUiSupport.showError(context, "Failed to read yearly log", ex);
          }
        };

    AdapterView.OnItemSelectedListener onSelect =
        new AdapterView.OnItemSelectedListener() {
          @Override
          public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
            reload.run();
          }

          @Override
          public void onNothingSelected(AdapterView<?> parent) {}
        };
    yearSpinner.setOnItemSelectedListener(onSelect);
    projSpinner.setOnItemSelectedListener(onSelect);

    DialogUiSupport.addLabeledField(context, root, "Year", yearSpinner);
    DialogUiSupport.addLabeledField(context, root, "Project", projSpinner);
    root.addView(emptyHint);
    root.addView(listView);
    reload.run();

    new MaterialAlertDialogBuilder(context)
        .setTitle("Completed Log")
        .setView(root)
        .setPositiveButton("Close", null)
        .setNeutralButton(
            "Export CSV",
            (ignored, w) -> {
              String year = DialogUiSupport.selectedChoiceId(yearSpinner);
              exportCallback.onExportRequested(
                  "completed-" + year + ".csv", "text/csv", LogExporter.toCsv(currentFiltered));
            })
        .setNegativeButton(
            "Export JSON",
            (ignored, w) -> {
              String year = DialogUiSupport.selectedChoiceId(yearSpinner);
              exportCallback.onExportRequested(
                  "completed-" + year + ".json",
                  "application/json",
                  LogExporter.toJson(currentFiltered));
            })
        .show();
  }
}
