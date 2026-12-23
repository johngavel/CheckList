/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import com.gavel.checklist.R;
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** Robolectric unit tests for {@link ChecklistSectionAdapter} midnight refresh and card borders. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ChecklistSectionAdapterTest {

  private static final Instant T0 = Instant.parse("2026-12-23T10:00:00Z");

  @Test
  public void midnightRollover_updatesTodayDueBadge_andSupportsCollapseAndRowCallbacks() {
    Context ctx = RuntimeEnvironment.getApplication();
    ctx.setTheme(R.style.Theme_CascadeChecklist);
    AtomicBoolean toggled = new AtomicBoolean();
    AtomicBoolean completed = new AtomicBoolean();
    AtomicBoolean edited = new AtomicBoolean();
    AtomicBoolean deleted = new AtomicBoolean();
    ChecklistSectionAdapter adapter =
        new ChecklistSectionAdapter(
            new ChecklistSectionAdapter.RowCallbacks(
                c -> toggled.set(true),
                t -> completed.set(true),
                t -> edited.set(true),
                t -> deleted.set(true)));

    Category cat = new Category("c1", "High Priority", 1, null, T0, false);
    Project proj = new Project("p1", "General", null, T0, false);
    LocalDate day1 = LocalDate.of(2026, 12, 23);
    LocalDate day2 = day1.plusDays(1);
    Task first = new Task("t1", "Due Day 1", proj.id(), cat.id(), day1, T0, false);
    Task second = new Task("t2", "Undated", proj.id(), cat.id(), null, T0, false);

    adapter.submitData(
        List.of(first, second), List.of(cat), Map.of(proj.id(), proj), Set.of(), day1);
    assertEquals(3, adapter.getItemCount());

    FrameLayout parent = new FrameLayout(ctx);
    var headerHolder = adapter.onCreateViewHolder(parent, adapter.getItemViewType(0));
    adapter.onBindViewHolder(headerHolder, 0);
    assertEquals(
        View.VISIBLE,
        headerHolder.itemView.findViewById(R.id.container_column_header).getVisibility());
    headerHolder.itemView.performClick();
    assertTrue(toggled.get());

    var firstHolder = adapter.onCreateViewHolder(parent, adapter.getItemViewType(1));
    adapter.onBindViewHolder(firstHolder, 1);
    assertEquals(
        "Today", ((TextView) firstHolder.itemView.findViewById(R.id.text_task_due)).getText());
    assertEquals(
        View.VISIBLE, firstHolder.itemView.findViewById(R.id.view_row_divider).getVisibility());
    firstHolder.itemView.findViewById(R.id.button_complete_task).performClick();
    firstHolder.itemView.performClick();
    firstHolder.itemView.performLongClick();
    assertTrue(completed.get());
    assertTrue(edited.get());
    assertTrue(deleted.get());

    var lastHolder = adapter.onCreateViewHolder(parent, adapter.getItemViewType(2));
    adapter.onBindViewHolder(lastHolder, 2);
    assertEquals(
        View.GONE, lastHolder.itemView.findViewById(R.id.view_row_divider).getVisibility());

    adapter.submitData(
        List.of(first, second), List.of(cat), Map.of(proj.id(), proj), Set.of(), day2);
    adapter.onBindViewHolder(firstHolder, 1);
    assertEquals(
        "12/23/2026", ((TextView) firstHolder.itemView.findViewById(R.id.text_task_due)).getText());

    adapter.submitData(
        List.of(first, second), List.of(cat), Map.of(proj.id(), proj), Set.of("c1"), day2);
    assertEquals(1, adapter.getItemCount());
    adapter.onBindViewHolder(headerHolder, 0);
    assertEquals(
        View.GONE,
        headerHolder.itemView.findViewById(R.id.container_column_header).getVisibility());

    Task orphan1 = new Task("t-orphan-1", "Orphan 1", proj.id(), "deleted-cat-1", day1, T0, false);
    Task orphan2 = new Task("t-orphan-2", "Orphan 2", proj.id(), "deleted-cat-2", day1, T0, false);
    adapter.submitData(
        List.of(first, orphan1, orphan2), List.of(cat), Map.of(proj.id(), proj), Set.of(), day1);
    assertEquals(5, adapter.getItemCount());
    adapter.onBindViewHolder(headerHolder, 2);
    assertEquals(
        "Uncategorized",
        ((TextView) headerHolder.itemView.findViewById(R.id.text_category_title)).getText());
    assertEquals(
        "2 tasks",
        ((TextView) headerHolder.itemView.findViewById(R.id.text_category_count)).getText());
  }
}
