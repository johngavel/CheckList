/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.content.Context;
import android.content.DialogInterface;
import android.widget.EditText;
import androidx.appcompat.app.AlertDialog;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.service.ChecklistService;
import java.io.IOException;

/** Helper methods for {@link RecurringTasksDialog} deletion, lookup, and custom-day parsing. */
final class RecurringDialogSupport {

  private RecurringDialogSupport() {}

  static RecurringTask findRecurringById(ChecklistService service, String recId) {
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

  static void wireDeleteButton(
      AlertDialog dialog,
      Context context,
      ChecklistService service,
      RecurringTask existing,
      Runnable onDeleted) {
    if (existing == null) {
      return;
    }
    dialog
        .getButton(DialogInterface.BUTTON_NEUTRAL)
        .setOnClickListener(
            ignored ->
                DialogUiSupport.confirmDelete(
                    context,
                    "Delete Recurring Task",
                    "Delete schedule '" + existing.title() + "'?",
                    () -> {
                      try {
                        service.deleteRecurringTask(existing.id());
                        dialog.dismiss();
                        onDeleted.run();
                      } catch (IllegalArgumentException | IOException ex) {
                        DialogUiSupport.showError(context, "Failed to delete schedule", ex);
                        onDeleted.run();
                      }
                    },
                    null));
  }

  static Integer parseCustomDaysIfNeeded(RecurrenceFrequency freq, EditText customDaysField) {
    if (freq != RecurrenceFrequency.CUSTOM_DAYS) {
      return null;
    }
    try {
      return Integer.parseInt(customDaysField.getText().toString().trim());
    } catch (NumberFormatException ex) {
      throw new IllegalArgumentException("Every N Days must be a positive integer", ex);
    }
  }
}
