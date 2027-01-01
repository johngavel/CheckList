/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

/** Signals a non-auth transport, serialization, or protocol failure during Drive sync. */
public final class SyncException extends Exception {

  private final int httpStatus;

  /** Creates a {@code SyncException} with the given detail message. */
  public SyncException(String message) {
    this(message, -1, null);
  }

  /** Creates a {@code SyncException} with the given detail message and HTTP status code. */
  public SyncException(String message, int httpStatus) {
    this(message, httpStatus, null);
  }

  /** Creates a {@code SyncException} with a message and underlying cause. */
  public SyncException(String message, Throwable cause) {
    this(message, -1, cause);
  }

  private SyncException(String message, int httpStatus, Throwable cause) {
    super(message, cause);
    this.httpStatus = httpStatus;
  }

  /** Returns the HTTP status code associated with this error, or {@code -1} if unavailable. */
  public int httpStatus() {
    return httpStatus;
  }
}
