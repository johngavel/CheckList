/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.Context;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.RecurringTaskInput;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Dialog managing Recurring Task schedules across all 10 frequencies + Custom days. */
public final class RecurringTasksDialog {

  private RecurringTasksDialog() {}

  public static void show(Context context, ChecklistService service, Runnable onDataChanged) {
    List<RecurringTask> items;
    Map<String, Project> projects;
    Map<String, Category> categories;
    try {
      items = service.listRecurringTasks();
      projects = UiFormatters.mapProjectsById(service.listProjects());
      categories = UiFormatters.mapCategoriesById(service.listCategories());
    } catch (IOException ex) {
      DialogUiSupport.showError(context, "Failed to load recurring tasks", ex);
      return;
    }

    String[] rows = new String[items.size()];
    for (int i = 0; i < items.size(); i++) {
      RecurringTask r = items.get(i);
      String proj = projects.containsKey(r.projectId()) ? projects.get(r.projectId()).name() : "?";
      String cat =
          categories.containsKey(r.categoryId()) ? categories.get(r.categoryId()).name() : "?";
      rows[i] =
          r.title()
              + "\n"
              + formatFrequency(r)
              + " | Next: "
              + UiFormatters.formatUsDate(r.nextRunDate())
              + " | "
              + proj
              + " / "
              + cat;
    }

    MaterialAlertDialogBuilder builder =
        new MaterialAlertDialogBuilder(context)
            .setTitle("Recurring Tasks")
            .setPositiveButton("Close", null)
            .setNeutralButton(
                "+ New Schedule",
                (ignored, w) -> showEditor(context, service, null, onDataChanged));
    if (rows.length == 0) {
      builder.setMessage("No recurring tasks yet. Tap + New Schedule to automate repeating tasks.");
    } else {
      builder.setItems(
          rows, (ignored, idx) -> showActions(context, service, items.get(idx), onDataChanged));
    }
    DialogUiSupport.showManaged(
        context, builder, null, () -> DialogUiSupport.kindBundle("recurring"));
  }

  public static void showFromDraft(
      Context context, ChecklistService service, Bundle draft, Runnable onDataChanged) {
    if (draft == null || !draft.containsKey("recTitle")) {
      show(context, service, onDataChanged);
      return;
    }
    String recId = draft.getString("recId");
    RecurringTask existing = null;
    if (recId != null) {
      try {
        existing =
            service.listRecurringTasks().stream()
                .filter(rt -> rt.id().equals(recId))
                .findFirst()
                .orElse(null);
      } catch (IOException ignored) {
        existing = null;
      }
    }
    showEditorWithDraft(context, service, existing, draft, onDataChanged);
  }

  private static void showActions(
      Context context, ChecklistService service, RecurringTask task, Runnable onDataChanged) {
    String[] actions = {"Edit Schedule", "Delete Schedule"};
    DialogUiSupport.showManaged(
        context,
        new MaterialAlertDialogBuilder(context)
            .setTitle(task.title())
            .setItems(
                actions,
                (ignored, which) -> {
                  if (which == 0) {
                    showEditor(context, service, task, onDataChanged);
                  } else {
                    DialogUiSupport.confirmDelete(
                        context,
                        "Delete Schedule",
                        "Delete recurring schedule '" + task.title() + "'?",
                        () -> {
                          try {
                            service.deleteRecurringTask(task.id());
                            onDataChanged.run();
                            show(context, service, onDataChanged);
                          } catch (IllegalArgumentException | IOException ex) {
                            DialogUiSupport.showError(
                                context,
                                "Failed to delete schedule",
                                ex,
                                () -> show(context, service, onDataChanged));
                          }
                        },
                        () -> show(context, service, onDataChanged));
                  }
                })
            .setNegativeButton("Back", (ignored, w) -> show(context, service, onDataChanged)),
        () -> show(context, service, onDataChanged),
        () -> DialogUiSupport.kindBundle("recurring"));
  }

