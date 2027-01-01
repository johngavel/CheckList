/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.theme;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import java.awt.Color;
import java.awt.Image;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.UIManager;

/** Centralized FlatLaf theme, SteelBlue accent, rounded defaults, pill colors, and icons. */
public final class ThemeManager {

  public static final String ACCENT_HEX = "#4682B4";
  public static final Color ACCENT_COLOR = Color.decode(ACCENT_HEX);

  private static final int CORNER_ARC = 8;
  private static final int SCROLLBAR_WIDTH = 10;
  private static final String[] ICON_RESOURCES = {"/icons/icon-64.png", "/icons/icon.png"};

  private static final Color LIGHT_CANVAS = Color.decode("#EBF0F5");
  private static final Color LIGHT_CARD = Color.decode("#FFFFFF");
  private static final Color LIGHT_BORDER = Color.decode("#DCE1E8");
  private static final Color LIGHT_HOVER = Color.decode("#F3F6FA");
  private static final Color LIGHT_SELECT = Color.decode("#D6E6F7");
  private static final Color LIGHT_OVERDUE_BG = Color.decode("#FDE8E8");
  private static final Color LIGHT_OVERDUE_FG = Color.decode("#A61B1B");
  private static final Color LIGHT_SOON_BG = Color.decode("#FEF3C7");
  private static final Color LIGHT_SOON_FG = Color.decode("#92400E");
  private static final Color LIGHT_CHIP_BG = Color.decode("#EDF2F7");
  private static final Color LIGHT_CHIP_FG = Color.decode("#334155");
  private static final Color LIGHT_ACCENT_PILL_BG = Color.decode("#E0ECF7");
  private static final Color LIGHT_ACCENT_PILL_FG = Color.decode("#2B5B84");

  private static final Color DARK_CANVAS = Color.decode("#1E2024");
  private static final Color DARK_CARD = Color.decode("#26292E");
  private static final Color DARK_BORDER = Color.decode("#383D47");
  private static final Color DARK_HOVER = Color.decode("#2F333A");
  private static final Color DARK_SELECT = Color.decode("#2B4661");
  private static final Color DARK_OVERDUE_BG = Color.decode("#5B2323");
  private static final Color DARK_OVERDUE_FG = Color.decode("#FECACA");
  private static final Color DARK_SOON_BG = Color.decode("#574316");
  private static final Color DARK_SOON_FG = Color.decode("#FDE68A");
  private static final Color DARK_CHIP_BG = Color.decode("#343944");
  private static final Color DARK_CHIP_FG = Color.decode("#CBD5E1");
  private static final Color DARK_ACCENT_PILL_BG = Color.decode("#233A50");
  private static final Color DARK_ACCENT_PILL_FG = Color.decode("#93C5FD");

  private ThemeManager() {}

  /** Applies Light or Dark FlatLaf look-and-feel with modern rounded UI defaults. */
  public static void applyTheme(boolean dark) {
    FlatLaf.setGlobalExtraDefaults(Collections.singletonMap("@accentColor", ACCENT_HEX));
    configureUiDefaults();
    if (dark) {
      FlatDarkLaf.setup();
    } else {
      FlatLightLaf.setup();
    }
    FlatLaf.updateUI();
  }

  private static void configureUiDefaults() {
    UIManager.put("Button.arc", CORNER_ARC);
    UIManager.put("Component.arc", CORNER_ARC);
    UIManager.put("TextComponent.arc", CORNER_ARC);
    UIManager.put("ScrollBar.width", SCROLLBAR_WIDTH);
    UIManager.put("ScrollBar.showButtons", false);
    UIManager.put("TitlePane.unifiedBackground", true);
  }

  /** Styles a primary call-to-action button using SteelBlue accent styling. */
  public static void stylePrimaryButton(JButton button) {
    button.putClientProperty(
        FlatClientProperties.STYLE,
        "background: " + ACCENT_HEX + "; foreground: #FFFFFF; borderWidth: 0; font: bold");
  }

  /** Styles a flat borderless toolbar/navigation button with subtle hover highlight. */
  public static void styleToolbarButton(JButton button) {
    button.putClientProperty(
        FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
  }

  /** Returns {@code true} if Dark FlatLaf is currently active. */
  public static boolean isDarkActive() {
    return UIManager.getLookAndFeel() instanceof FlatDarkLaf;
  }

  public static Color canvasBackground() {
    return isDarkActive() ? DARK_CANVAS : LIGHT_CANVAS;
  }

  public static Color cardBackground() {
    return isDarkActive() ? DARK_CARD : LIGHT_CARD;
  }

  public static Color cardBorderColor() {
    return isDarkActive() ? DARK_BORDER : LIGHT_BORDER;
  }

  public static Color hoverRowBackground() {
    return isDarkActive() ? DARK_HOVER : LIGHT_HOVER;
  }

  public static Color selectedRowBackground() {
    return isDarkActive() ? DARK_SELECT : LIGHT_SELECT;
  }

  public static Color overduePillBackground() {
    return isDarkActive() ? DARK_OVERDUE_BG : LIGHT_OVERDUE_BG;
  }

  public static Color overduePillForeground() {
    return isDarkActive() ? DARK_OVERDUE_FG : LIGHT_OVERDUE_FG;
  }

  public static Color soonPillBackground() {
    return isDarkActive() ? DARK_SOON_BG : LIGHT_SOON_BG;
  }

  public static Color soonPillForeground() {
    return isDarkActive() ? DARK_SOON_FG : LIGHT_SOON_FG;
  }

  public static Color neutralChipBackground() {
    return isDarkActive() ? DARK_CHIP_BG : LIGHT_CHIP_BG;
  }

  public static Color neutralChipForeground() {
    return isDarkActive() ? DARK_CHIP_FG : LIGHT_CHIP_FG;
  }

  public static Color accentPillBackground() {
    return isDarkActive() ? DARK_ACCENT_PILL_BG : LIGHT_ACCENT_PILL_BG;
  }

  public static Color accentPillForeground() {
    return isDarkActive() ? DARK_ACCENT_PILL_FG : LIGHT_ACCENT_PILL_FG;
  }

  /** Loads multi-resolution application icons from classpath resources. */
  public static List<Image> loadAppIcons() {
    List<Image> icons = new ArrayList<>();
    for (String resource : ICON_RESOURCES) {
      try (InputStream stream = ThemeManager.class.getResourceAsStream(resource)) {
        if (stream != null) {
          icons.add(ImageIO.read(stream));
        }
      } catch (IOException ex) {
        return List.copyOf(icons);
      }
    }
    return List.copyOf(icons);
  }
}
