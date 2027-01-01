/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui.dialogs;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.core.service.WaterfallValidator;
import com.gavel.checklist.desktop.theme.ThemeManager;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridBagLayout;
import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;

/** Modal dialog for managing categories, waterfall ordering/insertion/detach, and chain preview. */
public final class CategoriesDialog extends JDialog {

  private static final int PAD = 14;
  private static final int WIDTH = 820;
  private static final int HEIGHT = 540;
  private static final int LIST_WIDTH = 260;
  private static final int NAME_COLS = 20;
  private static final int PREVIEW_ROWS = 4;
  private static final int MAX_SORT_ORDER = 10_000;
  private static final int DEFAULT_NEW_ORDER = 10;

  private final ChecklistService service;
  private final Runnable onChanged;
  private final DefaultListModel<CategoryRow> model = new DefaultListModel<>();
  private final JList<CategoryRow> categoryList = new JList<>(model);
  private final JTextField nameField = new JTextField(NAME_COLS);
  private final JSpinner sortOrderSpinner =
      new JSpinner(new SpinnerNumberModel(DEFAULT_NEW_ORDER, 0, MAX_SORT_ORDER, 1));
  private final JComboBox<DialogSupport.ComboChoice> nextCombo = new JComboBox<>();
  private final JTextArea chainsArea = new JTextArea(PREVIEW_ROWS, NAME_COLS);

  /** Creates and displays the Categories &amp; Waterfall dialog. */
  public CategoriesDialog(Frame owner, ChecklistService service, Runnable onChanged) {
    super(owner, "Categories & Waterfall", true);
    this.service = service;
    this.onChanged = onChanged;
    buildUi();
    refreshAll();
    setSize(WIDTH, HEIGHT);
    setLocationRelativeTo(owner);
  }

