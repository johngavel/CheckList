/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.theme;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.Icon;

/** Crisp 14px navigation, category, project, and row-action vector icons. */
public final class NavIcons {

  private static final int SIZE = 14;
  private static final int SIZE_MICRO = 11;
  private static final int TEETH = 8;
  private static final float STROKE = 1.5f;
  private static final double MICRO_SCALE = 11.0 / 14.0;
  private static final double FOLDER_X1 = 1.5;
  private static final double FOLDER_X2 = 5.2;
  private static final double FOLDER_X3 = 6.6;
  private static final double FOLDER_X4 = 12.5;
  private static final double FOLDER_Y1 = 3.0;
  private static final double FOLDER_Y2 = 4.6;
  private static final double FOLDER_Y3 = 11.2;
  private static final double LAYER_Y1 = 3.2;
  private static final double LAYER_Y2 = 7.0;
  private static final double LAYER_Y3 = 10.8;
  private static final double LAYER_LEN = 7.0;
  private static final double LAYER_X1 = 2.0;
  private static final double LAYER_X2 = 3.8;
  private static final double LAYER_X3 = 5.5;
  private static final double NOTE_PAD = 2.5;
  private static final double NOTE_TOP = 1.5;
  private static final double NOTE_W = 9.0;
  private static final double NOTE_H = 11.0;
  private static final double NOTE_ARC = 2.0;
  private static final double NOTE_LX1 = 4.5;
  private static final double NOTE_LX2 = 9.5;
  private static final double NOTE_LY1 = 5.2;
  private static final double NOTE_LY2 = 7.8;
  private static final double SHORT_INSET = 1.5;
  private static final double CLOCK_PAD = 2.0;
  private static final double CLOCK_D = 10.0;
  private static final double REPEAT_ARC = 4.0;
  private static final double TICK_TOP = 1.8;
  private static final double CENTER = 7.0;
  private static final double HAND_Y = 4.2;
  private static final double HAND_X = 9.4;
  private static final double GEAR_R = 2.8;
  private static final double GEAR_OUTER = 5.4;
  private static final double GEAR_INNER = 3.9;
  private static final double INFO_DOT_R = 0.8;
  private static final double INFO_DOT_Y = 4.4;
  private static final double INFO_STEM_Y1 = 6.6;
  private static final double INFO_STEM_Y2 = 9.8;
  private static final double PEN_LOW = 11.2;
  private static final double PEN_HIGH = 2.8;
  private static final double PEN_OFFSET = 1.8;
  private static final double TRASH_TOP = 4.0;
  private static final double TRASH_BOT = 11.5;
  private static final double TRASH_L = 3.0;
  private static final double TRASH_R = 11.0;
  private static final double TRASH_LID = 5.5;
  private static final double TRASH_LID_Y = 2.2;
  private static final double TRASH_LID_R_INSET = 2.5;
  private static final double TRASH_TAPER = 0.6;
  private static final double TRASH_WALL_BOT_INSET = 1.6;

  private NavIcons() {}

  public static Icon folder() {
    return glyph((g2, x, y) -> drawFolder(g2, x, y, VectorIcons.defaultFg(), 1.0));
  }

  public static Icon folderMicro(Color color) {
    return new VectorIcons.SizedIcon(SIZE_MICRO) {
      @Override
      public void paintIcon(Component c, Graphics g, int x, int y) {
        Graphics2D g2 = prepareOutline(g, color);
        drawFolder(g2, x, y, color, MICRO_SCALE);
        g2.dispose();
      }
    };
  }

  public static Icon layers() {
    return glyph((g2, x, y) -> drawLayers(g2, x, y, ThemeManager.ACCENT_COLOR));
  }

  public static Icon note() {
    return glyph(NavIcons::drawNote);
  }

  public static Icon template() {
    return glyph(NavIcons::drawTemplate);
  }

  public static Icon repeat() {
    return glyph(NavIcons::drawRepeat);
  }

  public static Icon history() {
    return glyph(NavIcons::drawClock);
  }

  public static Icon gear() {
    return glyph(NavIcons::drawGear);
  }

  public static Icon info() {
    return glyph(NavIcons::drawInfo);
  }

  public static Icon pencil() {
    return glyph(NavIcons::drawPencil);
  }

