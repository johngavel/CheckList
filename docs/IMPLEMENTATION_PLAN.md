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
3. Create `/home/user/Android/Checklist/local.properties` *(gitignored)*:
   ```properties
   # Copyright (c) 2026 John J. Gavel
   # SPDX-License-Identifier: MIT

   sdk.dir=/home/user/Android/Sdk
   ```
4. Create `/home/user/Android/Checklist/keystore.properties` *(gitignored, `chmod 600`)*:
   ```properties
   # Copyright (c) 2026 John J. Gavel
   # SPDX-License-Identifier: MIT

   storeFile=/home/user/.config/checklist-signing/release.jks
   storePassword=YOUR_STORE_PASSWORD
   keyAlias=checklist
   keyPassword=YOUR_KEY_PASSWORD
   ```
5. **Verify keystore, permissions, and gitignore:**
   - Run `chmod 600 /home/user/Android/Checklist/keystore.properties`
   - Verify `git check-ignore -v local.properties keystore.properties`
   - Verify `storePassword`, `keyAlias`, and `keyPassword` with `keytool -list` and a temporary `jarsigner` test JAR check (`rm -rf` temp dir afterward).

**Phase 0 Exit Criteria:** OpenJDK `17.0.21.1` (`java`, `javac`, `jpackage`, `keytool`, `jarsigner`), `codespell`, `gradle`, `fakeroot`, `adb` (`37.0.3`), `platforms;android-34`, `build-tools;34.0.0`, `local.properties`, `keystore.properties` (`-rw-------`), and `~/.config/checklist-signing/release.jks` are all verified on Ubuntu (`checklist_api34` AVD on Windows host deferred to Phase 4).

---

## Phase 1 — Gradle Multi-Module Skeleton & CI/CD Pipeline *(Complete)*
**Goal:** Stand up the pinned Gradle 9 wrapper, formatting, coding-standard enforcement, static analysis, spellcheck, packaging, and GitHub Actions workflows *before* writing feature code.

