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
import com.google.android.gms.auth.GoogleAuthException;
import com.google.android.gms.auth.GoogleAuthUtil;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.Scope;
import java.io.IOException;
import java.util.Objects;

/** Google Sign-In OAuth token provider using {@code drive.file} scope on Android. */
@SuppressWarnings("deprecation")
public final class AndroidOAuthTokenProvider implements AuthTokenProvider {

  private final Context appContext;
  private final AndroidPreferences preferences;

  public AndroidOAuthTokenProvider(Context context, AndroidPreferences preferences) {
    this.appContext = context.getApplicationContext();
    this.preferences = Objects.requireNonNull(preferences, "preferences must not be null");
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
    GoogleSignInAccount account = GoogleSignIn.getLastSignedInAccount(appContext);
    return account != null && GoogleSignIn.hasPermissions(account, driveScope());
  }

  @Override
  public String getAccessToken() throws AuthException {
    GoogleSignInAccount account = GoogleSignIn.getLastSignedInAccount(appContext);
    if (account == null || account.getAccount() == null) {
      throw new AuthException("Google Drive is not connected on this device.");
    }
    Account androidAccount = account.getAccount();
    try {
      String token =
          GoogleAuthUtil.getToken(
              appContext, androidAccount, "oauth2:" + ChecklistConstants.DRIVE_FILE_SCOPE);
      if (token == null || token.isBlank()) {
        throw new AuthException("Failed to obtain Google Drive access token.");
      }
      return token;
    } catch (GoogleAuthException | IOException ex) {
      throw new AuthException(
          "Google Drive authorization expired or failed: " + ex.getMessage(), ex);
    }
  }

  public void recordConnectedAccount(GoogleSignInAccount account) {
    if (account != null) {
      preferences.setConnectedEmail(account.getEmail());
    }
  }

  public String connectedEmail() {
    GoogleSignInAccount account = GoogleSignIn.getLastSignedInAccount(appContext);
    if (account != null && account.getEmail() != null) {
      return account.getEmail();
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

  private static Scope driveScope() {
    return new Scope(ChecklistConstants.DRIVE_FILE_SCOPE);
  }
}
