/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui;

import com.gavel.checklist.core.service.ChecklistService;
import com.gavel.checklist.desktop.app.DesktopSettings;
import com.gavel.checklist.desktop.sync.SyncStatusListener;
import com.gavel.checklist.desktop.theme.NavIcons;
import com.gavel.checklist.desktop.theme.ThemeManager;
import com.gavel.checklist.desktop.theme.VectorIcons;
import com.gavel.checklist.desktop.ui.dialogs.CategoriesDialog;
import com.gavel.checklist.desktop.ui.dialogs.CompletedLogDialog;
import com.gavel.checklist.desktop.ui.dialogs.HelpAboutDialog;
import com.gavel.checklist.desktop.ui.dialogs.NotesDialog;
import com.gavel.checklist.desktop.ui.dialogs.RecurringTasksDialog;
import com.gavel.checklist.desktop.ui.dialogs.TemplatesDialog;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GridBagLayout;
import java.awt.Taskbar;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.nio.file.Path;
import java.util.List;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRootPane;
import javax.swing.KeyStroke;
import javax.swing.UIManager;
import javax.swing.border.Border;

/**
 * Responsive header bar, overflow menu, footer bar, empty state, and shortcuts for {@link
 * MainFrame}.
 */
final class MainFrameChrome {

  private static final int COMPACT_BREAKPOINT_PX = 860;
  private static final int BAR_PAD_V = 6;
  private static final int BAR_PAD_H = 12;
  private static final int NAV_GAP = 4;
  private static final int EMPTY_GAP = 10;
  private static final int EMPTY_PAD = 32;
  private static final float EMPTY_HEADING_DELTA = 3.0f;
  private static final Color SYNC_GREEN = Color.decode("#22C55E");
  private static final Color SYNC_AMBER = Color.decode("#F59E0B");
  private static final Color SYNC_GRAY = Color.decode("#94A3B8");

  private MainFrameChrome() {}

  record ToolbarWidgets(JButton undoButton, JButton syncButton, JLabel syncStatusLabel) {}

  record ToolbarCallbacks(
      Runnable onNewTask,
      Runnable onUndo,
      Runnable onLocalEdit,
      Runnable onSyncNow,
      Runnable onOpenProjects,
      Runnable onOpenSettings) {}

  record ShortcutCallbacks(
      Runnable onNewTask,
      Runnable onUndo,
      Runnable onSyncNow,
      Runnable onEditSelected,
      Runnable onDeleteSelected,
      Runnable onClearSelection) {}

  /** Header wrapper switching smoothly between inline nav buttons and a compact menu button. */
  static final class ResponsiveHeader {
    private final JPanel panel;
    private final JPanel wideNav;
    private final JPanel wideRight;
    private final JButton menuButton;

    ResponsiveHeader(JPanel panel, JPanel wideNav, JPanel wideRight, JButton menuButton) {
      this.panel = panel;
      this.wideNav = wideNav;
      this.wideRight = wideRight;
      this.menuButton = menuButton;
    }

    JPanel panel() {
      return panel;
    }

    void updateWidth(int width) {
      boolean compact = width > 0 && width < COMPACT_BREAKPOINT_PX;
      wideNav.setVisible(!compact);
      wideRight.setVisible(!compact);
      menuButton.setVisible(compact);
      panel.revalidate();
    }

    void applyThemeBackground() {
      panel.setBackground(ThemeManager.cardBackground());
    }
  }

  static void applyWindowDefaults(JFrame frame, DesktopSettings settings) {
    frame.setMinimumSize(new Dimension(DesktopSettings.MIN_WIDTH, DesktopSettings.MIN_HEIGHT));
    frame.setSize(settings.windowWidth(), settings.windowHeight());
    if (settings.windowX() != null
        && settings.windowY() != null
        && TaskRowSupport.isVisibleOnAnyScreen(
            settings.windowX(),
            settings.windowY(),
            settings.windowWidth(),
            settings.windowHeight())) {
      frame.setLocation(settings.windowX(), settings.windowY());
    } else {
      frame.setLocationRelativeTo(null);
    }
    List<java.awt.Image> icons = ThemeManager.loadAppIcons();
    if (!icons.isEmpty()) {
      frame.setIconImages(icons);
      if (Taskbar.isTaskbarSupported()
          && Taskbar.getTaskbar().isSupported(Taskbar.Feature.ICON_IMAGE)) {
        Taskbar.getTaskbar().setIconImage(icons.get(icons.size() - 1));
      }
    }
  }

