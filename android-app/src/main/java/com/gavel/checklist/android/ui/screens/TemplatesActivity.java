/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.screens;

import android.content.Intent;
import android.os.Bundle;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.gavel.checklist.R;
import com.gavel.checklist.android.ui.dialogs.DialogUiSupport;
import com.gavel.checklist.android.ui.dialogs.TemplatesDialogSupport;
import com.gavel.checklist.core.model.TaskTemplate;
import java.io.IOException;
import java.util.List;

/** Full-screen Task Templates screen with Apply, Edit (detail screen), and Delete cards. */
public final class TemplatesActivity extends BaseScreenActivity {

  private TemplatesCardAdapter adapter;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    initScreenServices(R.layout.activity_list_screen, getString(R.string.action_templates));
    setupRecycler();
    findViewById(R.id.fab_screen_add).setOnClickListener(ignored -> openDetail(null));
    findViewById(R.id.button_empty_create).setOnClickListener(ignored -> openDetail(null));
    refreshContent();
    Bundle draft = savedDialogDraft(savedInstanceState);
    if (draft != null && "template_apply".equals(draft.getString("dialogKind"))) {
      com.gavel.checklist.android.ui.dialogs.TemplatesApplySupport.showApplyDialogFromDraft(
          this, service(), draft, this::onLocalEdit);
    }
  }

  @Override
  protected void onStart() {
    super.onStart();
    refreshContent();
  }

  private void setupRecycler() {
    RecyclerView recycler = findViewById(R.id.recycler_screen_items);
    recycler.setLayoutManager(new LinearLayoutManager(this));
    this.adapter =
        new TemplatesCardAdapter(
            new TemplatesCardAdapter.Callbacks() {
              @Override
              public void onApply(TaskTemplate template) {
                TemplatesDialogSupport.showStandaloneApplyDialog(
                    TemplatesActivity.this,
                    service(),
                    template,
                    TemplatesActivity.this::onLocalEdit);
              }

              @Override
              public void onEdit(TaskTemplate template) {
                openDetail(template.id());
              }

              @Override
              public void onDelete(TaskTemplate template) {
                confirmDelete(template);
              }
            });
    recycler.setAdapter(adapter);
  }

  @Override
  protected void refreshContent() {
    try {
      List<TaskTemplate> templates = service().listTemplates();
      adapter.submitData(templates);
      String summary = templates.size() == 1 ? "1 template" : templates.size() + " templates";
      updateEmptyAndSummary(
          templates.isEmpty(),
          R.string.templates_empty_title,
          R.string.templates_empty_subtitle,
          summary);
    } catch (IOException ex) {
      DialogUiSupport.showError(this, "Failed to load templates", ex);
    }
  }

  private void openDetail(String templateId) {
    Intent intent = new Intent(this, TemplateDetailActivity.class);
    if (templateId != null) {
      intent.putExtra(TemplateDetailActivity.EXTRA_TEMPLATE_ID, templateId);
    }
    startActivity(intent);
  }

  private void confirmDelete(TaskTemplate template) {
    DialogUiSupport.confirmDelete(
        this,
        "Delete Template",
        "Delete template '" + template.name() + "'?",
        () -> {
          try {
            service().deleteTemplate(template.id());
            onLocalEdit();
          } catch (IllegalArgumentException | IOException ex) {
            DialogUiSupport.showError(this, "Failed to delete template", ex);
          }
        },
        null);
  }
}
