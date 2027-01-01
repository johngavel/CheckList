<!-- Copyright (c) 2026-2027 John J. Gavel | SPDX-License-Identifier: MIT -->

# Checklist — Project & GitHub Cheat Sheet

Quick reference for building, testing, signing, and releasing **Cascade Checklist**.

---

## 1. Repository & Key Locations
- **GitHub Repo:** `https://github.com/johngavel/CheckList` (`git@github.com:johngavel/CheckList.git`)
- **App Name / Android ID:** `Cascade Checklist` (`com.gavel.checklist`)
- **Local Repo:** `/home/user/Android/Checklist`
- **Desktop Data Dir:**
  - Linux: `~/.local/share/gavel-checklist/`
  - Windows: `%LOCALAPPDATA%\GavelChecklist\`
- **Android Keystore (outside repo):** `~/.config/checklist-signing/release.jks`
- **Android SDK (`ANDROID_HOME`):** `~/Android/Sdk`
- **Google Drive Sync Folder:** `/GavelChecklistData/`

---

## 2. Key Project Files
| File / Path | Purpose |
| :--- | :--- |
| `ci.sh` | Local CI/CD script (checks, Javadoc + builds `dist/` artifacts) |
| `update-deps.sh` | Local CI/CD script to update Android SDK and check Gradle/library updates |
| `build.gradle`, `settings.gradle` | Multi-module Gradle build (`:sync-core`, `:desktop-app`, `:android-app`) |
| `gradle.properties` | Single source for `appVersion` & `versionCode` |
| `build-number.properties` | *(Gitignored)* Auto-incremented local `buildNumber` (`appVersion+<buildNumber>`) |
| `local.properties` | *(Gitignored)* `sdk.dir=/home/user/Android/Sdk` |
| `keystore.properties` | *(Gitignored)* Keystore path & passwords for release APK signing |
| `.codespellrc` | Spellcheck configuration & ignore list |
| `.github/workflows/ci.yml` | Runs verification checks on every `push` to `main` |
| `.github/workflows/release.yml` | Runs on `v*` tags to build `.deb`, `.exe`, `.msi`, `.jar`, `.apk` & publish GitHub Release |
| `snap/snapcraft.yaml` | Ubuntu Software / Snap Store packaging manifest |
| `CHANGELOG.md` | Release notes for tagged versions |
| `LICENSE` | MIT License |
| `dist/` | *(Gitignored)* Packaged local outputs (`checklist-desktop.jar`, `.deb`, `checklist-android.apk`) |
| `build/docs/javadoc/` | *(Gitignored)* Complete unified HTML Javadoc (`:sync-core`, `:desktop-app`, `:android-app`, generated on every `./ci.sh` build) |
| `docs/REQUIREMENTS.md` | Functional & non-functional requirements |
| `docs/DESIGN.md` | Architecture, data model, sync protocol, UI & CI/CD design |
| `docs/CODING_STANDARDS.md` | Java, Android, formatting, testing, and security standards |
| `docs/IMPLEMENTATION_PLAN.md` | Phased plan (tooling, CI/CD, coding, testing, and deployment) |
| `docs/PLAY_STORE_RELEASE.md` | Google Play Store `.aab`, Play App Signing, and OAuth verification guide |
| `docs/PRIVACY_POLICY.md` | Privacy policy for public/Play Store distribution |
| `docs/TEST_PLAN.md` | Manual acceptance checklist (live Google Drive OAuth & installers) |
| `docs/TODO.md` | Local task list & backlog |

---

## 3. Daily Git Commands (Single-Branch `main` Workflow)
```bash
cd /home/user/Android/Checklist

# Check status & diff
git status
git diff

# Stage & commit
git add .
git commit -m "Describe your change"

# Push to GitHub (triggers .github/workflows/ci.yml)
git push origin main
```

---

## 4. Local Build, Format & Test Commands
```bash
# Run full local CI/CD (checks, Javadoc + build dist/ artifacts)
./ci.sh

# Generate complete Javadoc HTML only (build/docs/javadoc/index.html)
./gradlew generateJavadoc

# Update Android SDK & check Gradle/Java/Android dependency updates
./update-deps.sh

# Auto-format all Java files (Spotless)
./gradlew spotlessApply

# Run verification checks only (Spotless, Checkstyle, PMD, SpotBugs, Android Lint, all tests)
./gradlew check

# Build signed Android App Bundle (.aab) for Google Play Store
./gradlew :android-app:bundleRelease

# Run spellcheck manually
codespell

# Run Desktop app from fat-JAR
java -jar dist/checklist-desktop.jar

# Run Desktop headless smoke test
java -jar dist/checklist-desktop.jar --smoke-test

# On Windows host: start the Android 14 emulator and install the built APK
emulator -avd checklist_api34
adb install -r checklist-android.apk
```

---

## 5. Cutting an Official GitHub Release
Releases are triggered by **version tags** (`v*`), not by normal pushes to `main`:
1. Run `./ci.sh` locally and verify `docs/TEST_PLAN.md`.
2. Bump `appVersion` / `versionCode` in `gradle.properties` and update `CHANGELOG.md`.
3. Commit and push to `main`:
   ```bash
   git add gradle.properties CHANGELOG.md
   git commit -m "Release v1.0.0"
   git push origin main
   ```
4. Create and push the version tag (triggers `.github/workflows/release.yml`):
   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```
   GitHub Actions will build and attach the **Ubuntu `.deb`**, **Windows `.exe` & `.msi`**, `checklist-desktop.jar`, and **Android `.apk`** to the GitHub Release.

---

## 6. One-Time Local Setup (When Starting Implementation)
### Create Persistent Android Keystore
```bash
mkdir -p ~/.config/checklist-signing
keytool -genkeypair -v \
  -keystore ~/.config/checklist-signing/release.jks \
  -alias checklist \
  -keyalg RSA -keysize 2048 -validity 10000
```
*(Keep a backup of `release.jks` and its password in a safe place—your Android OAuth SHA-1 fingerprint and in-place APK updates depend on it.)*

### `local.properties` (repo root, gitignored)
```properties
sdk.dir=/home/user/Android/Sdk
```

### `keystore.properties` (repo root, gitignored)
```properties
storeFile=/home/user/.config/checklist-signing/release.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=checklist
keyPassword=YOUR_KEY_PASSWORD
```

### GitHub Actions Secrets (Optional, for signed APKs & bundled Desktop OAuth in GitHub Releases)
In **GitHub Repo → Settings → Secrets and variables → Actions**, add:
- `ANDROID_KEYSTORE_BASE64`: output of `base64 -w 0 ~/.config/checklist-signing/release.jks`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS` (`checklist`)
- `ANDROID_KEY_PASSWORD`
- `DESKTOP_OAUTH_CLIENT_JSON`: raw JSON contents of the Desktop `oauth-client.json` downloaded from Google Cloud Console (embedded into `.jar`, `.deb`, `.exe`, and `.msi` release builds)