  static ResponsiveHeader buildHeader(
      Frame owner,
      Path dataDir,
      ChecklistService service,
      ToolbarWidgets widgets,
      ToolbarCallbacks callbacks) {
    JPanel bar = new JPanel(new BorderLayout(NAV_GAP, 0));
    bar.setBackground(ThemeManager.cardBackground());
    bar.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 2, 0, ThemeManager.ACCENT_COLOR),
            BorderFactory.createEmptyBorder(BAR_PAD_V, BAR_PAD_H, BAR_PAD_V, BAR_PAD_H)));

    JPanel left = buildPrimaryLeft(widgets, callbacks);
    JPanel wideNav = buildWideNav(owner, service, callbacks);
    JPanel wideRight = buildWideRight(owner, dataDir, callbacks.onOpenSettings());
    JButton menuButton = buildCompactMenuButton(owner, dataDir, service, callbacks);

    JPanel eastWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, NAV_GAP, 0));
    eastWrap.setOpaque(false);
    eastWrap.add(wideRight);
    eastWrap.add(menuButton);

    bar.add(left, BorderLayout.WEST);
    bar.add(wideNav, BorderLayout.CENTER);
    bar.add(eastWrap, BorderLayout.EAST);
    ResponsiveHeader header = new ResponsiveHeader(bar, wideNav, wideRight, menuButton);
    header.updateWidth(DesktopSettings.DEFAULT_WIDTH);
    return header;
  }

  private static JPanel buildPrimaryLeft(ToolbarWidgets widgets, ToolbarCallbacks callbacks) {
    JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, NAV_GAP, 0));
    left.setOpaque(false);
    JLabel brand = new JLabel(VectorIcons.appEmblem());
    brand.setToolTipText("Cascade Checklist");
    left.add(brand);

    JButton newBtn = new JButton("New Task", VectorIcons.plus(Color.WHITE));
    ThemeManager.stylePrimaryButton(newBtn);
    newBtn.addActionListener(ignored -> callbacks.onNewTask().run());
    left.add(newBtn);

    widgets.undoButton().setIcon(VectorIcons.undo());
    ThemeManager.styleToolbarButton(widgets.undoButton());
    widgets.undoButton().addActionListener(ignored -> callbacks.onUndo().run());
    left.add(widgets.undoButton());
    return left;
  }

  private record NavEntry(String wideLabel, String menuLabel, Icon icon, Runnable action) {}

  private static List<NavEntry> buildNavEntries(
      Frame owner, ChecklistService service, ToolbarCallbacks callbacks) {
    Runnable onEdit = callbacks.onLocalEdit();
    return List.of(
        new NavEntry(
            "Notes",
            "Notes",
            NavIcons.note(),
            () -> new NotesDialog(owner, service, onEdit).setVisible(true)),
        new NavEntry(
            "Templates",
            "Templates",
            NavIcons.template(),
            () -> new TemplatesDialog(owner, service, onEdit).setVisible(true)),
        new NavEntry(
            "Recurring",
            "Recurring Tasks",
            NavIcons.repeat(),
            () -> new RecurringTasksDialog(owner, service, onEdit).setVisible(true)),
        new NavEntry("Projects", "Projects", NavIcons.folder(), callbacks.onOpenProjects()),
        new NavEntry(
            "Categories",
            "Categories & Waterfall",
            NavIcons.layers(),
            () -> new CategoriesDialog(owner, service, onEdit).setVisible(true)),
        new NavEntry(
            "Log",
            "Completed Log",
            NavIcons.history(),
            () -> new CompletedLogDialog(owner, service).setVisible(true)));
  }

  private static JPanel buildWideNav(
      Frame owner, ChecklistService service, ToolbarCallbacks callbacks) {
    JPanel nav = new JPanel(new FlowLayout(FlowLayout.LEFT, NAV_GAP, 0));
    nav.setOpaque(false);
    for (NavEntry entry : buildNavEntries(owner, service, callbacks)) {
      nav.add(subtleButton(entry.wideLabel(), entry.icon(), entry.action()));
    }
    return nav;
  }

  private static JPanel buildWideRight(Frame owner, Path dataDir, Runnable onOpenSettings) {
    JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, NAV_GAP, 0));
    right.setOpaque(false);
    right.add(subtleButton("Settings", NavIcons.gear(), onOpenSettings));
    right.add(
        subtleButton(
            "About", NavIcons.info(), () -> new HelpAboutDialog(owner, dataDir).setVisible(true)));
    return right;
  }

  private static JButton buildCompactMenuButton(
      Frame owner, Path dataDir, ChecklistService service, ToolbarCallbacks callbacks) {
    JButton menuBtn = new JButton("Menu ▾");
    ThemeManager.styleToolbarButton(menuBtn);
    menuBtn.addActionListener(
        ignored -> {
          JPopupMenu menu = new JPopupMenu();
          for (NavEntry entry : buildNavEntries(owner, service, callbacks)) {
            addItem(menu, entry.menuLabel(), entry.icon(), entry.action());
          }
          menu.addSeparator();
          addItem(menu, "Settings", NavIcons.gear(), callbacks.onOpenSettings());
          addItem(
              menu,
              "Help / About",
              NavIcons.info(),
              () -> new HelpAboutDialog(owner, dataDir).setVisible(true));
          menu.show(menuBtn, 0, menuBtn.getHeight());
        });
    return menuBtn;
  }

  static Border statusBarBorder() {
    return BorderFactory.createCompoundBorder(
        BorderFactory.createMatteBorder(1, 0, 0, 0, ThemeManager.cardBorderColor()),
        BorderFactory.createEmptyBorder(BAR_PAD_V, BAR_PAD_H, BAR_PAD_V, BAR_PAD_H));
  }

  static JPanel buildStatusBar(JLabel summaryLabel, JButton syncBtn, JLabel syncStatusLabel) {
    JPanel footer = new JPanel(new BorderLayout());
    footer.setBackground(ThemeManager.cardBackground());
    footer.setBorder(statusBarBorder());
    Color muted = UIManager.getColor("Label.disabledForeground");
    if (muted != null) {
      summaryLabel.setForeground(muted);
    }
    footer.add(summaryLabel, BorderLayout.WEST);

    JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, BAR_PAD_V, 0));
    right.setOpaque(false);
    syncStatusLabel.setIcon(VectorIcons.statusDot(SYNC_GRAY));
    right.add(syncStatusLabel);
    syncBtn.setIcon(VectorIcons.sync());
    syncBtn.setToolTipText("Sync Now (F5)");
    ThemeManager.styleToolbarButton(syncBtn);
    right.add(syncBtn);
    footer.add(right, BorderLayout.EAST);
    return footer;
  }

  static Color statusColor(SyncStatusListener.SyncBannerState state) {
    return switch (state) {
      case SYNCED -> SYNC_GREEN;
      case SYNCING -> ThemeManager.ACCENT_COLOR;
      case OFFLINE, AUTH_REQUIRED, SCHEMA_UPGRADE_REQUIRED -> SYNC_AMBER;
      case LOCAL_ONLY -> SYNC_GRAY;
    };
  }

  static JPanel buildEmptyState(Runnable onNewTask) {
    JPanel wrapper = new JPanel(new GridBagLayout());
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
    box.add(Box.createRigidArea(new Dimension(0, EMPTY_GAP)));
    box.add(heading);
    box.add(Box.createRigidArea(new Dimension(0, BAR_PAD_V)));
    box.add(sub);
    box.add(Box.createRigidArea(new Dimension(0, BAR_PAD_H)));
    box.add(cta);
    wrapper.add(box);
    return wrapper;
  }

  static void registerShortcuts(JRootPane pane, ShortcutCallbacks callbacks) {
    bindShortcut(
        pane,
        "newTask",
        KeyStroke.getKeyStroke(KeyEvent.VK_N, InputEvent.CTRL_DOWN_MASK),
        callbacks.onNewTask());
    bindShortcut(
        pane,
        "undo",
        KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK),
        callbacks.onUndo());
    bindShortcut(pane, "syncNow", KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0), callbacks.onSyncNow());
    bindShortcut(
        pane,
        "editTask",
        KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0),
        () -> TaskRowSupport.runIfTaskFocused(callbacks.onEditSelected()));
    bindShortcut(
        pane,
        "deleteTask",
        KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0),
        () -> TaskRowSupport.runIfTaskFocused(callbacks.onDeleteSelected()));
    bindShortcut(
        pane,
        "clearSelection",
        KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
        callbacks.onClearSelection());
  }

  private static JButton subtleButton(String label, Icon icon, Runnable action) {
    JButton button = new JButton(label, icon);
    ThemeManager.styleToolbarButton(button);
    button.addActionListener(ignored -> action.run());
    return button;
  }

  private static void addItem(JPopupMenu menu, String label, Icon icon, Runnable action) {
    JMenuItem item = new JMenuItem(label, icon);
    item.addActionListener(ignored -> action.run());
    menu.add(item);
  }

  private static void bindShortcut(
      JComponent comp, String name, KeyStroke stroke, Runnable action) {
    comp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(stroke, name);
    comp.getActionMap()
        .put(
            name,
            new AbstractAction() {
              @Override
              public void actionPerformed(ActionEvent ignored) {
                action.run();
              }
            });
  }
}
