/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.screens;

import android.annotation.SuppressLint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.gavel.checklist.R;
import com.gavel.checklist.core.model.CompletedLogEntry;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView adapter displaying completed task log entries with timestamp, project, and stage.
 */
final class CompletedLogAdapter extends RecyclerView.Adapter<CompletedLogAdapter.LogViewHolder> {

  private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("MM/dd/yyyy HH:mm");

  private final List<CompletedLogEntry> entries = new ArrayList<>();

  @SuppressLint("NotifyDataSetChanged")
  void submitData(List<CompletedLogEntry> items) {
    entries.clear();
    entries.addAll(items);
    notifyDataSetChanged();
  }

  @NonNull
  @Override
  public LogViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
    View view =
        LayoutInflater.from(parent.getContext())
            .inflate(R.layout.item_completed_log_row, parent, false);
    return new LogViewHolder(view);
  }

  @Override
  public void onBindViewHolder(@NonNull LogViewHolder holder, int position) {
    holder.bind(entries.get(position));
  }

  @Override
  public int getItemCount() {
    return entries.size();
  }

  static final class LogViewHolder extends RecyclerView.ViewHolder {
    private final TextView title;
    private final TextView timestamp;
    private final TextView project;
    private final TextView category;

    LogViewHolder(View itemView) {
      super(itemView);
      this.title = itemView.findViewById(R.id.text_log_title);
      this.timestamp = itemView.findViewById(R.id.text_log_timestamp);
      this.project = itemView.findViewById(R.id.text_log_project);
      this.category = itemView.findViewById(R.id.text_log_category);
    }

    void bind(CompletedLogEntry entry) {
      title.setText(entry.taskTitle());
      timestamp.setText(TS_FMT.format(entry.completedAt().atZone(ZoneId.systemDefault())));
      project.setText(entry.projectName());
      category.setText(entry.categoryName());
    }
  }
}
