/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui.dialogs;

import com.formdev.flatlaf.FlatClientProperties;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.GridBagConstraints;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.net.URI;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.AbstractAction;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.KeyStroke;

/** Shared modal dialog utilities, placeholders, table styling, Esc close, and error popups. */
public final class DialogSupport {

  private static final Logger LOGGER = Logger.getLogger(DialogSupport.class.getName());
  private static final int FIELD_INSET = 5;
  private static final int TABLE_ROW_HEIGHT = 28;

  /** Displayable dropdown item carrying an optional ID and visible label. */
  public record ComboChoice(String id, String label) {
    @Override
    public String toString() {
      return label;
    }
  }

  private DialogSupport() {}

  /** Binds the Escape key on {@code dialog} to close/dispose it. */
  public static void bindEscapeToClose(JDialog dialog) {
    dialog
        .getRootPane()
        .getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
        .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "closeDialog");
    dialog
        .getRootPane()
        .getActionMap()
        .put(
            "closeDialog",
            new AbstractAction() {
              @Override
              public void actionPerformed(ActionEvent ignored) {
                dialog.dispose();
              }
            });
  }

  /** Attaches FlatLaf placeholder hint text to a {@link JTextField}. */
  public static void setPlaceholder(JTextField field, String hint) {
    field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, hint);
  }

  /** Applies readable row spacing and subtle horizontal lines to a {@link JTable}. */
  public static void styleTable(JTable table) {
    table.setRowHeight(TABLE_ROW_HEIGHT);
    table.setShowHorizontalLines(true);
    table.setShowVerticalLines(false);
    table.setFillsViewportHeight(true);
  }

  /** Logs an exception and displays a readable dialog message. */
  public static void showError(Component parent, String prefix, Throwable ex) {
    LOGGER.log(Level.WARNING, prefix, ex);
    String detail =
        ex.getMessage() == null || ex.getMessage().isBlank() ? ex.toString() : ex.getMessage();
    JOptionPane.showMessageDialog(
        parent, prefix + ": " + detail, "Error", JOptionPane.ERROR_MESSAGE);
  }

  /** Adds a label and field row to a {@link java.awt.GridBagLayout} panel. */
  public static void addFormRow(JPanel form, int row, String label, JComponent field) {
    GridBagConstraints left = new GridBagConstraints();
    left.gridx = 0;
    left.gridy = row;
    left.anchor = GridBagConstraints.WEST;
    left.insets = new Insets(FIELD_INSET, FIELD_INSET, FIELD_INSET, FIELD_INSET);
    form.add(new JLabel(label), left);

    GridBagConstraints right = new GridBagConstraints();
    right.gridx = 1;
    right.gridy = row;
    right.weightx = 1.0;
    right.fill = GridBagConstraints.HORIZONTAL;
    right.insets = new Insets(FIELD_INSET, FIELD_INSET, FIELD_INSET, FIELD_INSET);
    form.add(field, right);
  }

  /** Shows a YES/NO delete confirmation dialog and returns {@code true} if confirmed. */
  public static boolean confirmDelete(Component parent, String itemDescription) {
    int confirm =
        JOptionPane.showConfirmDialog(
            parent, "Delete " + itemDescription + "?", "Confirm Delete", JOptionPane.YES_NO_OPTION);
    return confirm == JOptionPane.YES_OPTION;
  }

  /** Selects the dropdown entry matching {@code id}. */
  public static void selectChoice(JComboBox<ComboChoice> combo, String id) {
    for (int i = 0; i < combo.getItemCount(); i++) {
      ComboChoice choice = combo.getItemAt(i);
      if (Objects.equals(choice.id(), id)) {
        combo.setSelectedIndex(i);
        return;
      }
    }
    if (combo.getItemCount() > 0) {
      combo.setSelectedIndex(0);
    }
  }

  /** Copies text to the system clipboard. */
  public static void copyToClipboard(String text) {
    Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
  }

  /** Opens a URL in the default browser or copies it cleanly on headless/unsupported desktops. */
  public static void openUrl(Component parent, String url) {
    try {
      if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
        Desktop.getDesktop().browse(URI.create(url));
        return;
      }
    } catch (IOException ex) {
      LOGGER.log(Level.INFO, "Browser launch failed; falling back to clipboard", ex);
    }
    copyToClipboard(url);
    JOptionPane.showMessageDialog(parent, "Copied link to clipboard:\n" + url);
  }

  /** Attaches close and resize callbacks to a top-level frame. */
  public static void attachWindowLifecycle(
      javax.swing.JFrame frame, Runnable onClosing, Runnable onResize) {
    frame.addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowClosing(WindowEvent event) {
            onClosing.run();
          }
        });
    frame.addComponentListener(
        new ComponentAdapter() {
          @Override
          public void componentResized(ComponentEvent ignored) {
            onResize.run();
          }
        });
  }
}
