<!-- Copyright (c) 2026-2027 John J. Gavel | SPDX-License-Identifier: MIT -->

# Changelog

All notable changes to **Cascade Checklist** (`com.gavel.checklist`) are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project uses version + build stamping (`<appVersion>+<buildNumber>`).

---

## [Unreleased]
- Physical Android device installation/verification, live cross-device Drive sync checks, post-test cleanup, and `v1.0.0` promotion.

---

## [0.1.9] — 2027-01-01

### Fixed
- **`:sync-core` (`BUG-CORE-42..43`):** Published session-scoped `lastCreatedProjectId`/`lastCreatedCategoryId` thread-safely via `volatile LastCreatedDefaults`, prioritized active main-screen filters over session defaults (clearing stale IDs on project delete/leave and category delete), and added `SharedProjectRecovery` to copy a shared project and its items into a new private project when the owner leaves or Drive folder access is revoked/trashed.
- **`:desktop-app` (`BUG-DESK-29..32`, `TEST-UI-01`):** Made the task row Project column responsive (`112px` narrow / `208px` wide) with aligned header widths, cleared legacy `"desktop-user"` OAuth credentials with disconnect-generation guarding and `"Reconnect Google Drive"` UX, fixed `completed-<Year>.json` casing in Quick Help, upgraded `RecurringTasksDialog` to collapsible Category cards + Project/Category filters (`RecurringSectionPanel`), and added `DesktopUiMockupTest` snapshots.
- **`:android-app` (`BUG-AND-46..57`):** Fixed `ProjectsActivity` Share Result flow & rotation state, `CategoriesCardAdapter` tail Detach + `↑`/`↓` enablement & button padding, `RecurringSectionAdapter` 3-column alignment + card borders + `schedule_count` + orphan bucket + shared collapse state, `TemplateDetailActivity` dirty-state & item-editor rotation, Delete buttons in Recurring/Notes editors, managed `promptInsertDirection` dialog, `TextViewerActivity` background log loading (`MAX_TAIL_CHARS`), `ProjectsCardAdapter` `General` Delete parity, secondary screen `WorkManager`/edit-only sync lifecycle & switch-account cancel reconciliation, Option C portrait task row sub-line layout (`<520dp`) + `layout-w520dp` table layout, and `ChipGroup` pill wrapping.
- **Documentation (`REQ-01..03`, `DESIGN-08`):** Synchronized `REQUIREMENTS.md`, `DESIGN.md`, `PRIVACY_POLICY.md`, `PLAY_STORE_RELEASE.md`, `TEST_PLAN.md`, `TRACEABILITY_MATRIX.md`, `README.md`, and `BUGS.md` (Play Store publication deferred; GitHub Releases / Testing mode documented).

### Verification
- Verified `./ci.sh` (`166/166` passing tests: `74` `:sync-core`, `40` `:desktop-app`, `52` `:android-app`; JaCoCo line coverage `63.7%`) with zero Checkstyle, PMD, SpotBugs, `-Werror`, `codespell`, or Android Lint warnings.

---

## [0.1.8] — 2027-01-01

### Added
- **Session-Scoped New Task Defaults (`BUG-CORE-41`):** `TaskLifecycleService` / `ChecklistService` remember the last newly created task's Project and Category within the current app session (`resolveNewTaskProjectId` / `resolveNewTaskCategoryId`), falling back to active filters before the first task is created or if a remembered item was deleted (`Desktop` `TaskDialog` + `MainFrame`; `Android` `TaskEditorDialog` + `MainActivity`).
- **Full-Screen Android Management Screens (`BUG-AND-37..44`):** Replaced the 8 secondary Android popup list dialogs with full-screen Material Activities (`RecurringTasksActivity`, `NotesActivity`, `CompletedLogActivity`, `TemplatesActivity` + `TemplateDetailActivity`, `CategoriesActivity`, `ProjectsActivity`, `SettingsActivity`, and `HelpAboutActivity` + `TextViewerActivity`) featuring Back navigation, Light/Dark card styling, inline filters, and `+` FABs.

