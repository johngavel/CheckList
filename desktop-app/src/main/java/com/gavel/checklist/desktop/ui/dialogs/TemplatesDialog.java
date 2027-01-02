/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui.dialogs;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.desktop.theme.ThemeManager;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridBagLayout;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;

/** Modal dialog for creating, editing, deleting, and applying reusable task templates. */
public final class TemplatesDialog extends JDialog {

  private static final int PAD = 14;
  private static final int SMALL_GAP = 4;
  private static final int WIDTH = 840;
  private static final int HEIGHT = 520;
  private static final int LIST_WIDTH = 240;
  private static final int NAME_COLS = 22;
  private static final int OFFSET_COLS = 6;

  private final ChecklistService service;
  private final Runnable onChanged;

  private final DefaultListModel<TemplateRow> templateModel = new DefaultListModel<>();
  private final JList<TemplateRow> templateList = new JList<>(templateModel);
  private final DefaultListModel<ItemRow> itemModel = new DefaultListModel<>();
  private final JList<ItemRow> itemList = new JList<>(itemModel);

  private final JTextField nameField = new JTextField(NAME_COLS);
  private final JComboBox<DialogSupport.ComboChoice> overrideProjectCombo = new JComboBox<>();
  private final JTextField itemTitleField = new JTextField(NAME_COLS);
  private final JComboBox<DialogSupport.ComboChoice> itemProjectCombo = new JComboBox<>();
  private final JComboBox<DialogSupport.ComboChoice> itemCategoryCombo = new JComboBox<>();
  private final JTextField dueOffsetField = new JTextField(OFFSET_COLS);
  private final JButton updateItemBtn = new JButton("Update Item");
  private final JButton removeItemBtn = new JButton("Remove Item");
  private final JButton moveItemUpBtn = new JButton("Move Up");
  private final JButton moveItemDownBtn = new JButton("Move Down");

  /** Creates and displays the Templates dialog. */
  public TemplatesDialog(Frame owner, ChecklistService service, Runnable onChanged) {
    super(owner, "Task Templates", true);
    this.service = service;
    this.onChanged = onChanged;
    buildUi();
    loadData();
    setSize(WIDTH, HEIGHT);
    setLocationRelativeTo(owner);
  }

