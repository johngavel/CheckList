/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;
import com.gavel.checklist.R;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** Multi-type {@link RecyclerView.Adapter} rendering collapsible Category cards and task rows. */
public final class ChecklistSectionAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

  private static final int TYPE_HEADER = 0;
  private static final int TYPE_TASK = 1;
  private static final float PILL_RADIUS_DP = 10f;

  /** Interaction callbacks wired by {@link com.gavel.checklist.android.MainActivity}. */
  public record RowCallbacks(
      Consumer<Category> onToggleCollapse,
      Consumer<Task> onCompleteTask,
      Consumer<Task> onEditTask,
      Consumer<Task> onDeleteTask) {}

  private sealed interface RowItem permits HeaderItem, TaskItem {}

  private record HeaderItem(Category category, int count, boolean collapsed) implements RowItem {}

  private record TaskItem(
      Task task, String projectName, LocalDate renderDate, boolean lastInSection)
      implements RowItem {}

  private final RowCallbacks callbacks;
  private final List<RowItem> items = new ArrayList<>();

  public ChecklistSectionAdapter(RowCallbacks callbacks) {
    this.callbacks = callbacks;
  }

  public void submitData(
      List<Task> tasks,
      List<Category> categories,
      Map<String, Project> projectsById,
      Set<String> collapsedCategoryIds) {
    submitData(tasks, categories, projectsById, collapsedCategoryIds, LocalDate.now());
  }

  void submitData(
      List<Task> tasks,
      List<Category> categories,
      Map<String, Project> projectsById,
      Set<String> collapsedCategoryIds,
      LocalDate renderDate) {
    RenderContext ctx = new RenderContext(projectsById, collapsedCategoryIds, renderDate);
    List<RowItem> next = buildRowItems(tasks, categories, ctx);
    List<RowItem> previous = new ArrayList<>(items);
    DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new RowDiffCallback(previous, next));
    items.clear();
    items.addAll(next);
    diff.dispatchUpdatesTo(this);
  }

  private static List<RowItem> buildRowItems(
      List<Task> tasks, List<Category> categories, RenderContext ctx) {
    List<RowItem> next = new ArrayList<>();
    Map<String, List<Task>> grouped = UiFormatters.groupTasksByCategory(tasks, categories);
    Set<String> seenCategoryIds = new HashSet<>();
    for (Category category : categories) {
      seenCategoryIds.add(category.id());
      appendCategoryGroup(next, category, grouped.getOrDefault(category.id(), List.of()), ctx);
    }
    List<Task> orphanTasks = collectOrphanTasks(grouped, seenCategoryIds);
    if (!orphanTasks.isEmpty()) {
      Category orphanCat =
          new Category(
              "__uncategorized__", "Uncategorized", Integer.MAX_VALUE, null, Instant.EPOCH, false);
      appendCategoryGroup(next, orphanCat, orphanTasks, ctx);
    }
    return next;
  }

  private static List<Task> collectOrphanTasks(
      Map<String, List<Task>> grouped, Set<String> seenCategoryIds) {
    List<Task> orphanTasks = new ArrayList<>();
    for (Map.Entry<String, List<Task>> entry : grouped.entrySet()) {
      if (!seenCategoryIds.contains(entry.getKey())) {
        orphanTasks.addAll(entry.getValue());
      }
    }
    return orphanTasks;
  }

  private static void appendCategoryGroup(
      List<RowItem> out, Category category, List<Task> catTasks, RenderContext ctx) {
    if (catTasks.isEmpty()) {
      return;
    }
    boolean collapsed = ctx.collapsedCategoryIds().contains(category.id());
    out.add(new HeaderItem(category, catTasks.size(), collapsed));
    if (!collapsed) {
      for (int i = 0; i < catTasks.size(); i++) {
        Task task = catTasks.get(i);
        Project proj = ctx.projectsById().get(task.projectId());
        String projectName = proj == null ? "Unknown" : proj.name();
        out.add(new TaskItem(task, projectName, ctx.renderDate(), i == catTasks.size() - 1));
      }
    }
  }

  private record RenderContext(
      Map<String, Project> projectsById, Set<String> collapsedCategoryIds, LocalDate renderDate) {}

  private static final class RowDiffCallback extends DiffUtil.Callback {
    private final List<RowItem> previous;
    private final List<RowItem> next;

    RowDiffCallback(List<RowItem> previous, List<RowItem> next) {
      this.previous = previous;
      this.next = next;
    }

    @Override
    public int getOldListSize() {
      return previous.size();
    }

    @Override
    public int getNewListSize() {
      return next.size();
    }

    @Override
    public boolean areItemsTheSame(int oldPos, int newPos) {
      RowItem o = previous.get(oldPos);
      RowItem n = next.get(newPos);
      if (o instanceof HeaderItem oh && n instanceof HeaderItem nh) {
        return oh.category().id().equals(nh.category().id());
      }
      if (o instanceof TaskItem oldTask && n instanceof TaskItem newTask) {
        return oldTask.task().id().equals(newTask.task().id());
      }
      return false;
    }

    @Override
    public boolean areContentsTheSame(int oldPos, int newPos) {
      return previous.get(oldPos).equals(next.get(newPos));
    }
  }

  @Override
  public int getItemViewType(int position) {
    return items.get(position) instanceof HeaderItem ? TYPE_HEADER : TYPE_TASK;
  }

  @NonNull
  @Override
  public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
    LayoutInflater inflater = LayoutInflater.from(parent.getContext());
    if (viewType == TYPE_HEADER) {
      return new HeaderHolder(inflater.inflate(R.layout.item_category_header, parent, false));
    }
    return new TaskHolder(inflater.inflate(R.layout.item_task_row, parent, false));
  }

  @Override
  public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
    RowItem item = items.get(position);
    if (item instanceof HeaderItem header && holder instanceof HeaderHolder hh) {
      hh.bind(header, callbacks);
    } else if (item instanceof TaskItem taskItem && holder instanceof TaskHolder th) {
      th.bind(taskItem, callbacks);
    }
  }

  @Override
  public int getItemCount() {
    return items.size();
  }

  private static final class HeaderHolder extends RecyclerView.ViewHolder {
    private final ImageView chevronView;
    private final TextView titleView;
    private final TextView countView;
    private final View columnHeaderView;

    HeaderHolder(@NonNull View itemView) {
      super(itemView);
      this.chevronView = itemView.findViewById(R.id.image_category_chevron);
      this.titleView = itemView.findViewById(R.id.text_category_title);
      this.countView = itemView.findViewById(R.id.text_category_count);
      this.columnHeaderView = itemView.findViewById(R.id.container_column_header);
    }

    void bind(HeaderItem item, RowCallbacks callbacks) {
      itemView.setBackgroundResource(
          item.collapsed() ? R.drawable.bg_card : R.drawable.bg_card_top);
      chevronView.setImageResource(
          item.collapsed() ? R.drawable.ic_chevron_right : R.drawable.ic_chevron_down);
      titleView.setText(item.category().name());
      int count = item.count();
      countView.setText(
          itemView.getResources().getQuantityString(R.plurals.task_count, count, count));
      columnHeaderView.setVisibility(item.collapsed() ? View.GONE : View.VISIBLE);
      itemView.setOnClickListener(ignored -> callbacks.onToggleCollapse().accept(item.category()));
    }
  }

  private static final class TaskHolder extends RecyclerView.ViewHolder {
    private final ImageButton completeButton;
    private final TextView titleView;
    private final TextView dueView;
    private final TextView projectView;
    private final View dividerView;
    private final boolean compactMeta;

    TaskHolder(@NonNull View itemView) {
      super(itemView);
      this.completeButton = itemView.findViewById(R.id.button_complete_task);
      this.titleView = itemView.findViewById(R.id.text_task_title);
      this.dueView = itemView.findViewById(R.id.text_task_due);
      this.projectView = itemView.findViewById(R.id.text_task_project);
      this.dividerView = itemView.findViewById(R.id.view_row_divider);
      this.compactMeta = itemView.findViewById(R.id.container_task_meta) != null;
    }

    void bind(TaskItem item, RowCallbacks callbacks) {
      Task task = item.task();
      itemView.setBackgroundResource(
          item.lastInSection() ? R.drawable.bg_card_bottom : R.drawable.bg_card_middle);
      if (dividerView != null) {
        dividerView.setVisibility(item.lastInSection() ? View.GONE : View.VISIBLE);
      }
      titleView.setText(task.title());
      projectView.setText(item.projectName());
      bindDueBadge(dueView, task.dueDate(), item.renderDate(), compactMeta);
      completeButton.setOnClickListener(ignored -> callbacks.onCompleteTask().accept(task));
      itemView.setOnClickListener(ignored -> callbacks.onEditTask().accept(task));
      itemView.setOnLongClickListener(
          ignored -> {
            callbacks.onDeleteTask().accept(task);
            return true;
          });
    }

    private static void bindDueBadge(
        TextView view, LocalDate dueDate, LocalDate today, boolean compactMeta) {
      Context ctx = view.getContext();
      UiFormatters.DueUrgency urgency = UiFormatters.urgencyFor(dueDate, today);
      if (urgency == UiFormatters.DueUrgency.NONE) {
        if (compactMeta) {
          view.setVisibility(View.GONE);
          return;
        }
        view.setVisibility(View.VISIBLE);
        view.setText("—");
        view.setBackground(null);
        view.setTextColor(ContextCompat.getColor(ctx, R.color.text_muted));
      } else if (urgency == UiFormatters.DueUrgency.OVERDUE_OR_TODAY) {
        view.setVisibility(View.VISIBLE);
        view.setText(dueDate.equals(today) ? "Today" : UiFormatters.formatUsDate(dueDate));
        applyBadgeStyle(
            view,
            ContextCompat.getColor(ctx, R.color.overdue_bg),
            ContextCompat.getColor(ctx, R.color.overdue_fg));
      } else if (urgency == UiFormatters.DueUrgency.DUE_SOON) {
        view.setVisibility(View.VISIBLE);
        view.setText(UiFormatters.formatUsDate(dueDate));
        applyBadgeStyle(
            view,
            ContextCompat.getColor(ctx, R.color.soon_bg),
            ContextCompat.getColor(ctx, R.color.soon_fg));
      } else {
        view.setVisibility(View.VISIBLE);
        view.setText(UiFormatters.formatUsDate(dueDate));
        view.setBackground(null);
        view.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary));
      }
    }

    private static void applyBadgeStyle(TextView view, int bgColor, int fgColor) {
      GradientDrawable bg = new GradientDrawable();
      bg.setColor(bgColor);
      bg.setCornerRadius(PILL_RADIUS_DP * view.getResources().getDisplayMetrics().density);
      view.setBackground(bg);
      view.setTextColor(fgColor);
    }
  }
}