### Verification
- Verified `./ci.sh` (`152/152` passing tests: `72` `:sync-core`, `37` `:desktop-app`, `43` `:android-app`) with zero Checkstyle, PMD, SpotBugs, `-Werror`, or Android Lint warnings.

---

## [0.1.7] — 2027-01-01

### Fixed
- **Shared-Project Collaborator Access (`BUG-CORE-40`):** Upgraded Google Drive OAuth from `drive.file` to `https://www.googleapis.com/auth/drive` (`ChecklistConstants.DRIVE_SCOPE`) across `:sync-core`, `:desktop-app` (`desktop-user-drive` credential key so prior `drive.file` tokens re-consent), and `:android-app`, and added `supportsAllDrives=true` / `includeItemsFromAllDrives=true` across `DriveHttpClient` endpoints so collaborators can join and sync shared project folders without HTTP 404.
- **Wider Task Row Project Column (`BUG-DESK-28`):** Doubled Desktop `TaskRowSupport.PROJECT_COL_WIDTH` (`104` -> `208`) with pill width clamping so long project names ellipsize cleanly, and widened Android `col_project_width` (`84dp` -> `116dp` portrait, `168dp` on `w520dp` landscape/tablets).

### Changed
- **Build, Quality & Licensing Parity (`BUG-AND-36`):** Added POM-verified `THIRD_PARTY_NOTICES.md` generation/verification and in-app Open-Source Licenses viewer, `-Xlint:deprecation -Xlint:unchecked -Werror` compiler flags, Checkstyle/PMD/SpotBugs gates on `:android-app`, JaCoCo `0.8.14` coverage badge reporting, `-PrequireReleaseSigning=true` release signing guard, and dark-mode `@color/accent_text` + `UiMockupTest` rendering.
- **Tests & Docs:** Updated traceability and documentation (`142` passing automated tests across `:sync-core`, `:desktop-app`, and `:android-app`).

---

## [0.1.6] — 2026-12-27

### Fixed
- **Pass-4 Comprehensive Audit (`BUGS.md` — `BUG-CORE-31..39`, `BUG-DESK-24..27`, `BUG-AND-29..35`):**
  - **`:sync-core`:** Transitively flattened 3-way duplicate project/category remap chains in `SyncMerger`, validated recurring `startDate` against `MAX_CATCH_UP_OCCURRENCES` before persistence, bounded collision disambiguation suffixes to `MAX_TITLE_LENGTH` (200 chars), enabled `.bak` recovery on 0-byte truncated files while staging `.tmp` before `.bak` overwrite, removed double-counted `sharedOutcome.filesSynced()`, added `'root' in parents` + `orderBy=createdTime asc` + `JsonParseException` handling in `DriveHttpClient`, emitted remote-only personal tombstones on Private → Shared moves, canonicalized shared `categories.json` ordering, and normalized blank note links in `validateNoteLinks`.
  - **`:desktop-app` & Packaging:** Distinguished transient OAuth refresh `IOException` (`SyncException` → `OFFLINE`) from auth rejections (`AuthException`) in `DesktopOAuthTokenProvider`, tracked `activeSyncWorker` separately from Share/Join workers and guaranteed stale-epoch `continueFollowUpIfPending()`, added `network-bind` plug to `snap/snapcraft.yaml` for loopback OAuth under strict confinement, and resolved active `checklist.log.0` in `HelpAboutDialog.openLogFile()`.
  - **`:android-app`:** Fixed real-device `AlertController` `.setMessage()` + `.setItems()` conflicts in `NotesDialog.showNoteActions` (Edit/Delete buttons) and `HelpAboutDialog.show` (scrollable action buttons), caught `IllegalArgumentException` on orphaned task completion and stale-entity deletes, separated `foregroundSyncInFlight`/`workerSyncInFlight`/`sharedActionsInFlight` in `AndroidSyncController`, preserved busy state and dismissed stacked prompts on Share/Join rotation, fixed `CompletedLogDialog` year-switch project filtering and error caching, and preserved `NotesDialog` scope spinners and `TemplatesDialog.showItemEditor` parent drafts across rotation.
