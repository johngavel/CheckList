/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui.screens;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.gavel.checklist.R;
import com.gavel.checklist.android.ui.UiFormatters;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurringTask;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** RecyclerView adapter grouping recurring schedules into collapsible Category cards. */
final class RecurringSectionAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

  private static final int TYPE_HEADER = 0;
  private static final int TYPE_ROW = 1;
  private static final int HEADER_CHILD_COUNT = 4;
  private static final int COL_SCHEDULE_INDEX = 3;

  private sealed interface RowItem permits HeaderRow, ScheduleRow {}

  private record HeaderRow(Category category, int count, boolean collapsed) implements RowItem {}

  private record ScheduleRow(RecurringTask schedule, String projectName, boolean isLast)
      implements RowItem {}

  interface Callbacks {
    void onToggleCollapse(Category category);

    void onEditSchedule(RecurringTask schedule);

    void onDeleteSchedule(RecurringTask schedule);
  }

  private final Callbacks callbacks;
  private final List<RowItem> items = new ArrayList<>();

  RecurringSectionAdapter(Callbacks callbacks) {
    this.callbacks = callbacks;
  }

  @SuppressLint("NotifyDataSetChanged")
  void submitData(
      List<RecurringTask> schedules,
      List<Category> categories,
      Map<String, Project> projectsById,
      Set<String> collapsedIds) {
    items.clear();
    Map<String, List<RecurringTask>> byCat = new LinkedHashMap<>();
    for (Category c : categories) {
      byCat.put(c.id(), new ArrayList<>());
    }
    for (RecurringTask r : schedules) {
      List<RecurringTask> bucket = byCat.get(r.categoryId());
      if (bucket != null) {
        bucket.add(r);
      }
    }
    for (Category c : categories) {
      appendCategoryRows(c, byCat.get(c.id()), projectsById, collapsedIds);
    }
    notifyDataSetChanged();
  }

  private void appendCategoryRows(
      Category category,
      List<RecurringTask> group,
      Map<String, Project> projectsById,
      Set<String> collapsedIds) {
    if (group == null || group.isEmpty()) {
      return;
    }
    boolean collapsed = collapsedIds.contains(category.id());
    items.add(new HeaderRow(category, group.size(), collapsed));
    if (collapsed) {
      return;
    }
    for (int i = 0; i < group.size(); i++) {
      RecurringTask r = group.get(i);
      Project p = projectsById.get(r.projectId());
      items.add(new ScheduleRow(r, p != null ? p.name() : "?", i == group.size() - 1));
    }
  }

  @Override
  public int getItemViewType(int position) {
    return items.get(position) instanceof HeaderRow ? TYPE_HEADER : TYPE_ROW;
  }

  @NonNull
  @Override
  public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
    LayoutInflater inflater = LayoutInflater.from(parent.getContext());
    if (viewType == TYPE_HEADER) {
      return new HeaderViewHolder(
          inflater.inflate(R.layout.item_category_header, parent, false),
          callbacks::onToggleCollapse);
    }
    return new ScheduleViewHolder(
        inflater.inflate(R.layout.item_recurring_row, parent, false),
        callbacks::onEditSchedule,
        callbacks::onDeleteSchedule);
  }

  @Override
  public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
    RowItem item = items.get(position);
    if (item instanceof HeaderRow h && holder instanceof HeaderViewHolder vh) {
      vh.bind(h);
    } else if (item instanceof ScheduleRow s && holder instanceof ScheduleViewHolder vh) {
      vh.bind(s);
    }
  }

  @Override
  public int getItemCount() {
    return items.size();
  }

  private static final class HeaderViewHolder extends RecyclerView.ViewHolder {
    private final ImageView chevron;
    private final TextView title;
    private final TextView count;
    private final View columnHeader;
    private Category bound;

    HeaderViewHolder(View itemView, Consumer<Category> onToggle) {
      super(itemView);
      this.chevron = itemView.findViewById(R.id.image_category_chevron);
      this.title = itemView.findViewById(R.id.text_category_title);
      this.count = itemView.findViewById(R.id.text_category_count);
      this.columnHeader = itemView.findViewById(R.id.container_column_header);
      itemView.setOnClickListener(
          ignored -> {
            if (bound != null) {
              onToggle.accept(bound);
            }
          });
    }

    void bind(HeaderRow row) {
      this.bound = row.category;
      Context ctx = itemView.getContext();
      title.setText(row.category.name());
      count.setText(
          ctx.getResources().getQuantityString(R.plurals.task_count, row.count, row.count));
      chevron.setImageResource(
          row.collapsed ? R.drawable.ic_chevron_right : R.drawable.ic_chevron_down);
      columnHeader.setVisibility(row.collapsed ? View.GONE : View.VISIBLE);
      updateColumnLabels(ctx);
    }

    private void updateColumnLabels(Context ctx) {
      ViewGroup row = (ViewGroup) ((ViewGroup) columnHeader).getChildAt(1);
      if (row != null && row.getChildCount() >= HEADER_CHILD_COUNT) {
        ((TextView) row.getChildAt(1)).setText(ctx.getString(R.string.col_next_run));
        ((TextView) row.getChildAt(2)).setText(ctx.getString(R.string.col_frequency));
        ((TextView) row.getChildAt(COL_SCHEDULE_INDEX))
            .setText(ctx.getString(R.string.col_schedule));
      }
    }
  }

  private static final class ScheduleViewHolder extends RecyclerView.ViewHolder {
    private final TextView nextRun;
    private final TextView frequency;
    private final TextView project;
    private final TextView title;
    private final View divider;
    private RecurringTask bound;

    ScheduleViewHolder(
        View itemView, Consumer<RecurringTask> onEdit, Consumer<RecurringTask> onDelete) {
      super(itemView);
      this.nextRun = itemView.findViewById(R.id.text_recurring_next_run);
      this.frequency = itemView.findViewById(R.id.text_recurring_frequency);
      this.project = itemView.findViewById(R.id.text_recurring_project);
      this.title = itemView.findViewById(R.id.text_recurring_title);
      this.divider = itemView.findViewById(R.id.view_row_divider);
      itemView.setOnClickListener(
          ignored -> {
            if (bound != null) {
              onEdit.accept(bound);
            }
          });
      itemView.setOnLongClickListener(
          ignored -> {
            if (bound != null) {
              onDelete.accept(bound);
            }
            return true;
          });
    }

    void bind(ScheduleRow row) {
      this.bound = row.schedule;
      nextRun.setText(UiFormatters.formatUsDate(row.schedule.nextRunDate()));
      frequency.setText(UiFormatters.formatFrequencyLabel(row.schedule));
      project.setText(row.projectName);
      title.setText(row.schedule.title());
      divider.setVisibility(row.isLast ? View.GONE : View.VISIBLE);
    }
  }
}
