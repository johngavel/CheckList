/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.model;

/**
 * Single task definition inside a reusable {@link TaskTemplate}.
 *
 * @param title single-line task title
 * @param projectId default project ID (can be overridden when applying the template)
 * @param categoryId initial category ID
 * @param dueOffsetDays optional due date offset in days from apply date ({@code null} = no due
 *     date)
 */
public record TemplateItem(
    String title, String projectId, String categoryId, Integer dueOffsetDays) {

  /** Validates fields for {@link TemplateItem}. */
  public TemplateItem {
    title = ValidationUtils.requireSingleLine(title, "TemplateItem title");
    projectId = ValidationUtils.requireId(projectId, "TemplateItem projectId");
    categoryId = ValidationUtils.requireId(categoryId, "TemplateItem categoryId");
    if (dueOffsetDays != null && dueOffsetDays < 0) {
      throw new IllegalArgumentException("TemplateItem dueOffsetDays must be >= 0");
    }
  }
}