- **Tests & Docs:** Refactored `BUGS.md` to match the standard project template (`Conventions`, `Summary`, `Open Issues`, `Resolved Issues`) and expanded automated verification to **`137` passing tests** (`70` `:sync-core`, `34` `:desktop-app`, `33` `:android-app`).

---

## [0.1.5] — 2026-12-23

### Added
- **Two-User Shared Project Spaces (`sync-core`, `desktop-app`, `android-app`):** Partitioned shared projects into dedicated Google Drive folders (`schemaVersion: 2`, `Project.sharedFolderId`, per-folder `SyncState.sharedLastSyncAt`) while keeping personal `/GavelChecklistData/` private, with optimistic concurrency upload checks (`RemoteConflictException` + re-merge retry), `SeedData`/name/auto-import category reconciliation, **Share / Join / Leave Shared Project** flows in `ProjectsDialog`, `[Shared]` badges, and in-app **How to Share a Project** quick help (`HelpAboutDialog`).
- **Full Entity Edit Parity (`desktop-app`, `android-app`):** Added **Edit Item** support to `TemplatesDialog` on both Desktop (**Update Item** after selecting an item) and Android (tap any item row or **Edit Item** to edit title, project, category, due offset, or delete any item).
- **Bundled Desktop OAuth (`desktop-app`):** Added build-time bundling of Desktop OAuth client credentials (`generateDesktopOAuthConfig` from `DESKTOP_OAUTH_CLIENT_JSON`, env vars, or local developer `oauth-client.json`) with runtime override support in `DesktopOAuthTokenProvider` and release workflow injection (`DESKTOP_OAUTH_CLIENT_JSON`).
- **Snap Packaging & Release Hardening:** Added `snap/` packaging metadata (`snap/snapcraft.yaml`, desktop entry, icon, launcher) and ran `:desktop-app:test` prior to Windows installer packaging in `.github/workflows/release.yml`.

### Changed
- **Upcoming (7d) Filter (`sync-core`):** Updated `TaskLifecycleService.listTasksFiltered` so tasks with no due date remain visible on both Desktop and Android, hiding only tasks due more than 7 days ahead.

### Fixed
- **Three-Pass Comprehensive Review (`BUGS.md` — all Pass 1–3 items resolved):**
  - **`:sync-core`:** Implemented `.bak` backup fallback recovery in `JsonStore` (without masking `SchemaVersionException`), disambiguated active private-vs-shared project name collisions in `SyncMerger`/`SharedProjectSync`, fixed `updateRecurringTask` `customIntervalDays` edits and avoided historical backfill on past-`startDate` frequency edits, purged deleted tasks from `undoStack`, remapped uploaded shared category `nextCategoryId` links, and hardened Drive HTTP transport/token invalidation, shared partition sync, and validation/referential-integrity edge cases.
  - **`:desktop-app`:** Overrode `DesktopOAuthTokenProvider.invalidateAccessToken(String)` for HTTP 401 refresh, added epoch/shutdown guards across `DesktopSyncController` and `DesktopSyncWorkers`, consolidated orphaned tasks under `"Uncategorized"` on `MainFrame`, disabled Share on `General` in `ProjectsDialog`, and resolved UI/dialog/filter/shutdown edge cases.
  - **`:android-app`:** Fixed `TemplatesDialog` crash when adding items to a new template, delivered post-rotation `AsyncShareJoinOutcome` live to active `MainActivity`, enabled account switching on **Reconnect Drive** with safe cancel fallback, switched `CompletedLogDialog` to weighted flexible height, omitted `"Share Project"` for `General`, consolidated orphaned tasks into a single `"Uncategorized"` section, and preserved unsaved dialog drafts across screen rotation (`CategoriesDialog`, `RecurringTasksDialog`, `TemplatesDialog`, `ProjectsDialog`).
