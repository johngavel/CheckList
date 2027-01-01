/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.ui.dialogs;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.storage.SeedData;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** Headless verification for Pass-3 dialog guards (BUG-DESK-23). */
class ProjectsDialogGuardTest {

  private static final Instant T0 = Instant.parse("2026-12-23T12:00:00Z");

  @Test
  void canShareProject_blocksGeneralProjectAndBusyStates() {
    Project general = new Project(SeedData.GENERAL_PROJECT_ID, "General", null, T0, false);
    Project custom = new Project("p-custom", "Team", null, T0, false);
    assertFalse(ProjectsDialog.canShareProject(general, true, false));
    assertFalse(ProjectsDialog.canShareProject(null, true, false));
    assertFalse(ProjectsDialog.canShareProject(custom, false, false));
    assertFalse(ProjectsDialog.canShareProject(custom, true, true));
    assertTrue(ProjectsDialog.canShareProject(custom, true, false));
  }
}
