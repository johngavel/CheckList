<!-- Copyright (c) 2026 John J. Gavel | SPDX-License-Identifier: MIT -->

# Checklist — Implementation Plan

Phased execution plan from environment & CI/CD setup through coding, testing, and GitHub Release deployment.

---

## Phase 0 — Environment, Signing & Tooling Setup *(Complete on Ubuntu)*
**Goal:** Prepare the local Ubuntu 26.04.1 machine with all required free/open-source SDKs and persistent signing keys. *(Already installed: `git`, `curl`, `unzip`, `dpkg-deb`.)*

### Step 0.1 — Install OpenJDK 17, `fakeroot`, `codespell`, and Gradle
```bash
sudo apt update
sudo apt install -y openjdk-17-jdk fakeroot codespell gradle
```
- **What each provides:**
  - `openjdk-17-jdk`: `java`, `javac`, `jar`, `keytool`, and `jpackage`
  - `fakeroot`: Required by `jpackage` to build Ubuntu `.deb` packages without root
  - `codespell`: Local CI spellchecker
  - `gradle`: Bootstraps the pinned `./gradlew` wrapper in Phase 1
- **Verify:**
  ```bash
  java -version
  jpackage --version
  codespell --version
  gradle --version
  ```

### Step 0.2 — Install Android SDK Command-Line Tools
1. Download the latest Linux **Command line tools only** zip (`commandlinetools-linux-*_latest.zip`) from:
   https://developer.android.com/studio#command-line-tools-only
2. Extract directly into `~/Android/Sdk/cmdline-tools/latest` *(make sure `cmdline-tools/` lives inside `~/Android/Sdk/`, not directly under `~/Android/`)*:
   ```bash
   mkdir -p ~/Android/Sdk/cmdline-tools
   unzip ~/Downloads/commandlinetools-linux-*_latest.zip -d ~/Android/Sdk/cmdline-tools
   mv ~/Android/Sdk/cmdline-tools/cmdline-tools ~/Android/Sdk/cmdline-tools/latest
   ```
3. Add Android SDK environment variables to `~/.bashrc` and reload:
   ```bash
   cat << 'EOF' >> ~/.bashrc

   # Android SDK
   export ANDROID_HOME="$HOME/Android/Sdk"
   export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
   EOF
   source ~/.bashrc
   ```
4. **Verify:**
   ```bash
   which android           # should print: /home/user/Android/Sdk/cmdline-tools/latest/bin/android
   android --version
   ```

### Step 0.3 — Install Android 14 (API 34) Build Packages on Ubuntu
*(Because Ubuntu runs inside a VMware guest without `/dev/kvm` nested VT-x, the Android emulator cannot run inside the Ubuntu VM—only the build/test SDK packages are needed on Ubuntu, while the Android 14 emulator runs on the **Windows host**.)*

1. Install platform tools, API 34 SDK, and build tools on Ubuntu using Android CLI (`android sdk`, replacing deprecated `sdkmanager`):
   ```bash
   android sdk install \
     "platform-tools" \
     "platforms;android-34" \
     "build-tools;34.0.0"
   ```
   *(Verified installed: `platform-tools` 37.0.3, `platforms;android-34`, `build-tools;34.0.0`.)*
2. **Verify on Ubuntu:**
   ```bash
   adb version
   ```
3. **Android 14 Emulator Setup (on Windows Host):**
   - On the **Windows** host (which has native hardware acceleration via Windows Hypervisor Platform), install Android Studio or Windows Android SDK Command-Line Tools, install `platforms;android-34` + `system-images;android-34;google_apis;x86_64`, and create AVD `checklist_api34` (`pixel_6`) to run/test `checklist-android.apk` via `adb install -r`.

### Step 0.4 — Create Persistent Android Signing Keystore & Local Config Files
1. Generate the persistent release keystore **outside** the repository:
   ```bash
   mkdir -p ~/.config/checklist-signing
   keytool -genkeypair -v \
     -keystore ~/.config/checklist-signing/release.jks \
     -alias checklist \
     -keyalg RSA -keysize 2048 -validity 10000
   ```
   *(Back up `~/.config/checklist-signing/release.jks` and its password—your Android OAuth SHA-1 fingerprint and in-place APK updates depend on it.)*
2. Print and save your keystore's SHA-1 fingerprint for Google Cloud Android OAuth later:
   ```bash
   keytool -list -v -keystore ~/.config/checklist-signing/release.jks -alias checklist | grep SHA1
   ```