- **Tests & Docs:** Expanded automated test suite to **`123` passing tests** (`65` `:sync-core`, `31` `:desktop-app`, `27` `:android-app`) and updated `BUGS.md`, `REQUIREMENTS.md`, `DESIGN.md`, `TRACEABILITY_MATRIX.md`, `TEST_PLAN.md`, `IMPLEMENTATION_PLAN.md`, and `TODO.md`.

---

## [0.1.4] — 2026-12-22

### Changed
- **JDK 21 & Android 36 Platform Toolchain:** Upgraded build toolchain and GitHub Actions workflows to **OpenJDK 21**, **Checkstyle `14.5.0`**, `compileSdk 36` (`platforms;android-36`), **JUnit `6.1.3`**, **Robolectric `4.18.1`**, **AppCompat `1.8.0`**, **Material `1.14.0`**, **WorkManager `2.12.0`**, **FlatLaf `3.8`**, **Gson `2.15.0`**, **ArchUnit `1.5.1`**, **OkHttp `4.12.1`**, **google-oauth-client-jetty `1.40.0`**, and **`io.github.ben-manes.versions` `0.67.0`** (zero deprecation warnings).

---

## [0.1.3] — 2026-12-22

### Changed
- **Build toolchain & CI hygiene:** Upgraded to Gradle `9.6.0`, AGP `9.5.3`, Spotless `8.12.0`, SpotBugs `6.5.15`, Shadow `9.6.1`, and `com.github.ben-manes.versions` `0.54.0` (resolving SDK XML v4 warnings and Gradle 9 compatibility).
- **Zero-warning & zero-deprecation cleanup:** Eliminated all Gradle 10 Groovy DSL assignment deprecations (`android-app/build.gradle`), Shadow `DuplicatesStrategy` warnings (`desktop-app/build.gradle`), and Android Lint warnings (enabled `warningsAsErrors = true` with Data Extraction Rules, RTL support, `<monochrome>` launcher icon, `DiffUtil` adapter updates, overdraw/layout cleanup, and localized string/plural resources), and codified the Zero-Warning / Zero-Deprecation Gate in `docs/REQUIREMENTS.md`.
- **Traceability documentation:** Added `docs/TRACEABILITY_MATRIX.md` linking requirements, design, code, automated tests (`33/33`), and physical-device acceptance scope.

---

## [0.1.2] — 2026-12-22

### Changed
- **Sync lifecycle & early-close resilience:** `DesktopSyncController.shutdown()` now briefly awaits any active `SyncWorker` (up to `2.5s`) before flushing pending debounced changes, and `AndroidSyncController.onForegroundStop()` immediately promotes pending debounced edits to a one-time `DriveSyncWorker` (`WorkManager` with `NetworkType.CONNECTED`).
- **Documentation & tests:** Added System Architecture Overview and Mermaid diagram to `docs/DESIGN.md`; updated `REQUIREMENTS.md`, `IMPLEMENTATION_PLAN.md`, and `TEST_PLAN.md` for `/home/user/Android/Checklist` paths and Phase 5 verification; added Desktop/Android disconnect & flush tests and middle-Category deletion bridging test.

---

## [0.1.1] — 2026-12-21

