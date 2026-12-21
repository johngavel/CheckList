/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

/** Provides a valid OAuth 2.0 Bearer token for Google Drive API calls. */
@FunctionalInterface
public interface AuthTokenProvider {

  /** Returns an active OAuth access token or throws {@link AuthException} when signed out. */
  String getAccessToken() throws AuthException;

  /** Returns {@code true} when OAuth client credentials are configured for this platform. */
  default boolean isConfigured() {
    return true;
  }
}