  private static void showEditor(
      Context context, ChecklistService service, RecurringTask existing, Runnable onDataChanged) {
    showEditorWithDraft(context, service, existing, null, onDataChanged);
  }

  private static void showEditorWithDraft(
      Context context,
      ChecklistService service,
      RecurringTask existing,
      Bundle draft,
      Runnable onDataChanged) {
    List<Project> projects;
    List<Category> categories;
    try {
      projects = service.listProjects();
      categories = service.listCategories();
    } catch (IOException ex) {
      DialogUiSupport.showError(context, "Failed to load metadata", ex);
      return;
    }

    String initTitle =
        draft != null
            ? draft.getString("recTitle", "")
            : (existing == null ? "" : existing.title());
    String initProj =
        draft != null
            ? draft.getString("recProjId")
            : (existing == null ? null : existing.projectId());
    String initCat =
        draft != null
            ? draft.getString("recCatId")
            : (existing == null ? null : existing.categoryId());
    String initStart =
        draft != null
            ? draft.getString("recStart", "")
            : UiFormatters.formatUsDate(existing == null ? LocalDate.now() : existing.startDate());
    String initFreq =
        draft != null
            ? draft.getString("recFreq", RecurrenceFrequency.WEEKLY.name())
            : (existing == null ? RecurrenceFrequency.WEEKLY.name() : existing.frequency().name());
    String initCustom =
        draft != null
            ? draft.getString("recCustomDays", "")
            : (existing != null && existing.customIntervalDays() != null
                ? String.valueOf(existing.customIntervalDays())
                : "");

    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText titleField = DialogUiSupport.singleLineInput(context, "Task title", initTitle);
    Spinner projSpinner = DialogUiSupport.buildSpinner(context, projectChoices(projects), initProj);
    Spinner catSpinner =
        DialogUiSupport.buildSpinner(context, categoryChoices(categories), initCat);
    EditText startField = new EditText(context);
    startField.setText(initStart);

    Spinner freqSpinner = DialogUiSupport.buildSpinner(context, frequencyChoices(), initFreq);
    EditText customDaysField = new EditText(context);
    customDaysField.setInputType(InputType.TYPE_CLASS_NUMBER);
    customDaysField.setHint("Days (>= 1)");
    if (!initCustom.isEmpty()) {
      customDaysField.setText(initCustom);
    }
    DialogUiSupport.addLabeledField(context, form, "Title", titleField);
    DialogUiSupport.addLabeledField(context, form, "Project", projSpinner);
    DialogUiSupport.addLabeledField(context, form, "Category", catSpinner);
    DialogUiSupport.addLabeledField(
        context, form, "Start Date", DialogUiSupport.buildDateRow(context, startField, false));
    DialogUiSupport.addLabeledField(context, form, "Frequency", freqSpinner);
    var customDaysLabel =
        DialogUiSupport.addLabeledField(
            context, form, "Every N Days (Custom only)", customDaysField);
    Runnable updateCustomVisibility =
        () -> {
          String sel = DialogUiSupport.selectedChoiceId(freqSpinner);
          int vis = RecurrenceFrequency.CUSTOM_DAYS.name().equals(sel) ? View.VISIBLE : View.GONE;
          customDaysLabel.setVisibility(vis);
          customDaysField.setVisibility(vis);
        };
    freqSpinner.setOnItemSelectedListener(
        new AdapterView.OnItemSelectedListener() {
          @Override
          public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
            updateCustomVisibility.run();
          }

          @Override
          public void onNothingSelected(AdapterView<?> parent) {}
        });
    updateCustomVisibility.run();

