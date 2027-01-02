<!-- Copyright (c) 2026-2027 John J. Gavel | SPDX-License-Identifier: MIT -->

# Checklist — Architecture & Design

> Status: **v0.1.9 Active (Phase 5 Acceptance)** — `sync-core`, `desktop-app`, and `android-app` implemented & verified (including Two-User Shared Project Spaces, full entity add/edit/delete parity, and bundled Desktop OAuth); Phase 5 physical Android device & cross-device live Drive verification in progress.

---

## 1. System Architecture

### 1.1 Architecture Overview
Cascade Checklist follows an **offline-first, shared-core multi-module architecture** built in Java 21 with strict boundaries between platform UI layers and shared domain/storage/sync logic:

- **Platform UI & Shell (`desktop-app`, `android-app`):** Handle UI rendering (`Swing` + FlatLaf on Linux/Windows; Material 3 Android Views on Android), platform-specific theme/UI state (`desktop-settings.json` / `SharedPreferences`), file-system paths (`AppPaths` / `AndroidPaths`), rotating diagnostic logs, background timers (launch, 6s edit debounce, 5-minute periodic, midnight rollover, and early-close flush), and OAuth 2.0 sign-in (`DesktopOAuthTokenProvider` loopback flow vs. `AndroidOAuthTokenProvider` Google Sign-In).
- **Shared Core (`sync-core`):** Pure Java 21 library shared identically by Desktop and Android with zero Swing, AWT UI, or Android imports (enforced by ArchUnit). Owns all domain models, validation, waterfall rules (`WaterfallValidator`), recurring evaluation (`RecurrenceEngine`), completion log export (`LogExporter`), facade orchestration (`ChecklistService`), atomic local JSON persistence (`LocalRepository`, `JsonStore`, `SeedData`), and Google Drive REST v3 merge/sync (`DriveSyncEngine`, `DriveHttpClient`).
- **Local-First Storage & Optional Cloud Sync:** All mutations commit immediately and atomically (`*.tmp` + `.bak`) to local JSON files under `<app-data-dir>`. Google Drive sync is optional; when connected via `AuthTokenProvider` (`drive` scope), `DriveSyncEngine` synchronizes `/GavelChecklistData/` using newer-`updatedAt`-wins conflict resolution and automatic case-insensitive catalog deduplication.

### 1.2 System Architecture Diagram

```mermaid
flowchart TB
    subgraph Desktop["Desktop Client (desktop-app — Swing + FlatLaf)"]
        DUI["MainFrame & Dialogs"]
        DTheme["ThemeManager & DesktopSettingsStore"]
        DSync["DesktopSyncController (SwingWorker + Shutdown Flush)"]
        DAuth["DesktopOAuthTokenProvider (Loopback Jetty)"]
    end

    subgraph Android["Android Client (android-app — Views + Material 3)"]
        AUI["MainActivity, ui.screens.* & Dialogs"]
        APrefs["AndroidPreferences"]
        ASync["AndroidSyncController & DriveSyncWorker (WorkManager)"]
        AAuth["AndroidOAuthTokenProvider (Google Sign-In)"]
    end

    subgraph Core["Shared Pure-Java Core (sync-core — Zero UI Dependencies)"]
        Service["ChecklistService"]
        Domain["WaterfallValidator, RecurrenceEngine, LogExporter"]
        Repo["LocalRepository & JsonStore (Atomic .tmp/.bak + SeedData)"]
        Engine["DriveSyncEngine, PersonalSyncSupport, SharedProjectSync, SharedProjectRecovery, SharedCategorySync, SharedPartitionSync & SyncMerger"]
        Client["DriveHttpClient (OkHttp) & DriveIoSupport"]
        AuthIF["AuthTokenProvider (Interface)"]
    end

    LocalDisk[("Local Storage (<app-data-dir>/*.json)")]
    GDrive[("Google Drive API v3 (/GavelChecklistData/)")]

    DUI --> Service
    DUI --> DTheme
    DSync --> Service
    DSync --> Engine
    DAuth -.->|implements| AuthIF

    AUI --> Service
    AUI --> APrefs
    ASync --> Service
    ASync --> Engine
    AAuth -.->|implements| AuthIF

    Service --> Domain
    Service --> Repo
    Engine --> Repo
    Engine --> Client
    Client --> AuthIF
    Repo <--> LocalDisk
    Client <-->|drive HTTPS| GDrive
```

