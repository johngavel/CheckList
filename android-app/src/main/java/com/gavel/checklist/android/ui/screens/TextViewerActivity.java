/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.screens;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.TextView;
import androidx.annotation.NonNull;
import com.gavel.checklist.R;
import com.gavel.checklist.android.app.ChecklistApp;
import com.gavel.checklist.android.app.DiagnosticLogManager;
import com.gavel.checklist.android.ui.dialogs.DialogUiSupport;
import com.gavel.checklist.android.ui.dialogs.HelpAboutDialog;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Full-screen scrollable text viewer used by HelpAboutActivity for Help, Licenses, and Logs. */
public final class TextViewerActivity extends BaseScreenActivity {

  /** Content source loaded by {@link TextViewerActivity}. */
  public enum Source {
    QUICK_HELP,
    LICENSES,
    DIAGNOSTIC_LOG
  }

  private static final String EXTRA_TITLE = "viewer_title";
  private static final String EXTRA_BODY = "viewer_body";
  private static final String EXTRA_SOURCE = "viewer_source";
  private static final String EXTRA_MONOSPACE = "viewer_monospace";
  private static final String EXTRA_SHAREABLE = "viewer_shareable";

  private final ExecutorService loaderExecutor = Executors.newSingleThreadExecutor();
  private String titleText = "";
  private String bodyText = "";
  private boolean shareable;

  static void openSource(Context context, Source source) {
    Intent intent = new Intent(context, TextViewerActivity.class);
    intent.putExtra(EXTRA_SOURCE, source.name());
    switch (source) {
      case QUICK_HELP -> {
        intent.putExtra(EXTRA_TITLE, "Quick Help");
        intent.putExtra(EXTRA_MONOSPACE, false);
        intent.putExtra(EXTRA_SHAREABLE, false);
      }
      case LICENSES -> {
        intent.putExtra(EXTRA_TITLE, "Open Source Licenses");
        intent.putExtra(EXTRA_MONOSPACE, true);
        intent.putExtra(EXTRA_SHAREABLE, false);
      }
      case DIAGNOSTIC_LOG -> {
        intent.putExtra(EXTRA_TITLE, "Diagnostic Log");
        intent.putExtra(EXTRA_MONOSPACE, true);
        intent.putExtra(EXTRA_SHAREABLE, true);
      }
    }
    context.startActivity(intent);
  }

  static void open(
      Context context, String title, String body, boolean monospace, boolean allowShare) {
    Intent intent = new Intent(context, TextViewerActivity.class);
    intent.putExtra(EXTRA_TITLE, title);
    intent.putExtra(EXTRA_BODY, body);
    intent.putExtra(EXTRA_MONOSPACE, monospace);
    intent.putExtra(EXTRA_SHAREABLE, allowShare);
    context.startActivity(intent);
  }

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    this.titleText = nonNull(getIntent().getStringExtra(EXTRA_TITLE));
    this.shareable = getIntent().getBooleanExtra(EXTRA_SHAREABLE, false);
    initScreenServices(R.layout.activity_text_viewer, titleText);
    TextView body = findViewById(R.id.text_viewer_body);
    if (getIntent().getBooleanExtra(EXTRA_MONOSPACE, false)) {
      body.setTypeface(Typeface.MONOSPACE);
    }
    String sourceName = getIntent().getStringExtra(EXTRA_SOURCE);
    if (sourceName != null) {
      loadFromSource(Source.valueOf(sourceName), body);
    } else {
      this.bodyText = nonNull(getIntent().getStringExtra(EXTRA_BODY));
      body.setText(bodyText);
    }
  }

  private void loadFromSource(Source source, TextView bodyView) {
    if (source == Source.QUICK_HELP || source == Source.LICENSES) {
      this.bodyText =
          source == Source.QUICK_HELP
              ? HelpAboutDialog.quickHelpText()
              : HelpAboutDialog.readBundledNotices(this);
      bodyView.setText(bodyText);
      return;
    }
    this.bodyText = "Loading...";
    bodyView.setText(bodyText);
    Path dataDir = ChecklistApp.from(this).dataDir();
    loaderExecutor.execute(
        () -> {
          String loaded = readSourceAsync(source, dataDir);
          runOnUiThread(
              () -> {
                if (isFinishing() || isDestroyed()) {
                  return;
                }
                this.bodyText = loaded;
                bodyView.setText(loaded);
              });
        });
  }

  private String readSourceAsync(Source source, Path dataDir) {
    if (source == Source.LICENSES) {
      return HelpAboutDialog.readBundledNotices(this);
    }
    try {
      return DiagnosticLogManager.readRecentLogTail(dataDir);
    } catch (IOException ex) {
      return "Failed to read log: " + ex.getMessage();
    }
  }

  @Override
  protected void onDestroy() {
    loaderExecutor.shutdownNow();
    super.onDestroy();
  }

  @Override
  protected void refreshContent() {}

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.menu_text_viewer, menu);
    MenuItem share = menu.findItem(R.id.menu_viewer_share);
    if (share != null) {
      share.setVisible(shareable);
    }
    return true;
  }

  @Override
  public boolean onOptionsItemSelected(@NonNull MenuItem item) {
    if (item.getItemId() == R.id.menu_viewer_copy) {
      DialogUiSupport.copyText(this, titleText, bodyText);
      return true;
    }
    if (item.getItemId() == R.id.menu_viewer_share && shareable) {
      shareBody();
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  private void shareBody() {
    Intent share = new Intent(Intent.ACTION_SEND);
    share.setType("text/plain");
    share.putExtra(Intent.EXTRA_SUBJECT, "Cascade Checklist " + titleText);
    share.putExtra(Intent.EXTRA_TEXT, bodyText);
    try {
      startActivity(Intent.createChooser(share, "Share " + titleText));
    } catch (ActivityNotFoundException ex) {
      DialogUiSupport.showError(this, "No sharing app installed", ex);
    }
  }

  private static String nonNull(String value) {
    return value == null ? "" : value;
  }
}
