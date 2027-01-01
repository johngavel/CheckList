/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import com.gavel.checklist.core.model.Project;

/**
 * Result of sharing a {@link Project} via a dedicated Google Drive folder.
 *
 * @param project updated project carrying {@code sharedFolderId}
 * @param folderId Google Drive folder ID for the shared project space
 * @param shareUrl shareable Google Drive folder URL
 */
public record ShareProjectResult(Project project, String folderId, String shareUrl) {}