### 1.3 Repository Layout
```text
Checklist/
├── .github/workflows/
│   ├── ci.yml                  # Mirrors local ./ci.sh checks on every push to main
│   └── release.yml             # Tag-triggered (v*) build for .deb, .exe, .msi, .jar, .apk
├── docs/
│   ├── BUGS.md                 # Tracked bugs, design mismatches, and resolved audit findings
│   ├── CHEATSHEET.md
│   ├── CODING_STANDARDS.md
│   ├── DESIGN.md
│   ├── IMPLEMENTATION_PLAN.md
│   ├── PLAY_STORE_RELEASE.md   # Google Play Store (.aab) publishing & OAuth verification guide
│   ├── PRIVACY_POLICY.md       # Privacy policy for public / Play Store release
│   ├── REQUIREMENTS.md
│   ├── TEST_PLAN.md            # Manual end-to-end acceptance checklist (live Drive OAuth & installers)
│   ├── TODO.md
│   └── TRACEABILITY_MATRIX.md  # Requirements -> Design -> Code -> Test traceability mapping
├── gradle/wrapper/             # Pinned Gradle Wrapper (gradle-wrapper.jar + properties)
├── config/
│   ├── checkstyle/checkstyle.xml
│   ├── checkstyle/suppressions.xml
│   ├── licenses/APACHE-2.0.txt
│   ├── pmd/ruleset.xml
│   └── spotbugs/exclude.xml
├── snap/
│   ├── gui/                    # Snap desktop launcher entry & icon (cascade-checklist.desktop, cascade-checklist.png)
│   ├── local/cascade-checklist # Snap OpenJDK 21 launch script
│   └── snapcraft.yaml          # Ubuntu Software / Snap Store packaging manifest
├── sync-core/
│   ├── build.gradle
│   └── src/
│       ├── main/java/com/gavel/checklist/core/
│       │   ├── model/          # Project, Category, Task, RecurringTask, TaskTemplate, Note, CompletedLogEntry
│       │   ├── service/        # ChecklistService, CatalogAndWaterfallService, TaskLifecycleService, ScheduleAndNoteService, WaterfallValidator, RecurrenceEngine, LogExporter (CSV/JSON/Markdown)
│       │   ├── storage/        # JsonStore (atomic writes), LocalRepository, SeedData
│       │   └── sync/           # DriveSyncEngine, PersonalSyncSupport, SharedProjectSync, SharedProjectRecovery, SharedCategorySync, SharedPartitionSync, DriveHttpClient, DriveTransportSupport, DriveIoSupport, SyncMerger, AuthTokenProvider
│       └── test/java/com/gavel/checklist/core/   # Unit + integration tests (JUnit 6 + ArchUnit)
├── desktop-app/
│   ├── build.gradle            # Application + Shadow fat-JAR + jpackage config
│   └── src/
│       ├── main/java/com/gavel/checklist/desktop/
│       │   ├── Main.java       # App entry point + headless --smoke-test runner
│       │   ├── app/            # AppPaths, DesktopSettings, DesktopSettingsStore, DiagnosticLogManager, SingleInstanceLock
│       │   ├── sync/           # DesktopOAuthTokenProvider, DesktopSyncController, DesktopSyncSupport, DesktopSyncWorkers, SyncStatusListener
│       │   ├── theme/          # ThemeManager (FlatLaf Light/Dark + ACCENT_HEX), VectorIcons, NavIcons
│       │   └── ui/             # MainFrame, MainFrameChrome, CategorySectionPanel, RecurringSectionPanel, TaskRowSupport, TaskFilterHelper, WrapLayout, DateFormats
│       │       └── dialogs/    # Task, Notes, Templates, RecurringTasks, Projects, Categories, CompletedLog, Settings, HelpAbout, DialogSupport
│       ├── main/packaging/linux/  # Linux jpackage desktop entry (cascade-checklist.desktop)
│       ├── main/resources/icons/  # SteelBlue app icons (icon-64.png, icon.png, icon.ico)
│       └── test/java/com/gavel/checklist/desktop/  # Headless sync, UI, settings, log, and smoke tests
├── android-app/
│   ├── build.gradle            # AGP (applicationId "com.gavel.checklist", minSdk 26, targetSdk 34), signing config, Android Lint
│   └── src/
│       ├── main/AndroidManifest.xml
│       ├── main/java/com/gavel/checklist/android/
│       │   ├── MainActivity.java
│       │   ├── MainActivityDialogRouter.java
│       │   ├── app/            # ChecklistApp, AndroidPaths, AndroidPreferences, DiagnosticLogManager
│       │   ├── sync/           # AndroidOAuthTokenProvider (Google Sign-In), AndroidSyncController, AndroidSyncSupport, SyncSlotTracker, DriveSyncWorker, SyncStatusListener
│       │   └── ui/             # ChecklistSectionAdapter, UiFormatters, screens/ (Activities & RecyclerView adapters: RecurringTasksActivity, NotesActivity, CompletedLogActivity, TemplatesActivity, TemplateDetailActivity, CategoriesActivity, ProjectsActivity, SettingsActivity, HelpAboutActivity, TextViewerActivity, BaseScreenActivity), dialogs/ (TaskEditor, Notes, Templates, RecurringTasks, Projects, Categories, CompletedLog, Settings, HelpAbout, DialogUiSupport)
│       ├── main/res/           # layouts, menus, vector drawables, dimens.xml, xml/*, values/ + values-night/ colors & DayNight theme (#4682B4), mipmap-* adaptive icons
│       └── test/java/com/gavel/checklist/android/  # Robolectric MainActivity, adapter, dialogs, sync, storage, and formatter tests
├── build.gradle                # Root Gradle config (Spotless, SpotBugs, shared Java 21 toolchain)
├── settings.gradle             # Includes :sync-core, :desktop-app, :android-app
├── gradle.properties           # JVM args, AndroidX flags, single-source appVersion & versionCode
├── gradlew / gradlew.bat       # Gradle Wrapper scripts (Linux & Windows)
├── build-number.properties     # Gitignored local auto-incrementing buildNumber counter
├── ci.sh                       # Local CI/CD entry point (checks + dist/ packaging)
├── update-deps.sh              # Local CI/CD maintenance script (Android SDK + Gradle/library update check)
├── .codespellrc                # Spellcheck config / ignore words
├── .gitignore
├── CHANGELOG.md                # Release notes for GitHub Releases
├── LICENSE                     # MIT License
├── THIRD_PARTY_NOTICES.md    # POM-verified runtime open-source library attributions
└── dist/                       # Gitignored local build artifacts (.jar, .deb/.exe, .apk)
```

### 1.4 Dependency Rules
- `desktop-app` → depends on `sync-core`
- `android-app` → depends on `sync-core`
- `sync-core` → **zero** Swing, JavaFX, or Android SDK dependencies (fully unit-testable on the JVM), with concise **Javadoc** on all public service/sync interfaces (`ChecklistService`, `DriveSyncEngine`, `AuthTokenProvider`).

### 1.5 External Toolset & Local Environment Locations (Outside Repo)
- **OpenJDK 21:** `/usr/lib/jvm/java-21-openjdk-amd64` (provides `java`, `javac`, `jar`, `jpackage`)
- **Gradle:** Pinned via `./gradlew` (no global Gradle install strictly required once wrapper is generated)
- **Android SDK (`ANDROID_HOME`):** `~/Android/Sdk` on Ubuntu (`platform-tools/adb`, `platforms/android-34`, `platforms/android-36`, `build-tools/34.0.0`, `build-tools/36.0.0`), referenced by gitignored `local.properties` (`sdk.dir=...`). The Android 14 (`android-34` Google APIs) `checklist_api34` emulator runs on the **Windows host** (since the Ubuntu VMware guest lacks `/dev/kvm`).
- **Spellcheck (`codespell`):** `/usr/bin/codespell` (or `~/.local/bin/codespell`)
- **Local Signing & OAuth Secrets (never committed):**
  - Android persistent keystore: `~/.config/checklist-signing/release.jks` + `keystore.properties`
  - Desktop OAuth client & refresh tokens: release builds inject `DESKTOP_OAUTH_CLIENT_JSON` at build time; local overrides read `<desktop-data-dir>/oauth-client.json` (or env vars) and store refresh tokens under `<desktop-data-dir>/tokens/`

---

## 2. Domain Data Model (`sync-core`)

All entities use UUID strings for `id` and UTC ISO-8601 timestamps (`Instant` / `2026-12-17T21:00:00Z`) for `updatedAt`. Timestamps are captured from the system clock in UTC (for timezone-safe sync) and automatically displayed and evaluated (`today`, current log year) using the device's system timezone (`ZoneId.systemDefault()`)—no manual timezone setting required.

### 2.1 `Project`
| Field | Type | Notes |
| :--- | :--- | :--- |
| `id` | `String` (UUID) | Primary key |
| `name` | `String` | Non-empty display name (unique, case-insensitive) |
| `sharedFolderId` | `String` (nullable) | Shared Google Drive folder ID (`schemaVersion = 2`); `null` = private project in `/GavelChecklistData/` |
| `updatedAt` | `Instant` | Last modification timestamp |
| `deleted` | `boolean` | Tombstone flag for sync |

### 2.2 `Category` (Global)
| Field | Type | Notes |
| :--- | :--- | :--- |
| `id` | `String` (UUID) | Primary key |
| `name` | `String` | Non-empty display name (unique, case-insensitive) |
| `sortOrder` | `int` | Priority/display order (lower = higher priority) |
| `nextCategoryId` | `String` (nullable UUID) | Next stage in waterfall; `null` = final stage |
| `updatedAt` | `Instant` | Last modification timestamp |
| `deleted` | `boolean` | Tombstone flag for sync |

