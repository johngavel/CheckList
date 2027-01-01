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
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.storage.SeedData;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * RecyclerView adapter rendering project cards with [Shared] badge and Share/Leave/Delete actions.
 */
final class ProjectsCardAdapter extends RecyclerView.Adapter<ProjectsCardAdapter.ProjectHolder> {

  interface Callbacks {
    void onRename(Project project);

    void onShare(Project project);

    void onLeave(Project project);

    void onDelete(Project project);
  }

  private final Callbacks callbacks;
  private final List<Project> projects = new ArrayList<>();
  private boolean syncEnabled = true;

  ProjectsCardAdapter(Callbacks callbacks) {
    this.callbacks = callbacks;
  }

  void submitData(List<Project> items) {
    submitData(items, true);
  }

  @SuppressLint("NotifyDataSetChanged")
  void submitData(List<Project> items, boolean driveSyncEnabled) {
    projects.clear();
    projects.addAll(items);
    this.syncEnabled = driveSyncEnabled;
    notifyDataSetChanged();
  }

  @NonNull
  @Override
  public ProjectHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
    View view =
        LayoutInflater.from(parent.getContext()).inflate(R.layout.item_project_card, parent, false);
    return new ProjectHolder(view, callbacks);
  }

  @Override
  public void onBindViewHolder(@NonNull ProjectHolder holder, int position) {
    holder.bind(projects.get(position), syncEnabled);
  }

  @Override
  public int getItemCount() {
    return projects.size();
  }

  static final class ProjectHolder extends RecyclerView.ViewHolder {
    private final TextView name;
    private final TextView sharedBadge;
    private final Button shareBtn;
    private final Button leaveBtn;
    private final Button deleteBtn;
    private Project bound;

    ProjectHolder(View itemView, Callbacks callbacks) {
      super(itemView);
      this.name = itemView.findViewById(R.id.text_project_name);
      this.sharedBadge = itemView.findViewById(R.id.text_project_shared_badge);
      this.shareBtn = itemView.findViewById(R.id.button_project_share);
      this.leaveBtn = itemView.findViewById(R.id.button_project_leave);
      this.deleteBtn = itemView.findViewById(R.id.button_project_delete);
      itemView
          .findViewById(R.id.button_project_rename)
          .setOnClickListener(ignored -> run(callbacks::onRename));
      shareBtn.setOnClickListener(ignored -> run(callbacks::onShare));
      leaveBtn.setOnClickListener(ignored -> run(callbacks::onLeave));
      deleteBtn.setOnClickListener(ignored -> run(callbacks::onDelete));
    }

    private void run(Consumer<Project> action) {
      if (bound != null) {
        action.accept(bound);
      }
    }

    void bind(Project project, boolean syncEnabled) {
      this.bound = project;
      name.setText(project.name());
      boolean shared = project.isShared();
      boolean isDefault = SeedData.GENERAL_PROJECT_ID.equals(project.id());
      sharedBadge.setText(R.string.badge_shared);
      sharedBadge.setVisibility(shared ? View.VISIBLE : View.GONE);
      shareBtn.setVisibility(isDefault ? View.GONE : View.VISIBLE);
      shareBtn.setEnabled(syncEnabled);
      leaveBtn.setVisibility(shared ? View.VISIBLE : View.GONE);
      deleteBtn.setVisibility(shared ? View.GONE : View.VISIBLE);
    }
  }
}
