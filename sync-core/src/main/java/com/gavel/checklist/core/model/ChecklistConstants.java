/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.model;

/** Shared constants for bounds, storage filenames, and Google Drive synchronization. */
public final class ChecklistConstants {

  /** Current JSON storage schema version. */
  public static final int SCHEMA_VERSION = 2;

  /** Maximum character length for single-line names and titles. */
  public static final int MAX_TITLE_LENGTH = 200;

  /** Maximum character length for multi-line short notes. */
  public static final int MAX_NOTE_LENGTH = 500;

  /** Maximum number of completion receipts retained in the session undo stack. */
  public static final int MAX_UNDO_STACK = 50;

  /** Days before soft-deleted tombstones are pruned during save or sync. */
  public static final int TOMBSTONE_RETENTION_DAYS = 90;

  /** Number of days ahead highlighted in yellow as upcoming due dates. */
  public static final int UPCOMING_DUE_DAYS = 7;

  /** Visible root folder name in Google Drive for synced JSON data. */
  public static final String DRIVE_FOLDER_NAME = "GavelChecklistData";

  /** Prefix used when creating dedicated shared Google Drive folders for a Project. */
  public static final String SHARED_FOLDER_PREFIX = "CascadeChecklist - ";

  /**
   * Google Drive OAuth scope allowing access to app folders and user-joined shared project folders.
   */
  public static final String DRIVE_SCOPE = "https://www.googleapis.com/auth/drive";

  /** JSON filename for a single shared project inside its shared Drive folder. */
  public static final String SHARED_PROJECT_FILE = "project.json";

  /** JSON filename for projects. */
  public static final String PROJECTS_FILE = "projects.json";

  /** JSON filename for global categories. */
  public static final String CATEGORIES_FILE = "categories.json";

  /** JSON filename for open tasks and task tombstones. */
  public static final String TASKS_FILE = "tasks.json";

  /** JSON filename for recurring task definitions. */
  public static final String RECURRING_TASKS_FILE = "recurring-tasks.json";

  /** JSON filename for reusable task templates. */
  public static final String TEMPLATES_FILE = "templates.json";

  /** JSON filename for short notes. */
  public static final String NOTES_FILE = "notes.json";

  /** JSON filename for local sync metadata (not uploaded to Google Drive). */
  public static final String SYNC_STATE_FILE = "sync-state.json";

  /** Filename prefix for yearly completion logs. */
  public static final String COMPLETED_LOG_PREFIX = "completed-";

  /** Standard JSON file extension. */
  public static final String JSON_EXTENSION = ".json";

  private ChecklistConstants() {}
}