### 2.3 `Task` (Open Task List)
| Field | Type | Notes |
| :--- | :--- | :--- |
| `id` | `String` (UUID) | Primary key |
| `title` | `String` | Non-empty task description |
| `projectId` | `String` (UUID) | Associated Project |
| `categoryId` | `String` (UUID) | Current Category |
| `dueDate` | `LocalDate` (nullable) | Optional `YYYY-MM-DD`; `null` = no due date |
| `updatedAt` | `Instant` | Last modification timestamp |
| `deleted` | `boolean` | Tombstone flag (also set when task finishes final category) |

### 2.4 `CompletedLogEntry` (Yearly Log)
| Field | Type | Notes |
| :--- | :--- | :--- |
| `id` | `String` (UUID) | Unique log entry ID |
| `taskId` | `String` (UUID) | Task that was completed |
| `taskTitle` | `String` | Snapshot of task title at completion |
| `projectId` | `String` (UUID) | Project ID at completion |
| `projectName` | `String` | Snapshot of project name |
| `categoryId` | `String` (UUID) | Category that was just completed |
| `categoryName` | `String` | Snapshot of category name |
| `completedAt` | `Instant` | Completion timestamp |
| `updatedAt` | `Instant` | Last modification timestamp (for Undo tombstone sync) |
| `deleted` | `boolean` | Tombstone flag (set by Undo; pruned after 90 days) |

*(Storing name snapshots keeps historical logs readable even if a project or category is later renamed or deleted.)*

### 2.5 `RecurringTask`
| Field | Type | Notes |
| :--- | :--- | :--- |
| `id` | `String` (UUID) | Primary key |
| `title` | `String` | Title for generated tasks |
| `projectId` | `String` (UUID) | Project for generated tasks |
| `categoryId` | `String` (UUID) | Category for generated tasks |
| `startDate` | `LocalDate` | Initial trigger date |
| `frequency` | `RecurrenceFrequency` | `DAILY`, `WEEKDAYS`, `WEEKLY`, `BIWEEKLY`, `MONTHLY`, `BIMONTHLY`, `QUARTERLY`, `SEMI_ANNUAL`, `ANNUAL`, `CUSTOM_DAYS` |
| `customIntervalDays` | `Integer` (nullable) | Required (`>= 1`) when `frequency == CUSTOM_DAYS`; `null` otherwise |
| `nextRunDate` | `LocalDate` | Next date to generate a task (starts at `startDate`) |
| `updatedAt` | `Instant` | Last modification timestamp |
| `deleted` | `boolean` | Tombstone flag for sync |

---

### 2.6 `TaskTemplate` & `TemplateItem`
| Field (`TaskTemplate`) | Type | Notes |
| :--- | :--- | :--- |
| `id` | `String` (UUID) | Primary key |
| `name` | `String` | Unique template name (case-insensitive) |
| `items` | `List<TemplateItem>` | Ordered list of tasks to create when applied |
| `updatedAt` | `Instant` | Last modification timestamp |
| `deleted` | `boolean` | Tombstone flag for sync |

| Field (`TemplateItem`) | Type | Notes |
| :--- | :--- | :--- |
| `title` | `String` | Non-empty task title |
| `projectId` | `String` (UUID) | Default Project when applied (can be overridden at apply-time) |
| `categoryId` | `String` (UUID) | Initial Category when applied |
| `dueOffsetDays` | `Integer` (nullable) | `null` = no due date, `0` = today, `+N` = `today.plusDays(N)` |

### 2.7 `Note`
| Field | Type | Notes |
| :--- | :--- | :--- |
| `id` | `String` (UUID) | Primary key |
| `content` | `String` | Short note text (multi-line allowed, max 500 characters) |
| `projectId` | `String` (nullable UUID) | Optional Project (`null` for stand-alone note) |
| `categoryId` | `String` (nullable UUID) | Optional Category (`null` for stand-alone or project-only note; requires `projectId` when set) |
| `updatedAt` | `Instant` | Last modification timestamp |
| `deleted` | `boolean` | Tombstone flag for sync |

---

## 3. Core Business Rules (`sync-core`)

### 3.1 Open Task List Sorting & Filtering
- **Default sort order:**
  1. **Category `sortOrder`** (ascending, then **Category name** A→Z as tie-breaker)
  2. **Due date** (chronological earliest first; `null` due dates placed after dated tasks)
  3. **Project name** (case-insensitive A→Z)
  4. **Task title** (case-insensitive A→Z, tie-breaker)
- **`Upcoming (7d)` filter rule:** Retains open tasks with **no due date** (`dueDate == null`) alongside tasks whose due date is overdue, today, or within the next 7 days (`!dueDate.isAfter(today.plusDays(7))`), hiding only tasks scheduled strictly beyond 7 days.

### 3.2 Waterfall & Sort-Order Validation
When setting `category.nextCategoryId = targetId` or updating a category's `sortOrder`:
- **Sort-order enforcement:** Any linked pair must satisfy `category.sortOrder < nextCategory.sortOrder`.
- **Cycle prevention:** Enforcing strictly increasing `sortOrder` along waterfall links guarantees no cycles (a category can never link to itself or loop back). Validation rejects any link or `sortOrder` edit that violates `prev.sortOrder < category.sortOrder < next.sortOrder`.
- **Insert into waterfall (`insertBefore` / `insertAfter`):** Inserts a category `X` into an existing chain (`A → C` becomes `A → X → C`), automatically assigning `X.sortOrder` between `A` and `C` (and shifting downstream `sortOrder` values by `+1` when adjacent integers leave no room, updating `updatedAt = now` on modified categories).
- **Re-sort within waterfall (`moveEarlier` / `moveLater`):** Moves a category one step earlier or later in its chain (`A → B → C → D` becomes `A → C → B → D`), swapping their `sortOrder` values and updating the affected `nextCategoryId` links atomically (`updatedAt = now`).
- **Detach from waterfall (`detachCategory`):** Removes a category `B` from a chain (`A → B → C` becomes `A → C` and `B.nextCategoryId = null`) without deleting `B` or its assigned tasks/notes/templates (`updatedAt = now`).

### 3.3 Completing a Task
When the user completes a task `T` currently in category `C`:
1. **Always log the step:** Create a `CompletedLogEntry` with `completedAt = Instant.now()` and append it to `completed-<YYYY>.json` where `<YYYY>` is the current local year.
2. **Advance or finish:**
   - If `C.nextCategoryId` is non-null and points to an existing, non-deleted category:
     - Set `T.categoryId = C.nextCategoryId`
     - Set `T.updatedAt = now`
   - Else (`C.nextCategoryId == null`):
     - Set `T.deleted = true` (removes `T` from the open task list)
     - Set `T.updatedAt = now`
3. **Undo completion (`undoLastCompletion`):**
   - `sync-core` returns a `CompletionReceipt` (holding `taskId`, `previousCategoryId`, `wasFinished`, `logEntryId`, and `logYear`) pushed onto an **in-memory session undo stack** (capped at 50 entries; clears when the app restarts).
   - Calling `undoLastCompletion()` pops the most recent `CompletionReceipt`, restores `T.categoryId = receipt.previousCategoryId`, sets `T.deleted = false`, updates `T.updatedAt = now`, and marks `logEntry.deleted = true` (`logEntry.updatedAt = now`) in `completed-<YYYY>.json` so the undo deletion persists across syncs.