### Changed
- **Android UI layout parity:** Updated Android Category cards with `DUE | PROJECT | TASK` column headers and horizontal task rows (**Check Circle → Due Date → Project Chip → Task Title** matching Desktop).
- **Light mode & SteelBlue accent polish:** Deepened Light mode canvas slightly (`#EBF0F5`) across Desktop and Android and added matching `SteelBlue` (`#4682B4`) accents (2px/2dp toolbar underline, 3px/3dp left category bar + layers tint + SteelBlue count pill, check-circle outline, and Android `Upcoming (7d)` checkbox tint).
- **CI/CD workflows:** Upgraded GitHub Actions steps (`checkout@v7`, `setup-java@v6`, `upload-artifact@v7`, `download-artifact@v8`, `action-gh-release@v3`) to native Node 24 versions.

---

## [0.1.0] — 2026-12-21

### Added
- **`sync-core` (Pure Java 17 Core):**
  - Domain models (`Project`, `Category`, `Task`, `CompletedLogEntry`, `RecurringTask`, `TaskTemplate`, `TemplateItem`, `Note`, `SyncState`) with single-line and length validations (`200` chars single-line, `500` chars notes).
  - Global waterfall categories with cycle-safe `sortOrder` validation plus **Insert Before/After**, **Move Earlier/Later**, **Detach**, and **Progression Chains** view.
  - Session **Undo** stack (up to 50 completions) that propagates undo tombstones cleanly to yearly completion logs (`completed-<YYYY>.json`) across syncs.
  - Recurring task engine (`Daily`, `Weekdays`, `Weekly`, `Bi-weekly`, `Monthly`, `Bi-monthly`, `Quarterly`, `Semi-annual`, `Annual`, and `Custom` every `N` days) with deterministic occurrence IDs and catch-up.
  - Reusable **Task Templates** with optional apply-time Project override, plus 3-mode **Notes** (stand-alone, project-only, project+category).
  - Atomic JSON storage (`JsonStore` `.tmp` + `.bak`, `schemaVersion: 1`, 90-day tombstone pruning, lazy yearly logs) and two-way Google Drive REST v3 sync engine (`/GavelChecklistData/`, `drive.file` scope, single-flight coalescing, newer-`updatedAt` conflict resolution).
- **`desktop-app` (Linux & Windows Swing + FlatLaf):**
  - Modern FlatLaf Light/Dark UI (`SteelBlue` `#4682B4` accent), vector outline icons, responsive quarter-screen layout (`380×320` min bounds with compact `Menu ▾` overflow `< 860px`), and persistent window geometry.
  - Collapsible Category cards, red/amber due-date urgency pills, project chips, `Upcoming (7d)` filter, whole-row selection/unselection highlighting (`Esc`, re-click, empty canvas click), double-click edit, single-instance lock, rotating diagnostic logs (`logs/checklist.log`), and loopback Google OAuth 2.0 sync.
  - Full management dialogs, CSV/JSON log export, keyboard shortcuts (`Ctrl+N`, `Ctrl+Z`, `F5`, `Enter`, `Esc`, `Delete`), headless `--smoke-test`, and `jpackage` `.deb`/`.exe`/`.msi` + Shadow fat-JAR packaging.
- **`android-app` (Android 8.0+ / API 26–34):**
  - Material 3 Day/Night UI (`SteelBlue` `#4682B4`), adaptive launcher icon, and vector drawables matching the Desktop look and feel.
  - `MainActivity` with collapsible Category cards, Project/Category/`Upcoming (7d)` filters, check-circle completion, tap-to-edit, long-press/editor delete, Undo/Sync toolbar actions, and secondary management dialogs (`Notes`, `Templates`, `Recurring`, `Projects`, `Categories` + Waterfall actions, `Completed Log` SAF CSV/JSON export, `Settings`, and `Help / About` with Diagnostic Log sharing).
  - Google Sign-In (`drive.file`), `ExecutorService` debounced/foreground/midnight sync controller, and 15-minute `WorkManager` periodic background sync.
- **CI/CD & Documentation:**
  - Local `./ci.sh`, `./update-deps.sh`, Spotless, Checkstyle, PMD, SpotBugs, Android Lint, `codespell`, Robolectric tests, and GitHub Actions CI + release workflows.
