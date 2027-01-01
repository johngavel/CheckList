/*
 * Copyright (c) 2026 John J. Gavel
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
import com.gavel.checklist.android.ui.dialogs.DialogUiSupport;

/** Full-screen scrollable text viewer used by HelpAboutActivity for Help, Licenses, and Logs. */
public final class TextViewerActivity extends BaseScreenActivity {

  private static final String EXTRA_TITLE = "viewer_title";
  private static final String EXTRA_BODY = "viewer_body";
  private static final String EXTRA_MONOSPACE = "viewer_monospace";
  private static final String EXTRA_SHAREABLE = "viewer_shareable";

  private String titleText = "";
  private String bodyText = "";
  private boolean shareable;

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
    this.bodyText = nonNull(getIntent().getStringExtra(EXTRA_BODY));
    this.shareable = getIntent().getBooleanExtra(EXTRA_SHAREABLE, false);
    initScreenServices(R.layout.activity_text_viewer, titleText);
    TextView body = findViewById(R.id.text_viewer_body);
    body.setText(bodyText);
    if (getIntent().getBooleanExtra(EXTRA_MONOSPACE, false)) {
      body.setTypeface(Typeface.MONOSPACE);
    }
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