### 3.4 Adding, Editing & Deleting Entities
- **Add / Edit task:** Any open task can be created or edited to change its `title`, `projectId`, `categoryId`, or `dueDate`, updating `updatedAt = now` (duplicate task titles are allowed).
- **Delete task:** Sets `task.deleted = true` and `task.updatedAt = now` **without** writing a `CompletedLogEntry` (distinct from completion).
- **Add / Edit / Delete recurring task:** Create, edit (`title`, `projectId`, `categoryId`, `startDate`, `frequency`, `customIntervalDays` via `RecurringTaskInput`, initializing `nextRunDate` to `startDate` or the following Monday when `WEEKDAYS` starts on a weekend; editing `frequency`/`customIntervalDays` without changing `startDate` recalculates `nextRunDate` forward via `RecurrenceEngine.nextRunOnOrAfter` without historical backfill), or delete (`deleted = true`) a recurring task, updating `updatedAt = now`.
- **Add / Edit / Delete task template:** Create, edit (`name` unique case-insensitive, add/edit/reorder/remove `TemplateItem`s), or delete (`deleted = true`) a template, updating `updatedAt = now`.
- **Add / Edit / Delete note:** Create, edit (`content` max 500 chars / multi-line allowed, optional `projectId`, optional `categoryId` when `projectId` is set), or delete (`deleted = true`) a short note, updating `updatedAt = now`. Notes sort by Category (`sortOrder`, then name; `null` last) → Project (name; `null` last) → Content.
- **Single-line validation:** `Project.name`, `Category.name`, `Task.title`, `RecurringTask.title`, `TaskTemplate.name`, and `TemplateItem.title` must be non-empty single-line strings (newlines rejected, max 200 characters).
- **Add / Edit project:** Create or rename a project (rejecting duplicate names, case-insensitive), updating `updatedAt = now`.
- **Delete project:** Rejected if any open task (`!task.deleted`), active recurring task (`!rt.deleted`), active template item, or active note (`!note.deleted`) references `project.id`.
- **Add / Edit category:** Create or edit a category's `name` (unique, case-insensitive), `sortOrder`, and `nextCategoryId` (validated by Section 3.2), updating `updatedAt = now`.
- **Delete category:** Rejected if any open task (`!task.deleted`), active recurring task (`!rt.deleted`), active template item, or active note (`!note.deleted`) references `category.id`. If another category's `nextCategoryId` points to the deleted category, bridge it to `deletedCategory.nextCategoryId` (or `null`) and update `updatedAt = now`.

### 3.5 Recurring Task Evaluation
- Evaluated on app launch, after sync, and automatically at **local midnight** (via a lightweight timer/check while the app is running, which also refreshes due-date highlighting for the new day):
  - `while (!nextRunDate.isAfter(today))`:
  - For **each** missed recurrence (`nextRunDate`), generates a normal `Task` with **no due date** (`dueDate = null`) and deterministic `id = UUID.nameUUIDFromBytes(recurringTaskId + ":" + nextRunDate)` (capped at `MAX_CATCH_UP_OCCURRENCES = 2,000` per evaluation) so if two devices trigger offline before syncing, they merge cleanly without creating duplicate tasks.
  - Advances `nextRunDate` by the configured `RecurrenceFrequency` after each generated occurrence, and updates `updatedAt = now`. For `WEEKDAYS`, advance to the next Monday–Friday (skipping Saturday/Sunday; if `startDate` is on a weekend, the first occurrence is the following Monday). For month-based frequencies (`MONTHLY` +1m, `BIMONTHLY` +2m, `QUARTERLY` +3m, `SEMI_ANNUAL` +6m, `ANNUAL` +12m), compute the target day-of-month from `startDate` clamped to the target month's length (so `Jan 31 → Feb 28 → Mar 31`, and `Feb 29 → Feb 28` in non-leap years). For `CUSTOM_DAYS`, advance by `customIntervalDays`.

### 3.6 Initial Seed Data
- On first launch (when `projects.json` / `categories.json` do not yet exist locally), seed defaults using **fixed deterministic UUIDs** (e.g., `UUID.nameUUIDFromBytes("seed:project:general")`) so Desktop and Android never create duplicate defaults when synced later:
  - Seed default Project: `General`
  - Seed default Categories (with `nextCategoryId = null`): `High Priority` (`sortOrder = 1`), `Medium Priority` (`sortOrder = 2`), `Low Priority` (`sortOrder = 3`)

---

## 4. Local Storage Layout

Data is stored as UTF-8 JSON files wrapped with a `schemaVersion` (`{ "schemaVersion": 2, "items": [...] }`, backward-compatible with `schemaVersion: 1`) for future-proof migrations, using **atomic writes** (write to `*.tmp`, preserve a `.bak` copy of the prior file, then atomic move/replace):

```text
<app-data-dir>/
├── projects.json           (+ .bak)
├── categories.json         (+ .bak)
├── tasks.json              (+ .bak)
├── recurring-tasks.json    (+ .bak)
├── templates.json          (+ .bak)
├── notes.json              (+ .bak)
├── completed-2026.json     # One log file per year (+ .bak)
├── sync-state.json         # Sync enabled flag, Drive folder ID, last sync time, sharedLastSyncAt map
├── desktop-settings.json   # Desktop-only UI preferences (theme, window size/position, collapsed category IDs; not synced)
├── logs/checklist.log      # Rotating diagnostic log (max 1 MB × 3 files; never logs tokens/secrets)
└── .lock                   # Desktop single-instance file lock
```

### 4.1 Memory & Storage Bounds
- **Tombstone pruning:** Records with `deleted = true` and `updatedAt` older than **90 days** are automatically pruned during save/sync so state files stay small.
- **Lazy yearly logs:** Only the **current year's** `completed-<YYYY>.json` is held/loaded for normal task completion; historical years are loaded on demand only when selected in the Completed Log viewer.
- **Bounded undo & text:** Session undo stack is capped at **50 entries**; single-line titles/names are capped at **200 characters** and notes at **500 characters**.
- **Desktop JVM heap:** Packaged launchers (`jpackage`) configure `-Xms32m -Xmx128m` to keep memory usage minimal.

