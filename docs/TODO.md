<!-- Copyright (c) 2026 John J. Gavel | SPDX-License-Identifier: MIT -->

# Checklist — TODO & Change Tracker

Local task list and backlog for the **Cascade Checklist** project.

## Next Up — Tooling & Environment Setup
*(Already installed on Ubuntu 26.04.1: `git`, `curl`, `unzip`, `dpkg-deb`)*

- [ ] **OpenJDK 17 & `fakeroot`** (provides `java`, `javac`, `keytool`, `jpackage`, and `.deb` packaging):
  ```bash
  sudo apt update && sudo apt install -y openjdk-17-jdk fakeroot
  ```
- [ ] **`codespell`** (local CI spellcheck):
  ```bash
  sudo apt install -y codespell
  ```
- [ ] **Gradle** (used to bootstrap the `./gradlew` wrapper):
  ```bash
  sudo apt install -y gradle
  ```
- [ ] **Android SDK + Platform 34 + Build Tools + Android 14 Emulator (`checklist_api34`)**:
  1. Download `commandlinetools-linux-*_latest.zip` from https://developer.android.com/studio#command-line-tools-only
  2. Extract and install packages:
     ```bash
     mkdir -p ~/Android/Sdk/cmdline-tools
     unzip ~/Downloads/commandlinetools-linux-*_latest.zip -d ~/Android/Sdk/cmdline-tools
     mv ~/Android/Sdk/cmdline-tools/cmdline-tools ~/Android/Sdk/cmdline-tools/latest
     ```
  3. Add to `~/.bashrc` (then `source ~/.bashrc`):
     ```bash
     export ANDROID_HOME="$HOME/Android/Sdk"
     export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
     ```
  4. Accept licenses, install Android 14 SDK + emulator image, and create AVD:
     ```bash
     yes | sdkmanager --licenses
     sdkmanager "platform-tools" "platforms;android-34" "build-tools;34.0.0" "emulator" "system-images;android-34;google_apis;x86_64"
     avdmanager create avd -n checklist_api34 -k "system-images;android-34;google_apis;x86_64" -d "pixel_6"
     ```
- [ ] **Local `local.properties`** (gitignored, at `/home/user/Checklist/local.properties`):
  ```properties
  sdk.dir=/home/user/Android/Sdk
  ```
- [ ] **Persistent Android signing keystore** (`~/.config/checklist-signing/release.jks` + `keystore.properties`):
  ```bash
  mkdir -p ~/.config/checklist-signing
  keytool -genkeypair -v -keystore ~/.config/checklist-signing/release.jks -alias checklist -keyalg RSA -keysize 2048 -validity 10000
  ```

## Requirements & Design
- [x] Define v1 checklist and item fields
- [x] Define Google Drive sync behavior and conflict resolution
- [x] Choose Desktop UI toolkit (Swing)

## `sync-core`
- [ ] Initialize Gradle multi-module build (`settings.gradle`, `build.gradle`)
- [ ] Add system-level tests (two-device sync simulation, Desktop `--smoke-test`, Android Robolectric UI tests, and `docs/TEST_PLAN.md`)
- [ ] Set up local CI/CD (`./ci.sh`, Spotless + `licenseHeader`, Checkstyle, PMD, SpotBugs, Android Lint, header check, `codespell`, Shadow fat-JAR, `jpackage`, signed release APK with persistent keystore, and `dist/` artifact packaging)
- [ ] Add GitHub Actions CI workflow (`.github/workflows/ci.yml` mirroring local verification on `push` to `main`) and tag-triggered release workflow (`.github/workflows/release.yml` for Ubuntu `.deb`, Windows `.exe` & `.msi`, fat-JAR, and Android `.apk`)
- [ ] Implement domain models (`Project`, `Category`, `Task`, `CompletedLogEntry`, `RecurringTask`, `TaskTemplate`, `TemplateItem`, `Note`)
- [ ] Implement services (`ChecklistService`, `WaterfallValidator`, `RecurrenceEngine`, `LogExporter`) with concise Javadoc on public APIs
- [ ] Implement local JSON storage repository (`JsonStore` atomic writes + `.bak` recovery, `schemaVersion: 1` wrapper, deterministic `SeedData`)
- [ ] Implement Google Drive API v3 sync engine (`DriveSyncEngine`, `DriveHttpClient`, `AuthTokenProvider`)
- [ ] Add unit tests for models, waterfall/sort-order, recurrence, templates, notes, storage, and sync/conflict logic

## `desktop-app`
- [ ] Set up `ThemeManager` (FlatLaf Light/Dark + `SteelBlue` `#4682B4` accent) and `SteelBlue` app icons (`icon.png`, `icon.ico`)
- [ ] Build `MainFrame` (toolbar, Project/Category filters, collapsible Category sections, `Due Date | Project | Task` with red/yellow cues)
- [ ] Build dialogs (Task, Notes with `X / 500` counter, Templates + Apply/Override, Recurring, Projects, Categories + Waterfall Progression, Completed Log + Year/Project filter + Export, Settings, Help / About with open-source licenses & quick help)
- [ ] Wire midnight recurrence/date re-evaluation, single-instance `.lock`, rotating diagnostic logging, keyboard shortcuts, persisted UI/collapse state, graceful shutdown sync flush, `--smoke-test` flag, `SwingWorker` background sync, and Desktop OAuth 2.0 flow

## `android-app`
- [ ] Set up Android module (`minSdk 26`, `targetSdk 34`), `SteelBlue` theme/colors, adaptive launcher icon, and persistent release keystore
- [ ] Build `MainActivity` (Project/Category filters, collapsible Category `RecyclerView`, Undo/Sync, `Notes`, `Templates`, `Recurring`, `Projects`, `Categories` + Waterfall Progression, `Completed Log` + Export, `Help / About`)
- [ ] Wire Google Sign-In / Credential Manager (`drive.file`), offline storage, Robolectric UI/system tests, and Android 14 emulator testing

## Release & Polish
- [ ] Add `CHANGELOG.md`, single-source versioning (`appVersion` / `versionCode` in `gradle.properties`), and auto-incrementing build numbers (`build-number.properties` locally, `GITHUB_RUN_NUMBER` in GitHub Actions)
- [ ] *(Public Release)* Publish to **Google Play Store** ([PLAY_STORE_RELEASE.md](PLAY_STORE_RELEASE.md): `.aab`, Play App Signing SHA-1, OAuth verification, hosted [PRIVACY_POLICY.md](PRIVACY_POLICY.md), graphics, closed test)
- [ ] *(Public Release)* Publish `desktop-app` to **Microsoft Store** (Windows `.msi`/MSIX + Privacy Policy) and **Ubuntu Snap Store** (`snap/snapcraft.yaml`)

## Ideas / Future
- [ ] *(Add new ideas or changes here)*

## Hypothetical
- [ ] **Arduino / MCU To-Do Server & Display (Direct Google Drive + `LibraryV2.0`):** New `/home/user/Arduino` project using `LibraryV2.0` (e.g., `GavelServerStandard` web UI for full task management) + an attached screen showing today's to-do list, authenticating directly with Google Drive via OAuth2/HTTPS to read/write `/GavelChecklistData/` JSON files.

## Done
- [x] Finalize [DESIGN.md](DESIGN.md)
- [x] Finalize [REQUIREMENTS.md](REQUIREMENTS.md)
- [x] Create `/home/user/Checklist` directory structure and initial docs
- [x] Initialize local Git repository and push to GitHub
- [x] Add `Checklist` to `/home/user/local/bin/repository.sh`