  private void buildUi() {
    DialogSupport.bindEscapeToClose(this);
    DialogSupport.setPlaceholder(nameField, "Category name...");
    JPanel root = new JPanel(new BorderLayout(PAD, PAD));
    root.setBorder(BorderFactory.createEmptyBorder(PAD, PAD, PAD, PAD));

    categoryList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    categoryList.addListSelectionListener(ignored -> loadSelected());
    JScrollPane left = new JScrollPane(categoryList);
    left.setPreferredSize(new Dimension(LIST_WIDTH, HEIGHT));

    JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, buildEditorPanel());
    root.add(split, BorderLayout.CENTER);
    root.add(buildChainsPreviewPanel(), BorderLayout.SOUTH);
    setContentPane(root);
  }

  private JPanel buildEditorPanel() {
    JPanel panel = new JPanel(new BorderLayout(PAD, PAD));
    JPanel form = new JPanel(new GridBagLayout());
    int row = 0;
    DialogSupport.addFormRow(form, row++, "Name:", nameField);
    DialogSupport.addFormRow(form, row++, "Sort Order:", sortOrderSpinner);
    DialogSupport.addFormRow(form, row++, "Next Category:", nextCombo);
    panel.add(form, BorderLayout.NORTH);
    panel.add(buildWaterfallControls(), BorderLayout.CENTER);
    panel.add(buildCrudButtons(), BorderLayout.SOUTH);
    return panel;
  }

  private JPanel buildWaterfallControls() {
    JPanel box = new JPanel(new FlowLayout(FlowLayout.LEFT));
    box.setBorder(BorderFactory.createTitledBorder("Waterfall Actions"));
    box.add(btn("Insert Before", () -> insertRelative(true)));
    box.add(btn("Insert After", () -> insertRelative(false)));
    box.add(btn("Move Earlier", () -> runWaterfallOp(id -> service.moveCategoryEarlier(id))));
    box.add(btn("Move Later", () -> runWaterfallOp(id -> service.moveCategoryLater(id))));
    box.add(btn("Detach", () -> runWaterfallOp(id -> service.detachCategory(id))));
    return box;
  }

  private JPanel buildCrudButtons() {
    JPanel row = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    JButton addBtn = btn("Add New", this::createNewCategory);
    ThemeManager.stylePrimaryButton(addBtn);
    getRootPane().setDefaultButton(addBtn);
    row.add(addBtn);
    row.add(btn("Save Edit", this::updateSelectedCategory));
    row.add(btn("Delete", this::deleteSelectedCategory));
    row.add(btn("Close", this::dispose));
    return row;
  }

  private JScrollPane buildChainsPreviewPanel() {
    chainsArea.setEditable(false);
    JScrollPane scroll = new JScrollPane(chainsArea);
    scroll.setBorder(BorderFactory.createTitledBorder("Waterfall Progression Chains"));
    return scroll;
  }

  private void refreshAll(String selectCategoryId) {
    try {
      List<Category> categories = service.listCategories();
      model.clear();
      nextCombo.removeAllItems();
      nextCombo.addItem(new DialogSupport.ComboChoice(null, "None (Finish Task)"));
      int selectIdx = -1;
      for (Category category : categories) {
        model.addElement(new CategoryRow(category));
        nextCombo.addItem(new DialogSupport.ComboChoice(category.id(), category.name()));
        if (category.id().equals(selectCategoryId)) {
          selectIdx = model.size() - 1;
        }
      }
      renderChains(categories);
      if (selectIdx >= 0) {
        categoryList.setSelectedIndex(selectIdx);
      } else {
        nameField.setText("");
      }
    } catch (IOException ex) {
      DialogSupport.showError(this, "Failed to load categories", ex);
    }
  }

  private void refreshAll() {
    CategoryRow selected = categoryList.getSelectedValue();
    refreshAll(selected == null ? null : selected.category().id());
  }

  private void renderChains(List<Category> categories) {
    List<List<Category>> chains = WaterfallValidator.buildChains(categories);
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < chains.size(); i++) {
      String line = chains.get(i).stream().map(Category::name).collect(Collectors.joining(" -> "));
      sb.append("Chain ").append(i + 1).append(": ").append(line).append('\n');
    }
    chainsArea.setText(sb.toString());
  }

  private void loadSelected() {
    CategoryRow row = categoryList.getSelectedValue();
    if (row == null) {
      return;
    }
    Category category = row.category();
    nameField.setText(category.name());
    sortOrderSpinner.setValue(category.sortOrder());
    DialogSupport.selectChoice(nextCombo, category.nextCategoryId());
  }

  private void createNewCategory() {
    DialogSupport.ComboChoice next = (DialogSupport.ComboChoice) nextCombo.getSelectedItem();
    String nextId = next == null ? null : next.id();
    try {
      service.createCategory(nameField.getText(), (Integer) sortOrderSpinner.getValue(), nextId);
      nameField.setText("");
      sortOrderSpinner.setValue(DEFAULT_NEW_ORDER);
      if (nextCombo.getItemCount() > 0) {
        nextCombo.setSelectedIndex(0);
      }
      categoryList.clearSelection();
      onChanged.run();
      refreshAll(null);
    } catch (IllegalArgumentException | IOException ex) {
      DialogSupport.showError(this, "Cannot create category", ex);
    }
  }

  private void updateSelectedCategory() {
    CategoryRow selected = categoryList.getSelectedValue();
    if (selected == null) {
      DialogSupport.showError(
          this, "Select category", new IllegalArgumentException("Select a category to update"));
      return;
    }
    DialogSupport.ComboChoice next = (DialogSupport.ComboChoice) nextCombo.getSelectedItem();
    String nextId = next == null ? null : next.id();
    try {
      String id = selected.category().id();
      service.updateCategory(
          id, nameField.getText(), (Integer) sortOrderSpinner.getValue(), nextId);
      onChanged.run();
      refreshAll(id);
    } catch (IllegalArgumentException | IOException ex) {
      DialogSupport.showError(this, "Cannot update category", ex);
    }
  }

  private void insertRelative(boolean before) {
    CategoryRow anchor = categoryList.getSelectedValue();
    if (anchor == null) {
      DialogSupport.showError(
          this, "Select anchor", new IllegalArgumentException("Select a category anchor first"));
      return;
    }
    String newName =
        JOptionPane.showInputDialog(
            this,
            (before ? "Insert new category before '" : "Insert new category after '")
                + anchor.category().name()
                + "':");
    if (newName == null || newName.isBlank()) {
      return;
    }
    try {
      Category inserted =
          before
              ? service.insertCategoryBefore(anchor.category().id(), newName)
              : service.insertCategoryAfter(anchor.category().id(), newName);
      onChanged.run();
      refreshAll(inserted.id());
    } catch (IllegalArgumentException | IOException ex) {
      DialogSupport.showError(this, "Cannot insert category", ex);
    }
  }

  private void runWaterfallOp(CategoryOp op) {
    CategoryRow selected = categoryList.getSelectedValue();
    if (selected == null) {
      DialogSupport.showError(
          this, "Select category", new IllegalArgumentException("Select a category first"));
      return;
    }
    try {
      op.run(selected.category().id());
      onChanged.run();
      refreshAll();
    } catch (IllegalArgumentException | IOException ex) {
      DialogSupport.showError(this, "Waterfall update failed", ex);
    }
  }

  private void deleteSelectedCategory() {
    CategoryRow selected = categoryList.getSelectedValue();
    if (selected == null) {
      DialogSupport.showError(
          this, "Select category", new IllegalArgumentException("Select a category to delete"));
      return;
    }
    if (!DialogSupport.confirmDelete(this, "category '" + selected.category().name() + "'")) {
      return;
    }
    try {
      service.deleteCategory(selected.category().id());
      nameField.setText("");
      onChanged.run();
      refreshAll();
    } catch (IllegalStateException | IllegalArgumentException | IOException ex) {
      DialogSupport.showError(this, "Cannot delete category", ex);
    }
  }

  private static JButton btn(String label, Runnable action) {
    JButton button = new JButton(label);
    button.addActionListener(ignored -> action.run());
    return button;
  }

  @FunctionalInterface
  private interface CategoryOp {
    void run(String categoryId) throws IOException;
  }

  private record CategoryRow(Category category) {
    @Override
    public String toString() {
      return "[" + category.sortOrder() + "] " + category.name();
    }
  }
}