- **Desktop (`desktop-app`):**
  - **Linux:** `~/.local/share/gavel-checklist/` (respecting `$XDG_DATA_HOME`)
  - **Windows:** `%LOCALAPPDATA%\GavelChecklist\` (fallback `user.home`)
- **Android (`android-app`):** `Context.getFilesDir()/checklist/`

---

## 5. Google Drive Sync Design

### 5.1 Manual Setup, Disconnect & Offline-First Behavior
- Sync is **disabled by default** (`syncEnabled = false` in `sync-state.json`).
- All create/edit/complete/log operations work purely against local storage; Google Drive is never required for initial or offline use.
- When the user manually connects Google Drive in Settings, `syncEnabled` becomes `true` and an initial sync merges existing local data with Drive.
- Users may click **Disconnect** in Settings at any time (`disconnectDrive` / `disableDriveSync`), which sets `syncEnabled = false`, clears cached OAuth tokens, cancels timers and periodic `WorkManager` jobs, and keeps all local data intact.

### 5.2 Drive Folder & Files
- **Visible Drive folder:** `/GavelChecklistData/` in the user's Google Drive root (unique name, visible in Drive UI for easy inspection/backup).
- Inside `/GavelChecklistData/`, mirror the data files:
  - `projects.json`
  - `categories.json`
  - `tasks.json`
  - `recurring-tasks.json`
  - `templates.json`
  - `notes.json`
  - `completed-<YYYY>.json`

### 5.3 Sync Triggers, Single-Flight Queue & Conflict Resolution
Sync runs automatically (when `syncEnabled` and Drive is reachable) on:
- **App launch / resume**
- **Debounced local edits** (~5–10 seconds after the last local write)
- **Periodic background check** every **5 minutes** while open (plus **15-minute `WorkManager`** sync on Android)
- **Manual `Sync Now` button**

**Single-flight coalescing:** Only one sync runs at a time; if a trigger fires while a sync is already in flight, at most **one** follow-up sync is queued.

1. **State files (sync `projects.json` and `categories.json` first, then `tasks.json`, `recurring-tasks.json`, `templates.json`, `notes.json`):**
   - Fetch remote file (if it exists).
   - Merge by `id`:
     - Present on only one side → keep it.
     - Present on both sides → keep the record with the **newer `updatedAt`** timestamp.
   - For `projects.json` and `categories.json`, also apply case-insensitive `name` deduplication as a fallback (keeping the newer `updatedAt` record and remapping any task, recurring task, template item, note, and `category.nextCategoryId` references) so unique-name rules always hold after sync.
   - Prune `deleted = true` tombstones older than 90 days; save merged list locally; upload to Drive if remote differed or did not exist.
   - **Optimistic-concurrency upload retry (`DriveIoSupport`):** Updates verify remote `headRevisionId`/`md5Checksum` (`updateJsonFileChecked`). On `RemoteConflictException`, the uploader re-fetches metadata, re-downloads remote items, re-merges locally, and retries up to `3` attempts (`MAX_UPLOAD_ATTEMPTS`).
2. **Yearly log files (`completed-<YYYY>.json`):**
   - For each year present locally or remotely, merge entries by `CompletedLogEntry.id` using **newer `updatedAt` wins** (so Undo tombstones propagate cleanly), prune `deleted = true` tombstones older than 90 days, and sort by `completedAt` (only `!entry.deleted` entries are shown in the UI and exported).
   - Save locally if remote had new/updated entries; upload to Drive if local had new/updated entries.
3. **Failure handling, early close & non-blocking execution:**
   - Sync runs on a background thread (`SwingWorker` on Desktop, `ExecutorService` on Android) so the UI stays responsive, disabling `Sync Now` while in flight.
   - **Closing before sync finishes:** Every edit is saved atomically to local disk immediately. On clean Desktop exit, `DesktopSyncController.shutdown()` stops timers, flushes any pending debounced sync synchronously, and briefly awaits an active `DesktopSyncWorkers.syncWorker(...)` (`SwingWorker`, up to `2.5s`) before closing. On Android, `AndroidSyncController.onForegroundStop()` immediately promotes any pending debounced edit to a one-time `DriveSyncWorker` (`WorkManager` with `NetworkType.CONNECTED`). Any interrupted or offline upload reconciles automatically on the next launch/resume or periodic background sync.
   - If Drive is unreachable or auth fails, keep all local data intact, log the diagnostic error (never tokens), record the status for the UI indicator, and retry on the next sync trigger.
   - If a remote file has a higher `schemaVersion` than the running app supports, abort syncing that file safely and notify the user to update.

### 5.4 Authentication Abstraction
`sync-core` defines:
```java
public interface AuthTokenProvider {
    String getAccessToken() throws AuthException, SyncException;
    default void invalidateAccessToken(String token) {}
    default boolean isConfigured() { return true; }
}
```
- **`desktop-app`:** Loopback OAuth 2.0 (`google-oauth-client-jetty`) requesting the `drive` scope (`ChecklistConstants.DRIVE_SCOPE`), storing refresh tokens in `<desktop-data-dir>/tokens/` (outside the repo, under key `desktop-user-drive` so prior `drive.file` tokens trigger re-consent). Credentials resolve in order: runtime `<dataDir>/oauth-client.json`, `CHECKLIST_GOOGLE_CLIENT_ID`/`CHECKLIST_GOOGLE_CLIENT_SECRET` env vars, or the build-time bundled `/com/gavel/checklist/desktop/oauth-client.json` resource (injected from `DESKTOP_OAUTH_CLIENT_JSON`, gitignored `desktop-oauth-client.json`, or the developer's local `oauth-client.json`).
- **`android-app`:** Google Sign-In requesting the `drive` scope (both Desktop and Android OAuth Client IDs live in the same Google Cloud Project so both can access `/GavelChecklistData/` and joined shared project folders).

### 5.5 Two-User Shared Project Spaces (`schemaVersion: 2`)
To support sharing tasks between two separate Google accounts without standing up a backend server, sharing is implemented as **per-Project shared Drive folders** (`SharedProjectSync` + `SharedPartitionSync`, backward-compatible with `sharedFolderId = null`):

1. **Data Partitioning (`DriveSyncEngine`, `SharedPartitionSync`):**
   - **Personal space (`/GavelChecklistData/`):** Syncs all private projects (`sharedFolderId == null`) and the tasks, recurring tasks, templates (including mixed-project templates per `SyncCollections.isSingleSharedTemplate`), notes, and yearly completed logs belonging to private projects (plus stand-alone `projectId == null` notes).
   - **Shared spaces (one Drive folder per `sharedFolderId`):** Each shared project syncs its own `project.json`, `categories.json` (categories referenced by that project's entities), `tasks.json`, `recurring-tasks.json`, `templates.json` (where all items belong to that shared project), `notes.json`, and `completed-<YYYY>.json` scoped to that `projectId`.
   - **`SyncState` (`sync-state.json`):** Stores `Map<String, Instant> sharedLastSyncAt` keyed by `sharedFolderId` alongside personal `driveFolderId` and `lastSyncAt`.
2. **Drive Permissions & Join Flow (`SharedProjectSync`, `DriveHttpClient`):**
   - **Owner (`Share Project` / `prepareShare`):** Creates a dedicated Drive folder (`CascadeChecklist - <ProjectName>`), grants writer permission to the collaborator email via `POST /drive/v3/files/{folderId}/permissions` (`grantFolderWriterPermission`), updates `project.sharedFolderId`, and returns the shareable folder link/ID (`ShareProjectResult`). Partitioned files sync into that shared folder on the next sync pass.
   - **Collaborator (`Join Shared Project` / `prepareJoin`):** Accepts the shared Drive folder URL or ID pasted by User B, validates access via `getFileMetadata(folderId)` (with `supportsAllDrives=true` / `includeItemsFromAllDrives=true` across `DriveHttpClient` endpoints and `drive` OAuth scope), reads `project.json`, disambiguates local project naming collisions if needed, and registers the shared `Project` locally.
   - **`Leave Shared Project` & Owner-Leave Recovery (`SharedProjectRecovery`):** Removes the shared `Project` and its local tasks/recurring tasks/templates/notes/logs from User B's local repository without deleting or trashing User A's Drive folder. If the owner leaves or revokes/trashes the shared Drive folder (HTTP 403/404 or trashed/deleted folder), `SharedProjectRecovery.copySharedProjectToPrivate` atomically converts the collaborator's local copy into a new private project so no local items are lost.
3. **Category & Waterfall Reconciliation (`SharedCategorySync`):**
   - When importing a shared project's `categories.json`, resolve each category ID in order: (a) deterministic `SeedData` UUID match (`High Priority`, `Medium Priority`, `Low Priority`), (b) case-insensitive category `name` match via `SharedCategorySync` `categoryId` remapping to User B's local category, or (c) auto-import the missing category at the bottom `sortOrder` with `nextCategoryId = null` so shared imports never overwrite or introduce conflicts into User B's existing local waterfall chains.
4. **Optimistic Concurrency on Upload (`DriveHttpClient`, `DriveIoSupport.uploadJsonWithRetry`):**
   - Uploads record the remote file's `headRevisionId` / `md5Checksum` on download and verify before `PATCH` (or re-download, re-run `SyncMerger`, and retry on mismatch) so near-simultaneous edits by two users never overwrite each other.
5. **UI Parity (`desktop-app` & `android-app`):**
   - Desktop **Projects** dialog (`ProjectsDialog`) and Android **Projects** screen (`ProjectsActivity`) provide **Share Project**, **Join Shared Project**, and **Leave Shared Project** actions, rendering a **Shared** badge beside shared projects in project lists and main/secondary filter dropdowns.

---

## 6. UI Design

### 6.0 Theme & Accent Color
- **Default Accent Color & Canvas:** `SteelBlue` (`#4682B4`) accent paired with a soft cool-gray Light canvas (`#EBF0F5`) and dark slate Dark canvas (`#1E2024`), centralized in one theme configuration per platform:
  - **`desktop-app`:** Single `ACCENT_HEX` constant in `ThemeManager` applied globally via FlatLaf (`@accentColor` extra defaults) across both Light and Dark modes.
  - **`android-app`:** Single `<color name="accent">#4682B4</color>` entry in `res/values/colors.xml` referenced by `themes.xml`.

