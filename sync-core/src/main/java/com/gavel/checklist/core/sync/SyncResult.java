/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import java.time.Instant;

/** Summary of a single Drive sync pass. */
public record SyncResult(
    boolean syncEnabled,
    Instant syncedAt,
    int filesSynced,
    int recurringGenerated,
    boolean coalescedRetry) {}
