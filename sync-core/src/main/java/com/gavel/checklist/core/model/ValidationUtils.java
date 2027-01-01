/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.model;

/** Shared validation helpers enforcing non-blank, single-line, and bounded-length invariants. */
public final class ValidationUtils {

  private ValidationUtils() {}

  /**
   * Validates that {@code value} is non-null, non-blank, single-line, and within {@link
   * ChecklistConstants#MAX_TITLE_LENGTH}.
   *
   * @param value input text to validate
   * @param fieldName descriptive field name for error messages
   * @return trimmed single-line string
   */
  public static String requireSingleLine(String value, String fieldName) {
    if (value == null) {
      throw new IllegalArgumentException(fieldName + " must not be null");
    }
    String trimmed = value.trim();
    validateSingleLineContent(trimmed, fieldName);
    return trimmed;
  }

  private static void validateSingleLineContent(String trimmed, String fieldName) {
    if (trimmed.isEmpty()) {
      throw new IllegalArgumentException(fieldName + " must not be blank");
    }
    if (trimmed.indexOf('\n') >= 0 || trimmed.indexOf('\r') >= 0) {
      throw new IllegalArgumentException(fieldName + " must be a single line");
    }
    if (trimmed.length() > ChecklistConstants.MAX_TITLE_LENGTH) {
      throw new IllegalArgumentException(
          fieldName + " must not exceed " + ChecklistConstants.MAX_TITLE_LENGTH + " characters");
    }
  }

  /**
   * Validates multi-line note content is non-blank and within {@link
   * ChecklistConstants#MAX_NOTE_LENGTH}.
   *
   * @param content note text to validate
   * @return validated note content
   */
  public static String requireNoteContent(String content) {
    if (content == null) {
      throw new IllegalArgumentException("Note content must not be null");
    }
    if (content.trim().isEmpty()) {
      throw new IllegalArgumentException("Note content must not be blank");
    }
    if (content.length() > ChecklistConstants.MAX_NOTE_LENGTH) {
      throw new IllegalArgumentException(
          "Note content must not exceed " + ChecklistConstants.MAX_NOTE_LENGTH + " characters");
    }
    return content;
  }

  /**
   * Validates that a UUID/ID string is non-null and non-blank.
   *
   * @param id identifier value
   * @param fieldName descriptive field name for error messages
   * @return trimmed identifier
   */
  public static String requireId(String id, String fieldName) {
    if (id == null) {
      throw new IllegalArgumentException(fieldName + " must not be null");
    }
    String trimmed = id.trim();
    if (trimmed.isEmpty()) {
      throw new IllegalArgumentException(fieldName + " must not be blank");
    }
    return trimmed;
  }

  /**
   * Validates that an integer value is strictly positive ({@code >= 1}).
   *
   * @param value integer to check
   * @param fieldName descriptive field name for error messages
   * @return validated positive integer
   */
  public static int requirePositive(int value, String fieldName) {
    if (value < 1) {
      throw new IllegalArgumentException(fieldName + " must be at least 1");
    }
    return value;
  }
}