3. Create `/home/user/Checklist/local.properties` *(gitignored)*:
   ```properties
   # Copyright (c) 2026 John J. Gavel
   # SPDX-License-Identifier: MIT

   sdk.dir=/home/user/Android/Sdk
   ```
4. Create `/home/user/Checklist/keystore.properties` *(gitignored, `chmod 600`)*:
   ```properties
   # Copyright (c) 2026 John J. Gavel
   # SPDX-License-Identifier: MIT

   storeFile=/home/user/.config/checklist-signing/release.jks
   storePassword=YOUR_STORE_PASSWORD
   keyAlias=checklist
   keyPassword=YOUR_KEY_PASSWORD
   ```
5. **Verify keystore, permissions, and gitignore:**
   - Run `chmod 600 /home/user/Checklist/keystore.properties`
   - Verify `git check-ignore -v local.properties keystore.properties`
   - Verify `storePassword`, `keyAlias`, and `keyPassword` with `keytool -list` and a temporary `jarsigner` test JAR check (`rm -rf` temp dir afterward).

**Phase 0 Exit Criteria:** OpenJDK `17.0.21.1` (`java`, `javac`, `jpackage`, `keytool`, `jarsigner`), `codespell`, `gradle`, `fakeroot`, `adb` (`37.0.3`), `platforms;android-34`, `build-tools;34.0.0`, `local.properties`, `keystore.properties` (`-rw-------`), and `~/.config/checklist-signing/release.jks` are all verified on Ubuntu (`checklist_api34` AVD on Windows host deferred to Phase 4).

---

## Phase 1 — Gradle Multi-Module Skeleton & CI/CD Pipeline *(Complete)*
**Goal:** Stand up the pinned Gradle 8 wrapper, formatting, coding-standard enforcement, static analysis, spellcheck, packaging, and GitHub Actions workflows *before* writing feature code.