  public static Icon trash() {
    return glyph(NavIcons::drawTrash);
  }

  private static Icon glyph(GlyphPainter painter) {
    return new VectorIcons.SizedIcon(SIZE) {
      @Override
      public void paintIcon(Component c, Graphics g, int x, int y) {
        Graphics2D g2 = prepareOutline(g, VectorIcons.defaultFg());
        painter.draw(g2, x, y);
        g2.dispose();
      }
    };
  }

  private static Graphics2D prepareOutline(Graphics g, Color color) {
    Graphics2D g2 = VectorIcons.prepare((Graphics2D) g);
    g2.setColor(color);
    g2.setStroke(new BasicStroke(STROKE, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    return g2;
  }

  private static void drawFolder(Graphics2D g2, int x, int y, Color color, double scale) {
    g2.setColor(color);
    Path2D p = new Path2D.Double();
    p.moveTo(x + FOLDER_X1 * scale, y + FOLDER_Y1 * scale);
    p.lineTo(x + FOLDER_X2 * scale, y + FOLDER_Y1 * scale);
    p.lineTo(x + FOLDER_X3 * scale, y + FOLDER_Y2 * scale);
    p.lineTo(x + FOLDER_X4 * scale, y + FOLDER_Y2 * scale);
    p.lineTo(x + FOLDER_X4 * scale, y + FOLDER_Y3 * scale);
    p.lineTo(x + FOLDER_X1 * scale, y + FOLDER_Y3 * scale);
    p.closePath();
    g2.draw(p);
  }

  private static void drawLayers(Graphics2D g2, int x, int y, Color color) {
    g2.setColor(color);
    g2.drawLine(
        (int) Math.round(x + LAYER_X1),
        (int) Math.round(y + LAYER_Y1),
        (int) Math.round(x + LAYER_X1 + LAYER_LEN),
        (int) Math.round(y + LAYER_Y1));
    g2.drawLine(
        (int) Math.round(x + LAYER_X2),
        (int) Math.round(y + LAYER_Y2),
        (int) Math.round(x + LAYER_X2 + LAYER_LEN),
        (int) Math.round(y + LAYER_Y2));
    g2.drawLine(
        (int) Math.round(x + LAYER_X3),
        (int) Math.round(y + LAYER_Y3),
        (int) Math.round(x + LAYER_X3 + LAYER_LEN),
        (int) Math.round(y + LAYER_Y3));
  }

  private static void drawNote(Graphics2D g2, int x, int y) {
    g2.draw(
        new RoundRectangle2D.Double(
            x + NOTE_PAD, y + NOTE_TOP, NOTE_W, NOTE_H, NOTE_ARC, NOTE_ARC));
    g2.drawLine(
        (int) Math.round(x + NOTE_LX1),
        (int) Math.round(y + NOTE_LY1),
        (int) Math.round(x + NOTE_LX2),
        (int) Math.round(y + NOTE_LY1));
    g2.drawLine(
        (int) Math.round(x + NOTE_LX1),
        (int) Math.round(y + NOTE_LY2),
        (int) Math.round(x + NOTE_LX2 - SHORT_INSET),
        (int) Math.round(y + NOTE_LY2));
  }

  private static void drawTemplate(Graphics2D g2, int x, int y) {
    g2.draw(
        new RoundRectangle2D.Double(
            x + CLOCK_PAD, y + CLOCK_PAD, CLOCK_D, CLOCK_D, NOTE_ARC, NOTE_ARC));
    g2.drawLine(
        (int) Math.round(x + NOTE_LX1),
        (int) Math.round(y + NOTE_LY1),
        (int) Math.round(x + NOTE_LX2),
        (int) Math.round(y + NOTE_LY1));
    g2.drawLine(
        (int) Math.round(x + NOTE_LX1),
        (int) Math.round(y + INFO_STEM_Y2 - SHORT_INSET),
        (int) Math.round(x + NOTE_LX2),
        (int) Math.round(y + INFO_STEM_Y2 - SHORT_INSET));
  }

  private static void drawRepeat(Graphics2D g2, int x, int y) {
    g2.draw(
        new RoundRectangle2D.Double(
            x + CLOCK_PAD, y + LAYER_Y1, CLOCK_D, LAYER_Y3 - LAYER_Y1, REPEAT_ARC, REPEAT_ARC));
    g2.drawLine(
        (int) Math.round(x + CENTER),
        (int) Math.round(y + TICK_TOP),
        (int) Math.round(x + HAND_X),
        (int) Math.round(y + LAYER_Y1));
  }

  private static void drawClock(Graphics2D g2, int x, int y) {
    g2.draw(new Ellipse2D.Double(x + CLOCK_PAD, y + CLOCK_PAD, CLOCK_D, CLOCK_D));
    g2.drawLine(
        (int) Math.round(x + CENTER),
        (int) Math.round(y + CENTER),
        (int) Math.round(x + CENTER),
        (int) Math.round(y + HAND_Y));
    g2.drawLine(
        (int) Math.round(x + CENTER),
        (int) Math.round(y + CENTER),
        (int) Math.round(x + HAND_X),
        (int) Math.round(y + LAYER_Y2 + 1.0));
  }

  private static void drawGear(Graphics2D g2, int x, int y) {
    double cx = x + CENTER;
    double cy = y + CENTER;
    g2.draw(new Ellipse2D.Double(cx - GEAR_R, cy - GEAR_R, 2 * GEAR_R, 2 * GEAR_R));
    for (int i = 0; i < TEETH; i++) {
      double angle = (2.0 * Math.PI * i) / TEETH;
      g2.drawLine(
          (int) Math.round(cx + Math.cos(angle) * GEAR_INNER),
          (int) Math.round(cy + Math.sin(angle) * GEAR_INNER),
          (int) Math.round(cx + Math.cos(angle) * GEAR_OUTER),
          (int) Math.round(cy + Math.sin(angle) * GEAR_OUTER));
    }
  }

  private static void drawInfo(Graphics2D g2, int x, int y) {
    g2.draw(new Ellipse2D.Double(x + CLOCK_PAD, y + CLOCK_PAD, CLOCK_D, CLOCK_D));
    g2.fill(
        new Ellipse2D.Double(
            x + CENTER - INFO_DOT_R, y + INFO_DOT_Y - INFO_DOT_R, 2 * INFO_DOT_R, 2 * INFO_DOT_R));
    g2.drawLine(
        (int) Math.round(x + CENTER),
        (int) Math.round(y + INFO_STEM_Y1),
        (int) Math.round(x + CENTER),
        (int) Math.round(y + INFO_STEM_Y2));
  }

  private static void drawPencil(Graphics2D g2, int x, int y) {
    Path2D pen = new Path2D.Double();
    pen.moveTo(x + PEN_HIGH, y + PEN_LOW);
    pen.lineTo(x + CLOCK_PAD + SHORT_INSET, y + INFO_STEM_Y2 - 1.0);
    pen.lineTo(x + HAND_X, y + PEN_HIGH);
    pen.lineTo(x + PEN_LOW, y + PEN_HIGH + PEN_OFFSET);
    pen.lineTo(x + FOLDER_X2, y + PEN_LOW);
    pen.closePath();
    g2.draw(pen);
  }

  private static void drawTrash(Graphics2D g2, int x, int y) {
    g2.drawLine(
        (int) Math.round(x + TRASH_L),
        (int) Math.round(y + TRASH_TOP),
        (int) Math.round(x + TRASH_R),
        (int) Math.round(y + TRASH_TOP));
    g2.drawLine(
        (int) Math.round(x + TRASH_LID),
        (int) Math.round(y + TRASH_LID_Y),
        (int) Math.round(x + TRASH_R - TRASH_LID_R_INSET),
        (int) Math.round(y + TRASH_LID_Y));
    Path2D bin = new Path2D.Double();
    bin.moveTo(x + TRASH_TOP, y + TRASH_TOP);
    bin.lineTo(x + TRASH_TOP + TRASH_TAPER, y + TRASH_BOT);
    bin.lineTo(x + TRASH_R - TRASH_WALL_BOT_INSET, y + TRASH_BOT);
    bin.lineTo(x + TRASH_R - 1.0, y + TRASH_TOP);
    g2.draw(bin);
  }

  @FunctionalInterface
  private interface GlyphPainter {
    void draw(Graphics2D g2, int x, int y);
  }
}
