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
    String[] rows = formatRows(items, projects, categories);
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

  private static String[] formatRows(
      List<RecurringTask> items, Map<String, Project> projects, Map<String, Category> categories) {
    String[] rows = new String[items.size()];
    for (int i = 0; i < items.size(); i++) {
      RecurringTask r = items.get(i);
      String proj = projects.containsKey(r.projectId()) ? projects.get(r.projectId()).name() : "?";
      String cat =
          categories.containsKey(r.categoryId()) ? categories.get(r.categoryId()).name() : "?";
      rows[i] =
          r.title()
              + "\n"
              + UiFormatters.formatFrequencyLabel(r)
              + " | Next: "
              + UiFormatters.formatUsDate(r.nextRunDate())
              + " | "
              + proj
              + " / "
              + cat;
    }
    return rows;
  }

  public static void showFromDraft(
      Context context, ChecklistService service, Bundle draft, Runnable onDataChanged) {
    if (draft == null || !draft.containsKey("recTitle")) {
      show(context, service, onDataChanged);
      return;
    }
    RecurringTask existing = findRecurringById(service, draft.getString("recId"));
    showEditorWithDraft(new EditorRequest(context, service, existing, draft, onDataChanged, true));
  }

  public static void showStandaloneEditor(
      Context context, ChecklistService service, RecurringTask existing, Runnable onDataChanged) {
    showEditorWithDraft(new EditorRequest(context, service, existing, null, onDataChanged, false));
  }

  public static void showStandaloneFromDraft(
      Context context, ChecklistService service, Bundle draft, Runnable onDataChanged) {
    if (draft != null && draft.containsKey("recTitle")) {
      RecurringTask existing = findRecurringById(service, draft.getString("recId"));
      showEditorWithDraft(
          new EditorRequest(context, service, existing, draft, onDataChanged, false));
    }
  }

  private static RecurringTask findRecurringById(ChecklistService service, String recId) {
    if (recId == null) {
      return null;
    }
    try {
      return service.listRecurringTasks().stream()
          .filter(rt -> rt.id().equals(recId))
          .findFirst()
          .orElse(null);
    } catch (IOException ignored) {
      return null;
    }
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

  private record EditorRequest(
      Context context,
      ChecklistService service,
      RecurringTask existing,
      Bundle draft,
      Runnable onDataChanged,
      boolean reopenList) {}

  private static void showEditor(
      Context context, ChecklistService service, RecurringTask existing, Runnable onDataChanged) {
    showEditorWithDraft(new EditorRequest(context, service, existing, null, onDataChanged, true));
  }

  private static void showEditorWithDraft(EditorRequest req) {
    List<Project> projects;
    List<Category> categories;
    try {
      projects = req.service.listProjects();
      categories = req.service.listCategories();
    } catch (IOException ex) {
      DialogUiSupport.showError(req.context, "Failed to load metadata", ex);
      return;
    }
    RecurringFormViews views =
        buildFormViews(req.context, req.existing, req.draft, projects, categories);
    Runnable onDismiss =
        req.reopenList ? () -> show(req.context, req.service, req.onDataChanged) : null;
    var dialog =
        DialogUiSupport.showManaged(
            req.context,
            new MaterialAlertDialogBuilder(req.context)
                .setTitle(
                    req.existing == null ? "New Recurring Schedule" : "Edit Recurring Schedule")
                .setView(DialogUiSupport.wrapInScroll(req.context, views.form))
                .setNegativeButton("Cancel", (ignored, w) -> runIfPresent(onDismiss))
                .setPositiveButton("Save", null),
            onDismiss,
            () -> buildRecurringDraft(req.existing, views));
    if (dialog == null) {
      return;
    }
    dialog
        .getButton(android.content.DialogInterface.BUTTON_POSITIVE)
        .setOnClickListener(
            ignored -> {
              if (saveRecurring(req.context, req.service, req.existing, views)) {
                dialog.dismiss();
                req.onDataChanged.run();
                runIfPresent(onDismiss);
              }
            });
  }

  private static void runIfPresent(Runnable action) {
    if (action != null) {
      action.run();
    }
  }

  private record InitialFormValues(
      String title,
      String projectId,
      String categoryId,
      String startDate,
      String frequency,
      String customDays) {}

  private static InitialFormValues resolveInitialValues(RecurringTask existing, Bundle draft) {
    if (draft != null) {
      return new InitialFormValues(
          draft.getString("recTitle", ""),
          draft.getString("recProjId"),
          draft.getString("recCatId"),
          draft.getString("recStart", ""),
          draft.getString("recFreq", ""),
          draft.getString("recCustomDays", ""));
    }
    LocalDate start = existing == null ? LocalDate.now() : existing.startDate();
    String freq =
        existing == null ? RecurrenceFrequency.WEEKLY.name() : existing.frequency().name();
    String customDays =
        existing != null && existing.customIntervalDays() != null
            ? String.valueOf(existing.customIntervalDays())
            : "";
    return new InitialFormValues(
        existing == null ? "" : existing.title(),
        existing == null ? null : existing.projectId(),
        existing == null ? null : existing.categoryId(),
        UiFormatters.formatUsDate(start),
        freq,
        customDays);
  }

  private static RecurringFormViews buildFormViews(
      Context context,
      RecurringTask existing,
      Bundle draft,
      List<Project> projects,
      List<Category> categories) {
    InitialFormValues init = resolveInitialValues(existing, draft);
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    EditText titleField = DialogUiSupport.singleLineInput(context, "Task title", init.title);
    Spinner projSpinner =
        DialogUiSupport.buildSpinner(context, projectChoices(projects), init.projectId);
    Spinner catSpinner =
        DialogUiSupport.buildSpinner(context, categoryChoices(categories), init.categoryId);
    EditText startField = new EditText(context);
    startField.setText(init.startDate);
    Spinner freqSpinner =
        DialogUiSupport.buildSpinner(context, UiFormatters.frequencyChoices(), init.frequency);
    EditText customDaysField = new EditText(context);
    customDaysField.setInputType(InputType.TYPE_CLASS_NUMBER);
    customDaysField.setHint("Days (>= 1)");
    if (!init.customDays.isEmpty()) {
      customDaysField.setText(init.customDays);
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
    wireCustomFrequencyVisibility(freqSpinner, customDaysLabel, customDaysField);
    return new RecurringFormViews(
        form, titleField, projSpinner, catSpinner, startField, freqSpinner, customDaysField);
  }

  private static void wireCustomFrequencyVisibility(
      Spinner freqSpinner, View customDaysLabel, EditText customDaysField) {
    Runnable update =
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
            update.run();
          }

          @Override
          public void onNothingSelected(AdapterView<?> parent) {}
        });
    update.run();
  }

  private static Bundle buildRecurringDraft(RecurringTask existing, RecurringFormViews views) {
    Bundle b = DialogUiSupport.kindBundle("recurring");
    if (existing != null) {
      b.putString("recId", existing.id());
    }
    b.putString("recTitle", views.titleField.getText().toString());
    b.putString("recProjId", DialogUiSupport.selectedChoiceId(views.projSpinner));
    b.putString("recCatId", DialogUiSupport.selectedChoiceId(views.catSpinner));
    b.putString("recStart", views.startField.getText().toString());
    b.putString("recFreq", DialogUiSupport.selectedChoiceId(views.freqSpinner));
    b.putString("recCustomDays", views.customDaysField.getText().toString());
    return b;
  }

  private static boolean saveRecurring(
      Context context, ChecklistService service, RecurringTask existing, RecurringFormViews views) {
    try {
      RecurrenceFrequency freq =
          RecurrenceFrequency.valueOf(DialogUiSupport.selectedChoiceId(views.freqSpinner));
      Integer customDays = parseCustomDaysIfNeeded(freq, views.customDaysField);
      RecurringTaskInput input =
          new RecurringTaskInput(
              views.titleField.getText().toString(),
              DialogUiSupport.selectedChoiceId(views.projSpinner),
              DialogUiSupport.selectedChoiceId(views.catSpinner),
              UiFormatters.parseUsDate(views.startField.getText().toString()),
              freq,
              customDays);
      if (existing == null) {
        service.createRecurringTask(input);
      } else {
        service.updateRecurringTask(existing.id(), input);
      }
      service.generateDueRecurringTasks();
      return true;
    } catch (IllegalArgumentException | IOException ex) {
      DialogUiSupport.showError(context, "Could not save schedule", ex);
      return false;
    }
  }

  private record RecurringFormViews(
      LinearLayout form,
      EditText titleField,
      Spinner projSpinner,
      Spinner catSpinner,
      EditText startField,
      Spinner freqSpinner,
      EditText customDaysField) {}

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