    var dialog =
        DialogUiSupport.showManaged(
            context,
            new MaterialAlertDialogBuilder(context)
                .setTitle(existing == null ? "New Recurring Schedule" : "Edit Recurring Schedule")
                .setView(DialogUiSupport.wrapInScroll(context, form))
                .setNegativeButton("Cancel", (ignored, w) -> show(context, service, onDataChanged))
                .setPositiveButton("Save", null),
            () -> show(context, service, onDataChanged),
            () -> {
              Bundle b = DialogUiSupport.kindBundle("recurring");
              if (existing != null) {
                b.putString("recId", existing.id());
              }
              b.putString("recTitle", titleField.getText().toString());
              b.putString("recProjId", DialogUiSupport.selectedChoiceId(projSpinner));
              b.putString("recCatId", DialogUiSupport.selectedChoiceId(catSpinner));
              b.putString("recStart", startField.getText().toString());
              b.putString("recFreq", DialogUiSupport.selectedChoiceId(freqSpinner));
              b.putString("recCustomDays", customDaysField.getText().toString());
              return b;
            });
    if (dialog == null) {
      return;
    }
    dialog
        .getButton(android.content.DialogInterface.BUTTON_POSITIVE)
        .setOnClickListener(
            ignored -> {
              try {
                RecurrenceFrequency freq =
                    RecurrenceFrequency.valueOf(DialogUiSupport.selectedChoiceId(freqSpinner));
                Integer customDays = parseCustomDaysIfNeeded(freq, customDaysField);
                RecurringTaskInput input =
                    new RecurringTaskInput(
                        titleField.getText().toString(),
                        DialogUiSupport.selectedChoiceId(projSpinner),
                        DialogUiSupport.selectedChoiceId(catSpinner),
                        UiFormatters.parseUsDate(startField.getText().toString()),
                        freq,
                        customDays);
                if (existing == null) {
                  service.createRecurringTask(input);
                } else {
                  service.updateRecurringTask(existing.id(), input);
                }
                service.generateDueRecurringTasks();
                dialog.dismiss();
                onDataChanged.run();
                show(context, service, onDataChanged);
              } catch (IllegalArgumentException | IOException ex) {
                DialogUiSupport.showError(context, "Could not save schedule", ex);
              }
            });
  }

  private static Integer parseCustomDaysIfNeeded(
      RecurrenceFrequency freq, EditText customDaysField) {
    if (freq != RecurrenceFrequency.CUSTOM_DAYS) {
      return null;
    }
    try {
      return Integer.parseInt(customDaysField.getText().toString().trim());
    } catch (NumberFormatException ex) {
      throw new IllegalArgumentException("Every N Days must be a positive integer", ex);
    }
  }

  private static String formatFrequency(RecurringTask r) {
    if (r.frequency() == RecurrenceFrequency.CUSTOM_DAYS) {
      return "Every " + r.customIntervalDays() + " days";
    }
    return labelFor(r.frequency());
  }

  private static String labelFor(RecurrenceFrequency freq) {
    return switch (freq) {
      case DAILY -> "Daily";
      case WEEKDAYS -> "Weekdays (Mon-Fri)";
      case WEEKLY -> "Weekly";
      case BIWEEKLY -> "Bi-weekly";
      case MONTHLY -> "Monthly";
      case BIMONTHLY -> "Bi-monthly (2m)";
      case QUARTERLY -> "Quarterly (3m)";
      case SEMI_ANNUAL -> "Semi-annual (6m)";
      case ANNUAL -> "Annual (Yearly)";
      case CUSTOM_DAYS -> "Custom (Every N days)";
    };
  }

  private static List<UiFormatters.ComboChoice> frequencyChoices() {
    List<UiFormatters.ComboChoice> list = new ArrayList<>();
    for (RecurrenceFrequency f : RecurrenceFrequency.values()) {
      list.add(new UiFormatters.ComboChoice(f.name(), labelFor(f)));
    }
    return list;
  }

  private static List<UiFormatters.ComboChoice> projectChoices(List<Project> projects) {
    List<UiFormatters.ComboChoice> list = new ArrayList<>();
    for (Project p : projects) {
      list.add(new UiFormatters.ComboChoice(p.id(), p.name()));
    }
    return list;
  }

  private static List<UiFormatters.ComboChoice> categoryChoices(List<Category> categories) {
    List<UiFormatters.ComboChoice> list = new ArrayList<>();
    for (Category c : categories) {
      list.add(new UiFormatters.ComboChoice(c.id(), c.name()));
    }
    return list;
  }
}
