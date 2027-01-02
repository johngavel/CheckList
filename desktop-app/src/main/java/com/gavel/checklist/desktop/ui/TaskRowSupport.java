/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui;

import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.desktop.app.DesktopSettings;
import com.gavel.checklist.desktop.app.DesktopSettingsStore;
import com.gavel.checklist.desktop.app.SingleInstanceLock;
import com.gavel.checklist.desktop.sync.DesktopSyncController;
import com.gavel.checklist.desktop.theme.ThemeManager;
import com.gavel.checklist.desktop.theme.VectorIcons;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.io.IOException;
import java.time.LocalDate;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.text.JTextComponent;

/** Card container, column header, badge pills, and selection styling helpers for task sections. */
final class TaskRowSupport {

  static final int HEADER_PAD_H = 10;
  static final int HEADER_GAP = 6;
  static final int ROW_HEIGHT = 38;
  static final int DONE_COL_WIDTH = 28;
  static final int DUE_COL_WIDTH = 88;
  static final int PROJECT_COL_WIDTH = 208;
  static final int PROJECT_COL_WIDTH_WIDE = PROJECT_COL_WIDTH;
  static final int PROJECT_COL_WIDTH_NARROW = 112;
  private static final int NARROW_BREAKPOINT = 560;

  private static final int CARD_ARC = 12;
  private static final int PILL_ARC = 10;
  private static final int EMPTY_PAD = 24;
  private static final float EMPTY_HEADING_DELTA = 4.0f;
  private static final int EMPTY_ICON_GAP = 10;
  private static final int EMPTY_SUB_GAP = 6;
  private static final int EMPTY_CTA_GAP = 14;
  private static final int SUBHEADER_HEIGHT = 24;
  private static final int SEL_BAR_WIDTH = 4;
  private static final int PILL_PAD_H = 7;
  private static final int PILL_PAD_V = 3;
  private static final float SMALL_DELTA = -1.0f;

  private TaskRowSupport() {}