### 6.1 Desktop App (`desktop-app` — Swing + FlatLaf)
- **Theme, Chrome & Vector Icons (`ThemeManager`, `VectorIcons`, `NavIcons`):**
  - Rounded FlatLaf controls (`arc = 8`), SteelBlue (`#4682B4`) accent and header `appEmblem()`, status indicator dots, and crisp 14px Java2D monochrome/accent outline icons (`note`, `template`, `repeat`, `folder`, `layers`, `history`, `gear`, `info`, `pencil`, `trash`, `folderMicro`, `checkCircle`).
  - Task rows stay uncluttered (clickable vector check circle on the left + rounded category/project pills; no redundant icon beside task titles).
- **Responsive Quarter-Screen Window & Persistent Bounds (`MainFrameChrome`, `WrapLayout`, `DesktopSettings`):**
  - Supports resizing down to **`380×320`** (default `980×720`); windows narrower than **`860px`** automatically collapse secondary toolbar destinations into a compact **`Menu ▾`** popup menu while keeping the brand emblem, `+ New Task`, and `Undo` pinned on the left.
  - Window width, height, `(X, Y)` screen position, Light/Dark theme, and collapsed category IDs are saved in `desktop-settings.json` on window close (`shutdownAndExit`) and settings/collapse updates, and restored on launch (OS maximized state is not stored as a separate flag).
- **Top Toolbar & Filter Bar (`TaskFilterHelper`):**
  - Wide toolbar: Brand emblem, `+ New Task`, `Undo` (reverts last completion), `Notes`, `Templates`, `Recurring`, `Projects`, `Categories`, `Log`, `Settings`, `About` (`Menu ▾` popup on compact widths).
  - Wrapping filter bar (`WrapLayout`): **Project** label+dropdown (`pairedControl`), **Category** label+dropdown (`pairedControl`), **`Upcoming (7d)`** toggle, and contextual **Complete**, **Edit**, and **Delete** buttons (atomic filter pairs stay together on narrow widths).
  - Bottom status bar: visible task count summary + compact indeterminate `JProgressBar` (visible while syncing) + sync status indicator (`Local-only`, `Syncing...`, `Synced at HH:mm:ss`, `Offline`, `Auth Required`, `Update app required`) + `Sync` / `"Syncing..."` trigger button.
- **Main Panel (`CategorySectionPanel`, `TaskRowSupport`):**
  - Scrollable rounded **Category cards** (ordered by `Category.sortOrder`, then name), each header displaying a collapse chevron, category layers icon, `<Category Name>`, and a pill `<N> tasks` count (collapse state persisted in `desktop-settings.json`).
  - Inside each expanded card: `DUE | PROJECT | TASK` column headers and fixed-height rows (`MM/DD/YYYY` due dates with **Red** pill for due today/overdue and **Amber/Yellow** pill for due within 7 days; neutral pill with micro folder icon for Project, using responsive width `projectColWidthFor(int)` — `112px` narrow / `208px` wide).
  - **Row interactions & highlighting:** Single-clicking anywhere on a row (title, due pill, project chip, or blank space, excluding the Complete circle) selects and highlights the entire row (`#D6E6F7` light / `#2B4661` dark fill + `4px` left `SteelBlue` bar + accent top/bottom borders) while keeping the highlight intact when the mouse leaves toward toolbar actions; clicking an already-selected row again, clicking the empty canvas/viewport background, or pressing `Esc` clears selection; hovering highlights unselected rows; double-clicking ensures selection and opens **Edit**; clicking the check circle completes/advances directly; **Delete** prompts for confirmation.
