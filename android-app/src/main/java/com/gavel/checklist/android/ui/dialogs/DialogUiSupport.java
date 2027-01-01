/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.dialogs;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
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
import androidx.appcompat.app.AlertDialog;
import com.gavel.checklist.android.ui.UiFormatters;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.lang.ref.WeakReference;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/** Shared Android Material dialog, form, date-picker, clipboard, and URL helpers. */
public final class DialogUiSupport {

  private static final int PAD_DP = 18;
  private static final int GAP_DP = 8;
  private static final int WEEK_DAYS = 7;
  private static final Map<Context, List<TrackedDialog>> TRACKED_DIALOGS = new WeakHashMap<>();

  private record TrackedDialog(WeakReference<Dialog> dialogRef, Supplier<Bundle> draftSupplier) {}

  private DialogUiSupport() {}

  public static AlertDialog showManaged(Context context, MaterialAlertDialogBuilder builder) {
    return showManaged(context, builder, null, null);
  }

  public static AlertDialog showManaged(
      Context context, MaterialAlertDialogBuilder builder, Runnable onCancel) {
    return showManaged(context, builder, onCancel, null);
  }

  public static AlertDialog showManaged(
      Context context,
      MaterialAlertDialogBuilder builder,
      Runnable onCancel,
      Supplier<Bundle> draftSupplier) {
    if (!isContextAlive(context)) {
      return null;
    }
    if (onCancel != null) {
      builder.setOnCancelListener(ignored -> onCancel.run());
    }
    AlertDialog dialog = builder.create();
    return trackAndShow(context, dialog, draftSupplier) ? dialog : null;
  }

  public static boolean trackAndShow(Context context, Dialog dialog) {
    return trackAndShow(context, dialog, null);
  }

  public static boolean trackAndShow(
      Context context, Dialog dialog, Supplier<Bundle> draftSupplier) {
    Context key = unwrapActivity(context);
    if (!isContextAlive(key) || dialog == null) {
      return false;
    }
    synchronized (TRACKED_DIALOGS) {
      List<TrackedDialog> entries =
          TRACKED_DIALOGS.computeIfAbsent(key, ignored -> new ArrayList<>());
      entries.removeIf(DialogUiSupport::isDeadOrHidden);
      entries.add(new TrackedDialog(new WeakReference<>(dialog), draftSupplier));
    }
    dialog.setOnDismissListener(
        ignored -> {
          synchronized (TRACKED_DIALOGS) {
            List<TrackedDialog> entries = TRACKED_DIALOGS.get(key);
            if (entries != null) {
              entries.removeIf(e -> isMatchingOrDead(e, dialog));
            }
          }
        });
    dialog.show();
    return true;
  }

  private static boolean isDeadOrHidden(TrackedDialog entry) {
    Dialog ref = entry.dialogRef().get();
    return ref == null || !ref.isShowing();
  }

  private static boolean isMatchingOrDead(TrackedDialog entry, Dialog target) {
    Dialog ref = entry.dialogRef().get();
    return ref == null || ref == target;
  }

  public static Bundle captureTopDraft(Context context) {
    Context key = unwrapActivity(context);
    synchronized (TRACKED_DIALOGS) {
      List<TrackedDialog> entries = TRACKED_DIALOGS.get(key);
      if (entries == null) {
        return null;
      }
      for (int i = entries.size() - 1; i >= 0; i--) {
        TrackedDialog entry = entries.get(i);
        Dialog dialog = entry.dialogRef().get();
        if (dialog != null && dialog.isShowing() && entry.draftSupplier() != null) {
          Bundle draft = entry.draftSupplier().get();
          if (draft != null) {
            return draft;
          }
        }
      }
      return null;
    }
  }

  public static void dismissAll(Context context) {
    Context key = unwrapActivity(context);
    List<TrackedDialog> refs;
    synchronized (TRACKED_DIALOGS) {
      refs = TRACKED_DIALOGS.remove(key);
    }
    if (refs == null) {
      return;
    }
    for (TrackedDialog ref : refs) {
      Dialog dialog = ref.dialogRef().get();
      if (dialog != null && dialog.isShowing()) {
        dialog.setOnDismissListener(null);
        dialog.dismiss();
      }
    }
  }

  public static Bundle kindBundle(String kind) {
    Bundle bundle = new Bundle();
    bundle.putString("kind", kind);
    return bundle;
  }

  public static ChipGroup makeWrappingButtonRow(Context context) {
    ChipGroup group = new ChipGroup(context);
    group.setChipSpacingHorizontal(dp(context, GAP_DP / 2));
    group.setChipSpacingVertical(dp(context, GAP_DP / 2));
    return group;
  }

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

  public static TextView addLabeledField(
      Context context, LinearLayout parent, String label, View field) {
    TextView tv = new TextView(context);
    tv.setText(label);
    tv.setPadding(0, dp(context, GAP_DP), 0, dp(context, GAP_DP / 2));
    parent.addView(tv);
    parent.addView(field);
    return tv;
  }

  public static boolean isContextAlive(Context context) {
    Context unwrapped = unwrapActivity(context);
    if (unwrapped instanceof Activity activity) {
      return !activity.isFinishing() && !activity.isDestroyed();
    }
    return unwrapped != null;
  }

  private static Context unwrapActivity(Context context) {
    Context current = context;
    while (current instanceof ContextWrapper wrapper && !(current instanceof Activity)) {
      current = wrapper.getBaseContext();
    }
    return current;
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

    ChipGroup buttons = makeWrappingButtonRow(context);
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
    if (!isContextAlive(context)) {
      return;
    }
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
            (ignored, year, monthZero, day) -> {
              if (isContextAlive(context)) {
                target.setText(UiFormatters.formatUsDate(LocalDate.of(year, monthZero + 1, day)));
              }
            },
            seed.getYear(),
            seed.getMonthValue() - 1,
            seed.getDayOfMonth());
    trackAndShow(context, picker);
  }

  public static void showError(Context context, String message, Exception ex) {
    showError(context, message, ex, null);
  }

  public static void showError(
      Context context, String message, Exception ex, Runnable afterDismiss) {
    if (!isContextAlive(context)) {
      return;
    }
    String detail = ex != null && ex.getMessage() != null ? "\n" + ex.getMessage() : "";
    showManaged(
        context,
        new MaterialAlertDialogBuilder(context)
            .setTitle("Unable to Complete")
            .setMessage(message + detail)
            .setPositiveButton(
                "OK",
                (ignored, w) -> {
                  if (afterDismiss != null) {
                    afterDismiss.run();
                  }
                }),
        afterDismiss);
  }

  public static void confirmDelete(
      Context context, String title, String message, Runnable onConfirm) {
    confirmDelete(context, title, message, onConfirm, null);
  }

  public static void confirmDelete(
      Context context, String title, String message, Runnable onConfirm, Runnable onCancel) {
    showManaged(
        context,
        new MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setMessage(message)
            .setNegativeButton(
                "Cancel",
                (ignored, w) -> {
                  if (onCancel != null) {
                    onCancel.run();
                  }
                })
            .setPositiveButton("Delete", (ignored, w) -> onConfirm.run()),
        onCancel);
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
