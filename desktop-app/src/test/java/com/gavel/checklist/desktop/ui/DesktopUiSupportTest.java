/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.desktop.theme.ThemeManager;
import com.gavel.checklist.desktop.ui.dialogs.DialogSupport;
import com.gavel.checklist.desktop.ui.dialogs.HelpAboutDialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.time.Instant;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import org.junit.jupiter.api.Test;

/** Headless unit tests for Desktop UI layout, theme constants, and filter helpers. */
class DesktopUiSupportTest {

  private static final Instant NOW = Instant.parse("2026-12-23T10:00:00Z");
  private static final int BTN_WIDTH = 120;
  private static final int BTN_HEIGHT = 28;
  private static final int NARROW_WIDTH = 150;
  private static final int GAP = 6;
  private static final int MIN_WIDTH_CHECK = 400;
  private static final int MIN_HEIGHT_CHECK = 320;

  @Test
  void wrapLayout_wrapsButtonsOntoMultipleRowsWhenWidthConstrained() {
    JPanel panel = new JPanel(new WrapLayout(FlowLayout.LEFT, GAP, GAP));
    for (int i = 0; i < 3; i++) {
      JButton btn = new JButton("Btn " + i);
      btn.setPreferredSize(new Dimension(BTN_WIDTH, BTN_HEIGHT));
      panel.add(btn);
    }
    panel.setSize(new Dimension(NARROW_WIDTH, BTN_HEIGHT));
    Dimension pref = panel.getLayout().preferredLayoutSize(panel);
    assertTrue(pref.height >= BTN_HEIGHT * 2 + GAP);
  }

  @Test
  void filterDropdowns_appendSharedSuffixAndPreserveSelection() {
    JComboBox<DialogSupport.ComboChoice> projCombo = new JComboBox<>();
    JComboBox<DialogSupport.ComboChoice> catCombo = new JComboBox<>();
    Project priv = new Project("p1", "Work", null, NOW, false);
    Project shared = new Project("p2", "Family", "folder-1", NOW, false);
    Category cat = new Category("c1", "Urgent", 1, null, NOW, false);

    TaskFilterHelper.populateFilterDropdowns(
        projCombo, catCombo, List.of(priv, shared), List.of(cat));
    assertEquals(3, projCombo.getItemCount());
    assertEquals("Family [Shared]", projCombo.getItemAt(2).label());

    projCombo.setSelectedIndex(2);
    TaskFilterHelper.populateFilterDropdowns(
        projCombo, catCombo, List.of(priv, shared), List.of(cat));
    assertEquals("p2", TaskFilterHelper.selectedFilterId(projCombo));
  }

  @Test
  void themeAccentAndScreenVisibilityHelpers_matchSpec() {
    assertEquals("#4682B4", ThemeManager.ACCENT_HEX);
    assertTrue(TaskRowSupport.isVisibleOnAnyScreen(0, 0, MIN_WIDTH_CHECK, MIN_HEIGHT_CHECK));
  }

  @Test
  void bundledThirdPartyNotices_containsRuntimeLibrariesAndExcludesTestDeps() {
    String notices = HelpAboutDialog.openSourceLicensesText();
    assertTrue(notices.contains("com.formdev:flatlaf"));
    assertTrue(notices.contains("Apache License"));
    assertFalse(notices.contains("junit-jupiter"));
  }
}