- **Graceful shutdown:** Closing the window persists window geometry/settings, flushes any pending debounced sync (or briefly awaits an in-flight `DesktopSyncWorkers.syncWorker(...)` up to `2.5s`), stops background timers, and releases `.lock`.
- **Keyboard shortcuts:** `Ctrl+N` (New Task), `Ctrl+Z` (Undo), `F5` (Sync Now), `Enter` (Edit selected / Save dialog), `Esc` (Close dialog / Unselect task), `Delete` (Delete selected task with confirmation).
- **Dialogs:**
  - **Task Dialog:** Title, Project dropdown, Category dropdown (active main-screen filter takes precedence, otherwise pre-selecting the session's last created task's Project/Category), Due Date (`MM/DD/YYYY` with quick **Today**, **+7 Days**, and **Clear** buttons)
  - **Notes Dialog:** View short notes sorted by **Category → Project → Content** (with Project/Category filters including `None` / stand-alone), plus Add / Edit / Delete note (multi-line input with `X / 500` character counter; optional Project dropdown (`None`) and Category dropdown (`None`, enabled when Project is selected))
  - **Templates Dialog:** Add / Edit / Delete templates and their items (**Add Item**, **Update Item**, **Move Up**, **Move Down**, **Remove Item**), plus **Apply Template** (with an optional **Override Project** dropdown) to spawn all its tasks into the open list
  - **Recurring Tasks Dialog:** Collapsible Category cards (`RecurringSectionPanel`, sharing collapsed state with the main view) with Project and Category filters, `NEXT RUN | FREQUENCY | SCHEDULE` columns, and Add / Edit / Delete recurring tasks (`Title`, `Project`, `Category`, `Start Date` in `MM/DD/YYYY` with **Today** button, `Frequency`, and `Every N days` input when `Custom` is selected)
  - **Projects Dialog:** Add / Rename / Delete projects, **Share Project** (collaborator email + copyable folder link/ID), **Join Shared Project** (paste folder link/ID), **Leave Shared Project** (Option A: **"Unshare (Keep Private Copy)"** vs. **"Leave & Remove Locally"** running asynchronously off the EDT via `DesktopSyncController.leaveSharedProject`), and `[Shared]` badge display
  - **Categories Dialog:** Add / Rename / Delete categories, set `Sort Order`, set `Next Category` dropdown (waterfall/sort-order validated), **Insert into Waterfall** (before/after an existing category), **Move Earlier / Later** in waterfall, **Detach** from waterfall, and view live **Waterfall Progression** chains (e.g., `Design → Implement → Test`)
  - **Completed Log Dialog:** Year selector + **Project filter** (`All` or specific) + read-only table (`Timestamp | Category | Project | Task`) + **Export / Download** button (`JFileChooser` to save CSV or JSON to a user-chosen path)
  - **Settings Dialog:** Connect / Disconnect / Reconnect Google Drive (with disconnect-generation guard in `DesktopOAuthTokenProvider`), view sync status, and toggle **Light / Dark theme** (FlatLaf)
  - **Help / About Dialog:** Displays app name (`Cascade Checklist`), `v<appVersion>+<buildNumber>`, copyright & MIT License, GitHub link, **"Get Android App"** link (`https://github.com/johngavel/CheckList/releases/latest`, plus Play Store once published), **Open Source Licenses** (POM-verified bundled `third_party_notices.txt`), **Quick Help** (waterfall behavior, `Upcoming (7d)` filter behavior, due-date color cues, two-user project sharing guide, keyboard shortcuts), and **Open / Copy Diagnostic Log** (`logs/checklist.log`)

### 6.2 Android App (`android-app`)
- **Theme, Vector Icons & Visual Parity:**
  - Centralized `SteelBlue` (`#4682B4`) accent in `res/values/colors.xml` + `Theme.Material3.DayNight.NoActionBar` (`themes.xml`) supporting **Light / Dark / System** selection persisted in `SharedPreferences`.
  - Crisp vector drawables matching Desktop's icons (`note`, `template`, `repeat`, `folder`, `layers`, `history`, `gear`, `info`, `pencil`, `trash`, check circle) plus adaptive launcher icon (`mipmap-*`).
- **Main Screen (`MainActivity`):**
  - **Filters:** **Project** dropdown/chip, **Category** dropdown/chip, and **`Upcoming (7d)`** toggle.
  - **Main List:** `RecyclerView` displaying rounded **Category cards** ordered by `Category.sortOrder`, then name (`▼ / ▶` chevron + layers glyph + `<Category Name>` + `<N> tasks` pill badge; collapse state persisted in `SharedPreferences`). On widths `>= 520dp` (`layout-w520dp`), cards include a `DUE | PROJECT | TASK` column subheader when expanded and horizontal task rows (`Check Circle | Due | Project | Task`, showing `—` when undated); on portrait `< 520dp`, the column subheader is omitted and rows use a metadata sub-line below the full-width task title for Due + Project pills (hiding undated `—` badges), displaying a clickable check-circle button, `MM/DD/YYYY` due date (**Red** pill for `Today`/overdue, **Amber/Yellow** pill for `<= 7d`), and neutral Project chip with folder glyph.
  - **Touch Interactions:** Tap check circle to **Complete/Advance**; tap row to **Edit**; **Delete Task** (with confirmation prompt) via long-press row action or **Delete** button inside the Task Editor.
  - **Chrome & Sync Banner:** Friendly empty states, task count summary, `+` FloatingActionButton, top-bar **Undo** and **Sync Now** actions (dimmed when disabled, with a `24dp` toolbar `ProgressBar` `actionView` and a `3dp` indeterminate `LinearProgressIndicator` `@+id/progress_sync` below the toolbar while syncing, plus `HH:mm:ss` timestamps and no Toasts), clear sync status indicator (`Local-only`, `Syncing...`, `Synced at HH:mm:ss`, `Offline`, `Auth Required`, `Update app required`), and overflow menu.
- **Secondary Full-Screen Screens (`ui.screens.*` — Full Desktop Feature Parity, legacy full-list popup dialogs removed):**
  - **Task Editor (`TaskEditorDialog`):** Title, Project, Category (active main-screen filter takes precedence, otherwise pre-selecting the session's last created task's Project/Category), Due Date (`MM/DD/YYYY` + date picker with quick **Today**, **+7 Days**, and **Clear** buttons), plus **Delete** (with confirmation when editing).
  - **Recurring Tasks (`RecurringTasksActivity`):** Full-screen view grouped into collapsible Category cards (sharing persisted collapsed state with `MainActivity`) with top Project/Category filters, aligned `NEXT RUN | FREQUENCY | SCHEDULE` columns (with Project pill), `[Shared]` badge, `+` FAB, and popup Add/Edit/Delete Schedule dialog. Returning to `MainActivity` from secondary screens triggers a full Drive sync only if edits were made (`markSecondaryEdit()`).
  - **Notes (`NotesActivity`):** Full-screen card list with inline Project/Category/`None` filter bar at top, scope pills, `+` FAB, and popup Add/Edit Note dialog (`X / 500` counter).
  - **Templates (`TemplatesActivity` + `TemplateDetailActivity`):** Full-screen template cards with one-tap **Apply** (optional Project override), **Delete**, and a full-screen `TemplateDetailActivity` for naming, adding/editing/reordering/deleting items, and saving.
  - **Categories & Waterfall (`CategoriesActivity`):** Full-screen screen showing live **Waterfall Progression** chains at top and Category cards with inline Edit, Move Earlier/Later (`↑`/`↓`), Insert, Detach, Delete, and `+` FAB.
  - **Projects (`ProjectsActivity`):** Full-screen Project cards with `[Shared]` badges, `+` FAB, toolbar **Join Shared**, and inline Rename / Share / Leave Shared (Option A: **"Unshare (Keep Private Copy)"** vs. **"Leave & Remove Locally"**) / Delete controls + live async Share/Join outcome delivery.
  - **Completed Log (`CompletedLogActivity`):** Full-screen log browser with Year/Project filter bar at top and toolbar **CSV & JSON Export/Download** via Android Storage Access Framework.
  - **Settings (`SettingsActivity`):** Full-screen screen for Connect / Disconnect Google Drive (`drive`), sync status details (`Sync Now` / `"Syncing..."` button), and **Light / Dark / System** theme toggle.
  - **Help / About (`HelpAboutActivity` + `TextViewerActivity`):** Full-screen screen displaying `Cascade Checklist v<appVersion>+<buildNumber>`, MIT License, GitHub link, **"Get Desktop App"** link, and full-screen `TextViewerActivity` viewers for Open Source Licenses, Quick Help, and Diagnostic Log (`logs/checklist.log`, with Copy/Share).

