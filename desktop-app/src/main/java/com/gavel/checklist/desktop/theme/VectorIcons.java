/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.theme;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.Icon;
import javax.swing.UIManager;

/** Crisp resolution-independent Java2D vector icons adapting to FlatLaf Light/Dark themes. */
public final class VectorIcons {

  private static final int DOT_SIZE = 8;
  private static final int ICON_SMALL = 14;
  private static final int ICON_MEDIUM = 16;
  private static final int ICON_BRAND = 20;
  private static final int ICON_LARGE = 44;
  private static final float STROKE_THIN = 1.6f;
  private static final float STROKE_MEDIUM = 2.0f;
  private static final float STROKE_LARGE = 3.0f;
  private static final double BRAND_ARC = 6.0;
  private static final double BRAND_BAR_Y = 0.74;
  private static final double BRAND_BAR_X1 = 0.30;
  private static final double BRAND_BAR_X2 = 0.70;
  private static final double HALF = 0.5;
  private static final double INSET_SMALL = 2.5;
  private static final double INSET_TINY = 1.5;
  private static final double ARC_SPAN = 5.0;
  private static final double UNDO_START_DEG = 135.0;
  private static final double UNDO_EXTENT_DEG = -220.0;
  private static final double UNDO_TIP = 6.5;
  private static final double SYNC_TOP_DEG = 35.0;
  private static final double SYNC_BOT_DEG = 215.0;
  private static final double SYNC_SPAN_DEG = 130.0;
  private static final double SYNC_INSET = 4.0;
  private static final double CHECK_X1 = 0.28;
  private static final double CHECK_Y1 = 0.52;
  private static final double CHECK_X2 = 0.44;
  private static final double CHECK_Y2 = 0.68;
  private static final double CHECK_X3 = 0.73;
  private static final double CHECK_Y3 = 0.35;
  private static final double CHEV_LEFT = 0.35;
  private static final double CHEV_RIGHT = 0.68;
  private static final double CHEV_LOW = 0.22;
  private static final double CHEV_MID = 0.36;
  private static final double CHEV_HIGH = 0.78;

  private VectorIcons() {}

  /** Returns the 20x20 SteelBlue Cascade Checklist emblem for the header bar. */
  public static Icon appEmblem() {
    return new SizedIcon(ICON_BRAND) {
      @Override
      public void paintIcon(Component c, Graphics g, int x, int y) {
        drawAppEmblem(g, x, y, ICON_BRAND);
      }
    };
  }

  /** Returns a crisp plus glyph. */
  public static Icon plus(Color color) {
    return new SizedIcon(ICON_SMALL) {
      @Override
      public void paintIcon(Component c, Graphics g, int x, int y) {
        drawPlus(g, x, y, ICON_SMALL, color);
      }
    };
  }

  /** Returns a curved undo arrow glyph. */
  public static Icon undo() {
    return new SizedIcon(ICON_SMALL) {
      @Override
      public void paintIcon(Component c, Graphics g, int x, int y) {
        drawUndo(g, x, y, ICON_SMALL, defaultFg());
      }
    };
  }

  /** Returns a circular sync refresh glyph. */
  public static Icon sync() {
    return new SizedIcon(ICON_SMALL) {
      @Override
      public void paintIcon(Component c, Graphics g, int x, int y) {
        drawSync(g, x, y, ICON_SMALL, defaultFg());
      }
    };
  }

  /** Returns a clean completion circle glyph for task rows. */
  public static Icon checkCircle(boolean activeHover) {
    Color stroke = activeHover ? ThemeManager.ACCENT_COLOR : defaultMutedFg();
    return new SizedIcon(ICON_MEDIUM) {
      @Override
      public void paintIcon(Component c, Graphics g, int x, int y) {
        drawCheckCircle(g, x, y, stroke, activeHover);
      }
    };
  }

