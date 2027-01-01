/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.screens;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.gavel.checklist.R;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.TemplateItem;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

/** RecyclerView adapter displaying template items with tap-to-edit and up/down reorder buttons. */
final class TemplateItemsAdapter extends RecyclerView.Adapter<TemplateItemsAdapter.ItemViewHolder> {

  interface Callbacks {
    void onEditItem(int index);

    void onMoveItem(int index, int delta);
  }

  private final Callbacks callbacks;
  private final List<TemplateItem> items = new ArrayList<>();
  private Map<String, Project> projects = Map.of();
  private Map<String, Category> categories = Map.of();

  TemplateItemsAdapter(Callbacks callbacks) {
    this.callbacks = callbacks;
  }

  @SuppressLint("NotifyDataSetChanged")
  void submitData(
      List<TemplateItem> list, Map<String, Project> projectMap, Map<String, Category> categoryMap) {
    items.clear();
    items.addAll(list);
    this.projects = projectMap;
    this.categories = categoryMap;
    notifyDataSetChanged();
  }

  @NonNull
  @Override
  public ItemViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
    View view =
        LayoutInflater.from(parent.getContext())
            .inflate(R.layout.item_template_item_row, parent, false);
    return new ItemViewHolder(view, callbacks);
  }

  @Override
  public void onBindViewHolder(@NonNull ItemViewHolder holder, int position) {
    holder.bind(position, items.size(), items.get(position), projects, categories);
  }

  @Override
  public int getItemCount() {
    return items.size();
  }

  static final class ItemViewHolder extends RecyclerView.ViewHolder {
    private final TextView title;
    private final TextView meta;
    private final Button upBtn;
    private final Button downBtn;
    private int boundPos = -1;

    ItemViewHolder(View itemView, Callbacks callbacks) {
      super(itemView);
      this.title = itemView.findViewById(R.id.text_template_item_title);
      this.meta = itemView.findViewById(R.id.text_template_item_meta);
      this.upBtn = itemView.findViewById(R.id.button_item_up);
      this.downBtn = itemView.findViewById(R.id.button_item_down);
      itemView.setOnClickListener(ignored -> runAtPos(callbacks::onEditItem));
      upBtn.setOnClickListener(ignored -> runAtPos(pos -> callbacks.onMoveItem(pos, -1)));
      downBtn.setOnClickListener(ignored -> runAtPos(pos -> callbacks.onMoveItem(pos, 1)));
    }

    private void runAtPos(IntConsumer action) {
      if (boundPos >= 0) {
        action.accept(boundPos);
      }
    }

    void bind(
        int pos,
        int total,
        TemplateItem item,
        Map<String, Project> projects,
        Map<String, Category> categories) {
      this.boundPos = pos;
      Context ctx = itemView.getContext();
      title.setText(ctx.getString(R.string.label_numbered_title, pos + 1, item.title()));
      Project p = projects.get(item.projectId());
      Category c = categories.get(item.categoryId());
      String pName = p != null ? p.name() : "?";
      String cName = c != null ? c.name() : "?";
      String offset =
          item.dueOffsetDays() == null
              ? ctx.getString(R.string.label_no_due_offset)
              : ctx.getString(R.string.label_due_offset_days, item.dueOffsetDays());
      meta.setText(ctx.getString(R.string.label_template_item_meta, pName, cName, offset));
      upBtn.setEnabled(pos > 0);
      downBtn.setEnabled(pos < total - 1);
    }
  }
}
