/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.screens;

import android.annotation.SuppressLint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.gavel.checklist.R;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.model.TemplateItem;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** RecyclerView adapter displaying task templates with Apply, Edit, and Delete card actions. */
final class TemplatesCardAdapter
    extends RecyclerView.Adapter<TemplatesCardAdapter.TemplateViewHolder> {

  interface Callbacks {
    void onApply(TaskTemplate template);

    void onEdit(TaskTemplate template);

    void onDelete(TaskTemplate template);
  }

  private final Callbacks callbacks;
  private final List<TaskTemplate> templates = new ArrayList<>();

  TemplatesCardAdapter(Callbacks callbacks) {
    this.callbacks = callbacks;
  }

  @SuppressLint("NotifyDataSetChanged")
  void submitData(List<TaskTemplate> items) {
    templates.clear();
    templates.addAll(items);
    notifyDataSetChanged();
  }

  @NonNull
  @Override
  public TemplateViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
    View view =
        LayoutInflater.from(parent.getContext())
            .inflate(R.layout.item_template_card, parent, false);
    return new TemplateViewHolder(view, callbacks);
  }

  @Override
  public void onBindViewHolder(@NonNull TemplateViewHolder holder, int position) {
    holder.bind(templates.get(position));
  }

  @Override
  public int getItemCount() {
    return templates.size();
  }

  static final class TemplateViewHolder extends RecyclerView.ViewHolder {
    private final TextView name;
    private final TextView count;
    private final TextView preview;
    private final Button applyBtn;
    private final Button editBtn;
    private final Button deleteBtn;
    private TaskTemplate bound;

    TemplateViewHolder(View itemView, Callbacks callbacks) {
      super(itemView);
      this.name = itemView.findViewById(R.id.text_template_name);
      this.count = itemView.findViewById(R.id.text_template_count);
      this.preview = itemView.findViewById(R.id.text_template_preview);
      this.applyBtn = itemView.findViewById(R.id.button_template_apply);
      this.editBtn = itemView.findViewById(R.id.button_template_edit);
      this.deleteBtn = itemView.findViewById(R.id.button_template_delete);
      itemView.setOnClickListener(ignored -> runIfBound(callbacks::onEdit));
      applyBtn.setOnClickListener(ignored -> runIfBound(callbacks::onApply));
      editBtn.setOnClickListener(ignored -> runIfBound(callbacks::onEdit));
      deleteBtn.setOnClickListener(ignored -> runIfBound(callbacks::onDelete));
    }

    private void runIfBound(Consumer<TaskTemplate> action) {
      if (bound != null) {
        action.accept(bound);
      }
    }

    void bind(TaskTemplate template) {
      this.bound = template;
      name.setText(template.name());
      int n = template.items().size();
      count.setText(n == 1 ? "1 item" : n + " items");
      if (template.items().isEmpty()) {
        preview.setText(R.string.label_no_items_yet);
      } else {
        List<String> titles = new ArrayList<>();
        for (TemplateItem item : template.items()) {
          titles.add(item.title());
        }
        preview.setText(String.join(" • ", titles));
      }
    }
  }
}
