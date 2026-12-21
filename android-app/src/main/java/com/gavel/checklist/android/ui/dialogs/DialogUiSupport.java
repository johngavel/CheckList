/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.app.DatePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import com.gavel.checklist.android.ui.UiFormatters;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.time.LocalDate;
import java.util.List;

/** Shared Android Material dialog, form, date-picker, clipboard, and URL helpers. */
public final class DialogUiSupport {

  private static final int PAD_DP = 18;
  private static final int GAP_DP = 8;
  private static final int WEEK_DAYS = 7;

  private DialogUiSupport() {}

  public static int dp(Context context, int dp) {
    return Math.round(dp * context.getResources().getDisplayMetrics().density);
  }

  public static ScrollView wrapInScroll(Context context, View content) {
    ScrollView scroll = new ScrollView(context);
    scroll.addView(content);
    return scroll;
  }

  public static LinearLayout makeFormContainer(Context context) {
    LinearLayout panel = new LinearLayout(context);
    panel.setOrientation(LinearLayout.VERTICAL);
    int pad = dp(context, PAD_DP);
    panel.setPadding(pad, pad / 2, pad, pad / 2);
    return panel;
  }

  public static void addLabeledField(
      Context context, LinearLayout parent, String label, View field) {
    TextView tv = new TextView(context);
    tv.setText(label);
    tv.setPadding(0, dp(context, GAP_DP), 0, dp(context, GAP_DP / 2));
    parent.addView(tv);
    parent.addView(field);
  }

  public static EditText singleLineInput(Context context, String hint, String initial) {
    EditText input = new EditText(context);
    input.setHint(hint);
    input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
    input.setSingleLine(true);
    if (initial != null) {
      input.setText(initial);
    }
    return input;
  }

  public static Spinner buildSpinner(
      Context context, List<UiFormatters.ComboChoice> choices, String selectedId) {
    Spinner spinner = new Spinner(context);
    ArrayAdapter<UiFormatters.ComboChoice> adapter =
        new ArrayAdapter<>(context, android.R.layout.simple_spinner_item, choices);
    adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    spinner.setAdapter(adapter);
    if (selectedId != null) {
      for (int i = 0; i < choices.size(); i++) {
        if (selectedId.equals(choices.get(i).id())) {
          spinner.setSelection(i);
          break;
        }
      }
    }
    return spinner;
  }

  public static String selectedChoiceId(Spinner spinner) {
    Object item = spinner.getSelectedItem();
    return item instanceof UiFormatters.ComboChoice choice ? choice.id() : null;
  }

  public static View buildDateRow(Context context, EditText dateField, boolean includeClear) {
    dateField.setHint("MM/DD/YYYY");
    dateField.setInputType(InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_DATE);
    dateField.setSingleLine(true);

    LinearLayout row = new LinearLayout(context);
    row.setOrientation(LinearLayout.VERTICAL);
    row.addView(dateField);

    LinearLayout buttons = new LinearLayout(context);
    buttons.setOrientation(LinearLayout.HORIZONTAL);
    buttons.addView(smallActionButton(context, "Pick", () -> showDatePicker(context, dateField)));
    buttons.addView(
        smallActionButton(
            context, "Today", () -> dateField.setText(UiFormatters.formatUsDate(LocalDate.now()))));
    if (includeClear) {
      buttons.addView(
          smallActionButton(
              context,
              "+7d",
              () ->
                  dateField.setText(
                      UiFormatters.formatUsDate(LocalDate.now().plusDays(WEEK_DAYS)))));
      buttons.addView(smallActionButton(context, "Clear", () -> dateField.setText("")));
    }
    row.addView(buttons);
    return row;
  }

  private static Button smallActionButton(Context context, String label, Runnable onClick) {
    Button btn = new Button(context, null, android.R.attr.borderlessButtonStyle);
    btn.setText(label);
    btn.setOnClickListener(ignored -> onClick.run());
    return btn;
  }

  private static void showDatePicker(Context context, EditText target) {
    LocalDate seed = LocalDate.now();
    try {
      LocalDate parsed = UiFormatters.parseUsDate(target.getText().toString());
      if (parsed != null) {
        seed = parsed;
      }
    } catch (IllegalArgumentException ignored) {
      // Fallback to today when field has invalid partial input.
    }
    DatePickerDialog picker =
        new DatePickerDialog(
            context,
            (ignored, year, monthZero, day) ->
                target.setText(UiFormatters.formatUsDate(LocalDate.of(year, monthZero + 1, day))),
            seed.getYear(),
            seed.getMonthValue() - 1,
            seed.getDayOfMonth());
    picker.show();
  }

  public static void showError(Context context, String message, Exception ex) {
    String detail = ex != null && ex.getMessage() != null ? "\n" + ex.getMessage() : "";
    new MaterialAlertDialogBuilder(context)
        .setTitle("Unable to Complete")
        .setMessage(message + detail)
        .setPositiveButton("OK", null)
        .show();
  }

  public static void confirmDelete(
      Context context, String title, String message, Runnable onConfirm) {
    new MaterialAlertDialogBuilder(context)
        .setTitle(title)
        .setMessage(message)
        .setNegativeButton("Cancel", null)
        .setPositiveButton("Delete", (ignored, w) -> onConfirm.run())
        .show();
  }

  public static void copyText(Context context, String label, String text) {
    ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
    if (cm != null) {
      cm.setPrimaryClip(ClipData.newPlainText(label, text));
      Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show();
    }
  }

  public static void openUrl(Context context, String url) {
    try {
      context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
    } catch (RuntimeException ex) {
      copyText(context, "URL", url);
      showError(context, "No browser available; URL copied:\n" + url, null);
    }
  }
}
