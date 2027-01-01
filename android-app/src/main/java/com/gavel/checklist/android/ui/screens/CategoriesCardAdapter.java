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
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.service.WaterfallValidator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** RecyclerView adapter rendering Waterfall Progression header + Category management cards. */
final class CategoriesCardAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

  private static final int TYPE_HEADER = 0;
  private static final int TYPE_CATEGORY = 1;

  interface Callbacks {
    void onEdit(Category category);

    void onMoveEarlier(Category category);

    void onMoveLater(Category category);

    void onInsert(Category category);

    void onDetach(Category category);

    void onDelete(Category category);
  }

  private final Callbacks callbacks;
  private final List<Category> categories = new ArrayList<>();
  private Map<String, Category> byId = Map.of();
  private java.util.Set<String> incomingIds = java.util.Set.of();
  private String chainsText = "";

  CategoriesCardAdapter(Callbacks callbacks) {
    this.callbacks = callbacks;
  }

  @SuppressLint("NotifyDataSetChanged")
  void submitData(List<Category> items, Map<String, Category> map) {
    categories.clear();
    categories.addAll(items);
    this.byId = map;
    java.util.Set<String> incoming = new java.util.HashSet<>();
    for (Category c : items) {
      if (c.nextCategoryId() != null) {
        incoming.add(c.nextCategoryId());
      }
    }
    this.incomingIds = incoming;
    this.chainsText = buildChainsSummary(items);
    notifyDataSetChanged();
  }

  private static String buildChainsSummary(List<Category> items) {
    List<List<Category>> chains = WaterfallValidator.buildChains(items);
    if (chains.isEmpty()) {
      return "No waterfall chains defined yet.";
    }
    List<String> lines = new ArrayList<>();
    for (List<Category> chain : chains) {
      List<String> names = new ArrayList<>();
      for (Category c : chain) {
        names.add(c.name());
      }
      lines.add(String.join(" → ", names));
    }
    return String.join("\n", lines);
  }

  @Override
  public int getItemViewType(int position) {
    return position == 0 ? TYPE_HEADER : TYPE_CATEGORY;
  }

  @NonNull
  @Override
  public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
    LayoutInflater inflater = LayoutInflater.from(parent.getContext());
    if (viewType == TYPE_HEADER) {
      return new HeaderHolder(inflater.inflate(R.layout.item_waterfall_header, parent, false));
    }
    return new CategoryHolder(
        inflater.inflate(R.layout.item_category_manage_card, parent, false), callbacks);
  }

  @Override
  public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
    if (position == 0 && holder instanceof HeaderHolder hh) {
      hh.chains.setText(chainsText);
    } else if (position > 0 && holder instanceof CategoryHolder ch) {
      ch.bind(categories.get(position - 1), byId, incomingIds);
    }
  }

  @Override
  public int getItemCount() {
    return categories.isEmpty() ? 0 : categories.size() + 1;
  }

  private static final class HeaderHolder extends RecyclerView.ViewHolder {
    private final TextView chains;

    HeaderHolder(View itemView) {
      super(itemView);
      this.chains = itemView.findViewById(R.id.text_waterfall_chains);
    }
  }

  private static final class CategoryHolder extends RecyclerView.ViewHolder {
    private final TextView name;
    private final TextView order;
    private final TextView next;
    private final Button upBtn;
    private final Button downBtn;
    private final Button detachBtn;
    private Category bound;

    CategoryHolder(View itemView, Callbacks callbacks) {
      super(itemView);
      this.name = itemView.findViewById(R.id.text_cat_manage_name);
      this.order = itemView.findViewById(R.id.text_cat_manage_order);
      this.next = itemView.findViewById(R.id.text_cat_manage_next);
      this.upBtn = itemView.findViewById(R.id.button_cat_up);
      this.downBtn = itemView.findViewById(R.id.button_cat_down);
      this.detachBtn = itemView.findViewById(R.id.button_cat_detach);
      itemView
          .findViewById(R.id.button_cat_edit)
          .setOnClickListener(ignored -> run(callbacks::onEdit));
      upBtn.setOnClickListener(ignored -> run(callbacks::onMoveEarlier));
      downBtn.setOnClickListener(ignored -> run(callbacks::onMoveLater));
      itemView
          .findViewById(R.id.button_cat_insert)
          .setOnClickListener(ignored -> run(callbacks::onInsert));
      detachBtn.setOnClickListener(ignored -> run(callbacks::onDetach));
      itemView
          .findViewById(R.id.button_cat_delete)
          .setOnClickListener(ignored -> run(callbacks::onDelete));
    }

    private void run(Consumer<Category> action) {
      if (bound != null) {
        action.accept(bound);
      }
    }

    void bind(Category cat, Map<String, Category> byId, java.util.Set<String> incomingIds) {
      this.bound = cat;
      name.setText(cat.name());
      order.setText(itemView.getContext().getString(R.string.label_order_num, cat.sortOrder()));
      Category nextCat = cat.nextCategoryId() != null ? byId.get(cat.nextCategoryId()) : null;
      boolean hasIncoming = incomingIds.contains(cat.id());
      next.setText(nextCat == null ? "Final stage" : "Next → " + nextCat.name());
      upBtn.setEnabled(hasIncoming);
      downBtn.setEnabled(nextCat != null);
      detachBtn.setVisibility(nextCat != null || hasIncoming ? View.VISIBLE : View.GONE);
    }
  }
}
