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
import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** RecyclerView adapter rendering multi-line notes as rounded cards with scope pills. */
final class NotesCardAdapter extends RecyclerView.Adapter<NotesCardAdapter.NoteViewHolder> {

  private final Consumer<Note> onEdit;
  private final Consumer<Note> onDelete;
  private final List<Note> notes = new ArrayList<>();
  private Map<String, Project> projects = Map.of();
  private Map<String, Category> categories = Map.of();

  NotesCardAdapter(Consumer<Note> onEdit, Consumer<Note> onDelete) {
    this.onEdit = onEdit;
    this.onDelete = onDelete;
  }

  @SuppressLint("NotifyDataSetChanged")
  void submitData(
      List<Note> items, Map<String, Project> projectMap, Map<String, Category> categoryMap) {
    notes.clear();
    notes.addAll(items);
    this.projects = projectMap;
    this.categories = categoryMap;
    notifyDataSetChanged();
  }

  @NonNull
  @Override
  public NoteViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
    View view =
        LayoutInflater.from(parent.getContext()).inflate(R.layout.item_note_card, parent, false);
    return new NoteViewHolder(view, onEdit, onDelete);
  }

  @Override
  public void onBindViewHolder(@NonNull NoteViewHolder holder, int position) {
    holder.bind(notes.get(position), projects, categories);
  }

  @Override
  public int getItemCount() {
    return notes.size();
  }

  static final class NoteViewHolder extends RecyclerView.ViewHolder {
    private final TextView content;
    private final TextView projectPill;
    private final TextView categoryPill;
    private Note bound;

    NoteViewHolder(View itemView, Consumer<Note> onEdit, Consumer<Note> onDelete) {
      super(itemView);
      this.content = itemView.findViewById(R.id.text_note_content);
      this.projectPill = itemView.findViewById(R.id.text_note_project_pill);
      this.categoryPill = itemView.findViewById(R.id.text_note_category_pill);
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

    void bind(Note note, Map<String, Project> projects, Map<String, Category> categories) {
      this.bound = note;
      content.setText(note.content());
      if (note.projectId() == null) {
        projectPill.setText(R.string.label_standalone);
        categoryPill.setVisibility(View.GONE);
      } else {
        Project p = projects.get(note.projectId());
        projectPill.setText(p != null ? p.name() : "Unknown");
        if (note.categoryId() == null) {
          categoryPill.setVisibility(View.GONE);
        } else {
          Category c = categories.get(note.categoryId());
          categoryPill.setText(c != null ? c.name() : "Unknown");
          categoryPill.setVisibility(View.VISIBLE);
        }
      }
    }
  }
}