  /** Returns a downward or rightward category disclosure chevron. */
  public static Icon chevron(boolean collapsed) {
    return new SizedIcon(ICON_SMALL) {
      @Override
      public void paintIcon(Component c, Graphics g, int x, int y) {
        drawChevron(g, x, y, defaultFg(), collapsed);
      }
    };
  }

  /** Returns a large centered checkmark emblem for the empty-state view. */
  public static Icon emptyBadge() {
    return new SizedIcon(ICON_LARGE) {
      @Override
      public void paintIcon(Component c, Graphics g, int x, int y) {
        drawEmptyBadge(g, x, y, ICON_LARGE);
      }
    };
  }

  /** Returns a compact colored status dot icon (`8x8`). */
  public static Icon statusDot(Color color) {
    return new SizedIcon(DOT_SIZE) {
      @Override
      public void paintIcon(Component c, Graphics g, int x, int y) {
        Graphics2D g2 = prepare((Graphics2D) g);
        g2.setColor(color);
        g2.fill(new Ellipse2D.Double(x, y, DOT_SIZE, DOT_SIZE));
        g2.dispose();
      }
    };
  }

  private static void drawPlus(Graphics g, int x, int y, int size, Color color) {
    Graphics2D g2 = prepare((Graphics2D) g);
    g2.setColor(color);
    g2.setStroke(new BasicStroke(STROKE_MEDIUM, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    int midX = (int) Math.round(x + size * HALF);
    int midY = (int) Math.round(y + size * HALF);
    int start = (int) Math.round(INSET_SMALL);
    g2.drawLine(midX, y + start, midX, y + size - start);
    g2.drawLine(x + start, midY, x + size - start, midY);
    g2.dispose();
  }

  private static void drawUndo(Graphics g, int x, int y, int size, Color color) {
    Graphics2D g2 = prepare((Graphics2D) g);
    g2.setColor(color);
    g2.setStroke(new BasicStroke(STROKE_THIN, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g2.draw(
        new Arc2D.Double(
            x + INSET_SMALL,
            y + INSET_SMALL,
            size - ARC_SPAN,
            size - ARC_SPAN,
            UNDO_START_DEG,
            UNDO_EXTENT_DEG,
            Arc2D.OPEN));
    Path2D arrow = new Path2D.Double();
    arrow.moveTo(x + INSET_SMALL, y + INSET_SMALL);
    arrow.lineTo(x + INSET_SMALL, y + UNDO_TIP);
    arrow.lineTo(x + UNDO_TIP, y + UNDO_TIP);
    g2.draw(arrow);
    g2.dispose();
  }

  private static void drawSync(Graphics g, int x, int y, int size, Color color) {
    Graphics2D g2 = prepare((Graphics2D) g);
    g2.setColor(color);
    g2.setStroke(new BasicStroke(STROKE_THIN, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g2.draw(
        new Arc2D.Double(
            x + 2.0,
            y + 2.0,
            size - SYNC_INSET,
            size - SYNC_INSET,
            SYNC_TOP_DEG,
            SYNC_SPAN_DEG,
            Arc2D.OPEN));
    g2.draw(
        new Arc2D.Double(
            x + 2.0,
            y + 2.0,
            size - SYNC_INSET,
            size - SYNC_INSET,
            SYNC_BOT_DEG,
            SYNC_SPAN_DEG,
            Arc2D.OPEN));
    g2.dispose();
  }

  private static void drawCheckCircle(Graphics g, int x, int y, Color color, boolean showCheck) {
    int size = ICON_MEDIUM;
    Graphics2D g2 = prepare((Graphics2D) g);
    g2.setColor(color);
    g2.setStroke(new BasicStroke(STROKE_THIN, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g2.draw(
        new Ellipse2D.Double(
            x + INSET_TINY, y + INSET_TINY, size - 2.0 * INSET_TINY, size - 2.0 * INSET_TINY));
    if (showCheck) {
      Path2D check = new Path2D.Double();
      check.moveTo(x + size * CHECK_X1, y + size * CHECK_Y1);
      check.lineTo(x + size * CHECK_X2, y + size * CHECK_Y2);
      check.lineTo(x + size * CHECK_X3, y + size * CHECK_Y3);
      g2.draw(check);
    }
    g2.dispose();
  }

  private static void drawChevron(Graphics g, int x, int y, Color color, boolean right) {
    int size = ICON_SMALL;
    Graphics2D g2 = prepare((Graphics2D) g);
    g2.setColor(color);
    g2.setStroke(new BasicStroke(STROKE_MEDIUM, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    Path2D path = new Path2D.Double();
    if (right) {
      path.moveTo(x + size * CHEV_LEFT, y + size * CHEV_LOW);
      path.lineTo(x + size * CHEV_RIGHT, y + size * HALF);
      path.lineTo(x + size * CHEV_LEFT, y + size * CHEV_HIGH);
    } else {
      path.moveTo(x + size * CHEV_LOW, y + size * CHEV_MID);
      path.lineTo(x + size * HALF, y + size * CHEV_RIGHT);
      path.lineTo(x + size * CHEV_HIGH, y + size * CHEV_MID);
    }
    g2.draw(path);
    g2.dispose();
  }

  private static void drawAppEmblem(Graphics g, int x, int y, int size) {
    Graphics2D g2 = prepare((Graphics2D) g);
    g2.setColor(ThemeManager.ACCENT_COLOR);
    g2.fill(new RoundRectangle2D.Double(x, y, size, size, BRAND_ARC, BRAND_ARC));
    g2.setColor(Color.WHITE);
    g2.setStroke(new BasicStroke(STROKE_MEDIUM, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    Path2D check = new Path2D.Double();
    check.moveTo(x + size * CHECK_X1, y + size * CHECK_Y1);
    check.lineTo(x + size * CHECK_X2, y + size * CHECK_Y2);
    check.lineTo(x + size * CHECK_X3, y + size * CHECK_Y3);
    g2.draw(check);
    g2.setStroke(new BasicStroke(STROKE_THIN, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g2.drawLine(
        (int) Math.round(x + size * BRAND_BAR_X1),
        (int) Math.round(y + size * BRAND_BAR_Y),
        (int) Math.round(x + size * BRAND_BAR_X2),
        (int) Math.round(y + size * BRAND_BAR_Y));
    g2.dispose();
  }

  private static void drawEmptyBadge(Graphics g, int x, int y, int size) {
    Graphics2D g2 = prepare((Graphics2D) g);
    g2.setColor(ThemeManager.selectedRowBackground());
    g2.fill(new Ellipse2D.Double(x + 1.0, y + 1.0, size - 2.0, size - 2.0));
    g2.setColor(ThemeManager.ACCENT_COLOR);
    g2.setStroke(new BasicStroke(STROKE_LARGE, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    Path2D check = new Path2D.Double();
    check.moveTo(x + size * CHECK_X1, y + size * CHECK_Y1);
    check.lineTo(x + size * CHECK_X2, y + size * CHECK_Y2);
    check.lineTo(x + size * CHECK_X3, y + size * CHECK_Y3);
    g2.draw(check);
    g2.dispose();
  }

  static Graphics2D prepare(Graphics2D source) {
    Graphics2D g2 = (Graphics2D) source.create();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    return g2;
  }

  static Color defaultFg() {
    Color fg = UIManager.getColor("Button.foreground");
    return fg != null ? fg : Color.DARK_GRAY;
  }

  static Color defaultMutedFg() {
    Color fg = UIManager.getColor("Label.disabledForeground");
    return fg != null ? fg : Color.GRAY;
  }

  abstract static class SizedIcon implements Icon {
    private final int size;

    SizedIcon(int size) {
      this.size = size;
    }

    @Override
    public int getIconWidth() {
      return size;
    }

    @Override
    public int getIconHeight() {
      return size;
    }
  }
}