### Step 1.1 — Bootstrap Gradle 8 Wrapper & Root Configs *(Done)*
*(Ubuntu `apt` installs `Gradle 4.4.1`, which cannot run modern Java 17 / AGP 8 builds directly, so we generated a pinned Gradle `8.10.2` Wrapper first and regenerated its wrapper scripts using `8.10.2` directly.)*
1. Created `settings.gradle` (`:sync-core`, `:desktop-app`, `:android-app`) and generated `./gradlew`, `gradlew.bat`, and `gradle/wrapper/`.
2. Created `gradle.properties` (`appVersion=0.1.0`, `versionCode=1`, `android.useAndroidX=true`, `android.nonTransitiveRClass=true`, `-Xmx2048m`).
3. Created `CHANGELOG.md` and `.codespellrc` (`ignore-words-list = errorprone` for PMD's built-in `errorprone.xml` ruleset).
4. Configured local auto-incrementing `build-number.properties` (gitignored) in `build.gradle` + `ci.sh`, using `GITHUB_RUN_NUMBER` automatically in GitHub Actions.

### Step 1.2 — Static Analysis, Formatting & Coding-Standard Configs *(Done)*
1. Configured root `build.gradle` with **Java 17 toolchain**, **Spotless `6.25.0`** (Google Java Format `1.24.0` + `licenseHeader` for `.java` and `/* ... */` block headers for `.gradle`), **Checkstyle `10.20.2`**, **PMD `7.8.0`**, **SpotBugs `6.0.26`**, **JUnit `5.11.4`**, and **`com.github.ben-manes.versions` `0.51.0`** (`dependencyUpdates`).
2. Created `config/checkstyle/checkstyle.xml` + `config/checkstyle/suppressions.xml` enforcing:
   - Method LOC `≤ 40`, file LOC `≤ 400`, parameter count `≤ 5`, cyclomatic complexity `≤ 10`, nesting `≤ 3`
   - Standard Java naming (allowing `method_condition_result` underscores in `src/test/java`), no wildcard imports, Javadoc on public `sync-core` APIs, no empty `catch` blocks, no magic numbers in `src/main/java`
3. Created `config/pmd/ruleset.xml` enforcing:
   - Cyclomatic complexity `≤ 10`, cognitive complexity `≤ 15`, nesting depth `≤ 3`, empty `catch`, and unused locals/fields/methods

### Step 1.3 — Compilable Skeleton Modules (`:sync-core`, `:desktop-app`, `:android-app`) *(Done)*
1. **`:sync-core`:** `build.gradle`, `BuildInfo.java`, `BuildInfoTest.java`, and **ArchUnit `1.3.0`** `ModuleBoundaryTest.java` verifying zero Swing (`javax.swing`, `java.awt`), JavaFX, or Android (`android.*`, `androidx.*`) imports.
2. **`:desktop-app`:** `build.gradle` (Application + **Shadow `8.3.5`** → `dist/checklist-desktop.jar` + `jpackageDeb` / `jpackageWindows` tasks), `ThemeManager.java` (FlatLaf `3.5.4`, `#4682B4`), `Main.java` (`--smoke-test`), and `DesktopSmokeTest.java`.
3. **`:android-app`:** `build.gradle` (**AGP `8.7.3`**, `applicationId "com.gavel.checklist"`, `minSdk 26`, `targetSdk 34`, release signing via `keystore.properties` or `ANDROID_KEYSTORE_*` env vars, `packageApk`, Android Lint), `AndroidManifest.xml`, `colors.xml` (`#4682B4`), `strings.xml`, `themes.xml`, `MainActivity.java`, and **Robolectric `4.14.1`** `MainActivityTest.java` (SDK 34).
4. Removed starter `.gitkeep` placeholders and verified MIT copyright headers across all authored files.

### Step 1.4 — Local CI/CD (`./ci.sh`) & Maintenance (`./update-deps.sh`) Scripts *(Done)*
1. Created & verified **`ci.sh`**: increments `buildNumber`, runs `codespell`, verifies non-Java MIT headers across tracked and untracked non-ignored files, runs `./gradlew spotlessCheck checkstyleMain checkstyleTest pmdMain pmdTest spotbugsMain spotbugsTest :android-app:lint check`, builds `dist/checklist-desktop.jar`, `dist/cascade-checklist_0.1.0-1_amd64.deb`, and signed `dist/checklist-android.apk`, and runs `java -jar dist/checklist-desktop.jar --smoke-test`.
2. Created & verified **`update-deps.sh`**: runs `android update`, `android sdk update`, and `./gradlew dependencyUpdates`.

### Step 1.5 — GitHub Actions CI/CD Workflows *(CI Verified)*
1. Created **`.github/workflows/ci.yml`** (triggers on `push` to `main` & `workflow_dispatch`):
   - Installs JDK 17 and `codespell`, uses the preinstalled `$ANDROID_HOME` `sdkmanager` (`platform-tools`, `platforms;android-34`, `build-tools;34.0.0`).
   - Mirrors all Step 1.4 checks (`codespell`, copyright headers, `spotlessCheck`, `checkstyle`, `pmd`, `spotbugs`, `:android-app:lint`, `./gradlew check` incl. ArchUnit & Robolectric), builds `checklist-desktop.jar` stamped with `GITHUB_RUN_NUMBER`, and runs `--smoke-test`.
2. Created **`.github/workflows/release.yml`** (triggers on `v*` tags):
   - **`ubuntu-latest` job:** Runs verification, builds `checklist-desktop.jar`, Ubuntu `.deb` (`jpackage`), and Android `.apk` (signed using `ANDROID_KEYSTORE_*` GitHub Secrets if configured).
   - **`windows-latest` job:** Builds Windows `.exe` and `.msi` (`jpackage --type msi` for Microsoft Store ingestion).
   - **`release` job:** Creates the GitHub Release for the tag and attaches all 5 artifacts (`.deb`, `.exe`, `.msi`, `.jar`, `.apk`).

**Phase 1 Exit Criteria:** All met — `./ci.sh` and `./update-deps.sh` passed locally (`dist/` verified with runnable fat-JAR, Ubuntu `.deb`, signed `checklist-android.apk`, and `--smoke-test` exit `0`), and `.github/workflows/ci.yml` passed green on GitHub (`v0.1.0+2`, 95 tasks executed, `--smoke-test` exit `0`).

---

## Phase 2 — `sync-core` (Domain, Storage, Sync Engine & Core Tests)
**Goal:** Implement 100% of business logic, local persistence, and Google Drive sync in pure Java 17 (zero UI/Android dependencies).

1. **Domain models (`com.gavel.checklist.core.model`):**
   - `Project`, `Category` (`sortOrder`, `nextCategoryId`), `Task`, `CompletedLogEntry` (with `updatedAt` & `deleted` for Undo sync), `RecurringTask` (`RecurrenceFrequency`), `TaskTemplate` & `TemplateItem`, `Note`
   - All entities use UUID strings and UTC `Instant` timestamps
2. **Storage (`com.gavel.checklist.core.storage`):**
   - `JsonStore` using **Gson** (`schemaVersion: 1` wrapper, pretty-printed UTF-8, `.bak` backup before atomic `*.tmp` move)
   - 90-day tombstone pruning on save/sync
   - Lazy loading of `completed-<YYYY>.json` (current year loaded normally; past years on demand)
   - `SeedData` with deterministic UUIDs (`General`, `High/Medium/Low Priority`)
3. **Services (`com.gavel.checklist.core.service`, with Javadoc on public APIs):**
   - `ChecklistService` (CRUD, single-line & 200/500 char bounds, unique Project/Category names, delete-in-use guards, open task sorting `Category.sortOrder → Category.name → DueDate → Project.name → Title`, completion + `CompletionReceipt` + 50-entry session Undo stack)
   - `WaterfallValidator` (strictly increasing `sortOrder` & cycle prevention, bridge-on-delete)
   - `RecurrenceEngine` (catch-up per missed occurrence, `dueDate = null`, deterministic occurrence IDs, month-end clamping)
   - `LogExporter` (CSV and JSON export)
4. **Google Drive Sync (`com.gavel.checklist.core.sync`):**
   - `AuthTokenProvider` interface
   - `DriveHttpClient` (**OkHttp**, Drive REST API v3, `/GavelChecklistData/`, `drive.file` scope)
   - `DriveSyncEngine` (`projects.json` & `categories.json` synced first with name-dedup ID remapping, newer `updatedAt` wins across all state files & yearly logs, `schemaVersion` guard, single-flight coalescing)
5. **Testing Gate:**
   - **Unit tests (JUnit 5):** Waterfall validation, sorting, completion/undo, recurrence catch-up & month-end clamping, template apply + project override, note bounds, tombstone pruning, CSV/JSON export, and **ArchUnit / boundary check** (zero Swing/Android imports in `sync-core`)
   - **Integration & System tests:** Temp-dir JSON persistence + `OkHttp MockWebServer` **Two-Device Sync Simulation** (Desktop + Android offline edits, completions, undos, recurrences, and name-dedup merge)

**Exit Criteria:** `./gradlew :sync-core:check` passes with full unit, integration, and two-device sync simulation coverage.

---

## Phase 3 — `desktop-app` (Linux & Windows Swing + FlatLaf)
**Goal:** Build the cross-platform Desktop client and verify packaging & smoke tests.

1. **App shell, theme & reliability:**
   - `ThemeManager` (FlatLaf Light/Dark + centralized `SteelBlue` `#4682B4` accent) + `icon.png` / `icon.ico`
   - OS-aware data dir (`~/.local/share/gavel-checklist/` on Linux, `%LOCALAPPDATA%\GavelChecklist\` on Windows)
   - `desktop-settings.json` (theme, window size/position, collapsed category IDs)
   - Single-instance `.lock`, rotating `logs/checklist.log` (1 MB × 3 files), `--smoke-test` flag
2. **UI & interactions (`com.gavel.checklist.desktop.ui`):**
   - `MainFrame`: Top toolbar (`+ New Task`, `Undo`, `Notes`, `Templates`, `Recurring`, `Projects`, `Categories`, `Completed Log`, `Sync Now` + status label, `Settings`, `About`), Project/Category filters, collapsible Category sections, `Due Date | Project | Task` (`MM/DD/YYYY`, Red `<= today`, Yellow `<= +7 days`), empty states, keyboard shortcuts (`Ctrl+N`, `Ctrl+Z`, `F5`, `Enter`, `Esc`, `Delete`)
   - Dialogs: Task (`Today` / `+7 Days` / `Clear`), Notes (`X / 500` counter), Templates (+ Apply/Override Project), Recurring (`MM/DD/YYYY` + `Today`), Projects, Categories (+ live Waterfall Progression view), Completed Log (Year + Project filter + CSV/JSON Export), Settings (Connect/Disconnect Drive + Light/Dark), Help/About (version+buildNumber, MIT, Open Source Licenses, Quick Help, Open/Copy Diagnostic Log)
   - Midnight timer (re-evaluates recurring tasks & refreshes due-date colors)
   - Graceful shutdown (flushes pending debounced sync & releases `.lock`)
3. **Desktop OAuth & Background Sync:**
   - `DesktopOAuthTokenProvider` (`google-oauth-client-jetty` loopback OAuth2, `drive.file`, tokens in `<desktop-data-dir>/tokens/`)
   - `SwingWorker` background sync (launch, ~5–10s debounced edit, 5-min periodic, `Sync Now`)
4. **Testing Gate:**
   - `./ci.sh` passes, `java -jar dist/checklist-desktop.jar --smoke-test` passes, `jpackage` builds Ubuntu `.deb`

---

## Phase 4 — `android-app` (Java, API 26–34)
**Goal:** Build the Android client sharing `sync-core` and verify via Robolectric & Android 14 emulator.

1. **Android module & theme:**
   - `build.gradle` (AGP, `minSdk 26`, `targetSdk 34`, release keystore signing, Android Lint)
   - `res/values/colors.xml` (`accent = #4682B4`), `themes.xml`, adaptive launcher icon (`mipmap-*`)
2. **UI & screens (`com.gavel.checklist.android.ui`):**
   - `MainActivity`: Project/Category filters, `RecyclerView` with collapsible Category headers (persisted in `SharedPreferences`), empty states, sync status, `+` FAB, Undo/Sync toolbar actions
   - Overflow screens/dialogs: `Notes` (`X / 500` counter), `Templates` (+ Apply/Override), `Recurring Tasks`, `Projects`, `Categories` (+ Waterfall Progression), `Completed Log` (Year + Project filter + Storage Access Framework export), `Drive Settings`, `Help / About`
3. **Android OAuth & Background Sync:**
   - `AndroidOAuthTokenProvider` (Google Sign-In / Credential Manager with `drive.file`)
   - `ExecutorService` sync (launch/resume, ~5–10s debounced edit, 5-min periodic while open, optional 15-min `WorkManager`)
4. **Testing Gate:**
   - **Robolectric** JVM UI/system tests pass and `:android-app:lint` passes on Ubuntu; signed `dist/checklist-android.apk` installs and runs on the Windows-host `checklist_api34` emulator (`adb install -r checklist-android.apk`).

---

## Phase 5 — End-to-End Acceptance & Release Deployment
**Goal:** Verify live multi-device sync and publish the first official GitHub Release.

1. **Google Cloud Project setup:** Create one Google Cloud Project (`drive.file` scope) with Desktop and Android OAuth Client IDs (using `release.jks` SHA-1).
2. **Execute `docs/TEST_PLAN.md`:**
   - Verify live Desktop (Linux/Windows) ↔ Google Drive (`/GavelChecklistData/`) ↔ Windows-host Android 14 emulator (`checklist_api34`) sync, offline fallback, Undo across syncs, recurring midnight catch-up, templates, notes, and log exports.
   - Verify installing Ubuntu `.deb` locally (and Windows `.exe` on Windows).
3. **Publish `v1.0.0` GitHub Release:**
   - Update `appVersion` / `versionCode` in `gradle.properties` and `CHANGELOG.md`, commit & push to `main` (`ci.yml` green).
   - Tag and push `git tag v1.0.0 && git push origin v1.0.0` → `.github/workflows/release.yml` publishes Ubuntu `.deb`, Windows `.exe`, `checklist-desktop.jar`, and `checklist-android.apk`.

---

## Phase 6 — Public App Store Releases (Google Play, Microsoft Store, Ubuntu Snap Store)
**Goal:** Publish `Cascade Checklist` (`com.gavel.checklist`) across all three platform stores after v1 GitHub Releases are stable.

1. **Google Play Store (`android-app`, [PLAY_STORE_RELEASE.md](PLAY_STORE_RELEASE.md)):**
   - Build `.aab` (`./gradlew :android-app:bundleRelease` using `release.jks` as the Play upload key).
   - Add Google Play's App Signing SHA-1 to the Google Cloud Project Android OAuth Client ID, host [PRIVACY_POLICY.md](PRIVACY_POLICY.md), and complete Google OAuth verification for `drive.file`.
   - Upload 512×512 icon, 1024×500 feature graphic, emulator screenshots, Data Safety & Content Rating forms; complete the 14-day / 12-tester closed test, then promote to Production.
2. **Microsoft Store (`desktop-app` — Windows):**
   - Ensure `.github/workflows/release.yml` produces a Windows **`.msi`** (`jpackage --type msi`, silent `/qn` install/uninstall) alongside `.exe`.
   - Register in Microsoft Partner Center, submit the versioned HTTPS `.msi` release URL (`.../releases/download/v<ver>/CascadeChecklist-<ver>.msi`) or MSIX, link hosted [PRIVACY_POLICY.md](PRIVACY_POLICY.md), and upload store icons/screenshots.
3. **Ubuntu Software / Snap Store (`desktop-app` — Linux):**
   - Add `snap/snapcraft.yaml` bundling OpenJDK 17 + `checklist-desktop.jar` (or `jpackage` output), build with `snapcraft`, test locally (`snap install --dangerous`), and publish to the Snap Store.
