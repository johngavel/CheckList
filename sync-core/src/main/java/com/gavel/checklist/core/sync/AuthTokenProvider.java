/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

/** Provides a valid OAuth 2.0 Bearer token for Google Drive API calls. */
@FunctionalInterface
public interface AuthTokenProvider {

  /**
   * Returns an active OAuth access token, throws {@link AuthException} when signed out or
   * unauthorized, or throws {@link SyncException} on transient token-fetch failures.
   */
  String getAccessToken() throws AuthException, SyncException;

  /** Clears any platform-cached access token after an HTTP 401 unauthorized response. */
  default void invalidateAccessToken(String token) {}

  /** Returns {@code true} when OAuth client credentials are configured for this platform. */
  default boolean isConfigured() {
    return true;
  }
}
