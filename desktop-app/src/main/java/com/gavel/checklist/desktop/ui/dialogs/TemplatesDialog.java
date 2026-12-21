/*
 * Copyright (c) 2026 John J. Gavel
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
    JButton applyBtn = new JButton("Apply");
    applyBtn.addActionListener(ignored -> applySelectedTemplate());
    JButton delBtn = new JButton("Delete Template");
    delBtn.addActionListener(ignored -> deleteSelectedTemplate());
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
    right.add(new JScrollPane(itemList), BorderLayout.CENTER);

    JPanel bottom = new JPanel(new BorderLayout(SMALL_GAP, SMALL_GAP));
    bottom.add(buildItemEditor(), BorderLayout.CENTER);
    bottom.add(buildSaveButtons(), BorderLayout.SOUTH);
    right.add(bottom, BorderLayout.SOUTH);
    return right;
  }

  private JPanel buildItemEditor() {
    JPanel form = new JPanel(new GridBagLayout());
    form.setBorder(BorderFactory.createTitledBorder("Add Item"));
    int row = 0;
    DialogSupport.addFormRow(form, row++, "Title:", itemTitleField);
    DialogSupport.addFormRow(form, row++, "Project:", itemProjectCombo);
    DialogSupport.addFormRow(form, row++, "Category:", itemCategoryCombo);
    DialogSupport.addFormRow(form, row++, "Due Offset (days):", dueOffsetField);
    JPanel itemBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    JButton addItemBtn = new JButton("Add Item");
    addItemBtn.addActionListener(ignored -> addItemToModel());
    JButton removeItemBtn = new JButton("Remove Selected Item");
    removeItemBtn.addActionListener(ignored -> removeSelectedItem());
    itemBtns.add(removeItemBtn);
    itemBtns.add(addItemBtn);
    DialogSupport.addFormRow(form, row++, "", itemBtns);
    return form;
  }

  private JPanel buildSaveButtons() {
    JPanel panel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    JButton createBtn = new JButton("Save as New");
    ThemeManager.stylePrimaryButton(createBtn);
    createBtn.addActionListener(ignored -> saveTemplate(false));
    JButton updateBtn = new JButton("Update Selected");
    updateBtn.addActionListener(ignored -> saveTemplate(true));
    JButton closeBtn = new JButton("Close");
    closeBtn.addActionListener(ignored -> dispose());
    panel.add(createBtn);
    panel.add(updateBtn);
    panel.add(closeBtn);
    return panel;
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
      refreshTemplateList();
    } catch (IOException ex) {
      DialogSupport.showError(this, "Failed to load template options", ex);
    }
  }

  private void refreshTemplateList() throws IOException {
    templateModel.clear();
    for (TaskTemplate template : service.listTemplates()) {
      templateModel.addElement(new TemplateRow(template));
    }
  }

  private void loadSelectedTemplate() {
    TemplateRow selected = templateList.getSelectedValue();
    itemModel.clear();
    if (selected == null) {
      return;
    }
    nameField.setText(selected.template().name());
    for (TemplateItem item : selected.template().items()) {
      itemModel.addElement(new ItemRow(item));
    }
  }

  private void addItemToModel() {
    DialogSupport.ComboChoice proj = (DialogSupport.ComboChoice) itemProjectCombo.getSelectedItem();
    DialogSupport.ComboChoice cat = (DialogSupport.ComboChoice) itemCategoryCombo.getSelectedItem();
    if (proj == null || cat == null) {
      return;
    }
    try {
      String rawOffset = dueOffsetField.getText().trim();
      Integer offset = rawOffset.isEmpty() ? null : Integer.parseInt(rawOffset);
      itemModel.addElement(
          new ItemRow(new TemplateItem(itemTitleField.getText(), proj.id(), cat.id(), offset)));
      itemTitleField.setText("");
      dueOffsetField.setText("");
    } catch (IllegalArgumentException ex) {
      DialogSupport.showError(this, "Invalid template item", ex);
    }
  }

  private void removeSelectedItem() {
    int idx = itemList.getSelectedIndex();
    if (idx >= 0) {
      itemModel.remove(idx);
    }
  }

  private void saveTemplate(boolean updateSelected) {
    List<TemplateItem> items = new ArrayList<>();
    for (int i = 0; i < itemModel.size(); i++) {
      items.add(itemModel.get(i).item());
    }
    try {
      if (updateSelected) {
        TemplateRow selected = templateList.getSelectedValue();
        if (selected == null) {
          throw new IllegalArgumentException("Select a template to update");
        }
        service.updateTemplate(selected.template().id(), nameField.getText(), items);
      } else {
        service.createTemplate(nameField.getText(), items);
      }
      onChanged.run();
      refreshTemplateList();
    } catch (IllegalArgumentException | IOException ex) {
      DialogSupport.showError(this, "Cannot save template", ex);
    }
  }

  private void deleteSelectedTemplate() {
    TemplateRow selected = templateList.getSelectedValue();
    if (selected == null) {
      return;
    }
    try {
      service.deleteTemplate(selected.template().id());
      nameField.setText("");
      itemModel.clear();
      onChanged.run();
      refreshTemplateList();
    } catch (IOException ex) {
      DialogSupport.showError(this, "Cannot delete template", ex);
    }
  }

  private void applySelectedTemplate() {
    TemplateRow selected = templateList.getSelectedValue();
    if (selected == null) {
      return;
    }
    DialogSupport.ComboChoice override =
        (DialogSupport.ComboChoice) overrideProjectCombo.getSelectedItem();
    String overrideId = override == null ? null : override.id();
    try {
      List<Task> created = service.applyTemplate(selected.template().id(), overrideId);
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
      String offset =
          item.dueOffsetDays() == null ? "no due date" : "+" + item.dueOffsetDays() + "d";
      return item.title() + " (" + offset + ")";
    }
  }
}