---

## 7. Build, Tooling & CI/CD

### 7.1 Build & Libraries
- **JDK:** OpenJDK 21
- **Build & Quality Plugins:** Gradle Wrapper (`./gradlew`) multi-project build, **Spotless** (Google Java Format + `licenseHeader`), **Checkstyle**, **PMD**, **SpotBugs**, **Gradle Versions Plugin** (`dependencyUpdates`)
- **Libraries (`sync-core`):** Gson (pretty-printed JSON), OkHttp (direct Google Drive REST API v3 calls), **JUnit 6** (`6.1.3`) & **ArchUnit** for unit, integration, and boundary tests
- **Libraries (`desktop-app`):** Java Swing + FlatLaf, `google-oauth-client-jetty` (app title `Cascade Checklist`, supports `--smoke-test` headless verification flag against a temp directory)
- **Libraries (`android-app`):** Android Gradle Plugin (AGP, `applicationId "com.gavel.checklist"`, app title `Cascade Checklist`, `compileSdk 36`), AndroidX (`AppCompat`, `Material`, `androidx.work:work-runtime`), Google Play Services (`play-services-auth`), Robolectric (JVM UI/system tests), Min SDK 26 (Android 8.0+) / Target SDK 34 (Android 14)

### 7.2 Local CI/CD (`./ci.sh` / `./gradlew check`)
- **Verification on every run:**
  - **Spotless** (`spotlessCheck`, Google Java Format + `licenseHeader`)
  - **Checkstyle** (`checkstyleMain`, `checkstyleTest` across `:sync-core`, `:desktop-app`, and `:android-app` — LOC, params, naming, Javadoc, no magic numbers, no empty `catch`)
  - **PMD** (`pmdMain`, `pmdTest` across `:sync-core`, `:desktop-app`, and `:android-app` — cyclomatic complexity `≤ 10`, nesting depth `≤ 3`)
  - **SpotBugs** (`:sync-core`, `:desktop-app`, and `:android-app` Java static bug analysis)
  - **Third-Party Notices** (`verifyThirdPartyNotices` / `generateThirdPartyNotices`)
  - **Android Lint** (`:android-app:lint`, `warningsAsErrors = true`)
  - **Coverage (`JaCoCo 0.8.14`):** `:sync-core:jacocoTestReport`, `:desktop-app:jacocoTestReport`, `:android-app:jacocoTestReport`, and `generateCoverageBadge`
  - **Complete Javadoc Generation** (`generateJavadoc` → `build/docs/javadoc/index.html`, plus per-module `:sync-core:javadoc`, `:desktop-app:javadoc`, and `:android-app:javadoc` with `-Xdoclint:all,-missing` and `-Werror`)
  - **Non-Java copyright header check** (`.md`, `.sh`, `.yml`, `.yaml`, `.xml`, `.properties`, `.codespellrc`)
  - **`codespell`** (spellcheck across code and `docs/`, configured via `.codespellrc`)
  - **JUnit 6 (`sync-core`, `desktop-app`) & JUnit 4 / Robolectric (`android-app`)** unit, integration, and system tests across `sync-core`, `desktop-app`, and `android-app`:
    - Two-device end-to-end sync simulation (`OkHttp MockWebServer` + two local repositories)
    - **Robolectric** Android UI/system tests on the JVM (plus manual verification on a physical Android device or emulator)
    - Desktop fat-JAR launch smoke test (`java -jar dist/checklist-desktop.jar --smoke-test`)
- **Dependency & SDK Maintenance (`./update-deps.sh`):** On-demand CI/CD maintenance script that updates Android CLI/SDK packages (`android update`, `android sdk update`) and reports available Gradle Wrapper & Java/Android dependency updates (`./gradlew dependencyUpdates`) while keeping `./ci.sh` builds pinned and reproducible.
- **Local build numbering (`build-number.properties`, gitignored):** `./ci.sh` auto-increments `buildNumber` on every local CI run, producing `appVersion+<buildNumber>` (displayed in Desktop/Android Help / About) without dirtying Git.
- **Local artifact packaging (`dist/`, gitignored):**
  - **Desktop:** Runnable fat-JAR via **Gradle Shadow Plugin** (`dist/checklist-desktop.jar`) and native **`jpackage`** package (Ubuntu `.deb` when built on Linux; Windows `.exe` & `.msi` when built on Windows).
  - **Android:** Signed release APK via **AGP** (`dist/checklist-android.apk`) using a persistent local keystore (`~/.config/checklist-signing/release.jks`), installable on an Android device or emulator via `adb install -r checklist-android.apk`.

### 7.3 GitHub Actions CI/CD
- **CI Workflow (`.github/workflows/ci.yml`):** Triggered on every `push` to `main`; mirrors all local verification checks (`spotlessCheck`, `checkstyle`, `pmd`, `spotbugs`, `verifyThirdPartyNotices`, `:android-app:lint`, header check, `codespell`, `./gradlew check`, JaCoCo `generateCoverageBadge` pushing `coverage.json` to the `badges` branch, `generateJavadoc`, Robolectric, and Desktop `--smoke-test`) using `GITHUB_RUN_NUMBER` as the build number.
- **Manual Acceptance (`docs/TEST_PLAN.md`):** Checklist for live Google Drive OAuth login, cross-device `/GavelChecklistData/` sync, and `jpackage` `.deb`/`.exe` installation before cutting releases.
- **Release Workflow (`.github/workflows/release.yml`):** Triggered on milestone version tags (`v*`, e.g. `v1.0.0`); verifies that the tag matches `gradle.properties` (`appVersion`, single source of truth) and `snap/snapcraft.yaml`, runs on `ubuntu-latest` and `windows-latest`, builds with `-PrequireReleaseSigning=true`, injects `DESKTOP_OAUTH_CLIENT_JSON` into Desktop builds, and attaches the **Ubuntu `.deb`**, **Windows `.exe` & `.msi`** (`jpackage --type msi` for silent `/qn` Microsoft Store ingestion), `checklist-desktop.jar`, and **Android `.apk`** (stamped with `appVersion` + `GITHUB_RUN_NUMBER`) to the GitHub Release.
- **Google Play Store (`.aab`, `docs/PLAY_STORE_RELEASE.md`):** *(Currently deferred; Android APK builds are distributed via GitHub Releases with Google Drive OAuth in Testing mode.)* When published, build `./gradlew :android-app:bundleRelease` (signed with upload key `release.jks`), add Play App Signing SHA-1 to Google Cloud OAuth, and host `docs/PRIVACY_POLICY.md`.
- **Microsoft Store (Windows):** Publish `Cascade Checklist` via Microsoft Partner Center using the versioned HTTPS **`jpackage` `.msi`** URL (`.../releases/download/v<ver>/Cascade Checklist-<ver>.msi`, supporting silent `/qn` install/uninstall) or MSIX, with hosted `docs/PRIVACY_POLICY.md` and Help / About linking only to the Android companion app and GitHub homepage.
- **Ubuntu Software / Snap Store (Linux):** Package `Cascade Checklist` for the Ubuntu Snap Store using `snap/snapcraft.yaml` (alongside the `.deb` on GitHub Releases).
