/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.Context;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Toast;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.service.ChecklistService;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Helper for applying a {@link TaskTemplate} with an optional Project override. */
public final class TemplatesApplySupport {

  private TemplatesApplySupport() {}

  static void showApplyDialog(
      Context context,
      ChecklistService service,
      TaskTemplate tpl,
      Runnable onDataChanged,
      boolean reopenList) {
    showApplyDialogWithOverride(context, service, tpl, "", onDataChanged);
  }

  public static void showApplyDialogFromDraft(
      Context context, ChecklistService service, android.os.Bundle draft, Runnable onDataChanged) {
    String tplId = draft.getString("applyTemplateId", "");
    String overrideId = draft.getString("applyOverrideProjectId", "");
    try {
      TaskTemplate tpl =
          service.listTemplates().stream()
              .filter(t -> t.id().equals(tplId))
              .findFirst()
              .orElse(null);
      if (tpl != null) {
        showApplyDialogWithOverride(context, service, tpl, overrideId, onDataChanged);
      }
    } catch (IOException ex) {
      DialogUiSupport.showError(context, "Failed to restore template apply dialog", ex);
    }
  }

  static void showApplyDialogWithOverride(
      Context context,
      ChecklistService service,
      TaskTemplate tpl,
      String initialOverrideId,
      Runnable onDataChanged) {
    List<Project> projects;
    try {
      projects = service.listProjects();
    } catch (IOException ex) {
      DialogUiSupport.showError(context, "Failed to load projects", ex);
      return;
    }
    LinearLayout form = DialogUiSupport.makeFormContainer(context);
    Spinner overrideSpinner =
        DialogUiSupport.buildSpinner(
            context,
            buildOverrideChoices(projects),
            initialOverrideId == null ? "" : initialOverrideId);
    DialogUiSupport.addLabeledField(context, form, "Override Project (optional)", overrideSpinner);
    DialogUiSupport.showManaged(
        context,
        new MaterialAlertDialogBuilder(context)
            .setTitle("Apply '" + tpl.name() + "'")
            .setView(DialogUiSupport.wrapInScroll(context, form))
            .setNegativeButton("Cancel", null)
            .setPositiveButton(
                "Apply",
                (ignored, w) ->
                    applyTemplate(
                        context,
                        service,
                        tpl,
                        DialogUiSupport.selectedChoiceId(overrideSpinner),
                        onDataChanged)),
        null,
        () -> {
          android.os.Bundle b = DialogUiSupport.kindBundle("templates");
          b.putString("dialogKind", "template_apply");
          b.putString("applyTemplateId", tpl.id());
          b.putString("applyOverrideProjectId", DialogUiSupport.selectedChoiceId(overrideSpinner));
          return b;
        });
  }

  private static List<UiFormatters.ComboChoice> buildOverrideChoices(List<Project> projects) {
    List<UiFormatters.ComboChoice> choices = new ArrayList<>();
    choices.add(new UiFormatters.ComboChoice("", "Keep item default projects"));
    for (Project p : projects) {
      choices.add(new UiFormatters.ComboChoice(p.id(), p.name()));
    }
    return choices;
  }

  private static void applyTemplate(
      Context context,
      ChecklistService service,
      TaskTemplate tpl,
      String rawOverrideId,
      Runnable onDataChanged) {
    String overrideId = rawOverrideId == null || rawOverrideId.isBlank() ? null : rawOverrideId;
    try {
      int created = service.applyTemplate(tpl.id(), overrideId).size();
      Toast.makeText(
              context,
              "Created " + created + (created == 1 ? " task" : " tasks"),
              Toast.LENGTH_SHORT)
          .show();
      onDataChanged.run();
    } catch (IllegalArgumentException | IOException ex) {
      DialogUiSupport.showError(context, "Failed to apply template", ex);
    }
  }
}
