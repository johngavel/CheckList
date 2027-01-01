/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.model;

/**
 * Receipt returned when completing a task step, enabling session-scoped Undo.
 *
 * @param taskId ID of the completed task
 * @param previousCategoryId category ID prior to completion
 * @param wasFinished {@code true} if completion removed the task from the open list
 * @param logEntryId ID of the created {@link CompletedLogEntry}
 * @param logYear calendar year of the {@code completed-<YYYY>.json} log file
 */
public record CompletionReceipt(
    String taskId,
    String previousCategoryId,
    boolean wasFinished,
    String logEntryId,
    int logYear) {}
