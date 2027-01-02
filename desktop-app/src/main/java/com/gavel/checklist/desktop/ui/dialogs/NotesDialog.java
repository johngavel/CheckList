/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui.dialogs;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.desktop.theme.ThemeManager;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridBagLayout;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Modal dialog for viewing and editing stand-alone, project-linked, or project+category notes. */
public final class NotesDialog extends JDialog {

  private static final String FILTER_ALL = "__ALL__";
  private static final int PAD = 14;
  private static final int WIDTH = 780;
  private static final int HEIGHT = 480;
  private static final int LIST_WIDTH = 280;
  private static final int TEXT_ROWS = 8;
  private static final int TEXT_COLS = 30;

  private final ChecklistService service;
  private final Runnable onChanged;

  private final JComboBox<DialogSupport.ComboChoice> filterProject = new JComboBox<>();
  private final JComboBox<DialogSupport.ComboChoice> filterCategory = new JComboBox<>();
  private final DefaultListModel<NoteRow> listModel = new DefaultListModel<>();
  private final JList<NoteRow> noteList = new JList<>(listModel);
  private final JTextArea contentArea = new JTextArea(TEXT_ROWS, TEXT_COLS);
  private final JLabel counterLabel = new JLabel("0 / " + ChecklistConstants.MAX_NOTE_LENGTH);
  private final JComboBox<DialogSupport.ComboChoice> editProject = new JComboBox<>();
  private final JComboBox<DialogSupport.ComboChoice> editCategory = new JComboBox<>();
  private boolean initializing;

  /** Creates and displays the Notes manager dialog. */
  public NotesDialog(Frame owner, ChecklistService service, Runnable onChanged) {
    super(owner, "Notes", true);
    this.service = service;
    this.onChanged = onChanged;
    buildUi();
    loadAll();
    setSize(WIDTH, HEIGHT);
    setLocationRelativeTo(owner);
  }