  static JPanel createCardContainer() {
    JPanel card =
        new JPanel(new BorderLayout()) {
          @Override
          protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(ThemeManager.cardBackground());
            g2.fill(
                new RoundRectangle2D.Double(
                    0, 0, getWidth() - 1, getHeight() - 1, CARD_ARC, CARD_ARC));
            g2.setColor(ThemeManager.cardBorderColor());
            g2.draw(
                new RoundRectangle2D.Double(
                    0, 0, getWidth() - 1, getHeight() - 1, CARD_ARC, CARD_ARC));
            g2.dispose();
          }
        };
    card.setOpaque(false);
    card.setBorder(BorderFactory.createEmptyBorder(1, 1, 2, 1));
    return card;
  }

  static int projectColWidthFor(int availableWidth) {
    return availableWidth > 0 && availableWidth < NARROW_BREAKPOINT
        ? PROJECT_COL_WIDTH_NARROW
        : PROJECT_COL_WIDTH_WIDE;
  }

  static JPanel buildColumnHeader(int projectColWidth) {
    JPanel row = new JPanel();
    row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
    row.setOpaque(false);
    row.setPreferredSize(new Dimension(0, SUBHEADER_HEIGHT));
    row.setMaximumSize(new Dimension(Integer.MAX_VALUE, SUBHEADER_HEIGHT));
    row.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(1, 0, 1, 0, ThemeManager.cardBorderColor()),
            BorderFactory.createEmptyBorder(0, HEADER_PAD_H, 0, HEADER_PAD_H)));

    row.add(headerColLabel("", DONE_COL_WIDTH));
    row.add(Box.createHorizontalStrut(HEADER_GAP));
    row.add(headerColLabel("DUE", DUE_COL_WIDTH));
    row.add(Box.createHorizontalStrut(HEADER_GAP));
    row.add(headerColLabel("PROJECT", projectColWidth));
    row.add(Box.createHorizontalStrut(HEADER_GAP));
    JLabel taskHeader = headerColLabel("TASK", 0);
    taskHeader.setMaximumSize(new Dimension(Integer.MAX_VALUE, SUBHEADER_HEIGHT));
    row.add(taskHeader);
    return row;
  }

  private static JLabel headerColLabel(String text, int width) {
    JLabel label = new JLabel(text);
    label.setFont(label.getFont().deriveFont(Font.BOLD, label.getFont().getSize2D() + SMALL_DELTA));
    Color muted = UIManager.getColor("Label.disabledForeground");
    if (muted != null) {
      label.setForeground(muted);
    }
    Dimension dim = new Dimension(width, SUBHEADER_HEIGHT);
    label.setPreferredSize(dim);
    label.setMinimumSize(width > 0 ? dim : new Dimension(0, SUBHEADER_HEIGHT));
    label.setMaximumSize(dim);
    return label;
  }

  static JLabel createDueCell(Task task, LocalDate today) {
    if (task.dueDate() == null) {
      JLabel none = new JLabel("—");
      Color muted = UIManager.getColor("Label.disabledForeground");
      if (muted != null) {
        none.setForeground(muted);
      }
      return none;
    }
    String text = task.dueDate().equals(today) ? "Today" : DateFormats.formatUsDate(task.dueDate());
    DateFormats.DueUrgency urgency = DateFormats.urgencyFor(task.dueDate(), today);
    if (urgency == DateFormats.DueUrgency.OVERDUE_OR_TODAY) {
      return createPillLabel(
          text, ThemeManager.overduePillBackground(), ThemeManager.overduePillForeground());
    }
    if (urgency == DateFormats.DueUrgency.DUE_SOON) {
      return createPillLabel(
          text, ThemeManager.soonPillBackground(), ThemeManager.soonPillForeground());
    }
    return new JLabel(DateFormats.formatUsDate(task.dueDate()));
  }

  static JPanel wrapFixedCell(JLabel content, int width) {
    JPanel cell = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, HEADER_GAP));
    cell.setOpaque(false);
    Dimension pref = content.getPreferredSize();
    if (pref.width > width) {
      content.setPreferredSize(new Dimension(width, pref.height));
    }
    Dimension dim = new Dimension(width, ROW_HEIGHT);
    cell.setPreferredSize(dim);
    cell.setMinimumSize(dim);
    cell.setMaximumSize(dim);
    cell.add(content);
    return cell;
  }

  static JLabel createPillLabel(String text, Color bg, Color fg) {
    JLabel pill =
        new JLabel(text) {
          @Override
          protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(bg);
            g2.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), PILL_ARC, PILL_ARC));
            g2.dispose();
            super.paintComponent(g);
          }
        };
    pill.setForeground(fg);
    pill.setOpaque(false);
    pill.setFont(pill.getFont().deriveFont(Font.BOLD, pill.getFont().getSize2D() + SMALL_DELTA));
    pill.setBorder(BorderFactory.createEmptyBorder(PILL_PAD_V, PILL_PAD_H, PILL_PAD_V, PILL_PAD_H));
    return pill;
  }

  static void applyRowState(JPanel row, boolean selected, boolean hovered) {
    Color bg = ThemeManager.cardBackground();
    if (selected) {
      bg = ThemeManager.selectedRowBackground();
    } else if (hovered) {
      bg = ThemeManager.hoverRowBackground();
    }
    row.setBackground(bg);
    int leftStrip = selected ? SEL_BAR_WIDTH : 0;
    int leftPad = HEADER_PAD_H - leftStrip;
    int topStrip = selected ? 1 : 0;
    int topPad = selected ? 0 : 1;
    row.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(
                topStrip,
                leftStrip,
                1,
                0,
                selected ? ThemeManager.ACCENT_COLOR : ThemeManager.cardBorderColor()),
            BorderFactory.createEmptyBorder(topPad, leftPad, 0, HEADER_PAD_H)));
    row.repaint();
  }

  static void attachRowMouseListener(Component comp, MouseAdapter listener) {
    if (comp instanceof AbstractButton) {
      return;
    }
    comp.addMouseListener(listener);
    if (comp instanceof Container container) {
      for (Component child : container.getComponents()) {
        attachRowMouseListener(child, listener);
      }
    }
  }

  static void installBackgroundClearListener(Component comp, Runnable onClear) {
    comp.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent event) {
            if (SwingUtilities.isLeftMouseButton(event)) {
              onClear.run();
            }
          }
        });
  }

  static void applyContainerTheme(
      Container contentPane, JPanel sections, JPanel statusBar, JLabel summaryLabel) {
    contentPane.setBackground(ThemeManager.canvasBackground());
    sections.setBackground(ThemeManager.canvasBackground());
    if (sections.getParent() != null) {
      sections.getParent().setBackground(ThemeManager.canvasBackground());
    }
    if (statusBar != null) {
      statusBar.setBackground(ThemeManager.cardBackground());
      statusBar.setBorder(MainFrameChrome.statusBarBorder());
    }
    if (summaryLabel != null) {
      Color muted = UIManager.getColor("Label.disabledForeground");
      if (muted != null) {
        summaryLabel.setForeground(muted);
      }
    }
  }

  record ThemeTargets(
      Container contentPane,
      JPanel sections,
      JPanel statusBar,
      JLabel summaryLabel,
      MainFrameChrome.ResponsiveHeader header) {}

  static void applyWindowTheme(boolean darkMode, ThemeTargets targets) {
    ThemeManager.applyTheme(darkMode);
    applyContainerTheme(
        targets.contentPane(), targets.sections(), targets.statusBar(), targets.summaryLabel());
    targets.header().applyThemeBackground();
  }

  static JPanel buildEmptyState(Runnable onNewTask) {
    JPanel wrapper = new JPanel(new java.awt.GridBagLayout());
    wrapper.setOpaque(false);
    JPanel box = new JPanel();
    box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
    box.setOpaque(false);
    box.setBorder(BorderFactory.createEmptyBorder(EMPTY_PAD, EMPTY_PAD, EMPTY_PAD, EMPTY_PAD));
    JLabel icon = new JLabel(VectorIcons.emptyBadge());
    icon.setAlignmentX(JComponent.CENTER_ALIGNMENT);
    JLabel heading = new JLabel("All clear for now");
    heading.setAlignmentX(JComponent.CENTER_ALIGNMENT);
    heading.setFont(
        heading
            .getFont()
            .deriveFont(Font.BOLD, heading.getFont().getSize2D() + EMPTY_HEADING_DELTA));
    JLabel sub = new JLabel("Press Ctrl+N or click below to create a task.");
    sub.setAlignmentX(JComponent.CENTER_ALIGNMENT);
    Color muted = UIManager.getColor("Label.disabledForeground");
    if (muted != null) {
      sub.setForeground(muted);
    }
    JButton cta = new JButton("Create Task", VectorIcons.plus(Color.WHITE));
    ThemeManager.stylePrimaryButton(cta);
    cta.setAlignmentX(JComponent.CENTER_ALIGNMENT);
    cta.addActionListener(ignored -> onNewTask.run());
    box.add(icon);
    box.add(Box.createRigidArea(new Dimension(0, EMPTY_ICON_GAP)));
    box.add(heading);
    box.add(Box.createRigidArea(new Dimension(0, EMPTY_SUB_GAP)));
    box.add(sub);
    box.add(Box.createRigidArea(new Dimension(0, EMPTY_CTA_GAP)));
    box.add(cta);
    wrapper.add(box);
    return wrapper;
  }

  /** Functional interface for UI mutations that may throw {@link IOException}. */
  @FunctionalInterface
  public interface ThrowingIoAction {
    void run() throws IOException;
  }

  static void runIoAction(
      Component parent,
      String errorTitle,
      ThrowingIoAction action,
      Runnable onSuccess,
      Runnable onError) {
    try {
      action.run();
      onSuccess.run();
    } catch (IOException | IllegalArgumentException | IllegalStateException ex) {
      com.gavel.checklist.desktop.ui.dialogs.DialogSupport.showError(parent, errorTitle, ex);
      onError.run();
    }
  }

  static boolean isVisibleOnAnyScreen(int x, int y, int width, int height) {
    if (GraphicsEnvironment.isHeadless()) {
      return true;
    }
    Rectangle window = new Rectangle(x, y, Math.max(width, 1), Math.max(height, 1));
    for (GraphicsDevice device :
        GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
      GraphicsConfiguration config = device.getDefaultConfiguration();
      if (config != null && config.getBounds().intersects(window)) {
        return true;
      }
    }
    return false;
  }

  static void runIfTaskFocused(Runnable action) {
    if (!isInteractiveControlFocused()) {
      action.run();
    }
  }

  static boolean isInteractiveControlFocused() {
    return isInteractiveControl(
        KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner());
  }

  static boolean isInteractiveControl(Component focusOwner) {
    if (focusOwner == null) {
      return false;
    }
    return focusOwner instanceof AbstractButton
        || focusOwner instanceof JComboBox<?>
        || focusOwner instanceof JTextComponent;
  }

  static void shutdownWindowAsync(
      JFrame frame, DesktopSyncController syncController, SingleInstanceLock lock) {
    frame.setVisible(false);
    Thread shutdownThread =
        new Thread(
            () -> {
              syncController.shutdown();
              lock.close();
              SwingUtilities.invokeLater(frame::dispose);
            },
            "checklist-shutdown");
    shutdownThread.setDaemon(false);
    shutdownThread.start();
  }

  static void saveSettingsQuietly(DesktopSettingsStore store, DesktopSettings settings) {
    try {
      store.save(settings);
    } catch (IOException ex) {
      Logger.getLogger(TaskRowSupport.class.getName())
          .log(Level.WARNING, "Failed to save desktop settings", ex);
    }
  }
}
