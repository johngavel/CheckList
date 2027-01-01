<!-- Copyright (c) 2026-2027 John J. Gavel | SPDX-License-Identifier: MIT -->

# Checklist (`Cascade Checklist`)

Cross-platform **Cascade Checklist** application (Android `com.gavel.checklist` + Desktop for Linux and Windows) written in Java with local-first storage and optional Google Drive synchronization.

## Download & Install

Pre-built packages are published on the [**GitHub Releases (`latest`)**](https://github.com/johngavel/CheckList/releases/latest) page (all [**All Releases**](https://github.com/johngavel/CheckList/releases)):

| Platform | Download Location / Asset | Install / Run |
| :--- | :--- | :--- |
| **Windows (x64)** | Download `Cascade Checklist-<version>.exe` or `.msi` from [Latest Release](https://github.com/johngavel/CheckList/releases/latest) | Run either installer (no separate Java install required). |
| **Android (8.0+ / API 26+)** | Direct APK: [checklist-android.apk](https://github.com/johngavel/CheckList/releases/latest/download/checklist-android.apk) ([Latest Release](https://github.com/johngavel/CheckList/releases/latest)) | Open the `.apk` on your device to install (allow *Install unknown apps*), or run `adb install -r checklist-android.apk`. |
| **Linux (Ubuntu / Debian x64)** | Download `cascade-checklist_<version>_amd64.deb` from [Latest Release](https://github.com/johngavel/CheckList/releases/latest) | `sudo apt install ./cascade-checklist_*.deb` |
| **Cross-platform JAR** | Direct JAR: [checklist-desktop.jar](https://github.com/johngavel/CheckList/releases/latest/download/checklist-desktop.jar) ([Latest Release](https://github.com/johngavel/CheckList/releases/latest)) | Requires Java 21+: `java -Xms32m -Xmx128m -jar checklist-desktop.jar` |

*(Official **Google Play** [currently deferred], **Microsoft Store**, and **Ubuntu Snap Store** releases are planned after v1.0.0 stabilization — see `docs/PLAY_STORE_RELEASE.md` and `docs/IMPLEMENTATION_PLAN.md`.)*

### Optional Google Drive Sync
Cascade Checklist works offline out of the box with local JSON files and never requires an account to run.

#### For End Users (Windows, Linux & Android)
Official release builds bundle Cascade Checklist's Desktop OAuth client configuration at build time (Android uses the app's package signature), so **no Google Cloud Console setup or `oauth-client.json` file is required**:
1. Open **Settings → Connect Google Drive** (Desktop) or **Settings → Connect Drive** (Android).
2. Sign in with your Google account and grant permission for `/GavelChecklistData/`.
3. *(Pre-release / Testing note: While the Google Cloud OAuth Consent Screen is in **Testing** status before public verification, your Google account email must be added under **Test users** in the project's Google Cloud Console.)*

#### For Self-Builders & Custom OAuth Overrides
If you build from source without `DESKTOP_OAUTH_CLIENT_JSON` or want to use your own Google Cloud Project:
1. Create a Google Cloud Project at [Google Cloud Console](https://console.cloud.google.com/) and enable the **Google Drive API**.
2. Configure the **OAuth consent screen** (**External**, scope `https://www.googleapis.com/auth/drive`, and add your email + any shared-project collaborators under **Test users** while in Testing status).
3. Create a **Desktop app** OAuth Client ID, download the JSON, and either:
   - Place it at `~/.local/share/gavel-checklist/oauth-client.json` (Linux) or `%LOCALAPPDATA%\GavelChecklist\oauth-client.json` (Windows) — Gradle automatically embeds it into Desktop builds and the app also checks it at runtime as an override, **or**
   - Pass it via the `DESKTOP_OAUTH_CLIENT_JSON` build-time environment variable (or `CHECKLIST_GOOGLE_CLIENT_ID` / `CHECKLIST_GOOGLE_CLIENT_SECRET`).
4. For Android self-builds, add an **Android** OAuth Client ID (`com.gavel.checklist` + your keystore's SHA-1 fingerprint) in the **same** Google Cloud Project.

### Building From Source
Run the full local check and package suite on Linux:
```bash
./ci.sh
```
Outputs are written to `dist/` (`checklist-desktop.jar`, `cascade-checklist_*.deb`, and `checklist-android.apk`). On Windows, build native `.exe`/`.msi` installers with:
```bat
gradlew.bat :desktop-app:jpackageWindows
```

## Project Structure

- `docs/` — Requirements and architecture/design documentation
  - `docs/REQUIREMENTS.md` — Functional and non-functional requirements
  - `docs/DESIGN.md` — System architecture, data model, sync protocol, and UI design
  - `docs/TRACEABILITY_MATRIX.md` — End-to-end Requirements → Design → Code → Test traceability matrix
  - `docs/CODING_STANDARDS.md` — Java, Android, formatting, testing, and security standards
  - `docs/TEST_PLAN.md` — Manual end-to-end acceptance checklist
  - `docs/BUGS.md` — Tracked bugs, design mismatches, and resolved audit findings
  - `docs/IMPLEMENTATION_PLAN.md` — Phased plan covering CI/CD tools, coding, testing, and deployment
  - `docs/PLAY_STORE_RELEASE.md` — Guide for publishing `android-app` to the Google Play Store
  - `docs/PRIVACY_POLICY.md` — App privacy policy (local-first + `drive` scope)
  - `docs/CHEATSHEET.md` — Build, test, signing, Git, and GitHub Release command reference
  - `docs/TODO.md` — Local task list, planned changes, and backlog
- `THIRD_PARTY_NOTICES.md` — POM-verified runtime open-source library attributions
- `sync-core/` — Shared pure-Java library (data model, local storage, Google Drive API v3 sync engine)
- `desktop-app/` — Desktop Java application (Linux & Windows, Swing + FlatLaf)
- `android-app/` — Android application (`com.gavel.checklist`, Java / Android SDK)

## License
Licensed under the [MIT License](LICENSE).