  private void buildUi() {
    DialogSupport.bindEscapeToClose(this);
    JPanel root = new JPanel(new BorderLayout(PAD, PAD));
    root.setBorder(BorderFactory.createEmptyBorder(PAD, PAD, PAD, PAD));
    root.add(buildFilterPanel(), BorderLayout.NORTH);

    noteList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    noteList.addListSelectionListener(ignored -> populateEditorFromSelection());
    JScrollPane listScroll = new JScrollPane(noteList);
    listScroll.setPreferredSize(new Dimension(LIST_WIDTH, HEIGHT));

    JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, listScroll, buildEditorPanel());
    root.add(split, BorderLayout.CENTER);
    setContentPane(root);
  }

  private JPanel buildFilterPanel() {
    JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT));
    bar.add(new JLabel("Filter Project:"));
    filterProject.addActionListener(ignored -> onFilterChanged());
    bar.add(filterProject);
    bar.add(new JLabel("Category:"));
    filterCategory.addActionListener(ignored -> onFilterChanged());
    bar.add(filterCategory);
    return bar;
  }

  private void onFilterChanged() {
    if (!initializing) {
      reloadNotesList();
    }
  }

  private JPanel buildEditorPanel() {
    JPanel panel = new JPanel(new BorderLayout(PAD, PAD));
    contentArea.setLineWrap(true);
    contentArea.setWrapStyleWord(true);
    contentArea
        .getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(DocumentEvent e) {
                updateCounter();
              }

              @Override
              public void removeUpdate(DocumentEvent e) {
                updateCounter();
              }

              @Override
              public void changedUpdate(DocumentEvent e) {
                updateCounter();
              }
            });

    JPanel meta = new JPanel(new GridBagLayout());
    editProject.addActionListener(ignored -> syncCategoryEnablement());
    DialogSupport.addFormRow(meta, 0, "Project:", editProject);
    DialogSupport.addFormRow(meta, 1, "Category:", editCategory);
    DialogSupport.addFormRow(meta, 2, "Characters:", counterLabel);

    panel.add(meta, BorderLayout.NORTH);
    panel.add(new JScrollPane(contentArea), BorderLayout.CENTER);
    panel.add(buildActionButtons(), BorderLayout.SOUTH);
    return panel;
  }

  private JPanel buildActionButtons() {
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    JButton addNewBtn = new JButton("Add New");
    ThemeManager.stylePrimaryButton(addNewBtn);
    getRootPane().setDefaultButton(addNewBtn);
    addNewBtn.addActionListener(ignored -> saveNote(false));
    JButton updateBtn = new JButton("Save Selected");
    updateBtn.addActionListener(ignored -> saveNote(true));
    JButton deleteBtn = new JButton("Delete");
    deleteBtn.addActionListener(ignored -> deleteSelectedNote());
    JButton closeBtn = new JButton("Close");
    closeBtn.addActionListener(ignored -> dispose());
    buttons.add(addNewBtn);
    buttons.add(updateBtn);
    buttons.add(deleteBtn);
    buttons.add(closeBtn);
    return buttons;
  }

  private void loadAll() {
    try {
      List<Project> projects = service.listProjects();
      List<Category> categories = service.listCategories();
      populateCombos(projects, categories);
      reloadNotesList();
    } catch (IOException ex) {
      DialogSupport.showError(this, "Failed to load notes metadata", ex);
    }
  }

  private void populateCombos(List<Project> projects, List<Category> categories) {
    initializing = true;
    try {
      filterProject.removeAllItems();
      filterProject.addItem(new DialogSupport.ComboChoice(FILTER_ALL, "All"));
      filterProject.addItem(new DialogSupport.ComboChoice(null, "Stand-alone (None)"));
      editProject.removeAllItems();
      editProject.addItem(new DialogSupport.ComboChoice(null, "None (Stand-alone)"));
      for (Project project : projects) {
        filterProject.addItem(new DialogSupport.ComboChoice(project.id(), project.name()));
        editProject.addItem(new DialogSupport.ComboChoice(project.id(), project.name()));
      }

      filterCategory.removeAllItems();
      filterCategory.addItem(new DialogSupport.ComboChoice(FILTER_ALL, "All"));
      filterCategory.addItem(new DialogSupport.ComboChoice(null, "None"));
      editCategory.removeAllItems();
      editCategory.addItem(new DialogSupport.ComboChoice(null, "None"));
      for (Category category : categories) {
        filterCategory.addItem(new DialogSupport.ComboChoice(category.id(), category.name()));
        editCategory.addItem(new DialogSupport.ComboChoice(category.id(), category.name()));
      }
      syncCategoryEnablement();
    } finally {
      initializing = false;
    }
  }

  private void reloadNotesList(String selectNoteId) {
    listModel.clear();
    int selectIdx = -1;
    try {
      Map<String, String> projectNames = new HashMap<>();
      for (Project project : service.listProjects()) {
        projectNames.put(project.id(), project.name());
      }
      Map<String, String> categoryNames = new HashMap<>();
      for (Category category : service.listCategories()) {
        categoryNames.put(category.id(), category.name());
      }
      DialogSupport.ComboChoice pf = (DialogSupport.ComboChoice) filterProject.getSelectedItem();
      DialogSupport.ComboChoice cf = (DialogSupport.ComboChoice) filterCategory.getSelectedItem();
      for (Note note : service.listNotes()) {
        if (!matchesFilter(note, pf, cf)) {
          continue;
        }
        String scope = formatScope(note, projectNames, categoryNames);
        listModel.addElement(new NoteRow(note, scope));
        if (note.id().equals(selectNoteId)) {
          selectIdx = listModel.size() - 1;
        }
      }
      if (selectIdx >= 0) {
        noteList.setSelectedIndex(selectIdx);
      }
    } catch (IOException ex) {
      DialogSupport.showError(this, "Failed to load notes", ex);
    }
  }

  private void reloadNotesList() {
    reloadNotesList(null);
  }

  private static boolean matchesFilter(
      Note note, DialogSupport.ComboChoice pf, DialogSupport.ComboChoice cf) {
    if (pf != null && !FILTER_ALL.equals(pf.id()) && !Objects.equals(pf.id(), note.projectId())) {
      return false;
    }
    return cf == null || FILTER_ALL.equals(cf.id()) || Objects.equals(cf.id(), note.categoryId());
  }

  private static String formatScope(
      Note note, Map<String, String> projects, Map<String, String> categories) {
    String proj =
        note.projectId() == null
            ? "Stand-alone"
            : projects.getOrDefault(note.projectId(), "Project");
    String cat =
        note.categoryId() == null
            ? ""
            : " / " + categories.getOrDefault(note.categoryId(), "Category");
    String preview = note.content().replace('\n', ' ');
    return "[" + proj + cat + "] " + preview;
  }

  private void populateEditorFromSelection() {
    NoteRow row = noteList.getSelectedValue();
    if (row == null) {
      return;
    }
    Note note = row.note();
    contentArea.setText(note.content());
    DialogSupport.selectChoice(editProject, note.projectId());
    DialogSupport.selectChoice(editCategory, note.categoryId());
    updateCounter();
  }

  private void syncCategoryEnablement() {
    DialogSupport.ComboChoice proj = (DialogSupport.ComboChoice) editProject.getSelectedItem();
    boolean hasProject = proj != null && proj.id() != null;
    if (!hasProject) {
      DialogSupport.selectChoice(editCategory, null);
    }
    editCategory.setEnabled(hasProject);
  }

  private void updateCounter() {
    counterLabel.setText(
        contentArea.getText().length() + " / " + ChecklistConstants.MAX_NOTE_LENGTH);
  }

  private void saveNote(boolean updateExisting) {
    DialogSupport.ComboChoice proj = (DialogSupport.ComboChoice) editProject.getSelectedItem();
    DialogSupport.ComboChoice cat = (DialogSupport.ComboChoice) editCategory.getSelectedItem();
    String projId = proj == null ? null : proj.id();
    String catId = projId == null || cat == null ? null : cat.id();
    try {
      String selectedId = null;
      if (updateExisting) {
        NoteRow selected = noteList.getSelectedValue();
        if (selected == null) {
          throw new IllegalArgumentException("Select a note to update");
        }
        selectedId = selected.note().id();
        service.updateNote(selectedId, contentArea.getText(), projId, catId);
      } else {
        service.createNote(contentArea.getText(), projId, catId);
        resetEditor();
      }
      onChanged.run();
      reloadNotesList(selectedId);
    } catch (IllegalArgumentException | IOException ex) {
      DialogSupport.showError(this, "Cannot save note", ex);
    }
  }

  private void deleteSelectedNote() {
    NoteRow selected = noteList.getSelectedValue();
    if (selected == null || !DialogSupport.confirmDelete(this, "the selected note")) {
      return;
    }
    try {
      service.deleteNote(selected.note().id());
      resetEditor();
      onChanged.run();
      reloadNotesList(null);
    } catch (IllegalArgumentException | IOException ex) {
      DialogSupport.showError(this, "Cannot delete note", ex);
      resetEditor();
      onChanged.run();
      reloadNotesList(null);
    }
  }

  private void resetEditor() {
    contentArea.setText("");
    DialogSupport.selectChoice(editProject, null);
    syncCategoryEnablement();
    updateCounter();
  }

  private record NoteRow(Note note, String display) {
    @Override
    public String toString() {
      return display;
    }
  }
}
