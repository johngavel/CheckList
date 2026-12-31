/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.sync;

import android.accounts.Account;
import android.content.Context;
import com.gavel.checklist.android.app.AndroidPreferences;
import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.sync.AuthException;
import com.gavel.checklist.core.sync.AuthTokenProvider;
import com.gavel.checklist.core.sync.SyncException;
import com.google.android.gms.auth.GoogleAuthException;
import com.google.android.gms.auth.GoogleAuthUtil;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.Scope;
import java.io.IOException;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Google Sign-In OAuth token provider using {@code drive.file} scope on Android. */
@SuppressWarnings("deprecation")
public final class AndroidOAuthTokenProvider implements AuthTokenProvider {

  private static final Logger LOGGER = Logger.getLogger(AndroidOAuthTokenProvider.class.getName());
  private static final String OAUTH_SCOPE = "oauth2:" + ChecklistConstants.DRIVE_FILE_SCOPE;

  record AccountSnapshot(Account account, String email, boolean hasDriveScope) {
    AccountSnapshot(Account account, String email) {
      this(account, email, account != null);
    }
  }

  @FunctionalInterface
  interface TokenFetcher {
    String fetch(Account account, String scope) throws GoogleAuthException, IOException;
  }

  @FunctionalInterface
  interface TokenClearer {
    void clear(String token) throws GoogleAuthException, IOException;
  }

  private final Context appContext;
  private final AndroidPreferences preferences;
  private final Supplier<AccountSnapshot> accountLookup;
  private final TokenFetcher tokenFetcher;
  private final TokenClearer tokenClearer;

  public AndroidOAuthTokenProvider(Context context, AndroidPreferences preferences) {
    this(
        context,
        preferences,
        () -> toSnapshot(GoogleSignIn.getLastSignedInAccount(context.getApplicationContext())),
        (account, scope) ->
            GoogleAuthUtil.getToken(context.getApplicationContext(), account, scope),
        token -> GoogleAuthUtil.clearToken(context.getApplicationContext(), token));
  }

  AndroidOAuthTokenProvider(
      Context context,
      AndroidPreferences preferences,
      Supplier<AccountSnapshot> accountLookup,
      TokenFetcher tokenFetcher,
      TokenClearer tokenClearer) {
    this.appContext = context.getApplicationContext();
    this.preferences = Objects.requireNonNull(preferences, "preferences must not be null");
    this.accountLookup = Objects.requireNonNull(accountLookup);
    this.tokenFetcher = Objects.requireNonNull(tokenFetcher);
    this.tokenClearer = Objects.requireNonNull(tokenClearer);
  }

  private static AccountSnapshot toSnapshot(GoogleSignInAccount account) {
    if (account == null) {
      return null;
    }
    return new AccountSnapshot(
        account.getAccount(),
        account.getEmail(),
        GoogleSignIn.hasPermissions(account, new Scope(ChecklistConstants.DRIVE_FILE_SCOPE)));
  }

  public static GoogleSignInClient buildSignInClient(Context context) {
    Scope driveScope = new Scope(ChecklistConstants.DRIVE_FILE_SCOPE);
    GoogleSignInOptions options =
        new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(driveScope)
            .build();
    return GoogleSignIn.getClient(context, options);
  }

  @Override
  public boolean isConfigured() {
    AccountSnapshot snapshot = accountLookup.get();
    return snapshot != null && snapshot.account() != null && snapshot.hasDriveScope();
  }

  @Override
  public String getAccessToken() throws AuthException, SyncException {
    Account androidAccount =
        resolveAndroidAccount(accountLookup.get(), preferences.connectedEmail());
    if (androidAccount == null) {
      throw new AuthException("Google Drive is not connected on this device.");
    }
    return fetchToken(androidAccount);
  }

  private String fetchToken(Account androidAccount) throws AuthException, SyncException {
    try {
      String token = tokenFetcher.fetch(androidAccount, OAUTH_SCOPE);
      if (token == null || token.isBlank()) {
        throw new AuthException("Failed to obtain Google Drive access token.");
      }
      return token;
    } catch (GoogleAuthException ex) {
      throw new AuthException(
          "Google Drive authorization expired or failed: " + ex.getMessage(), ex);
    } catch (IOException ex) {
      throw new SyncException(
          "Transient network error obtaining Google Drive token: " + ex.getMessage(), ex);
    }
  }

  @Override
  public void invalidateAccessToken(String token) {
    if (token == null || token.isBlank()) {
      return;
    }
    try {
      tokenClearer.clear(token);
    } catch (GoogleAuthException | IOException ex) {
      LOGGER.log(Level.FINE, "Unable to clear cached OAuth token", ex);
    }
  }

  private static Account resolveAndroidAccount(AccountSnapshot snapshot, String savedEmail) {
    if (snapshot != null) {
      if (snapshot.account() != null) {
        return snapshot.account();
      }
      String email = snapshot.email();
      if (email != null && !email.isBlank()) {
        return new Account(email.trim(), GoogleAuthUtil.GOOGLE_ACCOUNT_TYPE);
      }
    }
    if (savedEmail != null && !savedEmail.isBlank()) {
      return new Account(savedEmail.trim(), GoogleAuthUtil.GOOGLE_ACCOUNT_TYPE);
    }
    return null;
  }

  public void recordConnectedAccount(GoogleSignInAccount account) {
    if (account != null) {
      preferences.setConnectedEmail(account.getEmail());
    }
  }

  public String connectedEmail() {
    AccountSnapshot snapshot = accountLookup.get();
    if (snapshot != null && snapshot.email() != null) {
      return snapshot.email();
    }
    return preferences.connectedEmail();
  }

  public void disconnect(Runnable onComplete) {
    preferences.setConnectedEmail(null);
    buildSignInClient(appContext)
        .signOut()
        .addOnCompleteListener(
            ignored -> {
              if (onComplete != null) {
                onComplete.run();
              }
            });
  }
}
