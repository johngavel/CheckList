<!-- Copyright (c) 2026-2027 John J. Gavel | SPDX-License-Identifier: MIT -->

# Checklist — Google Play Store Release Guide

> **Note:** Public Google Play Store publication is currently **deferred**. Android test and production-preview builds are distributed via GitHub Releases, and Google Drive sync operates in Google Cloud OAuth Testing mode.

Step-by-step guide for publishing `android-app` to the **Google Play Store** (Phase 6, after v1 GitHub Releases are stable).

---

## 1. Google Play Console Account
1. Register a Google Play Developer account at [play.google.com/console](https://play.google.com/console) ($25 USD one-time fee).
2. Note the **Closed Testing** rule for personal accounts: at least **12 testers** must stay opted-in continuously for **14 days** before Production access is unlocked.

## 2. Build & Sign the Android App Bundle (`.aab`)
Google Play requires `.aab` (not `.apk`):
```bash
./gradlew :android-app:bundleRelease
```
- Output: `android-app/build/outputs/bundle/release/android-app-release.aab`
- Signed with your persistent upload key (`~/.config/checklist-signing/release.jks` via `keystore.properties`).
- **Play App Signing:** Opt into Play App Signing in Play Console. Copy Google Play's **App Signing Key SHA-1** from *Setup → App integrity* and add it as an **Android OAuth Client ID** in your **same Google Cloud Project** (alongside your local upload keystore SHA-1).

## 3. Google Cloud OAuth Verification (`drive`)
Before public users can sign in without an "Unverified app" warning (or if using restricted `drive` scope outside GCP Testing mode):
1. Switch your Google Cloud OAuth Consent Screen to **In Production**.
2. Host [PRIVACY_POLICY.md](PRIVACY_POLICY.md) and a project homepage (e.g., via GitHub Pages on `johngavel/CheckList`).
3. Verify domain ownership in **Google Search Console**.
4. Submit OAuth verification (plus CASA security assessment if publishing publicly with the restricted `drive` scope), including a short **screen-recording video** showing sign-in, `/GavelChecklistData/`, and shared project sync.

## 4. Store Listing & Compliance Forms
Prepare and upload in Play Console:
- **Graphics:**
  - App icon (`512 × 512` PNG)
  - Feature graphic (`1024 × 500` PNG)
  - Phone screenshots (minimum 2, e.g., captured from `checklist_api34` emulator)
- **Listing text:**
  - **App title:** `Cascade Checklist` *(17 chars, under 30-char limit)*
  - **Application ID:** `com.gavel.checklist`
  - **Short & full descriptions**, category (*Productivity*).
- **Forms:**
  - **Privacy Policy URL** (pointing to hosted `PRIVACY_POLICY.md`)
  - **Data Safety:** Declare optional Google Drive sync (`drive` scope), local-only without sign-in, no third-party sharing/ads/analytics
  - **Content Rating** questionnaire
  - **Target SDK:** Verify `targetSdk` meets Google Play's current annual API requirement (API 34/35+)

## 5. Rollout
1. Upload `.aab` to **Internal testing** → **Closed testing** (14 days / 12 testers for personal accounts).
2. Promote to **Production** once closed testing and OAuth verification are approved.
