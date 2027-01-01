/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

/** Signals that authentication is missing, expired, or rejected by Google Drive. */
public final class AuthException extends Exception {

  /** Creates an {@code AuthException} with the given detail message. */
  public AuthException(String message) {
    super(message);
  }

  /** Creates an {@code AuthException} with a message and underlying cause. */
  public AuthException(String message, Throwable cause) {
    super(message, cause);
  }
}
