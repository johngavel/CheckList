/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

/** Signals a non-auth transport, serialization, or protocol failure during Drive sync. */
public final class SyncException extends Exception {

  /** Creates a {@code SyncException} with the given detail message. */
  public SyncException(String message) {
    super(message);
  }

  /** Creates a {@code SyncException} with a message and underlying cause. */
  public SyncException(String message, Throwable cause) {
    super(message, cause);
  }
}