### Step 1.1 — Bootstrap Gradle 9 Wrapper & Root Configs *(Done)*
*(Ubuntu `apt` installs `Gradle 4.4.1`, which cannot run modern Java 17 / AGP 9 builds directly, so we use the pinned Gradle `9.6.0` Wrapper.)*
1. Created `settings.gradle` (`:sync-core`, `:desktop-app`, `:android-app`) and generated `./gradlew`, `gradlew.bat`, and `gradle/wrapper/`.
2. Created `gradle.properties` (`appVersion=0.1.0`, `versionCode=1`, `android.useAndroidX=true`, `android.nonTransitiveRClass=true`, `-Xmx2048m`).
3. Created `CHANGELOG.md` and `.codespellrc` (`ignore-words-list = errorprone` for PMD's built-in `errorprone.xml` ruleset).
4. Configured local auto-incrementing `build-number.properties` (gitignored) in `build.gradle` + `ci.sh`, using `GITHUB_RUN_NUMBER` automatically in GitHub Actions.

### Step 1.2 — Static Analysis, Formatting & Coding-Standard Configs *(Done)*
1. Configured root `build.gradle` with **Java 17 toolchain**, **Spotless `8.12.0`** (Google Java Format `1.24.0` + `licenseHeader` for `.java` and `/* ... */` block headers for `.gradle`), **Checkstyle `10.20.2`**, **PMD `7.8.0`**, **SpotBugs `6.5.15`**, **JUnit `5.11.4`**, and **`com.github.ben-manes.versions` `0.54.0`** (`dependencyUpdates`).
2. Created `config/checkstyle/checkstyle.xml` + `config/checkstyle/suppressions.xml` enforcing:
   - Method LOC `≤ 40`, file LOC `≤ 400`, parameter count `≤ 5`, cyclomatic complexity `≤ 10`, nesting `≤ 3`
   - Standard Java naming (allowing `method_condition_result` underscores in `src/test/java`), no wildcard imports, Javadoc on public `sync-core` APIs, no empty `catch` blocks, no magic numbers in `src/main/java`
3. Created `config/pmd/ruleset.xml` enforcing:
   - Cyclomatic complexity `≤ 10`, cognitive complexity `≤ 15`, nesting depth `≤ 3`, empty `catch`, and unused locals/fields/methods

### Step 1.3 — Compilable Skeleton Modules (`:sync-core`, `:desktop-app`, `:android-app`) *(Done)*
1. **`:sync-core`:** `build.gradle`, `BuildInfo.java`, `BuildInfoTest.java`, and **ArchUnit `1.3.0`** `ModuleBoundaryTest.java` verifying zero Swing (`javax.swing`, `java.awt`), JavaFX, or Android (`android.*`, `androidx.*`) imports.
2. **`:desktop-app`:** `build.gradle` (Application + **Shadow `9.6.1`** → `dist/checklist-desktop.jar` + `jpackageDeb` / `jpackageWindows` tasks), `ThemeManager.java` (FlatLaf `3.5.4`, `#4682B4`), `Main.java` (`--smoke-test`), and `DesktopSmokeTest.java`.
3. **`:android-app`:** `build.gradle` (**AGP `9.5.3`**, `applicationId "com.gavel.checklist"`, `minSdk 26`, `targetSdk 34`, release signing via `keystore.properties` or `ANDROID_KEYSTORE_*` env vars, `packageApk`, Android Lint), `AndroidManifest.xml`, `colors.xml` (`#4682B4`), `strings.xml`, `themes.xml`, `MainActivity.java`, and **Robolectric `4.14.1`** `MainActivityTest.java` (SDK 34).
4. Removed starter `.gitkeep` placeholders and verified MIT copyright headers across all authored files.

### Step 1.4 — Local CI/CD (`./ci.sh`) & Maintenance (`./update-deps.sh`) Scripts *(Done)*
1. Created & verified **`ci.sh`**: increments `buildNumber`, runs `codespell`, verifies non-Java MIT headers across tracked and untracked non-ignored files, runs `./gradlew spotlessCheck checkstyleMain checkstyleTest pmdMain pmdTest spotbugsMain spotbugsTest :android-app:lint check`, builds `dist/checklist-desktop.jar`, `dist/cascade-checklist_0.1.0-1_amd64.deb`, and signed `dist/checklist-android.apk`, and runs `java -jar dist/checklist-desktop.jar --smoke-test`.
2. Created & verified **`update-deps.sh`**: runs `android update`, `android sdk update`, and `./gradlew dependencyUpdates`.

### Step 1.5 — GitHub Actions CI/CD Workflows *(CI Verified)*
1. Created **`.github/workflows/ci.yml`** (triggers on `push` to `main` & `workflow_dispatch`):
   - Installs JDK 17 and `codespell`, uses the preinstalled `$ANDROID_HOME` `sdkmanager` (`platform-tools`, `platforms;android-34`, `build-tools;34.0.0`, `build-tools;36.0.0`).
   - Mirrors all Step 1.4 checks (`codespell`, copyright headers, `spotlessCheck`, `checkstyle`, `pmd`, `spotbugs`, `:android-app:lint`, `./gradlew check` incl. ArchUnit & Robolectric), builds `checklist-desktop.jar` stamped with `GITHUB_RUN_NUMBER`, and runs `--smoke-test`.
2. Created **`.github/workflows/release.yml`** (triggers on `v*` tags):
   - **`ubuntu-latest` job:** Runs verification, builds `checklist-desktop.jar`, Ubuntu `.deb` (`jpackage`), and Android `.apk` (signed using `ANDROID_KEYSTORE_*` GitHub Secrets if configured).
   - **`windows-latest` job:** Builds Windows `.exe` and `.msi` (`jpackage --type msi` for Microsoft Store ingestion).
   - **`release` job:** Creates the GitHub Release for the tag and attaches all 5 artifacts (`.deb`, `.exe`, `.msi`, `.jar`, `.apk`).

**Phase 1 Exit Criteria:** All met — `./ci.sh` and `./update-deps.sh` passed locally (`dist/` verified with runnable fat-JAR, Ubuntu `.deb`, signed `checklist-android.apk`, and `--smoke-test` exit `0`), and `.github/workflows/ci.yml` passed green on GitHub (`v0.1.0+2`, 95 tasks executed, `--smoke-test` exit `0`).

---

## Phase 2 — `sync-core` (Domain, Storage, Sync Engine & Core Tests) — **Completed**
**Goal:** Implement 100% of business logic, local persistence, and Google Drive sync in pure Java 17 (zero UI/Android dependencies, full Javadoc on public APIs, `≤ 40` LOC/method, `≤ 10` complexity).

### Step 2.1 — Domain Models, Validation & Constants (`com.gavel.checklist.core.model`) — *Completed*
1. **`ChecklistConstants`:** Named constants (`MAX_TITLE_LENGTH = 200`, `MAX_NOTE_LENGTH = 500`, `MAX_UNDO_STACK = 50`, `TOMBSTONE_RETENTION_DAYS = 90`, `SCHEMA_VERSION = 1`, `DRIVE_FOLDER_NAME = "GavelChecklistData"`, JSON filenames). Note: `ParameterNumber` in `config/checkstyle/checkstyle.xml` is scoped to `METHOD_DEF` so immutable record constructors remain ergonomic.
2. **`ValidationUtils`:** Shared helpers for `requireSingleLine` (trimmed, non-blank, ≤ 200 chars, no `\r`/`\n`), `requireNoteContent` (multi-line allowed, non-blank, ≤ 500 chars), `requireId`, and `requirePositive`.
3. **Entities & DTOs (UUID string `id`, UTC `Instant` `updatedAt`, `deleted` tombstone):**
   - `Project`, `Category` (`sortOrder`, `nextCategoryId`), `Task` (`dueDate` nullable `LocalDate`), `CompletedLogEntry` (name snapshots + `completedAt` + `updatedAt` + `deleted`), `RecurringTask` (`startDate`, `RecurrenceFrequency`, `customIntervalDays`, `nextRunDate`), `RecurrenceFrequency` (all 10 options), `TaskTemplate` & `TemplateItem` (`dueOffsetDays`), `Note` (`projectId` nullable, `categoryId` nullable — requires `projectId` if set), `SyncState`, `CompletionReceipt`.

### Step 2.2 — Storage Layer & Seed Data (`com.gavel.checklist.core.storage`) — *Completed*
1. **JSON & Schema Versioning:** `SchemaEnvelope<T>` (`schemaVersion`, `items`) + `SchemaVersionException` (thrown when remote/disk `schemaVersion > 1`) + Gson adapters for `Instant` (UTC ISO-8601) and `LocalDate` (`YYYY-MM-DD`).
2. **`JsonStore`:** Pretty-printed UTF-8 read/write; preserves `<file>.bak` before writing `*.tmp` and atomically moving/replacing target.
3. **`SeedData`:** Deterministic UUIDs (`UUID.nameUUIDFromBytes(...)`) for default `General` project and `High Priority` (`1`), `Medium Priority` (`2`), `Low Priority` (`3`) categories (`nextCategoryId = null` until linked in the waterfall)—seeded idempotently on first launch when project/category files do not yet exist.
4. **`LocalRepository`:** Manages `projects.json`, `categories.json`, `tasks.json`, `recurring-tasks.json`, `templates.json`, `notes.json`, `sync-state.json`, and **lazy** `completed-<YYYY>.json` (current year loaded for completions; historical years loaded on demand via `listCompletedLogYears()` / `loadCompletedLog(int year)`), applying 90-day tombstone pruning (`deleted && updatedAt < now - 90d`) on save/sync.

### Step 2.3 — Core Business Services (`com.gavel.checklist.core.service`, with Javadoc & `Clock` injection) — *Completed*
1. **`WaterfallValidator`:** Enforces `category.sortOrder < nextCategory.sortOrder` (guaranteeing cycle freedom), `insertBefore` / `insertAfter` (shifting downstream `sortOrder` values when needed), `moveEarlier` / `moveLater`, `detachCategory` (bridges `A → C`, sets `B.nextCategoryId = null`), `bridgeOnDelete`, and `buildChains()` for the live Waterfall Progression view.
2. **`RecurrenceEngine`:** `generateDueTasks(...)` evaluates `while (!nextRunDate.isAfter(today))` using injected `Clock`; supports all 10 frequencies (`DAILY`, `WEEKDAYS` Mon–Fri, `WEEKLY`, `BIWEEKLY`, `MONTHLY` +1m, `BIMONTHLY` +2m, `QUARTERLY` +3m, `SEMI_ANNUAL` +6m, `ANNUAL` +12m with `startDate` day-of-month clamping, and `CUSTOM_DAYS`); creates `Task` with `dueDate = null` and deterministic `UUID.nameUUIDFromBytes(recurringTaskId + ":" + nextRunDate)`.
3. **`LogExporter`:** Exports filtered `!deleted` `CompletedLogEntry` items (newest first) to RFC 4180 **CSV** (`MM/dd/yyyy HH:mm` local time), **JSON**, or **Markdown**.
4. **`ChecklistService`:** Public facade delegating across internal cohesive helpers (`CatalogAndWaterfallService`, `TaskLifecycleService`, `ScheduleAndNoteService`, `CatalogSupport`) with `RecurringTaskInput` / `TaskFilter`; coordinates CRUD across all entities (case-insensitive unique `Project.name`, `Category.name`, `TaskTemplate.name`; delete-in-use guards across open tasks, recurring tasks, templates, and notes), sorting (`Category.sortOrder → Category.name → DueDate → Project.name → Title`; Notes `Category → Project → Content` with `null` last), `applyTemplate(templateId, overrideProjectId)`, `completeTask(taskId)` (always logs step + advances or finishes + pushes `CompletionReceipt`), and `undoLastCompletion()` (50-entry session stack; sets `CompletedLogEntry.deleted = true` so undo survives syncs).

### Step 2.4 — Google Drive Sync Engine (`com.gavel.checklist.core.sync`) — *Completed*
1. **Interfaces & Exceptions:** `AuthTokenProvider` (`getAccessToken()`, `isConfigured()`), `AuthException`, `SyncException`, `SyncResult`.
2. **`DriveHttpClient`:** **OkHttp** REST v3 client (with injectable base URL for `MockWebServer`), finds/creates visible `/GavelChecklistData/` folder (`drive.file`), lists files, downloads media (`alt=media`), creates/updates JSON files via multipart upload.
3. **`DriveSyncEngine` (with `SyncMerger` & `SyncCollections`):** Single-flight coalesced sync (`projects.json` & `categories.json` synced **first** with `id` merge by newer `updatedAt` + case-insensitive name deduplication producing an ID-remapping table applied to `tasks`, `recurring-tasks`, `templates`, `notes`, `completed-<YYYY>.json`, and `category.nextCategoryId`), merges remaining entity files & yearly logs (`newer updatedAt wins`), enforces `schemaVersion` guard, prunes 90-day tombstones, and runs `RecurrenceEngine.generateDueTasks(...)` afterward.

### Step 2.5 — Testing Gate & Verification (`:sync-core`) — *Completed*
1. Added `com.squareup.okhttp3:mockwebserver:${rootProject.ext.okhttpVersion}` to `sync-core/build.gradle` `testImplementation`.
2. **Unit tests (JUnit 5 + `@TempDir` + fixed `Clock`):** `ValidationUtilsAndModelTest`, `JsonStoreAndSeedDataTest`, `WaterfallValidatorTest`, `RecurrenceEngineTest`, `ChecklistServiceTest`, `LogExporterTest`, `BuildInfoTest`, and ArchUnit `ModuleBoundaryTest`.
3. **Integration & System tests (`TwoDeviceSyncSimulationTest`):** Two independent `@TempDir` `LocalRepository` instances ("Desktop" & "Android") syncing against a stateful `MockWebServer` Drive mock—verifying offline edits, name-dedup ID remapping, Undo surviving sync, recurring catch-up without duplicates, `HTTP 401` -> `AuthException`, and higher `schemaVersion` abort.
4. Verified with `./ci.sh` locally (`codespell`, headers, Spotless, Checkstyle, PMD, SpotBugs, ArchUnit, `:sync-core:check`, `:desktop-app:check`, `:android-app:lint`, and full packaging).

**Phase 2 Exit Criteria:** All met — local `./ci.sh` verified green (`v0.1.0+17`, exit `0`) and `.github/workflows/ci.yml` passed on GitHub (`b9dade3`, `BUILD SUCCESSFUL in 3m 15s`, `95 actionable tasks: 95 executed`, `Smoke test passed: Cascade Checklist v0.1.0+5 accent=#4682B4`) with full unit, integration, and two-device sync simulation coverage in `:sync-core`.

---

## Phase 3 — `desktop-app` (Linux & Windows Swing + FlatLaf) — **Completed**
**Goal:** Build the cross-platform Desktop client (`≤ 40` LOC/method, `≤ 400` LOC/file, `≤ 10` complexity) and verify packaging & smoke tests.

### Step 3.1 — Dependencies, Icons, Shell & Reliability (`desktop-app`) — *Completed*
1. **Dependencies, SpotBugs DI filter & Icons:** Added `com.google.oauth-client:google-oauth-client-jetty:1.36.0`, scoped `config/spotbugs/exclude.xml` for UI constructor DI of `ChecklistService`, and generated `SteelBlue` `#4682B4` icons (`icon-64.png`, `icon.png`, `icon.ico`) in `desktop-app/src/main/resources/icons/` wired into `jpackage`.
2. **`AppPaths` & `DesktopSettingsStore`:** OS-aware data directory (`~/.local/share/gavel-checklist/` or `%LOCALAPPDATA%\GavelChecklist\`), `desktop-settings.json` persistence (Light/Dark theme, window size/`(X, Y)` bounds with `380×320` min size, collapsed category IDs).
3. **`DiagnosticLogManager` & `SingleInstanceLock`:** Rotating `logs/checklist.log` (`1 MB × 3` files, never logging tokens/secrets) and exclusive file lock (`.lock`) released cleanly on shutdown.
4. **`ThemeManager`, `VectorIcons` & `NavIcons`:** Centralized `ACCENT_HEX = "#4682B4"`, rounded FlatLaf Light/Dark styling, readable urgency/neutral pill colors, window icon loading, Java2D `appEmblem()`, status dots, and 14px navigation/filter/action/category/project outline icons.

### Step 3.2 — Google Drive OAuth & Background Sync (`com.gavel.checklist.desktop.sync`) — *Completed*
1. **`DesktopOAuthTokenProvider`:** Loopback `AuthorizationCodeFlow` OAuth 2.0 (`drive.file`) reading Desktop `oauth-client.json` (or env vars) and storing refresh tokens in `<desktop-data-dir>/tokens/`, plus `isConfigured()`, `connectInteractive()`, and `disconnect()`.
2. **`DesktopSyncController`:** Coordinates `DriveSyncEngine` on background `SwingWorker` threads for launch sync, ~6s debounced edit sync, 5-minute periodic sync, manual `Sync Now`, midnight recurrence/date rollover timer, `SyncStatusListener` callbacks (`Local-only`, `Syncing...`, `Synced`, `Offline`, `Auth Required`, `Update app required`), **Disconnect** (clears cached tokens while preserving local data), and graceful shutdown flush (flushing pending debounced sync or briefly awaiting an active `SyncWorker` up to `2.5s`).

### Step 3.3 — Main Window, Responsive Layout & Task Presentation (`com.gavel.checklist.desktop.ui`) — *Completed*
1. **`DateFormats`, `WrapLayout`, `TaskFilterHelper`, `TaskRowSupport` & `CategorySectionPanel`:** `MM/dd/yyyy` formatting/parsing, rounded elevated Category cards with `DUE | PROJECT | TASK` columns and urgency/neutral pills (Red `<= today`, Amber/Yellow `<= +7 days`), collapsible Category headers with layers icon and count badge (persisted in `desktop-settings.json`), project chips with `folderMicro`, whole-row mouse/hover forwarding (including child labels) with live `activeSelectedTaskId` highlighting (`4px` left `SteelBlue` strip + accent tint/border), toggle/background/`Esc` unselection, and wrapping filter/action bar with atomic `pairedControl` pairs (`Project` + dropdown, `Category` + dropdown, `Upcoming (7d)`, `Complete`, `Edit`, `Delete`).
2. **`MainFrame` & `MainFrameChrome`:** Quarter-screen minimum bounds (`380×320`, saved width/height/`(X, Y)` restored across launches), responsive header switching between full navigation bar and compact **`Menu ▾`** popup below `860px`, brand emblem + vector icons across toolbar/menu/filters/buttons, status bar (`Sync` + connection dot), empty state, and keyboard shortcuts (`Ctrl+N`, `Ctrl+Z`, `F5`, `Enter`, `Esc`, `Delete`).

### Step 3.4 — Management Dialogs (`com.gavel.checklist.desktop.ui.dialogs`) — *Completed*
1. **`DialogSupport`:** Shared modal helper (`Esc` close, error dialogs, form layout, clipboard/browser URL opening).
2. **`TaskDialog` & `NotesDialog`:** Task editor (`Today`/`+7 Days`/`Clear`) and multi-line Notes manager with live `X / 500` counter, filterable/sorted 3-mode scoping (stand-alone, project-only, project+category).
3. **`TemplatesDialog` & `RecurringTasksDialog`:** Template item builder + **Apply Template** with optional **Override Project**; recurring schedule manager covering all 10 frequencies + conditional `Every N days`.
4. **`ProjectsDialog` & `CategoriesDialog`:** Project CRUD, Category CRUD (`Sort Order`, `Next Category`), **Insert Before/After**, **Move Earlier/Later**, **Detach**, and live **Waterfall Progression** chains via `WaterfallValidator.buildChains(...)`.
5. **`CompletedLogDialog`, `SettingsDialog` & `HelpAboutDialog`:** Year + Project filter + read-only log table + CSV/JSON Export; Drive Connect/Disconnect & Light/Dark toggle; `Cascade Checklist v<appVersion>+<buildNumber>`, MIT License, **Get Android App** link, Open Source Licenses, Quick Help, and Diagnostic Log viewer/copy.

### Step 3.5 — Smoke Test, Desktop Tests & Verification — *Completed*
1. Updated `Main` to support headless `--smoke-test` exercising `DesktopSettingsStore`, `LocalRepository`, `ChecklistService`, and `ThemeManager` against a temporary directory.
2. Added JUnit 5 tests (`DesktopSmokeTest`, `DesktopSettingsAndLogTest`, `DateFormatsTest`) verifying settings persistence, file locking, rotating logger, date formatting/highlighting, and smoke execution.
3. Verified `./ci.sh` locally (`codespell`, headers, Spotless, Checkstyle, PMD, SpotBugs, Android Lint/tests, `:desktop-app:check`, `jpackageDeb`, `--smoke-test`, and `dist/` artifacts).

**Phase 3 Exit Criteria:** All met — local `./ci.sh` verified green (`v0.1.0+38`, exit `0`) and `.github/workflows/ci.yml` passed on GitHub (`c31eb3e`, `BUILD SUCCESSFUL in 3m 14s`, `96 actionable tasks: 96 executed`, `Smoke test passed: Cascade Checklist v0.1.0+6 accent=#4682B4`) with Desktop responsive UI, vector icons, paired filters, selection/unselection UX, OAuth sync, dialogs, and packaged artifacts verified; ready to begin Phase 4 (`android-app`).

---

## Phase 4 — `android-app` (Java, API 26–34) — **Completed (Ubuntu Build & Robolectric)**
**Goal:** Build the Android client sharing `sync-core` in full feature & visual parity with Desktop, verified via Robolectric & Android 14 emulator.

1. **Android module, theme & vector assets — *Completed*:**
   - Updated `build.gradle` and `android-app/build.gradle` with `androidx.work:work-runtime:2.9.1` and `com.google.android.gms:play-services-auth:21.3.0`.
   - Added Light (`values/colors.xml`) + Dark (`values-night/colors.xml`) palettes (`accent = #4682B4`), `Theme.Material3.DayNight.NoActionBar` (`themes.xml`), adaptive SteelBlue launcher icons (`mipmap-anydpi-v26/*`), and vector drawables (`ic_brand_emblem`, nav/filter/row glyphs, `bg_card`, `bg_pill`).
2. **UI & screens (`com.gavel.checklist.android.ui` & `dialogs`) — *Completed*:**
   - `MainActivity`, `ChecklistSectionAdapter`, and `UiFormatters`: Project, Category, and `Upcoming (7d)` filters; rounded collapsible Category cards (layers glyph, `<N> tasks` pill, persisted collapse state); red/amber due pills & project chips; check-circle completion; tap row to Edit; long-press/editor Delete; empty states; task summary & sync status dot; `+` FAB; Undo/Sync toolbar actions.
   - All secondary dialogs (`TaskEditorDialog`, `NotesDialog`, `TemplatesDialog`, `RecurringTasksDialog`, `ProjectsDialog`, `CategoriesDialog`, `CompletedLogDialog`, `SettingsDialog`, `HelpAboutDialog`, `DialogUiSupport`) including **Today/+7d/Clear**, `X / 500` counter + filtering, **Insert/Reorder/Detach/Waterfall Progression**, SAF CSV/JSON export, Light/Dark/System theme toggle, Desktop Companion link, and Diagnostic Log viewer/copy/share.
3. **Android OAuth, Logging & Background Sync (`app` & `sync`) — *Completed*:**
   - `ChecklistApp`, `AndroidPaths`, `AndroidPreferences`, and rotating `DiagnosticLogManager` (`logs/checklist.log`, `1 MB × 3` files).
   - `AndroidOAuthTokenProvider` (`drive.file` via `GoogleSignIn`), `AndroidSyncController` (`ExecutorService` + `Handler` 6s debounce, 5-min foreground periodic, midnight rollover, immediate one-time `WorkManager` flush when backgrounded with a pending debounce, and Disconnect clearing tokens while keeping local data), and 15-min `DriveSyncWorker` (`WorkManager`).
4. **Testing Gate:**
   - **Verified on Ubuntu & GitHub Actions:** Local `./ci.sh` (`v0.1.0+41`, exit `0`, signed `dist/checklist-android.apk` `5.8M`) and `.github/workflows/ci.yml` (`1fbdfc1`, `BUILD SUCCESSFUL in 2m 48s`, `96 actionable tasks: 96 executed`, `Smoke test passed: Cascade Checklist v0.1.0+8 accent=#4682B4`) both pass cleanly across `:android-app:lint`, Robolectric tests (`MainActivityTest`, `AndroidStorageAndLogTest`, `UiFormattersTest`), `:desktop-app:check`, and `:sync-core:check`.
   - **Latest Verified Baseline (`v0.1.3`):** Added [TRACEABILITY_MATRIX.md](TRACEABILITY_MATRIX.md), enforced the zero-warning / zero-deprecation CI gate (`warningsAsErrors = true` in `:android-app:lint`, Shadow `DuplicatesStrategy` fix, Gradle 10 deprecation cleanup, `io.github.ben-manes.versions` `0.67.0`), upgraded to **OpenJDK 21** (`JavaLanguageVersion.of(21)` / `VERSION_21`) + `compileSdk 36` + latest compatible libraries (`Checkstyle 14.5.0`, `ArchUnit 1.5.1`, `FlatLaf 3.8`, `JUnit 6.1.3`, `Robolectric 4.18.1`, `Gson 2.15.0`, `AppCompat 1.8.0`, `Material 1.14.0`, `WorkManager 2.12.0`, `OkHttp 4.12.1`, `google-oauth-client-jetty 1.40.0`) on Gradle `9.6.0` + `AGP 9.5.3`, and verified `./ci.sh` cleanly across **33 automated tests** and packaged `dist/` artifacts (`cascade-checklist_0.1.3-1_amd64.deb`, `checklist-desktop.jar`, `checklist-android.apk`).
   - **Pending Phase 5 device step:** Install `dist/checklist-android.apk` onto a physical Android device (or emulator) to complete `docs/TEST_PLAN.md` Sections 2.3–6.

---

## Phase 5 — End-to-End Acceptance & Release Deployment
**Goal:** Verify live multi-device sync and publish the first official GitHub Release.

1. **Google Cloud Project setup:** Create one Google Cloud Project (`drive.file` scope) with Desktop and Android OAuth Client IDs (using `release.jks` SHA-1).
2. **Execute `docs/TEST_PLAN.md`:**
   - Verify live Desktop (Linux/Windows) ↔ Google Drive (`/GavelChecklistData/`) ↔ physical Android device sync, Disconnect (tokens cleared, local data preserved), closing early before sync finishes, offline fallback, Undo across syncs, recurring midnight catch-up, templates, notes, and log exports.
   - Verify installing Ubuntu `.deb` locally and Windows `.exe` / `.msi` on Windows *(prereleases `v0.1.0`–`v0.1.3` published)*.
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
   - Add `snap/snapcraft.yaml` bundling OpenJDK 21 + `checklist-desktop.jar` (or `jpackage` output), build with `snapcraft`, test locally (`snap install --dangerous`), and publish to the Snap Store.