  private void buildUi() {
    DialogSupport.bindEscapeToClose(this);
    DialogSupport.setPlaceholder(nameField, "Template name...");
    DialogSupport.setPlaceholder(itemTitleField, "Task item title...");
    DialogSupport.setPlaceholder(dueOffsetField, "+days");
    JPanel root = new JPanel(new BorderLayout(PAD, PAD));
    root.setBorder(BorderFactory.createEmptyBorder(PAD, PAD, PAD, PAD));
    JSplitPane split =
        new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, buildLeftPanel(), buildRightPanel());
    root.add(split, BorderLayout.CENTER);
    setContentPane(root);
  }

  private JPanel buildLeftPanel() {
    JPanel left = new JPanel(new BorderLayout(PAD, PAD));
    left.setPreferredSize(new Dimension(LIST_WIDTH, HEIGHT));
    templateList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    templateList.addListSelectionListener(ignored -> loadSelectedTemplate());
    left.add(new JScrollPane(templateList), BorderLayout.CENTER);

    JPanel applyPanel = new JPanel(new BorderLayout(SMALL_GAP, SMALL_GAP));
    applyPanel.setBorder(BorderFactory.createTitledBorder("Apply Template"));
    applyPanel.add(overrideProjectCombo, BorderLayout.CENTER);
    JButton applyBtn = btn("Apply", this::applySelectedTemplate);
    JButton delBtn = btn("Delete Template", this::deleteSelectedTemplate);
    JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    btns.add(delBtn);
    btns.add(applyBtn);
    applyPanel.add(btns, BorderLayout.SOUTH);
    left.add(applyPanel, BorderLayout.SOUTH);
    return left;
  }

  private JPanel buildRightPanel() {
    JPanel right = new JPanel(new BorderLayout(PAD, PAD));
    JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
    top.add(new JLabel("Template Name:"));
    top.add(nameField);
    right.add(top, BorderLayout.NORTH);

    itemList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    itemList.addListSelectionListener(ignored -> loadSelectedItemIntoEditor());
    right.add(new JScrollPane(itemList), BorderLayout.CENTER);

    JPanel bottom = new JPanel(new BorderLayout(SMALL_GAP, SMALL_GAP));
    bottom.add(buildItemEditor(), BorderLayout.CENTER);
    bottom.add(buildSaveButtons(), BorderLayout.SOUTH);
    right.add(bottom, BorderLayout.SOUTH);
    return right;
  }

  private JPanel buildItemEditor() {
    JPanel form = new JPanel(new GridBagLayout());
    form.setBorder(BorderFactory.createTitledBorder("Template Item"));
    int row = 0;
    DialogSupport.addFormRow(form, row++, "Title:", itemTitleField);
    DialogSupport.addFormRow(form, row++, "Project:", itemProjectCombo);
    DialogSupport.addFormRow(form, row++, "Category:", itemCategoryCombo);
    DialogSupport.addFormRow(form, row++, "Due Offset (days):", dueOffsetField);
    JPanel itemBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    JButton addItemBtn = btn("Add Item", () -> saveItem(false));
    moveItemUpBtn.addActionListener(ignored -> moveSelectedItem(-1));
    moveItemDownBtn.addActionListener(ignored -> moveSelectedItem(1));
    updateItemBtn.addActionListener(ignored -> saveItem(true));
    removeItemBtn.addActionListener(ignored -> removeSelectedItem());
    for (JButton actionBtn :
        List.of(moveItemUpBtn, moveItemDownBtn, removeItemBtn, updateItemBtn)) {
      actionBtn.setEnabled(false);
      itemBtns.add(actionBtn);
    }
    itemBtns.add(addItemBtn);
    DialogSupport.addFormRow(form, row++, "", itemBtns);
    return form;
  }

  private JPanel buildSaveButtons() {
    JPanel panel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    JButton createBtn = btn("Save as New", () -> saveTemplate(false));
    ThemeManager.stylePrimaryButton(createBtn);
    getRootPane().setDefaultButton(createBtn);
    panel.add(btn("New / Clear", this::resetTemplateEditor));
    panel.add(createBtn);
    panel.add(btn("Update Selected", () -> saveTemplate(true)));
    panel.add(btn("Close", this::dispose));
    return panel;
  }

  private static JButton btn(String label, Runnable action) {
    JButton button = new JButton(label);
    button.addActionListener(ignored -> action.run());
    return button;
  }

  private void resetTemplateEditor() {
    templateList.clearSelection();
    nameField.setText("");
    itemModel.clear();
    itemList.clearSelection();
    clearItemEditor();
  }

  private void loadData() {
    try {
      overrideProjectCombo.removeAllItems();
      overrideProjectCombo.addItem(new DialogSupport.ComboChoice(null, "Keep Template Defaults"));
      itemProjectCombo.removeAllItems();
      for (Project project : service.listProjects()) {
        DialogSupport.ComboChoice choice =
            new DialogSupport.ComboChoice(project.id(), project.name());
        overrideProjectCombo.addItem(choice);
        itemProjectCombo.addItem(choice);
      }
      itemCategoryCombo.removeAllItems();
      for (Category category : service.listCategories()) {
        itemCategoryCombo.addItem(new DialogSupport.ComboChoice(category.id(), category.name()));
      }
      refreshTemplateList(null);
    } catch (IOException ex) {
      DialogSupport.showError(this, "Failed to load template options", ex);
    }
  }

  private void refreshTemplateList(String selectTemplateId) throws IOException {
    templateModel.clear();
    int selectedIdx = -1;
    for (TaskTemplate template : service.listTemplates()) {
      TemplateRow row = new TemplateRow(template);
      templateModel.addElement(row);
      if (template.id().equals(selectTemplateId)) {
        selectedIdx = templateModel.size() - 1;
      }
    }
    if (selectedIdx >= 0) {
      templateList.setSelectedIndex(selectedIdx);
    } else {
      nameField.setText("");
      itemModel.clear();
      clearItemEditor();
    }
  }

  private void loadSelectedTemplate() {
    TemplateRow selected = templateList.getSelectedValue();
    itemModel.clear();
    clearItemEditor();
    if (selected == null) {
      return;
    }
    nameField.setText(selected.template().name());
    for (TemplateItem item : selected.template().items()) {
      itemModel.addElement(new ItemRow(item));
    }
  }

  private void loadSelectedItemIntoEditor() {
    int idx = itemList.getSelectedIndex();
    boolean hasSelection = idx >= 0;
    updateItemBtn.setEnabled(hasSelection);
    removeItemBtn.setEnabled(hasSelection);
    moveItemUpBtn.setEnabled(idx > 0);
    moveItemDownBtn.setEnabled(hasSelection && idx + 1 < itemModel.size());
    if (!hasSelection) {
      return;
    }
    TemplateItem item = itemModel.get(idx).item();
    itemTitleField.setText(item.title());
    DialogSupport.selectChoice(itemProjectCombo, item.projectId());
    DialogSupport.selectChoice(itemCategoryCombo, item.categoryId());
    dueOffsetField.setText(
        item.dueOffsetDays() == null ? "" : Integer.toString(item.dueOffsetDays()));
  }

  private void saveItem(boolean updateExisting) {
    int idx = itemList.getSelectedIndex();
    if (updateExisting && idx < 0) {
      return;
    }
    TemplateItem item = buildItemFromEditor();
    if (item == null) {
      return;
    }
    if (updateExisting) {
      itemModel.set(idx, new ItemRow(item));
      itemList.clearSelection();
    } else {
      itemModel.addElement(new ItemRow(item));
    }
    clearItemEditor();
  }

  private TemplateItem buildItemFromEditor() {
    DialogSupport.ComboChoice proj = (DialogSupport.ComboChoice) itemProjectCombo.getSelectedItem();
    DialogSupport.ComboChoice cat = (DialogSupport.ComboChoice) itemCategoryCombo.getSelectedItem();
    if (proj == null || cat == null) {
      return null;
    }
    try {
      String rawOffset = dueOffsetField.getText().trim();
      Integer offset = rawOffset.isEmpty() ? null : Integer.parseInt(rawOffset);
      return new TemplateItem(itemTitleField.getText(), proj.id(), cat.id(), offset);
    } catch (IllegalArgumentException ex) {
      DialogSupport.showError(this, "Invalid template item", ex);
      return null;
    }
  }

  private void clearItemEditor() {
    itemTitleField.setText("");
    dueOffsetField.setText("");
    updateItemBtn.setEnabled(false);
    removeItemBtn.setEnabled(false);
    moveItemUpBtn.setEnabled(false);
    moveItemDownBtn.setEnabled(false);
  }

  private void moveSelectedItem(int delta) {
    int idx = itemList.getSelectedIndex();
    int targetIdx = idx + delta;
    if (idx < 0 || targetIdx < 0 || targetIdx >= itemModel.size()) {
      return;
    }
    ItemRow moved = itemModel.remove(idx);
    itemModel.add(targetIdx, moved);
    itemList.setSelectedIndex(targetIdx);
  }

  private void removeSelectedItem() {
    int idx = itemList.getSelectedIndex();
    if (idx >= 0) {
      itemModel.remove(idx);
      clearItemEditor();
    }
  }

  private void saveTemplate(boolean updateSelected) {
    List<TemplateItem> items = new ArrayList<>();
    for (int i = 0; i < itemModel.size(); i++) {
      items.add(itemModel.get(i).item());
    }
    try {
      TaskTemplate saved;
      if (updateSelected) {
        TemplateRow selected = templateList.getSelectedValue();
        if (selected == null) {
          throw new IllegalArgumentException("Select a template to update");
        }
        saved = service.updateTemplate(selected.template().id(), nameField.getText(), items);
      } else {
        saved = service.createTemplate(nameField.getText(), items);
      }
      onChanged.run();
      refreshTemplateList(saved.id());
    } catch (IllegalArgumentException | IOException ex) {
      DialogSupport.showError(this, "Cannot save template", ex);
    }
  }

  private TemplateRow requireSelectedTemplate(String action) {
    TemplateRow selected = templateList.getSelectedValue();
    if (selected == null) {
      DialogSupport.showError(
          this, "Select template", new IllegalArgumentException("Select a template to " + action));
    }
    return selected;
  }

  private void deleteSelectedTemplate() {
    TemplateRow selected = requireSelectedTemplate("delete");
    if (selected == null
        || !DialogSupport.confirmDelete(this, "template '" + selected.template().name() + "'")) {
      return;
    }
    try {
      service.deleteTemplate(selected.template().id());
    } catch (IllegalArgumentException | IOException ex) {
      DialogSupport.showError(this, "Cannot delete template", ex);
    }
    resetTemplateSelection();
  }

  private void resetTemplateSelection() {
    nameField.setText("");
    itemModel.clear();
    onChanged.run();
    try {
      refreshTemplateList(null);
    } catch (IOException ex) {
      DialogSupport.showError(this, "Failed to reload templates", ex);
    }
  }

  private void applySelectedTemplate() {
    TemplateRow selected = requireSelectedTemplate("apply");
    if (selected == null) {
      return;
    }
    var override = (DialogSupport.ComboChoice) overrideProjectCombo.getSelectedItem();
    try {
      List<Task> created =
          service.applyTemplate(selected.template().id(), override == null ? null : override.id());
      onChanged.run();
      JOptionPane.showMessageDialog(this, "Created " + created.size() + " tasks from template.");
    } catch (IllegalArgumentException | IOException ex) {
      DialogSupport.showError(this, "Cannot apply template", ex);
    }
  }

  private record TemplateRow(TaskTemplate template) {
    @Override
    public String toString() {
      return template.name() + " (" + template.items().size() + ")";
    }
  }

  private record ItemRow(TemplateItem item) {
    @Override
    public String toString() {
      String off = item.dueOffsetDays() == null ? "no due date" : "+" + item.dueOffsetDays() + "d";
      return item.title() + " (" + off + ")";
    }
  }
}
