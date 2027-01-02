/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;

/**
 * {@link FlowLayout} subclass that computes wrapped preferred heights as container width shrinks.
 */
public final class WrapLayout extends FlowLayout {

  WrapLayout(int align, int hgap, int vgap) {
    super(align, hgap, vgap);
  }

  @Override
  public Dimension preferredLayoutSize(Container target) {
    return computeSize(target, true);
  }

  @Override
  public Dimension minimumLayoutSize(Container target) {
    Dimension min = computeSize(target, false);
    min.width -= getHgap() + 1;
    return min;
  }

  private Dimension computeSize(Container target, boolean preferred) {
    synchronized (target.getTreeLock()) {
      int targetWidth = resolveTargetWidth(target);
      Insets insets = target.getInsets();
      int maxWidth = targetWidth - (insets.left + insets.right + getHgap() * 2);
      Dimension total = new Dimension(0, 0);
      int rowWidth = 0;
      int rowHeight = 0;
      for (int i = 0; i < target.getComponentCount(); i++) {
        Component comp = target.getComponent(i);
        if (!comp.isVisible()) {
          continue;
        }
        Dimension d = preferred ? comp.getPreferredSize() : comp.getMinimumSize();
        if (rowWidth + d.width > maxWidth && rowWidth > 0) {
          addRow(total, rowWidth, rowHeight);
          rowWidth = 0;
          rowHeight = 0;
        }
        if (rowWidth != 0) {
          rowWidth += getHgap();
        }
        rowWidth += d.width;
        rowHeight = Math.max(rowHeight, d.height);
      }
      addRow(total, rowWidth, rowHeight);
      total.width += insets.left + insets.right + getHgap() * 2;
      total.height += insets.top + insets.bottom + getVgap() * 2;
      return finalizeContainerSize(target, total);
    }
  }

  private int resolveTargetWidth(Container target) {
    int width = target.getSize().width;
    if (width == 0 && target.getParent() != null) {
      width = target.getParent().getSize().width;
    }
    return width > 0 ? width : Integer.MAX_VALUE;
  }

  private void addRow(Dimension total, int rowWidth, int rowHeight) {
    total.width = Math.max(total.width, rowWidth);
    if (total.height > 0) {
      total.height += getVgap();
    }
    total.height += rowHeight;
  }

  private static Dimension finalizeContainerSize(Container target, Dimension dim) {
    Container scrollPane = SwingUtilities.getAncestorOfClass(JScrollPane.class, target);
    if (scrollPane != null && target.isValid()) {
      dim.width -= target.getInsets().left + 1;
    }
    return dim;
  }

  public static JScrollPane createCanvasScrollPane(ViewportTrackingPanel canvas, int pad) {
    canvas.setLayout(new BoxLayout(canvas, BoxLayout.Y_AXIS));
    canvas.setOpaque(true);
    canvas.setBorder(BorderFactory.createEmptyBorder(pad, pad, pad, pad));
    JScrollPane scrollPane = new JScrollPane(canvas);
    scrollPane.setBorder(BorderFactory.createEmptyBorder());
    scrollPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    scrollPane.getVerticalScrollBar().setUnitIncrement(ViewportTrackingPanel.UNIT_SCROLL);
    return scrollPane;
  }

  /** Panel that stretches horizontally to match its enclosing {@link JScrollPane} viewport. */
  public static final class ViewportTrackingPanel extends JPanel implements Scrollable {
    private static final int UNIT_SCROLL = 16;

    @Override
    public Dimension getPreferredScrollableViewportSize() {
      return getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
      return UNIT_SCROLL;
    }

    @Override
    public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
      return UNIT_SCROLL;
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
      return true;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
      return false;
    }
  }

  static JScrollPane createBoardScrollPane(
      ViewportTrackingPanel sectionsContainer, int pad, Runnable clearSelection) {
    JScrollPane scrollPane = createCanvasScrollPane(sectionsContainer, pad);
    sectionsContainer.setBackground(
        com.gavel.checklist.desktop.theme.ThemeManager.canvasBackground());
    scrollPane
        .getViewport()
        .setBackground(com.gavel.checklist.desktop.theme.ThemeManager.canvasBackground());
    TaskRowSupport.installBackgroundClearListener(sectionsContainer, clearSelection);
    TaskRowSupport.installBackgroundClearListener(scrollPane.getViewport(), clearSelection);
    return scrollPane;
  }
}
