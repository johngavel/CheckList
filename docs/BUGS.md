<!-- Copyright (c) 2026-2027 John J. Gavel | SPDX-License-Identifier: MIT -->

# Checklist — Bugs & Issues Tracker

Local tracker for bugs, regressions, design mismatches, test gaps, and UI/UX issues found during development, requirements/design audits, and physical device testing ([docs/TEST_PLAN.md](docs/TEST_PLAN.md)) for **Cascade Checklist** (`com.gavel.checklist`).

---

## Conventions

- **Severity:**
  - `Critical` — Crash, data loss, or corrupt persistence/backup
  - `High` — Broken core workflow or incorrect domain math/rules
  - `Medium` — Degraded UX or layout issue with a workaround
  - `Low` — Minor visual polish, wording, or edge-case annoyance
- **Status:** `Open` | `In Progress` | `Fixed (Unverified)` | `Verified` | `Won't Fix`
- **Area:** `Core / Sync` | `Desktop UI` | `Android UI` | `Build / CI` | `Requirements / Spec` | `Design / Architecture` | `Tests / QA`

---

## Summary

| ID | Status | Severity | Area | Summary | Found In | Fixed In |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `BUG-CORE-01` | Verified | Critical | Core / Sync | Owner shared project renamed by collaborator name collision | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-02` | Verified | Critical | Core / Sync | Moving item from shared back to private resurrects across collaborators | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-03` | Verified | High | Core / Sync | Mixed private/shared and multi-shared `TaskTemplate` sync gaps | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-04` | Verified | Critical | Core / Sync | Second personal device leaks left shared items to personal Drive | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-05` | Verified | Medium | Core / Sync | Recurrence conflict reconcilers run unlocked on stale pre-HTTP snapshots | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-06` | Verified | Medium | Core / Sync | `executeSinglePass` shared error isolation, stale `sharedTimes`, and missed shared `nextRunDate` upload | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-07` | Verified | Medium | Core / Sync | Coalesced `syncNow()` waiters swallow active-thread sync errors | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-08` | Verified | Medium | Core / Sync | `TaskLifecycleService.undoLastCompletion` wedges `undoStack` on missing project/category | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-09` | Verified | Medium | Core / Sync | Null/missing JSON fields leak unchecked `NullPointerException` | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-10` | Verified | Medium | Core / Sync | `SyncMerger` private-vs-shared project dedup and category fan-in validation gaps | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-11` | Verified | Medium | Core / Sync | `SharedProjectSync` category tombstone, duplicate-UUID, URL `#fragment`, and `prepareShare` lock gaps | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-12` | Verified | Medium | Core / Sync | `DriveHttpClient` duplicate filenames, folder pagination, HTTP timeouts, and null revision check | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-13` | Verified | Low | Core / Sync | `RecurrenceEngine` lacks iteration cap for extreme historical `startDate` | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-14` | Verified | Critical | Core / Sync | Multi-step Undo broken (`undoLastCompletion()` never pops `CompletionReceipt` on success) | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-15` | Verified | High | Core / Sync | Shared collaborator items created in a name-matched category upload orphaned `categoryId`s | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-16` | Verified | High | Core / Sync | `SharedProjectSync.syncProjectDescriptor()` overwrites concurrent `leaveSharedProject` and ping-pongs `updatedAt` | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-17` | Verified | Critical | Core / Sync | Sharing/joining `SeedData.GENERAL_PROJECT_ID` converts collaborator's private `General` project and leaks private data | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-18` | Verified | Critical | Core / Sync | Post-sync recurrence overwrites remote `SchemaVersionException` `tasks.json` / `recurring-tasks.json` | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-19` | Verified | Medium | Core / Sync | `syncProjects()` and `syncCategories()` conflict retries lose concurrent local catalog edits | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-20` | Verified | Medium | Core / Sync | `PersonalSyncSupport.runRecurrenceAndUpload()` skips uploading updated `nextRunDate` when `generatedCount == 0` | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-21` | Verified | Medium | Core / Sync | `SharedCategorySync.reconcileCategories()` can create duplicate active category names when reviving a deleted ID | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-22` | Verified | Medium | Core / Sync | `JsonStore` propagates unchecked `DateTimeParseException` on malformed date/timestamp strings | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-23` | Verified | Medium | Core / Sync | `DriveHttpClient.isFolderAlive()` omits `tokenProvider.invalidateAccessToken` on HTTP 401 | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-24` | Verified | Low | Core / Sync | `ChecklistService.leaveSharedProject()` discards undo receipts before checking `isShared()` | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-25` | Verified | Medium | Core / Sync | `DriveSyncEngine.executeSinglePass()` advances `lastSyncAt` even when `personalOutcome.firstFailure()` failed | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-26` | Verified | High | Core / Sync | `JsonStore` writes `.bak` backups but never recovers from `.bak` on corrupt primary JSON | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-27` | Verified | High | Core / Sync | `SyncMerger.deduplicateProjects()` allows duplicate active Project names across private vs. shared projects | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-28` | Verified | Medium | Core / Sync | `ScheduleAndNoteService.updateRecurringTask()` ignores `customIntervalDays` edits and backfills historical dates | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-29` | Verified | Medium | Core / Sync | `TaskLifecycleService.deleteTask()` does not clear `undoStack` receipts for deleted task, letting Undo resurrect it | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-30` | Verified | Medium | Core / Sync | `SharedCategorySync` uploads shared category with `nextCategoryId` pointing to filtered-out/remapped local category ID | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-01` | Verified | High | Desktop UI | `DesktopSyncController.connectDrive` sets `OFFLINE` on error and flashes `SYNCED` before first sync | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-02` | Verified | High | Desktop UI | `DesktopSyncController.shutdown()` EDT blocking, daemon leak, and post-dispose `done()` callbacks | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-03` | Verified | High | Desktop UI | `Enter` and `Delete` shortcuts blocked by toolbar focus; `upcomingCheck` fires task shortcuts | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-04` | Verified | High | Desktop UI | `CategorySectionPanel` collapse click jitter/right-click and stuck `checkBtn` hover | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-05` | Verified | Medium | Desktop UI | `CategoriesDialog.createNewCategory()` overwrites cleared fields with old selection | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-06` | Verified | Medium | Desktop UI | `CompletedLogDialog` empty `yearCombo`, unrestricted empty export, and active-only project filter | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-07` | Verified | Medium | Desktop UI | `SettingsDialog` OAuth cancel/disposal leaks and stale `Sync Now` status | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-08` | Verified | Low | Desktop UI | `NotesDialog`, `RecurringTasksDialog`, and `TemplatesDialog` minor UX quirks | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-09` | Verified | Medium | Build / CI | `Main` installs log handler before acquiring lock; `applicationDefaultJvmArgs` misses `--add-opens` | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-10` | Verified | High | Desktop UI | Race between `disconnectDrive()` and in-flight `SyncWorker` corrupts `cachedSyncEnabled` and banner | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-11` | Verified | High | Desktop UI | Desktop `SettingsDialog` leaks `SyncStatusListener` and pending OAuth socket on title-bar `X` close | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-12` | Verified | High | Build / CI | `snap/snapcraft.yaml` has broken Java path, dumps extraneous `dist/` files, and lacks desktop entry | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-13` | Verified | Medium | Desktop UI | `DesktopSyncController.shutdown()` touches Swing timers off-EDT and leaves non-daemon exit thread | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-14` | Verified | Medium | Desktop UI | Desktop `ProjectsDialog` `Leave Shared` button misses `revalidate()` and async callbacks corrupt enablement | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-15` | Verified | Medium | Build / CI | Windows `jpackage` installers omit `--win-upgrade-uuid` | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-16` | Verified | Medium | Desktop UI | `DesktopOAuthTokenProvider` overlapping connect/cancel, no-browser fallback, and unsynchronized token dir | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-17` | Verified | Low | Desktop UI | `MainFrame.toggleCategoryCollapse()` unnecessarily rebuilds filter combos and loses scroll position | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-18` | Verified | Low | Desktop UI | Silent no-ops and editor reset quirks in Desktop `CategoriesDialog`, `RecurringTasksDialog`, and `TemplatesDialog` | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-19` | Verified | High | Desktop UI | `DesktopOAuthTokenProvider` does not override `invalidateAccessToken(String)`, making HTTP 401 invalidation a no-op | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-20` | Verified | High | Desktop UI | `DesktopSyncController.connectDrive()` and `completeBackgroundWorker()` lack `syncEpoch` / shutdown guards | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-21` | Verified | High | Build / CI | `snap/snapcraft.yaml` specifies invalid `desktop: meta/gui/...` path and overly restrictive `stage:` list | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-22` | Verified | Medium | Desktop UI | Desktop `MainFrame.rebuildSections()` drops orphaned tasks while `summaryLabel` counts them | `v0.1.4` | `v0.1.5` |
| `BUG-DESK-23` | Verified | Medium | Desktop UI | Desktop `ProjectsDialog` leaves `Share...` enabled for non-shareable `General` project | `v0.1.4` | `v0.1.5` |
| `BUG-AND-01` | Verified | High | Android UI | `AndroidOAuthTokenProvider` misclassifies transient `IOException` as `AuthException` | `v0.1.4` | `v0.1.5` |
| `BUG-AND-02` | Verified | High | Android UI | Unmanaged `AlertDialog` leaks on rotation and stopped-Activity `showError` / SAF cancel leaks | `v0.1.4` | `v0.1.5` |
| `BUG-AND-03` | Verified | High | Android UI | `MainActivity.onStart()` triggers Drive sync on every rotation, SAF return, and Reconnect Sign-In | `v0.1.4` | `v0.1.5` |
| `BUG-AND-04` | Verified | High | Android UI | `AndroidSyncController` worker/share `syncInFlight` gap and `disableDriveSync()` banner race | `v0.1.4` | `v0.1.5` |
| `BUG-AND-05` | Verified | High | Android UI | `ChecklistSectionAdapter` midnight `DiffUtil` bug and broken bottom/side card borders | `v0.1.4` | `v0.1.5` |
| `BUG-AND-06` | Verified | High | Android UI | `themes.xml` M3 purple dialog surfaces and white status bar icons on white bar | `v0.1.4` | `v0.1.5` |
| `BUG-AND-07` | Verified | Medium | Android UI | `TaskEditorDialog` Neutral `"Delete"` dismisses editor before confirmation | `v0.1.4` | `v0.1.5` |
| `BUG-AND-08` | Verified | Medium | Android UI | Android `TemplatesDialog` missing `"Cancel"`, missing item reorder, and uncaught `IllegalArgumentException` in Apply | `v0.1.4` | `v0.1.5` |
| `BUG-AND-09` | Verified | Medium | Android UI | Android `ProjectsDialog` async dismiss-before-error, unguarded `Join Shared`, and copy-retrigger | `v0.1.4` | `v0.1.5` |
| `BUG-AND-10` | Verified | Medium | Android UI | Android `CompletedLogDialog` unscrolled `ListView`, empty export, triple load, and active-only projects | `v0.1.4` | `v0.1.5` |
| `BUG-AND-11` | Verified | Medium | Android UI | Android `CategoriesDialog` signed sort-order keypad, reopen on error, and missing `wrapInScroll` | `v0.1.4` | `v0.1.5` |
| `BUG-AND-12` | Verified | High | Android UI | `AndroidSyncController.runSharedAction()` can permanently deadlock `syncInFlight = true` | `v0.1.4` | `v0.1.5` |
| `BUG-AND-13` | Verified | High | Android UI | `AndroidSyncController.runBlockingSyncForWorker()` races `syncInFlight` and drops `followUpSyncPending` | `v0.1.4` | `v0.1.5` |
| `BUG-AND-14` | Verified | Medium | Android UI | `MainActivity` Reconnect sign-in clears account before cancel check, alerts on `12501`, and can leak `suppressStartSyncOnce` | `v0.1.4` | `v0.1.5` |
| `BUG-AND-15` | Verified | Medium | Android UI | Orphaned tasks (deleted category) counted in `MainActivity` summary while dropped by `ChecklistSectionAdapter` | `v0.1.4` | `v0.1.5` |
| `BUG-AND-16` | Verified | Medium | Android UI | Android dialogs dismiss and lose unsaved edits / in-progress async share/join state on rotation | `v0.1.4` | `v0.1.5` |
| `BUG-AND-17` | Verified | Medium | Android UI | Narrow portrait screens clip horizontal button rows in Android `SettingsDialog` and `DialogUiSupport.buildDateRow` | `v0.1.4` | `v0.1.5` |
| `BUG-AND-18` | Verified | Medium | Android UI | `AndroidOAuthTokenProvider.isConfigured()` bypasses injected `accountLookup` | `v0.1.4` | `v0.1.5` |
| `BUG-AND-19` | Verified | Low | Android UI | `DialogUiSupport.TRACKED_DIALOGS` retains dismissed dialog refs until `onDestroy()` and skips `ContextWrapper` unwrap | `v0.1.4` | `v0.1.5` |
| `BUG-AND-20` | Verified | Low | Android UI | `item_category_header.xml` left accent bar overlaps 1dp card border and protrudes at `12dp` rounded corners | `v0.1.4` | `v0.1.5` |
| `BUG-AND-21` | Verified | Medium | Android UI | Sub-dialogs across Android list managers bypass parent `reopenList` on system Back / outside tap | `v0.1.4` | `v0.1.5` |
| `BUG-AND-22` | Verified | Medium | Android UI | `CompletedLogDialog` embeds `ListView` inside non-nested-scrolling `ScrollView` | `v0.1.4` | `v0.1.5` |
| `BUG-AND-23` | Verified | High | Android UI | `AndroidSyncController` drops live `AsyncShareJoinOutcome` delivery if Share/Join finishes after rotated `MainActivity.onStart()` | `v0.1.4` | `v0.1.5` |
| `BUG-AND-24` | Verified | High | Android UI | Android `MainActivity.launchGoogleSignIn()` removing `signOut()` prevents switching Google accounts via `Reconnect Drive` | `v0.1.4` | `v0.1.5` |
| `BUG-AND-25` | Verified | Medium | Android UI | Android `CompletedLogDialog` hardcodes `320dp` `ListView` height inside non-scrolling `LinearLayout` | `v0.1.4` | `v0.1.5` |
| `BUG-AND-26` | Verified | Medium | Android UI | Android `ProjectsDialog` still offers `"Share Project"` for reserved `General` project | `v0.1.4` | `v0.1.5` |
| `BUG-AND-27` | Verified | Low | Android UI | `ChecklistSectionAdapter` renders duplicate `"Uncategorized"` section cards across multiple deleted categories | `v0.1.4` | `v0.1.5` |
| `BUG-AND-28` | Verified | Medium | Android UI | Android rotation draft recovery omits unsaved inputs in `CategoriesDialog`, `RecurringTasksDialog`, `TemplatesDialog`, and `ProjectsDialog` | `v0.1.4` | `v0.1.5` |
| `DESIGN-01` | Verified | Low | Design / Architecture | Light canvas color mismatch (`#F5F7FA` vs `#EBF0F5`) | `v0.1.4` | `v0.1.5` |
| `DESIGN-02` | Verified | Medium | Design / Architecture | Upload-only-if-changed and per-file `SchemaVersionException` isolation not implemented | `v0.1.4` | `v0.1.5` |
| `DESIGN-03` | Verified | Low | Design / Architecture | `DESIGN.md §3.3`/`§3.4` signatures vs codebase (`undoCompletion(receipt)` / editable `nextRunDate`) | `v0.1.4` | `v0.1.5` |
| `DESIGN-04` | Verified | Low | Design / Architecture | Dialog and Help parity differences across Desktop and Android | `v0.1.4` | `v0.1.5` |
| `DESIGN-05` | Verified | Low | Build / CI | Repository layout and CI/CD details (`DESIGN.md §1.3`, `§7.2`, `§7.3`, `snap/`, Windows test gate) | `v0.1.4` | `v0.1.5` |
| `DESIGN-06` | Verified | Low | Design / Architecture | Stale version strings, test counts, missing doc entries, and `LogExporter.toMarkdown` timezone drift | `v0.1.4` | `v0.1.5` |
| `DESIGN-07` | Verified | Low | Design / Architecture | `docs/DESIGN.md §5.4` omits `AuthTokenProvider.invalidateAccessToken(String)` and `throws SyncException` | `v0.1.4` | `v0.1.5` |
| `TEST-CORE-01` | Verified | Medium | Tests / QA | Missing `:sync-core` tests for `DriveHttpClient` and `DriveIoSupport` pagination/error/conflict paths | `v0.1.4` | `v0.1.5` |
| `TEST-CORE-02` | Verified | Medium | Tests / QA | Missing `:sync-core` tests for `SharedProjectSync` and `SharedPartitionSync` edge cases | `v0.1.4` | `v0.1.5` |
| `TEST-CORE-03` | Verified | Medium | Tests / QA | Missing `:sync-core` tests for `WaterfallValidator`, `ChecklistService`, `RecurrenceEngine`, `LogExporter`, and `SyncMerger` | `v0.1.4` | `v0.1.5` |
| `TEST-CORE-04` | Verified | Medium | Tests / QA | Missing Pass-2 `:sync-core` regression tests (multi-step undo, shared remaps, `General` guard, schema guard, concurrency) | `v0.1.4` | `v0.1.5` |
| `TEST-DESK-01` | Verified | Medium | Tests / QA | Missing `:desktop-app` tests for sync controller, OAuth, `AppPaths`, `ThemeManager`, and Swing UI workflows | `v0.1.4` | `v0.1.5` |
| `TEST-DESK-02` | Verified | Medium | Tests / QA | Missing Pass-2 `:desktop-app` regression tests (disconnect race, shutdown flush, `SettingsDialog`, shortcuts, dialogs) | `v0.1.4` | `v0.1.5` |
| `TEST-AND-01` | Verified | Medium | Tests / QA | Missing `:android-app` tests for `DriveSyncWorker`, `AndroidOAuthTokenProvider`, `AndroidSyncController`, and Robolectric dialogs | `v0.1.4` | `v0.1.5` |
| `TEST-AND-02` | Verified | Medium | Tests / QA | Missing Pass-2 `:android-app` regression tests (`followUpSyncPending`, `MainActivity` sign-in/SAF, orphans, dialogs) | `v0.1.4` | `v0.1.5` |
| `TEST-PASS3-01` | Verified | Medium | Tests / QA | Missing Pass-3 automated regression tests across `:sync-core`, `:desktop-app`, and `:android-app` | `v0.1.4` | `v0.1.5` |
| `BUG-CORE-31` | Verified | High | Core / Sync | Non-transitive single-hop `idRemap` in `SyncMerger` orphans entities on 3-way duplicate names | `v0.1.5` | `v0.1.6` |
| `BUG-CORE-32` | Verified | High | Core / Sync | `ScheduleAndNoteService` persists historical `startDate`s exceeding `MAX_CATCH_UP_OCCURRENCES`, bricking launch/sync | `v0.1.5` | `v0.1.6` |
| `BUG-CORE-33` | Verified | High | Core / Sync | `SharedProjectSync.resolveUniqueLocalName` exceeds `MAX_TITLE_LENGTH` (200 chars) on collision | `v0.1.5` | `v0.1.6` |
| `BUG-CORE-34` | Verified | High | Core / Sync | `JsonStore` bypasses `.bak` recovery on 0-byte files and overwrites `.bak` before staging `.tmp` | `v0.1.5` | `v0.1.6` |
| `BUG-CORE-35` | Verified | Medium | Core / Sync | `DriveSyncEngine.executeSinglePass` double-counts `sharedOutcome.filesSynced()` | `v0.1.5` | `v0.1.6` |
| `BUG-CORE-36` | Verified | Medium | Core / Sync | `DriveHttpClient` omits `'root' in parents` / `orderBy` and leaks `JsonParseException` in `isFolderAlive` | `v0.1.5` | `v0.1.6` |
| `BUG-CORE-37` | Verified | Medium | Core / Sync | Moving an entity from Private to Shared emits no personal tombstone, letting a second device resurrect it | `v0.1.5` | `v0.1.6` |
| `BUG-CORE-38` | Verified | Low | Core / Sync | `SharedCategorySync.syncSharedCategories` ping-pongs `categories.json` uploads across different local orderings | `v0.1.5` | `v0.1.6` |
| `BUG-CORE-39` | Verified | Low | Core / Sync | `ScheduleAndNoteService.validateNoteLinks` rejects blank-string `projectId`/`categoryId` normalized to `null` by `Note` | `v0.1.5` | `v0.1.6` |
| `BUG-DESK-24` | Verified | High | Desktop UI | `DesktopOAuthTokenProvider.getAccessToken()` misclassifies transient network `IOException`s as `AuthException` | `v0.1.5` | `v0.1.6` |
| `BUG-DESK-25` | Verified | High | Desktop UI | `DesktopSyncController` / `DesktopSyncWorkers` clear `syncInFlight` prematurely and drop `followUpSyncPending` on stale epoch | `v0.1.5` | `v0.1.6` |
| `BUG-DESK-26` | Verified | High | Build / CI | `snap/snapcraft.yaml` omits `network-bind` plug, breaking Desktop loopback OAuth inside strict Snap | `v0.1.5` | `v0.1.6` |
| `BUG-DESK-27` | Verified | Low | Desktop UI | `HelpAboutDialog.openLogFile()` checks `checklist.log` instead of active rotating `checklist.log.0` | `v0.1.5` | `v0.1.6` |
| `BUG-AND-29` | Verified | Critical | Android UI | `NotesDialog.showNoteActions` combines `.setMessage()` and `.setItems()`, hiding Edit/Delete on Android | `v0.1.5` | `v0.1.6` |
| `BUG-AND-30` | Verified | High | Android UI | `HelpAboutDialog.show` combines `.setMessage()` and `.setItems()`, hiding all Help/About options on Android | `v0.1.5` | `v0.1.6` |
| `BUG-AND-31` | Verified | High | Android UI | Uncaught `IllegalArgumentException` crashes Android on orphaned task completion, double-tap, or sync-removed delete | `v0.1.5` | `v0.1.6` |
| `BUG-AND-32` | Verified | High | Android UI | `AndroidSyncController.runSharedAction()` races `runCoalescedSyncLoop()` on shared `syncInFlight` boolean | `v0.1.5` | `v0.1.6` |
| `BUG-AND-33` | Verified | Medium | Android UI | Rotating during in-flight Share/Join restores non-busy prompt and stacks outcome dialog on top | `v0.1.5` | `v0.1.6` |
| `BUG-AND-34` | Verified | Medium | Android UI | `CompletedLogDialog` filters with stale `projectId` on year switch and caches failed `IOException` queries | `v0.1.5` | `v0.1.6` |
| `BUG-AND-35` | Verified | Medium | Android UI | Rotation draft recovery drops Project/Category in `NotesDialog` and loses unsaved template in `TemplatesDialog.showItemEditor` | `v0.1.5` | `v0.1.6` |
| `BUG-AND-36` | Verified | Medium | Build / CI | Bundle full third-party open-source licenses (Apache 2.0 text + runtime dependency notices) into Android/Desktop builds and add in-app Open-Source Licenses viewer | `v0.1.6` | `v0.1.7` |
| `BUG-CORE-40` | Fixed (Unverified) | High | Core / Sync | Joining a shared project fails with HTTP 404 for collaborators under `drive.file` OAuth scope | `v0.1.6` | `v0.1.7` |
| `BUG-DESK-28` | Verified | Medium | Desktop UI | Task row Project column too narrow (~7 chars truncated); widened to 208px on Desktop and 116dp/168dp on Android | `v0.1.6` | `v0.1.7` |
| `BUG-AND-37` | Verified | Medium | Android UI | Replace Android `RecurringTasksDialog` list popup with a full-screen activity matching the main Tasks screen layout | `v0.1.7` | `v0.1.8` |
| `BUG-AND-38` | Verified | Medium | Android UI | Replace Android `NotesDialog` list popup with a full-screen `NotesActivity` matching the main Tasks screen | `v0.1.7` | `v0.1.8` |
| `BUG-AND-39` | Verified | Medium | Android UI | Replace Android `CompletedLogDialog` popup with a full-screen `CompletedLogActivity` matching the main Tasks screen | `v0.1.7` | `v0.1.8` |
| `BUG-AND-40` | Verified | Medium | Android UI | Replace Android `TemplatesDialog` nested popups with a full-screen `TemplatesActivity` matching the main Tasks screen | `v0.1.7` | `v0.1.8` |
| `BUG-AND-41` | Verified | Medium | Android UI | Replace Android `CategoriesDialog` popup with a full-screen `CategoriesActivity` showing live Waterfall Progression and category cards | `v0.1.7` | `v0.1.8` |
| `BUG-AND-42` | Verified | Medium | Android UI | Replace Android `ProjectsDialog` popup with a full-screen `ProjectsActivity` with `[Shared]` badges and Share/Join/Leave controls | `v0.1.7` | `v0.1.8` |
| `BUG-AND-43` | Verified | Low | Android UI | Replace Android `SettingsDialog` popup with a full-screen `SettingsActivity` for Drive sync and theme selection | `v0.1.7` | `v0.1.8` |
| `BUG-AND-44` | Verified | Low | Android UI | Replace Android `HelpAboutDialog` popup with a full-screen `HelpAboutActivity` for Quick Help, licenses, and Diagnostic Log | `v0.1.7` | `v0.1.8` |
| `BUG-CORE-41` | Verified | Medium | Core / Sync | Remember last created task's Project and Category for the current session when opening New Task (Desktop & Android) | `v0.1.7` | `v0.1.8` |
| `REQ-01` | Verified | Medium | Requirements / Spec | Contradictions & unimplemented claims in `REQUIREMENTS.md` and `PRIVACY_POLICY.md` (shared waterfall links, Drive picker, unlinked insert, shared folders) | `v0.1.8` | `v0.1.9` |
| `REQ-02` | Verified | Medium | Requirements / Spec | Unspecified behavioral rules for New Task session defaults, Shared Project lifecycle (`General`/delete/owner leave), and Recurring catch-up/parity | `v0.1.8` | `v0.1.9` |
| `REQ-03` | Verified | Medium | Requirements / Spec | Restricted `drive` scope vs. public Google Play Store CASA audit and `targetSdk 34` policy gap | `v0.1.8` | `v0.1.9` |
| `DESIGN-08` | Verified | Low | Design / Architecture | Stale `DESIGN.md`, `REQUIREMENTS.md`, `TEST_PLAN.md`, and `TRACEABILITY_MATRIX.md` references after `v0.1.7`–`v0.1.8` | `v0.1.8` | `v0.1.9` |
| `BUG-CORE-42` | Verified | Medium | Core / Sync | `TaskLifecycleService` `lastCreatedProjectId`/`lastCreatedCategoryId` lack thread-safe publication and retain stale IDs on delete/leave | `v0.1.8` | `v0.1.9` |
| `BUG-DESK-29` | Verified | High | Desktop UI | Fixed `PROJECT_COL_WIDTH = 208` crushes Task title to `0px` and misaligns headers at minimum window width (`380×320`) | `v0.1.8` | `v0.1.9` |
| `BUG-DESK-30` | Verified | Medium | Desktop UI | `DesktopOAuthTokenProvider` retains legacy `"desktop-user"` credential / races `disconnect()`; `SettingsDialog` blocks re-consent on upgrade | `v0.1.8` | `v0.1.9` |
| `BUG-DESK-31` | Verified | Low | Desktop UI | Desktop `HelpAboutDialog` documents wrong-case log filename `Completed-<Year>.json` | `v0.1.8` | `v0.1.9` |
| `BUG-AND-45` | Verified | Critical | Android UI | `CompletedLogActivity` infinite reload/re-layout loop, rotation spinner mismatch, and large export payload in `Bundle` | `v0.1.8` | `v0.1.8` |
| `BUG-AND-46` | Verified | High | Android UI | `ProjectsActivity` Share success reopens legacy `ProjectsDialog` popup and loses Share Result on rotation | `v0.1.8` | `v0.1.9` |
| `BUG-AND-47` | Verified | High | Android UI | `CategoriesCardAdapter` hides Detach on waterfall chain tails and leaves Move Up/Down enabled on invalid nodes | `v0.1.8` | `v0.1.9` |
| `BUG-AND-48` | Verified | High | Android UI | `RecurringSectionAdapter` & `RecurringTasksActivity` column header misalignment, broken card borders, wrong `"task"` badge, dropped orphans, and unpersisted collapse state | `v0.1.8` | `v0.1.9` |
| `BUG-AND-49` | Verified | High | Android UI | `TemplateDetailActivity` applies stale saved template, silently discards unsaved edits on Back, and loses item editor on rotation | `v0.1.8` | `v0.1.9` |
| `BUG-AND-50` | Verified | High | Android UI | Android Recurring Tasks & Notes edit dialogs lack a Delete action (undocumented long-press only) | `v0.1.8` | `v0.1.9` |
| `BUG-AND-51` | Verified | Medium | Android UI | `CategoriesActivity.promptInsertDirection` leaks unmanaged `AlertDialog` on rotation | `v0.1.8` | `v0.1.9` |
| `BUG-AND-52` | Verified | Medium | Android UI | `TextViewerActivity` passes diagnostic log body through `Intent` extras (`TransactionTooLargeException` risk) and reads log on UI thread | `v0.1.8` | `v0.1.9` |
| `BUG-AND-53` | Verified | Medium | Android UI | `ProjectsCardAdapter` hides Delete for `General` project (parity regression) and leaves Share enabled when Drive sync is off | `v0.1.8` | `v0.1.9` |
| `BUG-AND-54` | Verified | Medium | Android UI | Android secondary screen sync lifecycle gaps (lost `WorkManager` promotion on background, no live sync refresh, switch-account sign-out race, duplicate cold-start work) | `v0.1.8` | `v0.1.9` |
| `BUG-AND-55` | Verified | Medium | Android UI | `item_category_manage_card.xml` clips `↑`/`↓` arrows inside `48dp` Material3 buttons (`padding` not zeroed) | `v0.1.8` | `v0.1.9` |
| `BUG-AND-56` | Verified | Medium | Android UI | Portrait phone (`360dp`) Task title column squeezed by `116dp` fixed Project column; filter spinners truncate `"All Projects"`/`"All Categories"` and differ across screens | `v0.1.8` | `v0.1.9` |
| `BUG-AND-57` | Verified | Low | Android UI | Unconstrained pill rows in `item_note_card.xml`/`item_completed_log_row.xml`, empty subtitle gap, missing `[Shared]` badges in secondary filters, and deleted-entity edit draft fallback | `v0.1.8` | `v0.1.9` |
| `TEST-UI-01` | Verified | Low | Tests / QA | Android UI mockup snapshots added for all 11 Activities (16 PNGs); Desktop UI mockups added (`DesktopUiMockupTest`) | `v0.1.8` | `v0.1.9` |
| `BUG-CORE-43` | Verified | High | Core / Sync | Copy shared project and its items into a private project for the current user when owner leaves or Drive folder access is revoked/trashed | `v0.1.8` | `v0.1.9` |
| `BUG-DESK-32` | Verified | Medium | Desktop UI | Upgrade Desktop `RecurringTasksDialog` to collapsible Category cards with Project/Category filters for parity with Android | `v0.1.8` | `v0.1.9` |
| `REQ-04` | Verified | High | Requirements / Spec | Mixed-project template sync requirement (`REQUIREMENTS.md:109`) contradicts `SyncCollections.isSingleSharedTemplate` (keeps mixed templates in personal Drive) | `v0.1.9` | `main` |
| `REQ-05` | Verified | Medium | Requirements / Spec | `REQUIREMENTS.md` §4 & `TEST_PLAN.md` §2.3 still describe horizontal `DUE | PROJECT | TASK` rows on Android portrait (contradicting Option C `< 520dp` layout) and simplify `RecurringTask` `nextRunDate` rules | `v0.1.9` | `main` |
| `REQ-06` | Verified | Medium | Requirements / Spec | `REQUIREMENTS.md` §6.2 / `DESIGN.md` §7.3 claim `release.yml` stamps from Git tag (it reads `gradle.properties`); `README.md` cites wrong `.deb` filename (`-1_amd64.deb`); `snap/snapcraft.yaml` stale at `0.1.6`; `PRIVACY_POLICY.md` omits collaborator email permission API submission | `v0.1.9` | `main` |
| `DESIGN-09` | Verified | High | Design / Architecture | `TRACEABILITY_MATRIX.md` §2 has 3 nonexistent/stale symbol names (`AndroidSyncController.disconnectDrive`, `ValidationUtils.normalizeNotes`, stale `MainActivityTest` method) and 4 wrong test counts; `TEST_PLAN.md` omits `v0.1.9` owner-leave recovery & Recurring card checks | `v0.1.9` | `main` |
| `DESIGN-10` | Verified | Medium | Design / Architecture | `DESIGN.md` retains stale details across §1.2–§7.3 (Android Checkstyle/PMD/SpotBugs omitted from §7.2, JaCoCo/`verifyThirdPartyNotices`/`-PrequireReleaseSigning` omitted, `Theme.MaterialComponents.DayNight`, stale `SyncWorker` & static 4-library license list, `SharedCategorySync`/`DriveIoSupport` attribution, `JsonStore` write order, `CompletionReceipt.logYear`, Play Store deferred note) | `v0.1.9` | `main` |
| `BUG-CORE-44` | Verified | Critical | Core / Sync | Owner-leave recovery (`deleted` `project.json` descriptor) silently skips copying collaborator entities (`resolveDescriptor` writes `deleted=true` before `copySharedProjectToPrivate` checks `!p.deleted()`) and follow-up cleanup permanently deletes local data | `v0.1.9` | `main` |
| `BUG-CORE-45` | Verified | High | Core / Sync | Revoked/trashed shared Drive folder bypasses private-copy recovery when collaborator created any file inside the folder (`listFileEntries` returns non-empty HTTP 200, skipping `inspectFolder` and failing on `createJsonFileWithMeta`) | `v0.1.9` | `main` |
| `BUG-CORE-46` | Verified | High | Core / Sync | `SharedProjectRecovery.notifyOwnerLeaving()` uses raw `now` without checking remote `project.json` `updatedAt` (clock skew/tie drops `deleted=true`) and lacks `syncMonitor` coordination with concurrent `syncNow()` | `v0.1.9` | `main` |
| `BUG-CORE-47` | Verified | Medium | Core / Sync | Post-recovery personal follow-up sync is skipped during coalesced retries (`!coalescedRetry`), `runRecurrenceAndUpload()` uses stale pre-conversion `sharedProjectIds`, and `copySharedProjectToPrivate()` generates random UUIDs instead of deterministic IDs | `v0.1.9` | `main` |
| `BUG-DESK-33` | Verified | High | Desktop UI | `DesktopOAuthTokenProvider.connectInteractive()` does not clear cached `USER_KEY` before `authorize(USER_KEY)`, so `"Reconnect Google Drive"` returns the cached revoked/expired token without launching the browser | `v0.1.9` | `main` |
| `BUG-DESK-34` | Verified | High | Desktop UI | `SettingsDialog.applyLiveStatus()` ignores `needsReauthentication()`, and `DesktopSyncController.connectDrive()` overwrites `lastBannerState` to `LOCAL_ONLY` on failed/cancelled reconnect | `v0.1.9` | `main` |
| `BUG-DESK-35` | Verified | High | Desktop UI | `ProjectsDialog.leaveSelected()` executes blocking Google Drive HTTPS calls (`notifyOwnerLeavingSharedProject`) synchronously on the Swing EDT instead of a background `SwingWorker` | `v0.1.9` | `main` |
| `BUG-DESK-36` | Verified | High | Desktop UI | Uncaught `IllegalArgumentException` leaks to Swing EDT on Desktop task complete/delete/undo (`MainFrame`) and secondary dialog deletes (`NotesDialog`, `RecurringTasksDialog`, `TemplatesDialog`) | `v0.1.9` | `main` |
| `BUG-DESK-37` | Verified | Medium | Desktop UI | Desktop `RecurringTasksDialog` uses ephemeral local `HashSet` instead of sharing persisted `DesktopSettings.collapsedCategoryIds()` with `MainFrame` | `v0.1.9` | `main` |
| `BUG-DESK-38` | Verified | Medium | Desktop UI | `RecurringSectionPanel` title clicks swallowed by `ToolTipManager`, long titles compress `NEXT RUN`/`FREQUENCY` columns below headers, and `RecurringTasksDialog.refreshList()` leaves filtered-out schedule selected | `v0.1.9` | `main` |
| `BUG-AND-58` | Verified | High | Android UI | Activity transition `onStop()` unconditionally clears `SyncStatusListener`/`secondaryListener`, freezing `MainActivity` sync banner and dropping live updates; `ProjectsActivity`/`SettingsActivity` double-dispatch callbacks | `v0.1.9` | `main` |
| `BUG-AND-59` | Verified | High | Android UI | Uncaught `IllegalArgumentException` crash on Delete inside `v0.1.9` Android Notes (`NotesDialog.java:354-364`) and Recurring Tasks (`RecurringDialogSupport.java:53-61`) edit dialogs | `v0.1.9` | `main` |
| `BUG-AND-60` | Verified | High | Android UI | Owner-leave race in `AndroidSyncSupport.runLeaveShared` releases `engineLock` (and omits `SyncSlotTracker`) before `leaveSharedProject()`; `ProjectsDialogSupport.confirmLeave()` lacks busy-state and `isContextAlive` guards | `v0.1.9` | `main` |
| `BUG-AND-61` | Verified | High | Android UI | `SyncSlotTracker` non-atomic `shouldContinueCoalescedLoop()`/`finishForeground()` can drop coalesced follow-up syncs, and `tryBeginWorker()` does not check `workerSyncInFlight` (allowing overlapping `DriveSyncWorker` runs) | `v0.1.9` | `main` |
| `BUG-AND-62` | Verified | High | Android UI | `TemplateDetailActivity` omits `existing.id()` from `onSaveInstanceState()`, so rotating after `Apply` on a new template causes duplicate-name failure on subsequent Save/Apply | `v0.1.9` | `main` |
| `BUG-AND-63` | Verified | Medium | Android UI | Background resume onto a secondary screen skips Drive sync (`onActivityStart(false, false)`), and `triggerSyncNow()` does not clear `pendingSecondaryEdits` (causing redundant sync on return) | `v0.1.9` | `main` |
| `BUG-AND-64` | Verified | Medium | Android UI | `SettingsActivity.onStart()` unconditionally calls `reconcileIfSignedOut()`, silently disabling Drive sync on scope upgrade (`drive.file` -> `drive`) or auth-expired states | `v0.1.9` | `main` |
| `BUG-AND-65` | Verified | Medium | Android UI | Rotating `MainActivity` while a delivered `ShareProjectResult` dialog is open discards the link/ID and reopens legacy `ProjectsDialog`; rotating while **Apply Template** dialog is open dismisses it and loses Override Project | `v0.1.9` | `main` |
| `BUG-AND-66` | Verified | Medium | Android UI | Disabled `Undo` and `Sync Now` toolbar icons on `MainActivity` render at 100% opacity, and `item_category_manage_card.xml` `↑`/`↓` buttons (`insetTop/Bottom=0dp`) stick out 12dp taller than sibling `Edit`/`Insert` buttons | `v0.1.9` | `main` |
| `BUG-AND-67` | Verified | Medium | Android UI | Fixed narrow columns truncate 6 of 10 Recurring Frequency pills inside `84dp` (`item_recurring_row.xml`) and risk clipping `w520dp` Due Dates (`74dp`) at >1.0x font scale | `v0.1.9` | `main` |
| `BUG-AND-68` | Verified | Low | Android UI | UI/accessibility polish from mockups (Dark Mode `OutlinedButton`/dialog text contrast `3.55:1` < WCAG AA `4.5:1`, non-wrapping `item_template_card.xml` buttons, sub-`48dp` filter spinners/checkbox, missing `layout_marginEnd` before badges, circular vs `8dp` `↑`/`↓` buttons, `/GavelChecklistData/` split wrap, Quick Help missing owner-leave recovery) | `v0.1.9` | `main` |
| `BUG-AND-69` | Verified | Low | Android UI | `TextViewerActivity` still reads `Source.LICENSES` synchronously on UI thread (dead `readSourceAsync` branch & unused `open()`/`EXTRA_BODY`), and dead legacy popup dialog classes + unused `MainActivity` SAF/Sign-In launchers remain in `src/main` | `v0.1.9` | `main` |
| `TEST-UI-02` | Verified | Low | Tests / QA | `DesktopUiMockupTest` only renders bare `CategorySectionPanel`/`RecurringSectionPanel` cards instead of full `MainFrame`/`RecurringTasksDialog` chrome, and `UiMockupTest`'s raw `item_category_header.png`/`item_task_row.png` use stale sample formatting | `v0.1.9` | `main` |
| `BUILD-01` | Verified | Low | Build / CI | Update copyright year from `2026` to `2026-2027` across `LICENSE`, Spotless/CI header gates, source/doc files, and Help/About text | `v0.1.9` | `main` |
| `BUG-DESK-39` | Verified | Medium | Desktop UI | No immediate visual progress feedback when clicking Sync (`MainFrame` & `SettingsDialog` lack progress bar, `"Syncing..."` button text, and second-level timestamp) | `v0.1.9` | `main` |
| `BUG-AND-70` | Verified | Medium | Android UI | No immediate visual progress feedback when tapping Sync (`MainActivity` & `SettingsActivity` lack toolbar spinner, top progress bar, `"Syncing..."` button text, and second-level timestamp) | `v0.1.9` | `main` |

---

## Open Issues

### BUG-CORE-40 — Joining a shared project fails with HTTP 404 for collaborators under `drive.file` OAuth scope

- **Status:** Fixed (Unverified)
- **Severity:** High
- **Area:** Core / Sync
- **Found In:** `v0.1.6`
- **Steps to Reproduce:**
  1. User A shares a Cascade Checklist project with User B by email; Google Drive shows the shared folder and sends the share email to User B.
  2. User B confirms they can open and view the shared folder in Google Drive.
  3. User B pastes the shared folder link/ID into Cascade Checklist (`Projects -> Join Shared...`) and submits.
- **Expected:** Cascade Checklist reads `project.json` and joins the shared project, syncing tasks/notes/categories/recurring tasks/templates bidirectionally.
- **Actual:** Cascade Checklist fails with an HTTP `404` error from Google Drive API (`GET /drive/v3/files/{folderId}` in `SharedProjectSync.prepareJoin()` / `DriveHttpClient.getFileMetadata()`).
- **Root Cause / Notes:**
  - Cascade Checklist authenticates with the per-file OAuth scope `https://www.googleapis.com/auth/drive.file` (`ChecklistConstants.DRIVE_FILE_SCOPE`).
  - Under `drive.file`, Google Drive API restricts an authenticated user's token to files/folders **that user** created with the app or explicitly opened/selected through the app (e.g., via Google Picker / Drive "Open with"). A folder created by User A and shared with User B is visible to User B in the Google Drive web/mobile UI, but remains invisible to User B's `drive.file` API calls — Drive intentionally returns `HTTP 404 Not Found` (rather than `403`) to avoid disclosing existence.
  - Additionally, `DriveHttpClient` calls (`getFileMetadata`, `listFileEntries`, `downloadFileContent`, `createJsonFileWithMeta`, `updateJsonFileWithMeta`, `grantFolderWriterPermission`, `isFolderAlive`) do not pass `supportsAllDrives=true` / `includeItemsFromAllDrives=true`, which is also needed if a shared folder lives in a Google Workspace Shared Drive.
  - Candidate fix paths to decide before implementing: (A) integrate Google Drive Picker so the collaborator explicitly grants `drive.file` access to the shared folder while keeping the non-sensitive scope, or (B) upgrade OAuth scope to `https://www.googleapis.com/auth/drive` (requires re-authentication and Google restricted-scope verification if publishing publicly, though works in GCP Testing mode for up to 100 test users), plus adding `supportsAllDrives=true` / `includeItemsFromAllDrives=true` in `DriveHttpClient`.
- **Resolution:** Replaced `ChecklistConstants.DRIVE_FILE_SCOPE` (`drive.file`) with `ChecklistConstants.DRIVE_SCOPE` (`https://www.googleapis.com/auth/drive`) across `sync-core`, `desktop-app` (`DesktopOAuthTokenProvider`, bumping `USER_KEY` to `desktop-user-drive` so stale `drive.file` tokens re-consent), and `android-app` (`AndroidOAuthTokenProvider`), and added `supportsAllDrives=true` (plus `includeItemsFromAllDrives=true` on `listFileEntries`) across `DriveHttpClient` endpoints. Added unit tests in `SharedProjectEdgeCasesTest.driveScopeAndSharedDriveParams_coverSharedFolderRequests` and `AndroidSyncBugFixesTest`. *(Awaiting live two-account verification after updating GCP OAuth Consent Screen to `.../auth/drive`, adding the collaborator under Test Users, and reconnecting Drive on both devices.)*

### BUG-001 — Short descriptive title

- **Status:** Fixed (Unverified)
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.6`
- **Steps to Reproduce:**
  1. ...
- **Expected:** ...
- **Actual:** ...
- **Root Cause / Notes:** ...
- **Resolution:** Replaced `ChecklistConstants.DRIVE_FILE_SCOPE` (`drive.file`) with `ChecklistConstants.DRIVE_SCOPE` (`https://www.googleapis.com/auth/drive`) across `sync-core`, `desktop-app` (`DesktopOAuthTokenProvider`, bumping `USER_KEY` to `desktop-user-drive` so stale `drive.file` tokens re-consent), and `android-app` (`AndroidOAuthTokenProvider`), and added `supportsAllDrives=true` (plus `includeItemsFromAllDrives=true` on `listFileEntries`) across `DriveHttpClient` endpoints. Added unit tests in `SharedProjectEdgeCasesTest.driveScopeAndSharedDriveParams_coverSharedFolderRequests` and `AndroidSyncBugFixesTest`. *(Awaiting live two-account verification after updating GCP OAuth Consent Screen to `.../auth/drive`, adding the collaborator under Test Users, and reconnecting Drive on both devices.)*

### BUG-AND-37 — Replace Android RecurringTasksDialog list popup with a full-screen view matching the main Tasks screen

- **Status:** Open
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.7`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/RecurringTasksDialog.java`, `MainActivityDialogRouter.java`, `AndroidManifest.xml`
- **Expected:** Recurring task schedules open in a full-screen Activity matching the main Tasks screen look and feel (toolbar with back arrow, `@color/canvas_bg` canvas, rounded `@drawable/bg_card` cards, structured rows with Next Run Date / Frequency / Project / Category badges, empty state, and `+` FAB to add a new schedule; tap to edit, long-press or editor button to delete).
- **Actual:** Opening **Recurring Tasks** from the Android overflow menu shows a cramped `MaterialAlertDialogBuilder` plain-text `setItems()` popup (`<Title>\n<Frequency> | Next: <Date> | <Project> / <Category>`).
- **Root Cause / Notes:** `RecurringTasksDialog.show()` currently renders schedules as raw newline-separated strings in an `AlertDialog` list. Converting it to a dedicated `RecurringTasksActivity` (using `RecyclerView`, matching Light/Dark theme tokens, card styling, and pills from `MainActivity` / `item_task_row.xml`) is straightforward and keeps the existing add/edit form logic reusable.
- **Resolution:** *(fill when fixed)*

### BUG-AND-38 — Replace Android NotesDialog list popup with a full-screen NotesActivity

- **Status:** Open
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.7`
- **Location:** `android-app/.../ui/dialogs/NotesDialog.java`, `NotesDialogSupport.java`, `MainActivityDialogRouter.java`, `AndroidManifest.xml`
- **Expected:** Notes open in a full-screen `NotesActivity` matching the main Tasks screen (inline Project/Category/`None` filter bar at top, multi-line note cards with scope pills, empty state, and `+` FAB to add a note; tap to edit, long-press or editor button to delete).
- **Actual:** Opening **Notes** shows an `AlertDialog` plain-text list that requires opening a separate filter dialog to change Project/Category filters.
- **Root Cause / Notes:** Converting `NotesDialog.show()` to `NotesActivity` eliminates the nested filter popup and provides comfortable full-screen reading for multi-line notes (up to 500 chars), while reusing the note editor dialog.
- **Resolution:** *(fill when fixed)*

### BUG-AND-39 — Replace Android CompletedLogDialog popup with a full-screen CompletedLogActivity

- **Status:** Open
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.7`
- **Location:** `android-app/.../ui/dialogs/CompletedLogDialog.java`, `MainActivityDialogRouter.java`, `AndroidManifest.xml`
- **Expected:** Completed Log opens in a full-screen `CompletedLogActivity` matching the main Tasks screen (Year/Project filter bar at top, full-height `RecyclerView` log rows with timestamp/category/project badges, empty state, and toolbar actions for CSV/JSON SAF export).
- **Actual:** Opening **Completed Log** squeezes Year/Project spinners, a constrained `ListView`, and CSV/JSON export buttons into a popup dialog.
- **Root Cause / Notes:** Moving the log browser to a full-screen `CompletedLogActivity` provides full-height scrolling and cleaner toolbar export controls.
- **Resolution:** *(fill when fixed)*

### BUG-AND-40 — Replace Android TemplatesDialog nested popups with a full-screen TemplatesActivity

- **Status:** Open
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.7`
- **Location:** `android-app/.../ui/dialogs/TemplatesDialog.java`, `TemplatesDialogSupport.java`, `MainActivityDialogRouter.java`, `AndroidManifest.xml`
- **Expected:** Task Templates open in a full-screen `TemplatesActivity` matching the main Tasks screen (template cards with item previews, one-tap Apply, inline/detail item management & reordering, empty state, and `+` FAB).
- **Actual:** Managing templates currently stacks 3–4 `AlertDialog` popups deep (list → actions → template editor → item editor).
- **Root Cause / Notes:** Moving template browsing and item management to a full-screen `TemplatesActivity` eliminates multi-level dialog stacking.
- **Resolution:** *(fill when fixed)*

### BUG-AND-41 — Replace Android CategoriesDialog popup with a full-screen CategoriesActivity

- **Status:** Open
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.7`
- **Location:** `android-app/.../ui/dialogs/CategoriesDialog.java`, `CategoriesDialogSupport.java`, `MainActivityDialogRouter.java`, `AndroidManifest.xml`
- **Expected:** Categories & Waterfall open in a full-screen `CategoriesActivity` displaying the live **Waterfall Progression** chains at the top and Category cards with inline reorder/insert/edit/delete controls and `+` FAB.
- **Actual:** Opening **Categories** shows a plain-text `AlertDialog` list with a 7-option action popup and a separate dialog for Waterfall Progression.
- **Root Cause / Notes:** A full-screen `CategoriesActivity` makes waterfall progression visible alongside category cards and simplifies reordering.
- **Resolution:** *(fill when fixed)*

### BUG-AND-42 — Replace Android ProjectsDialog popup with a full-screen ProjectsActivity

- **Status:** Open
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.7`
- **Location:** `android-app/.../ui/dialogs/ProjectsDialog.java`, `ProjectsDialogSupport.java`, `MainActivityDialogRouter.java`, `AndroidManifest.xml`
- **Expected:** Projects open in a full-screen `ProjectsActivity` matching the main Tasks screen (project cards with `[Shared]` badges, `+` FAB, and clean Share / Join Shared / Leave Shared / Rename / Delete controls).
- **Actual:** Opening **Projects** uses a plain-text `AlertDialog` list that stacks additional dialogs for Share/Join/Leave actions and Drive network progress.
- **Root Cause / Notes:** A full-screen `ProjectsActivity` gives proper room for `[Shared]` badges and sharing controls without stacking progress popups.
- **Resolution:** *(fill when fixed)*

### BUG-AND-43 — Replace Android SettingsDialog popup with a full-screen SettingsActivity

- **Status:** Open
- **Severity:** Low
- **Area:** Android UI
- **Found In:** `v0.1.7`
- **Location:** `android-app/.../ui/dialogs/SettingsDialog.java`, `MainActivityDialogRouter.java`, `AndroidManifest.xml`
- **Expected:** Settings open in a full-screen `SettingsActivity` matching the app's Light/Dark theme for Google Drive sync status/controls and Light/Dark/System theme selection.
- **Actual:** Opening **Settings** shows a compact `AlertDialog` popup.
- **Root Cause / Notes:** Standard Android full-screen `SettingsActivity` provides a cleaner layout for Drive account status, sync actions, and theme controls.
- **Resolution:** *(fill when fixed)*

### BUG-AND-44 — Replace Android HelpAboutDialog popup with a full-screen HelpAboutActivity

- **Status:** Open
- **Severity:** Low
- **Area:** Android UI
- **Found In:** `v0.1.7`
- **Location:** `android-app/.../ui/dialogs/HelpAboutDialog.java`, `MainActivityDialogRouter.java`, `AndroidManifest.xml`
- **Expected:** Help / About opens in a full-screen `HelpAboutActivity` providing comfortable full-screen reading for Quick Help, Open Source Licenses, companion app links, and Diagnostic Log viewing/sharing.
- **Actual:** Opening **Help / About** shows a popup menu that opens nested scrollable `AlertDialog` popups for Quick Help, Open Source Licenses, and Diagnostic Logs.
- **Root Cause / Notes:** A full-screen `HelpAboutActivity` (or full-screen viewer sections) avoids cramped dialog reading for long license notices and diagnostic logs.
- **Resolution:** *(fill when fixed)*

### BUG-CORE-41 — Remember last created task's Project and Category for the current session when creating new tasks

- **Status:** Open
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.7`
- **Location:** `sync-core/.../service/ChecklistService.java`, `desktop-app/.../ui/dialogs/TaskDialog.java`, `android-app/.../ui/dialogs/TaskEditorDialog.java`
- **Expected:** When creating a series of new tasks during the same app session, opening **New Task** automatically pre-selects the Project and Category used for the last newly created task in that session (in-memory only — no cross-session persistence needed; falls back to defaults if the remembered Project/Category was deleted, and leaves **Edit Task** bound to the edited task's own Project/Category).
- **Actual:** Each time **New Task** is opened, Project and Category reset to the first/default items in the dropdowns, requiring re-selection for every task in a batch.
- **Root Cause / Notes:** `TaskLifecycleService` already tracks session-scoped in-memory state (`undoStack`) that resets on restart. Recording `lastCreatedProjectId` and `lastCreatedCategoryId` on `createTask(...)` (exposed via `ChecklistService`) and passing them as initial selections into Desktop `TaskDialog` and Android `TaskEditorDialog` when `existing == null` (while still honoring rotation drafts on Android) keeps Desktop and Android in parity cleanly.
- **Resolution:** *(fill when fixed)*
-->

---

---

## Resolved Issues

### BUG-CORE-01 — Owner shared project renamed by collaborator collision

- **Status:** Verified
- **Severity:** Critical
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedProjectSync.java` (`prepareJoin`, `computeJoinTimestamp`, `syncProjectDescriptor`)
- **Root Cause / Notes:** When Collaborator B had a private project with the same name, `prepareJoin` renamed B's local copy (`"<Name> (Shared)"`) with `joinedAt = now > remote.updatedAt()`. `syncProjectDescriptor` then uploaded `normalized` with `joinedAt` to the shared folder's `project.json`, overwriting the owner's project name.
- **Resolution:** Preserved the remote descriptor name on join collision without bumping `project.json` over the owner's canonical name; covered by unit tests and verified in `./ci.sh`.

### BUG-CORE-02 — Moving an item from shared back to private resurrects across collaborators

- **Status:** Verified
- **Severity:** Critical
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedPartitionSync.java` (`syncPartition`, `mergeAndSavePartition`, `filterCrossPartitionMoves`)
- **Root Cause / Notes:** Removing a task from a shared folder's `tasks.json` without a transfer marker/tombstone let Collaborator B's `SyncMerger.mergeById(localSlice, remoteSlice)` keep B's old copy and re-upload it into the shared folder.
- **Resolution:** Added cross-partition move filtering and tombstoning in `SharedPartitionSync`; covered by unit tests and verified in `./ci.sh`.

### BUG-CORE-03 — Mixed private/shared & multi-shared `TaskTemplate` sync gaps

- **Status:** Verified
- **Severity:** High
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SyncCollections.java` (`templateSpec`), `SharedPartitionSync.java` (`templatesSpec`)
- **Root Cause / Notes:** A template mixing private and shared items synced shared items to `/GavelChecklistData/`, while a template spanning two different shared projects (`S1` + `S2`) was excluded from personal sync and both shared folders.
- **Resolution:** Hardened template partitioning rules across `SyncCollections` and `SharedPartitionSync`; covered by unit tests and verified in `./ci.sh`.

### BUG-CORE-04 — Second personal device leaks left shared items to personal Drive

- **Status:** Verified
- **Severity:** Critical
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/service/CatalogAndWaterfallService.java` (`leaveSharedProject`), `DriveSyncEngine.java` (`activeSharedProjectIds`), `SharedProjectSync.java` (`syncSharedProject`)
- **Root Cause / Notes:** When Device 2 pulled `Project(deleted = true)` after Device 1 called `leaveSharedProject` (or when owner remotely deleted `project.json`), `activeSharedProjectIds` skipped deleted projects, causing Device 2's remaining local items for that project to be treated as private and uploaded to `/GavelChecklistData/`.
- **Resolution:** Excluded deleted/left shared project IDs from personal uploads and cleaned up orphaned local shared items; covered by unit tests and verified in `./ci.sh`.

### BUG-CORE-05 — Recurrence conflict reconcilers run unlocked on stale pre-HTTP snapshots

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/PersonalSyncSupport.java` (`reconcilePrivateRecurrenceTasks`, `reconcilePrivateRecurringSchedules`)
- **Root Cause / Notes:** Recurrence conflict reconcilers did not execute inside `io.runLocked(...)`, reload local lists, or run `LocalRepository.prune(...)`.
- **Resolution:** Wrapped conflict reconciliation inside `io.runLocked(...)`, reloaded fresh local state, and pruned tombstones; covered by unit tests and verified in `./ci.sh`.

### BUG-CORE-06 — `executeSinglePass` shared-project error isolation & stale `sharedTimes` / missed shared `nextRunDate` upload

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/DriveSyncEngine.java` (`executeSinglePass`, `syncAllSharedProjects`), `PersonalSyncSupport.java` (`uploadPrivateRecurrence`)
- **Root Cause / Notes:** One inaccessible shared folder (403/404) aborted `runRecurrenceAndUpload` and `saveSyncState`; `sharedTimes` snapshots could overwrite concurrent `leaveSharedProject`; advancing a shared `RecurringTask` with `generated == 0` did not upload updated `nextRunDate` in the same pass; `uploadPrivateRecurrence` uploaded personal files even when only shared schedules changed.
- **Resolution:** Isolated per-shared-folder failures, merged `sharedLastSyncAt` under lock, and scoped recurrence uploads to dirty partitions; covered by unit tests and verified in `./ci.sh`.

### BUG-CORE-07 — Coalesced `syncNow()` waiters swallow active-thread sync errors

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/DriveSyncEngine.java` (`syncNow`, `waitUntilIdle`)
- **Root Cause / Notes:** If the active sync thread failed with `AuthException`, `SyncException`, or `SchemaVersionException`, waiting callers returned `SyncResult(..., 0, 0, true)` instead of surfacing the failure.
- **Resolution:** Propagated active-thread failure outcomes to coalesced `syncNow()` waiters; covered by unit tests and verified in `./ci.sh`.

### BUG-CORE-08 — `TaskLifecycleService.undoLastCompletion` wedges `undoStack` on missing project/category

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/service/TaskLifecycleService.java` (`undoLastCompletion`)
- **Root Cause / Notes:** Deleting an unreferenced previous category, finishing and deleting its project, or calling `leaveSharedProject` left an un-undoable receipt stuck at the top of `undoStack`.
- **Resolution:** Popped/discarded un-undoable receipts and cleared invalid project receipts on `leaveSharedProject`; covered by unit tests and verified in `./ci.sh`.

### BUG-CORE-09 — Null/missing JSON fields leak unchecked `NullPointerException`

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/storage/JsonStore.java` (`parseListJson`, `readObject`), `DriveHttpClient.java` (`executeJson`)
- **Root Cause / Notes:** Missing/null fields in malformed JSON caused NPEs inside record compact constructors or null Gson returns instead of `IOException`/`SyncException`.
- **Resolution:** Caught malformed payload exceptions and null deserialization results in `JsonStore` and `DriveHttpClient`, converting them into checked `IOException`/`SyncException`; covered by unit tests and verified in `./ci.sh`.

### BUG-CORE-10 — `SyncMerger` private-vs-shared project dedup & category fan-in validation gaps

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SyncMerger.java` (`deduplicateProjects`, `normalizeCategoryLinks`)
- **Root Cause / Notes:** `deduplicateProjects` could merge a private and shared project with identical lowercase names; `normalizeCategoryLinks` did not resolve duplicate active `nextCategoryId` fan-in targets produced offline.
- **Resolution:** Separated private vs. shared dedup keys and resolved offline `nextCategoryId` fan-in deterministically; covered by unit tests and verified in `./ci.sh`.

### BUG-CORE-11 — `SharedProjectSync` category tombstone, duplicate-UUID, URL `#fragment`, and `prepareShare` lock gaps

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedProjectSync.java` (`prepareShare`, `parseFolderUrlToken`, `importMissingCategories`, `syncSharedCategories`)
- **Root Cause / Notes:** Locally tombstoned category matching a remote shared ID stayed `deleted = true`; matching-name custom UUIDs could duplicate into shared `categories.json`; `#fragment` / `*_id=` URL edge cases failed parsing; `prepareShare` loaded/saved projects in separate locks across network `createFolder`.
- **Resolution:** Extracted `SharedCategorySync`, hardened Drive folder URL token parsing, revived tombstoned shared category IDs, and reloaded under lock in `prepareShare`; covered by unit tests and verified in `./ci.sh`.

### BUG-CORE-12 — `DriveHttpClient` duplicate filenames, folder search pagination, HTTP timeouts & null revision check

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/DriveHttpClient.java` (`findFolderByName`, `listFileEntries`, `updateJsonFileChecked`)
- **Root Cause / Notes:** Folder/file listing lacked full `nextPageToken` pagination, deterministic duplicate handling, explicit HTTP timeouts, and null-safe revision checks.
- **Resolution:** Added pagination, deterministic duplicate tie-breaking, explicit OkHttp timeouts, and null-safe revision comparison via `DriveTransportSupport`; covered by unit tests and verified in `./ci.sh`.

### BUG-CORE-13 — `RecurrenceEngine` lacks iteration cap for extreme historical `startDate`

- **Status:** Verified
- **Severity:** Low
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/service/RecurrenceEngine.java` (`appendDueInstances`)
- **Root Cause / Notes:** An extreme historical `startDate` could cause unbounded catch-up iteration.
- **Resolution:** Added `MAX_CATCH_UP_OCCURRENCES` safety cap in `RecurrenceEngine`; covered by unit tests and verified in `./ci.sh`.

### BUG-CORE-14 — Multi-step Undo broken (`undoLastCompletion()` never pops `CompletionReceipt` on success)

- **Status:** Verified
- **Severity:** Critical
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/service/TaskLifecycleService.java` (`undoLastCompletion`)
- **Root Cause / Notes:** `undoLastCompletion()` called `undoStack.peek()` and returned `restored` without removing `receipt` from `undoStack` on success (removal only ran in `catch`), violating `REQUIREMENTS.md §2.3` and `DESIGN.md §3.3`.
- **Resolution:** Popped `receipt` from `undoStack` on successful undo; covered by `SyncCorePass2PersonalTest` and verified in `./ci.sh`.

### BUG-CORE-15 — Shared collaborator items created in a name-matched category upload orphaned `categoryId`s

- **Status:** Verified
- **Severity:** High
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedCategorySync.java`, `SharedPartitionSync.java`
- **Root Cause / Notes:** Collaborator B (`cB`, matching Owner A's `cA` by name) stripped `cB` via `filterDuplicateRemoteNames` so Drive kept `cA`, while `SharedPartitionSync` only remapped `cA -> cB` on download and never reverse-remapped `cB -> cA` on upload.
- **Resolution:** Added bidirectional category ID remapping (`uploadRemap` / `downloadRemap`) between `SharedCategorySync` and `SharedPartitionSync`; covered by `SyncCorePass2SharedTest` and verified in `./ci.sh`.

### BUG-CORE-16 — `SharedProjectSync.syncProjectDescriptor()` overwrites concurrent `leaveSharedProject` and ping-pongs `updatedAt`

- **Status:** Verified
- **Severity:** High
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedProjectSync.java` (`syncProjectDescriptor`, `canonicalizeDescriptorName`)
- **Root Cause / Notes:** Unconditionally upserted pre-HTTP `localProject` inside `io.runLocked`, reviving a project if `leaveSharedProject` ran mid-sync; `canonicalizeDescriptorName` also overwrote `localProject.updatedAt` with remote `T0 < T_join`, ping-ponging `updatedAt` every sync after a collision rename.
- **Resolution:** Checked fresh local state under lock before upserting and stabilized `updatedAt` handling; covered by `SyncCorePass2SharedTest` and verified in `./ci.sh`.

### BUG-CORE-17 — Sharing/joining `SeedData.GENERAL_PROJECT_ID` converts collaborator's private `General` project and leaks private data

- **Status:** Verified
- **Severity:** Critical
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedProjectSync.java` (`prepareShare`, `prepareJoin`), `SeedData.java`
- **Root Cause / Notes:** Because `GENERAL_PROJECT_ID` is identical across all installs, joining a shared `General` project replaced User B's local private `General` descriptor with `sharedFolderId` and uploaded User B's private tasks/notes/templates/logs to User A's shared folder (`REQUIREMENTS.md §3.1`).
- **Resolution:** Rejected `SeedData.GENERAL_PROJECT_ID` in both `prepareShare()` and `prepareJoin()`; covered by `SyncCorePass2SharedTest` and verified in `./ci.sh`.

### BUG-CORE-18 — Post-sync recurrence overwrites remote `SchemaVersionException` `tasks.json` / `recurring-tasks.json`

- **Status:** Verified
- **Severity:** Critical
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/DriveSyncEngine.java`, `PersonalSyncSupport.java`, `DriveIoSupport.java`
- **Root Cause / Notes:** When `tasks.json` or `recurring-tasks.json` threw `SchemaVersionException` during `syncPersonalEntities`, `runRecurrenceAndUpload` still executed and overwrote the newer-schema file on Drive with `schemaVersion = 2` data if a private recurring task was due (`DESIGN.md §5.3`).
- **Resolution:** Tracked schema-blocked filenames and skipped recurrence uploads for any blocked file; covered by `SyncCorePass2PersonalTest` and verified in `./ci.sh`.

### BUG-CORE-19 — `syncProjects()` & `syncCategories()` conflict retries lose concurrent local catalog edits

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/DriveSyncEngine.java` (`reconcileProjectsOnConflict`, `reconcileCategoriesOnConflict`)
- **Root Cause / Notes:** Conflict retry callbacks passed stale `resultRef.get().items()` instead of reloading from `repository` inside `io.runLocked`.
- **Resolution:** Reloaded current local projects and categories from `repository` inside `io.runLocked` on conflict retry; covered by `SyncCorePass2PersonalTest` and verified in `./ci.sh`.

### BUG-CORE-20 — `PersonalSyncSupport.runRecurrenceAndUpload()` skips uploading updated `nextRunDate` when `generatedCount == 0`

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/PersonalSyncSupport.java` (`runRecurrenceAndUpload`)
- **Root Cause / Notes:** When recurring schedules advanced `nextRunDate` without creating new tasks (`generatedCount == 0`), updated schedules were not uploaded.
- **Resolution:** Uploaded modified `recurring-tasks.json` whenever schedules changed even if `generatedCount == 0`; covered by unit tests and verified in `./ci.sh`.

### BUG-CORE-21 — `SharedCategorySync.reconcileCategories()` can create duplicate active category names when reviving a deleted ID

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedCategorySync.java` (`importMissingCategories`)
- **Root Cause / Notes:** Reviving a locally tombstoned category ID could collide with another active local category using the same name.
- **Resolution:** Checked active category names before revival and disambiguated or mapped cleanly; covered by `SyncCorePass2SharedTest` and verified in `./ci.sh`.

### BUG-CORE-22 — `JsonStore` propagates unchecked `DateTimeParseException` on malformed date/timestamp strings

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/storage/JsonStore.java` (`isJsonPayloadFailure`), `GsonFactory.java`
- **Root Cause / Notes:** Malformed ISO date/timestamp strings caused unchecked `DateTimeParseException` to escape `JsonStore`.
- **Resolution:** Treated `DateTimeParseException` as a JSON payload failure converted into checked `IOException`; covered by `SyncCorePass2PersonalTest` and verified in `./ci.sh`.

### BUG-CORE-23 — `DriveHttpClient.isFolderAlive()` omits `tokenProvider.invalidateAccessToken` on HTTP 401

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/DriveHttpClient.java` (`isFolderAlive`)
- **Root Cause / Notes:** HTTP 401 responses in `isFolderAlive()` did not invalidate cached bearer tokens via `DriveTransportSupport`.
- **Resolution:** Wired HTTP 401 bearer invalidation in `isFolderAlive()`; covered by unit tests and verified in `./ci.sh`.

### BUG-CORE-24 — `ChecklistService.leaveSharedProject()` discards undo receipts before checking `isShared()`

- **Status:** Verified
- **Severity:** Low
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/service/ChecklistService.java`
- **Root Cause / Notes:** Calling `leaveSharedProject()` on a non-shared project purged `undoStack` before throwing `IllegalArgumentException`.
- **Resolution:** Validated `isShared()` before clearing project receipts from `undoStack`; covered by unit tests and verified in `./ci.sh`.

### BUG-CORE-25 — `DriveSyncEngine.executeSinglePass()` advances `lastSyncAt` even when `personalOutcome.firstFailure()` failed

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/DriveSyncEngine.java`
- **Root Cause / Notes:** Partial personal sync failures still updated `SyncState.lastSyncAt`, masking failed passes.
- **Resolution:** Only advanced `lastSyncAt` when personal sync completed without failures; covered by unit tests and verified in `./ci.sh`.

### BUG-CORE-26 — `JsonStore` writes `.bak` backups but never recovers from `.bak` on corrupt primary JSON

- **Status:** Verified
- **Severity:** High
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/storage/JsonStore.java` (`readList`, `readObject`, `writeAtomic`)
- **Root Cause / Notes:** `writeAtomic()` copied the prior file to `<name>.bak`, yet `readList()` and `readObject()` threw `IOException` on malformed/truncated primary JSON instead of attempting fallback recovery from `.bak` (while never masking `SchemaVersionException`).
- **Resolution:** Added `.bak` fallback recovery (`recoverListFromBackup`, `recoverObjectFromBackup`) preserving `SchemaVersionException` propagation; covered by `SyncCorePass3Test` and `JsonStoreAndSeedDataTest`.

### BUG-CORE-27 — `SyncMerger.deduplicateProjects()` allows duplicate active Project names across private vs. shared projects (or two shared projects)

- **Status:** Verified
- **Severity:** High
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SyncMerger.java` (`deduplicateProjects`, `projectDedupKey`), `SharedProjectSync.java`
- **Root Cause / Notes:** `projectDedupKey()` used `"S:" + sharedFolderId` for shared projects and `"P:" + name.toLowerCase()` for private ones, allowing both active projects to persist with the same name after offline concurrent creation.
- **Resolution:** Added `SharedProjectSync.disambiguateActiveProjectNames()` wired into `SyncMerger.deduplicateProjects()`; covered by `SyncCorePass3Test`.

### BUG-CORE-28 — `ScheduleAndNoteService.updateRecurringTask()` ignores `customIntervalDays` edits and backfills historical dates on frequency changes

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/service/ScheduleAndNoteService.java` (`updateRecurringTask`), `RecurrenceEngine.java`
- **Root Cause / Notes:** The `nextRunDate` preservation check compared only `startDate` and `frequency`, ignoring `customIntervalDays` edits, and changing `frequency` on a past `startDate` reset `nextRunDate` into the past, backfilling historical occurrences.
- **Resolution:** Added O(1) `RecurrenceEngine.nextRunOnOrAfter(...)` and updated `updateRecurringTask()` (`computeUpdatedNextRun`) to recompute cleanly on `customIntervalDays` or frequency edits without historical backfill; covered by `SyncCorePass3Test`.

### BUG-CORE-29 — `TaskLifecycleService.deleteTask()` does not clear `undoStack` receipts for the deleted task, letting Undo resurrect it

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/service/TaskLifecycleService.java` (`deleteTask`, `applyUndo`)
- **Root Cause / Notes:** Completing a task in stage 1 (advancing to stage 2) and then deleting it left the stage-1 receipt on `undoStack`, allowing Undo to resurrect the deleted task.
- **Resolution:** Purged matching `taskId` receipts from `undoStack` inside `deleteTask()`; covered by `SyncCorePass3Test`.

### BUG-CORE-30 — `SharedCategorySync` can upload a shared category with `nextCategoryId` pointing to a filtered-out / remapped local category ID

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedCategorySync.java` (`syncSharedCategories`, `filterDuplicateRemoteNames`, `collectProjectCategories`)
- **Root Cause / Notes:** When Collaborator B's `"Draft"` (`cDraft`, `nextCategoryId = cB`) chained into `"Review"` (`cB`, name-matched to Owner A's `cA`), `filterDuplicateRemoteNames()` omitted `cB` while uploading `cDraft` with dangling `nextCategoryId = cB`.
- **Resolution:** Added `remapUploadedNextLink()` in `SharedCategorySync` to remap/sanitize uploaded `nextCategoryId` targets through `uploadRemap`; covered by `SyncCorePass3Test`.

### BUG-DESK-01 — `DesktopSyncController.connectDrive` sets `OFFLINE` on error and flashes `SYNCED` before first sync

- **Status:** Verified
- **Severity:** High
- **Area:** Desktop UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/sync/DesktopSyncController.java` (`connectDrive`, `runBackground`), `DesktopSyncWorkers.java`
- **Root Cause / Notes:** Failed OAuth set `OFFLINE` instead of `LOCAL_ONLY`, successful connect flashed `SYNCED` before `triggerSyncNow()` ran, and Share/Join errors collapsed `AuthException`/`SchemaVersionException` into `OFFLINE`.
- **Resolution:** Corrected status transitions for connect, sync, and Share/Join error categories; covered by `DesktopSyncControllerTest`.

### BUG-DESK-02 — `DesktopSyncController.shutdown()` EDT blocking, daemon leak & post-dispose `done()` callbacks

- **Status:** Verified
- **Severity:** High
- **Area:** Desktop UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/sync/DesktopSyncController.java` (`shutdown`), `MainFrame.java` (`shutdownAndExit`)
- **Root Cause / Notes:** Shutdown could block EDT up to 5s, release `.lock` while background writes continued, track only one `activeWorker`, invoke post-dispose `done()` callbacks, and read disk in `isSyncEnabled()` on EDT.
- **Resolution:** Added cached sync-enabled state, bounded off-EDT shutdown flushing, shutdown guards on callbacks, and clean lock release; covered by `DesktopSyncControllerTest`.

### BUG-DESK-03 — `Enter` & `Delete` shortcuts blocked by toolbar focus; `upcomingCheck` fires task shortcuts

- **Status:** Verified
- **Severity:** High
- **Area:** Desktop UI
- **Found In:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/CategorySectionPanel.java` (`wireRowMouseEvents`), `TaskRowSupport.java` (`isInteractiveControlFocused`), `MainFrameChrome.java` (`registerShortcuts`)
- **Root Cause / Notes:** Clicking a task row left focus on toolbar buttons/combos so `Enter`/`Delete` were suppressed, while `isInteractiveControlFocused()` omitted `JCheckBox`.
- **Resolution:** Focused task rows on click and included `JCheckBox` in `isInteractiveControlFocused()`; covered by `DesktopPanelsTest`.

### BUG-DESK-04 — `CategorySectionPanel` collapse click jitter/right-click & stuck `checkBtn` hover

- **Status:** Verified
- **Severity:** High
- **Area:** Desktop UI
- **Found In:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/CategorySectionPanel.java` (`createHeaderPanel`, `wireRowMouseEvents`), `TaskRowSupport.java` (`attachRowMouseListener`)
- **Root Cause / Notes:** Right-clicks toggled section collapse, minor click movement dropped clicks, and `checkBtn` hover highlight could stick.
- **Resolution:** Filtered collapse clicks to primary mouse button on release and reset hover state reliably; covered by `DesktopPanelsTest`.

### BUG-DESK-05 — `CategoriesDialog.createNewCategory()` overwrites cleared fields with old selection

- **Status:** Verified
- **Severity:** Medium
- **Area:** Desktop UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/CategoriesDialog.java` (`createNewCategory`, `insertRelative`, `refreshAll`)
- **Root Cause / Notes:** Clearing selection triggered list-selection listeners that repopulated editor fields with the prior category.
- **Resolution:** Guarded programmatic list updates against overwriting cleared editor inputs; verified in `./ci.sh`.

### BUG-DESK-06 — `CompletedLogDialog` empty `yearCombo`, unrestricted empty export & active-only project filter

- **Status:** Verified
- **Severity:** Medium
- **Area:** Desktop UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/CompletedLogDialog.java` (`loadFilters`, `export`)
- **Root Cause / Notes:** Empty log history left `yearCombo` empty, allowed exporting 0 rows, and omitted historical/deleted project names from the filter.
- **Resolution:** Populated fallback current year, guarded empty export, and included project names present in logs; covered by `CompletedLogFilterHelperTest`.

### BUG-DESK-07 — `SettingsDialog` OAuth cancel/disposal leaks & stale `Sync Now` status

- **Status:** Verified
- **Severity:** Medium
- **Area:** Desktop UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/SettingsDialog.java` (`connectDrive`, `refreshState`), `DesktopOAuthTokenProvider.java`
- **Root Cause / Notes:** Cancelling/closing `SettingsDialog` left local OAuth receiver running and stale status/enablement after `Sync Now`.
- **Resolution:** Added pending-connect cancellation and live status listener updates; covered by `DesktopPass2UiTest`.

### BUG-DESK-08 — `NotesDialog`, `RecurringTasksDialog` & `TemplatesDialog` minor UX quirks

- **Status:** Verified
- **Severity:** Low
- **Area:** Desktop UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `NotesDialog.java`, `RecurringTasksDialog.java`, `TemplatesDialog.java`
- **Root Cause / Notes:** `NotesDialog.populateCombos` performed redundant reloads, `RecurringTasksDialog.clearEditor` reset interval to `1` instead of `DEFAULT_CUSTOM_DAYS = 14`, `TemplatesDialog` lacked a New/Clear button, and management dialogs lacked delete confirmation prompts.
- **Resolution:** Eliminated redundant reloads, restored `14`-day default interval, added New/Clear action, and added delete confirmations across Desktop management dialogs; verified in `./ci.sh`.

### BUG-DESK-09 — `Main` installs log handler before acquiring lock; `applicationDefaultJvmArgs` misses `--add-opens`

- **Status:** Verified
- **Severity:** Medium
- **Area:** Build / CI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/Main.java` (`launchGui`, `configureLinuxDesktopWmClass`), `desktop-app/build.gradle`
- **Root Cause / Notes:** Secondary launches could rotate/open `checklist.log` before failing the single-instance `.lock`, and `applicationDefaultJvmArgs` omitted `--add-opens` needed for Linux WM_CLASS setup.
- **Resolution:** Acquired `SingleInstanceLock` before installing the rotating log handler and added `--add-opens` in `desktop-app/build.gradle`; verified in `./ci.sh`.

### BUG-DESK-10 — Race between `disconnectDrive()` and in-flight `SyncWorker` corrupts `cachedSyncEnabled` and banner

- **Status:** Verified
- **Severity:** High
- **Area:** Desktop UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/sync/DesktopSyncController.java`, `DesktopSyncWorkers.java`
- **Root Cause / Notes:** An in-flight `SyncWorker` completing after `disconnectDrive()` set `cachedSyncEnabled = true` and overwrote `"Local-only"`, while an error overwrote `"Local-only"` with `AUTH_REQUIRED`/`OFFLINE`.
- **Resolution:** Introduced monotonic `syncEpoch` invalidation on `disconnectDrive()` so stale worker callbacks are ignored; covered by `DesktopSyncControllerTest`.

### BUG-DESK-11 — Desktop `SettingsDialog` leaks `SyncStatusListener` & pending OAuth socket on title-bar `X` close

- **Status:** Verified
- **Severity:** High
- **Area:** Desktop UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/SettingsDialog.java`
- **Root Cause / Notes:** `SettingsDialog` used `HIDE_ON_CLOSE` and only handled `windowClosed` (never `windowClosing`), so clicking `X` skipped `removeStatusListener` and `cancelPendingConnect()`.
- **Resolution:** Set `DISPOSE_ON_CLOSE` and wired idempotent cleanup on `windowClosing`/`windowClosed`; covered by `DesktopPass2UiTest`.

### BUG-DESK-12 — `snap/snapcraft.yaml` has broken Java path, dumps extraneous `dist/` files, and lacks desktop entry

- **Status:** Verified
- **Severity:** High
- **Area:** Build / CI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `snap/snapcraft.yaml`
- **Root Cause / Notes:** `usr/bin/java` did not exist in staged `openjdk-21-jre` without alternatives setup, `source: dist/` dumped `.deb`/`.apk` into the snap, no desktop entry/icon was wired, and the description advertised unsupported Markdown UI export.
- **Resolution:** Added `snap/local/cascade-checklist` launcher, `snap/gui/cascade-checklist.desktop` + icon, and updated description/packaging; refined further in `BUG-DESK-21`.

### BUG-DESK-13 — `DesktopSyncController.shutdown()` touches Swing timers/`midnightTimer` off-EDT & leaves non-daemon exit thread

- **Status:** Verified
- **Severity:** Medium
- **Area:** Desktop UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `DesktopSyncController.java`, `DesktopSyncSupport.java`, `TaskRowSupport.java`
- **Root Cause / Notes:** `shutdownWindowAsync()` stopped timers off-EDT, `midnightTimer` was non-volatile, and `flushBoundedSyncOnExit` spawned a non-daemon `"checklist-exit-sync"` thread that could keep the JVM alive if network I/O stalled past `2.5s`.
- **Resolution:** Stopped Swing timers on EDT, made `midnightTimer` volatile, and marked the exit-flush thread as a daemon thread; covered by `DesktopSyncControllerTest`.

### BUG-DESK-14 — Desktop `ProjectsDialog` `Leave Shared` button misses `revalidate()` & async callbacks corrupt button enablement

- **Status:** Verified
- **Severity:** Medium
- **Area:** Desktop UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/ProjectsDialog.java`
- **Root Cause / Notes:** Toggling `leaveBtn` visibility did not revalidate/repaint the button bar, and async share/join completion bypassed `onSelectionChanged()` button-state rules.
- **Resolution:** Revalidated/repainted button container and restored button enablement through `onSelectionChanged()` after async callbacks; verified in `./ci.sh`.

### BUG-DESK-15 — Windows `jpackage` installers omit `--win-upgrade-uuid`

- **Status:** Verified
- **Severity:** Medium
- **Area:** Build / CI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `desktop-app/build.gradle` (`registerWindowsInstaller`)
- **Root Cause / Notes:** Generating a random UpgradeCode per build broke in-place Windows MSI/EXE upgrades.
- **Resolution:** Added a fixed `--win-upgrade-uuid` in `desktop-app/build.gradle`; verified in `./ci.sh`.

### BUG-DESK-16 — `DesktopOAuthTokenProvider` overlapping connect/cancel, no-browser fallback & token dir unsynchronized

- **Status:** Verified
- **Severity:** Medium
- **Area:** Desktop UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/sync/DesktopOAuthTokenProvider.java`
- **Root Cause / Notes:** Concurrent OAuth connect/cancel attempts and token directory reads/writes lacked synchronization and safe headless/no-browser handling.
- **Resolution:** Synchronized token directory access, cancelled prior receivers before launching a new sign-in flow, and handled unsupported desktop browser environments safely; verified in `./ci.sh`.

### BUG-DESK-17 — `MainFrame.toggleCategoryCollapse()` unnecessarily rebuilds filter combos and loses scroll position

- **Status:** Verified
- **Severity:** Low
- **Area:** Desktop UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/MainFrame.java`
- **Root Cause / Notes:** Toggling a category section called full `refreshBoard()`, rebuilding filter combos and resetting the scroll viewport.
- **Resolution:** Rebuilt only the sections while preserving scroll position on collapse toggle; verified in `./ci.sh`.

### BUG-DESK-18 — Silent no-ops and editor reset quirks in Desktop `CategoriesDialog`, `RecurringTasksDialog` & `TemplatesDialog`

- **Status:** Verified
- **Severity:** Low
- **Area:** Desktop UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `CategoriesDialog.java`, `RecurringTasksDialog.java`, `TemplatesDialog.java`
- **Root Cause / Notes:** Edge-case reorder/delete/reset operations could silently no-op or leave stale editor fields.
- **Resolution:** Surfaced feedback and normalized editor state resets across all three dialogs; verified in `./ci.sh`.

### BUG-DESK-19 — `DesktopOAuthTokenProvider` does not override `invalidateAccessToken(String)`, making HTTP 401 token invalidation a no-op

- **Status:** Verified
- **Severity:** High
- **Area:** Desktop UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/sync/DesktopOAuthTokenProvider.java`, `AuthTokenProvider.java`
- **Root Cause / Notes:** Inheriting the default no-op `invalidateAccessToken(String)` meant HTTP 401 invalidation had no effect while local `expiresInSeconds > 60L`, causing repeated 401 failures without forcing `credential.refreshToken()`.
- **Resolution:** Overrode `invalidateAccessToken(String)` and forced `credential.refreshToken()` on subsequent fetch when the cached token matched the invalidated token; covered by `DesktopOAuthTokenProviderTest`.

### BUG-DESK-20 — `DesktopSyncController.connectDrive()` and `completeBackgroundWorker()` lack `syncEpoch` / shutdown guards

- **Status:** Verified
- **Severity:** High
- **Area:** Desktop UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/sync/DesktopSyncController.java`, `DesktopSyncWorkers.java`
- **Root Cause / Notes:** If `disconnectDrive()` or `shutdown()` ran while `connectInteractive()`, `shareProject()`, or `joinSharedProject()` was finishing, stale callbacks still re-enabled sync or overwrote `"Local-only"` with `"Synced at ..."`.
- **Resolution:** Captured `startedEpoch` and gated callbacks with `isEpochActive(startedEpoch, ...)` across `connectDrive`, `shareProject`, and `joinSharedProject`; covered by `DesktopSyncPass3Test`.

### BUG-DESK-21 — `snap/snapcraft.yaml` specifies invalid `desktop: meta/gui/...` path and overly restrictive `stage:` list for `core22` `openjdk-21-jre`

- **Status:** Verified
- **Severity:** High
- **Area:** Build / CI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `snap/snapcraft.yaml`
- **Root Cause / Notes:** Snapcraft `core22` auto-stages `snap/gui/cascade-checklist.desktop` into `meta/gui/` (`desktop: meta/gui/...` fails validation relative to `$CRAFT_PRIME`), and an explicit allow-list `stage:` risked dropping `lib64/` or arch-specific JRE files.
- **Resolution:** Removed invalid `desktop: meta/gui/cascade-checklist.desktop` and switched `stage:` to negative exclusions (`- -*.deb`, `- -*.rpm`, `- -*.apk`, `- -*.exe`, `- -*.msi`); verified in `./ci.sh`.

### BUG-DESK-22 — Desktop `MainFrame.rebuildSections()` drops orphaned tasks (deleted category) while `summaryLabel` counts them

- **Status:** Verified
- **Severity:** Medium
- **Area:** Desktop UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/MainFrame.java` (`refreshBoard`, `rebuildSections`), `TaskFilterHelper.java`
- **Root Cause / Notes:** `TaskFilterHelper.groupTasksByCategory()` retained tasks whose `categoryId` was missing from active `categories`, while `MainFrame.rebuildSections()` iterated only active `categories`, leaving orphaned tasks counted in `summaryLabel` but invisible on canvas.
- **Resolution:** Added `TaskFilterHelper.buildCategoryGroups()` consolidating orphaned tasks under `"Uncategorized"` and wired it into `MainFrame.rebuildSections()`; covered by `DesktopPass2UiTest`.

### BUG-DESK-23 — Desktop `ProjectsDialog` leaves `Share...` enabled for the non-shareable `General` project

- **Status:** Verified
- **Severity:** Medium
- **Area:** Desktop UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/ProjectsDialog.java` (`onSelectionChanged`)
- **Root Cause / Notes:** `SharedProjectSync.prepareShare()` rejects `SeedData.GENERAL_PROJECT_ID` (`BUG-CORE-17`), yet Desktop `ProjectsDialog` still enabled `Share...` when `"General"` was selected.
- **Resolution:** Added `canShareProject(...)` disabling `shareBtn` with an explanatory tooltip when `SeedData.GENERAL_PROJECT_ID` is selected; covered by `ProjectsDialogGuardTest`.

### BUG-AND-01 — `AndroidOAuthTokenProvider` misclassifies transient `IOException` as `AuthException`

- **Status:** Verified
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/sync/AndroidOAuthTokenProvider.java` (`getAccessToken`)
- **Root Cause / Notes:** Network `IOException` during `GoogleAuthUtil.getToken` threw `AuthException`, flipping UI to `"Auth Required"` and making `DriveSyncWorker` return `Result.success()` instead of `Result.retry()`; also lacked `GoogleAuthUtil.clearToken` on HTTP 401 and null `account.getAccount()` handling.
- **Resolution:** Distinguished transient `IOException` (`SyncException`) from `GoogleAuthException` (`AuthException`), implemented `invalidateAccessToken` via `GoogleAuthUtil.clearToken`, and guarded null accounts; covered by `AndroidSyncBugFixesTest`.

### BUG-AND-02 — Unmanaged `AlertDialog` leaks on rotation & stopped-Activity `showError` / SAF cancel leaks

- **Status:** Verified
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/MainActivity.java`, `DialogUiSupport.java`, all 9 dialog classes
- **Root Cause / Notes:** Static `AlertDialog` builders leaked on rotation/theme change; `MainActivity` detached its listener in `onDestroy()` instead of `onStop()`; `showError`/`confirmDelete`/`showDatePicker` omitted `isContextAlive` guards; cancelled SAF `writeExportUri(null)` failed to clear `pendingExportPayload`.
- **Resolution:** Routed all dialogs through `DialogUiSupport.showManaged`, dismissed tracked dialogs cleanly on destroy, detached listener in `onStop()`, guarded `isContextAlive`, and cleared `pendingExportPayload` on SAF cancel; covered by `AndroidDialogsTest` and `MainActivityTest`.

### BUG-AND-03 — `MainActivity.onStart()` triggers Drive sync on every rotation, SAF return & Reconnect Sign-In

- **Status:** Verified
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/MainActivity.java` (`onStart`), `SettingsDialog.java`, `AndroidOAuthTokenProvider.java`
- **Root Cause / Notes:** `MainActivity.onStart()` triggered Drive sync unconditionally on configuration changes, SAF returns, and Reconnect Sign-In returns.
- **Resolution:** Guarded `onStart()` sync triggers across config changes and sign-in/SAF flows; covered by `MainActivityTest` and `AndroidSyncPass2Test`.

### BUG-AND-04 — `AndroidSyncController` worker/share `syncInFlight` gap & `disableDriveSync()` banner race

- **Status:** Verified
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/sync/AndroidSyncController.java` (`runBlockingSyncForWorker`, `runSharedAction`, `disableDriveSync`, `executeSingleForegroundSync`)
- **Root Cause / Notes:** Worker/shared sync operations did not coordinate cleanly with `syncInFlight` or guard `disableDriveSync()` against stale banner updates.
- **Resolution:** Synchronized worker/shared operations with `syncInFlight` and added generation guards on `disableDriveSync()`; covered by `AndroidSyncBugFixesTest`.

### BUG-AND-05 — `ChecklistSectionAdapter` midnight `DiffUtil` bug & broken bottom/side card borders

- **Status:** Verified
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/ChecklistSectionAdapter.java` (`TaskItem`, `DiffUtil.Callback`), `item_category_header.xml`, `item_task_row.xml`
- **Root Cause / Notes:** `DiffUtil` missed urgency re-classification across local midnight, and card sections lacked distinct top/middle/bottom rounded border drawables.
- **Resolution:** Included due urgency/date in `TaskItem` equality and added `bg_card_top.xml`, `bg_card_middle.xml`, and `bg_card_bottom.xml`; covered by `ChecklistSectionAdapterTest`.

### BUG-AND-06 — `themes.xml` M3 purple dialog surfaces & white status bar icons on white bar

- **Status:** Verified
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/res/values/themes.xml`, `values-night/themes.xml`
- **Root Cause / Notes:** `Theme.Material3.DayNight.NoActionBar` lacked M3 surface/container color overrides (causing default Material purple dialogs) and lacked `android:windowLightStatusBar="true"` for light mode.
- **Resolution:** Added explicit SteelBlue/neutral Material 3 surface/container overrides in light and night `themes.xml` and enabled `android:windowLightStatusBar="true"` in light mode; verified in `./ci.sh`.

### BUG-AND-07 — `TaskEditorDialog` Neutral `"Delete"` dismisses editor before confirmation

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/TaskEditorDialog.java` (`setNeutralButton`)
- **Root Cause / Notes:** Clicking `"Delete"` closed the editor immediately so cancelling confirmation discarded unsaved task edits.
- **Resolution:** Intercepted the Neutral button click without auto-dismissing the editor until delete confirmation succeeds; covered by `AndroidDialogsTest`.

### BUG-AND-08 — Android `TemplatesDialog` missing `"Cancel"`, missing item reorder & uncaught `IllegalArgumentException` in Apply

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/TemplatesDialog.java` (`showTemplateEditor`, `showApplyDialog`)
- **Root Cause / Notes:** Template editor lacked explicit `"Cancel"` and item up/down reorder controls, and Apply did not catch `IllegalArgumentException`.
- **Resolution:** Added `"Cancel"`, item reorder controls, and exception handling around template application; covered by `AndroidRemainingDialogsTest`.

### BUG-AND-09 — Android `ProjectsDialog` async dismiss-before-error, unguarded `Join Shared` & copy-retrigger

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/ProjectsDialog.java`
- **Root Cause / Notes:** Async share/join dialogs could dismiss before surfacing errors, allow unguarded Join while disconnected, or retrigger actions on copy.
- **Resolution:** Guarded Drive-connected prerequisites, preserved error feedback cleanly, and prevented unintended re-triggers; covered by `AndroidDialogsTest`.

### BUG-AND-10 — Android `CompletedLogDialog` unscrolled `ListView`, empty export, triple load & active-only projects

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/CompletedLogDialog.java`
- **Root Cause / Notes:** Spinner setup triggered redundant loads, allowed exporting empty logs, and omitted historical/deleted projects from the filter.
- **Resolution:** Deduplicated initial load, guarded empty export, and populated historical project names from log entries; covered by `AndroidRemainingDialogsTest`.

### BUG-AND-11 — Android `CategoriesDialog` signed sort-order keypad, reopen on error & missing `wrapInScroll` (`CategoriesDialog`/`NotesDialog`)

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/CategoriesDialog.java`, `NotesDialog.java`
- **Root Cause / Notes:** Sort-order input lacked signed numeric flag, validation errors dismissed the editor, and compact screens could clip `CategoriesDialog`/`NotesDialog` forms.
- **Resolution:** Enabled signed numeric input, kept editor open on validation error, and wrapped form layouts in scrollable containers; covered by `AndroidRemainingDialogsTest`.

### BUG-AND-12 — `AndroidSyncController.runSharedAction()` can permanently deadlock `syncInFlight = true`

- **Status:** Verified
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/sync/AndroidSyncController.java`
- **Root Cause / Notes:** If `triggerSyncNow()` set `followUpSyncPending = true` while `runSharedAction` held `syncInFlight == true`, `runSharedAction`'s `finally` executed `syncInFlight = followUpSyncPending` without clearing `followUpSyncPending` or scheduling `runCoalescedSyncLoop`, permanently locking `syncInFlight = true`.
- **Resolution:** Cleared `followUpSyncPending` and dispatched the follow-up coalesced sync loop from `runSharedAction`'s `finally`; covered by `AndroidSyncPass2Test`.

### BUG-AND-13 — `AndroidSyncController.runBlockingSyncForWorker()` races `syncInFlight` and drops `followUpSyncPending`

- **Status:** Verified
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/sync/AndroidSyncController.java`
- **Root Cause / Notes:** `runBlockingSyncForWorker()` set `syncInFlight = true` without checking existing work and its `finally { finishSyncSlot(); }` unconditionally reset both `syncInFlight` and `followUpSyncPending` to `false`.
- **Resolution:** Coordinated worker entry with `syncInFlight` and preserved/dispatched `followUpSyncPending` cleanly; covered by `AndroidSyncPass2Test`.

### BUG-AND-14 — `MainActivity` Reconnect sign-in clears account before cancel check, alerts on `12501`, and can leak `suppressStartSyncOnce`

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/MainActivity.java`
- **Root Cause / Notes:** Cancelling Google Sign-In (`12501`) displayed an error dialog and cleared the existing account; `suppressStartSyncOnce` could also stick across failed launches.
- **Resolution:** Treated status code `12501` as a silent cancel, cleared `suppressStartSyncOnce` reliably, and preserved existing account state on cancel (extended in `BUG-AND-24`); covered by `AndroidUiPass2Test`.

### BUG-AND-15 — Orphaned tasks (deleted category) counted in `MainActivity` summary while dropped by `ChecklistSectionAdapter`

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `UiFormatters.java`, `ChecklistSectionAdapter.java`, `MainActivity.java`
- **Root Cause / Notes:** Tasks whose category had been deleted were counted in `MainActivity`'s task summary while omitted from `ChecklistSectionAdapter`.
- **Resolution:** Rendered orphaned tasks in an `"Uncategorized"` section card (consolidated in `BUG-AND-27`); covered by `ChecklistSectionAdapterTest`.

### BUG-AND-16 — Android dialogs dismiss and lose unsaved edits / in-progress async share/join state on rotation

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `MainActivity.java`, `DialogUiSupport.java`, all 9 Android dialog classes
- **Root Cause / Notes:** Destroying dialogs on configuration change lost open dialog state and pending async Share/Join results.
- **Resolution:** Added instance-state dialog draft saving/restoration and `AsyncShareJoinOutcome` retention in `AndroidSyncController` (completed across remaining forms in `BUG-AND-23` and `BUG-AND-28`); covered by `AndroidUiPass2Test` and `AndroidPass3Test`.

### BUG-AND-17 — Narrow portrait screens clip horizontal button rows in Android `SettingsDialog` & `DialogUiSupport.buildDateRow`

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `SettingsDialog.java`, `DialogUiSupport.java`
- **Root Cause / Notes:** Fixed horizontal button rows overflowed narrow portrait dialogs.
- **Resolution:** Wrapped compact button rows responsively so buttons stay visible and tappable on narrow screens; covered by `AndroidUiPass2Test`.

### BUG-AND-18 — `AndroidOAuthTokenProvider.isConfigured()` bypasses injected `accountLookup`

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `AndroidOAuthTokenProvider.java`
- **Root Cause / Notes:** `isConfigured()` queried Google Play services directly instead of delegating through the injected `accountLookup`.
- **Resolution:** Routed `isConfigured()` through `accountLookup`; covered by `AndroidSyncPass2Test`.

### BUG-AND-19 — `DialogUiSupport.TRACKED_DIALOGS` retains dismissed dialog refs until `onDestroy()` & skips `ContextWrapper` unwrap

- **Status:** Verified
- **Severity:** Low
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `DialogUiSupport.java`
- **Root Cause / Notes:** Dismissed dialogs stayed referenced in `TRACKED_DIALOGS` until activity destruction, and wrapped `ContextThemeWrapper` contexts failed to resolve the host `Activity`.
- **Resolution:** Removed dialogs on dismiss listener and unwrapped `ContextWrapper` chains when resolving host `Activity`; covered by `AndroidUiPass2Test`.

### BUG-AND-20 — `item_category_header.xml` left accent bar overlaps 1dp card border & protrudes at `12dp` rounded corners

- **Status:** Verified
- **Severity:** Low
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/res/layout/item_category_header.xml`
- **Root Cause / Notes:** The 3dp SteelBlue accent bar sat flush at `(0,0)` over the 1dp rounded border, clipping outside the `12dp` corner radius.
- **Resolution:** Inset the left accent bar within the card padding/corner radius; verified in `./ci.sh`.

### BUG-AND-21 — Sub-dialogs across Android list managers bypass parent `reopenList` on system Back / outside tap

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `NotesDialog`, `TemplatesDialog`, `ProjectsDialog`, `CategoriesDialog`, `RecurringTasksDialog`, `HelpAboutDialog`
- **Root Cause / Notes:** Pressing system Back or tapping outside a child action/editor dialog closed straight to `MainActivity` instead of reopening the parent list dialog.
- **Resolution:** Passed `onCancel` parent-reopen callbacks through `DialogUiSupport.showManaged` across all Android list managers; covered by `AndroidUiPass2Test`.

### BUG-AND-22 — `CompletedLogDialog` embeds `ListView` inside non-nested-scrolling `ScrollView`

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `CompletedLogDialog.java`, `DialogUiSupport.java`
- **Root Cause / Notes:** Nesting a `ListView` inside `ScrollView` broke list scrolling on touch devices.
- **Resolution:** Removed `wrapInScroll()` around `CompletedLogDialog` (and switched `listView` to weighted flexible height in `BUG-AND-25`); covered by `AndroidPass3Test`.

### BUG-AND-23 — `AndroidSyncController` drops live `AsyncShareJoinOutcome` delivery if Share/Join finishes *after* rotated `MainActivity.onStart()`

- **Status:** Verified
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/sync/AndroidSyncController.java`, `SyncStatusListener.java`, `MainActivity.java`
- **Root Cause / Notes:** When `MainActivity` rotated while `shareProject()` or `joinSharedProject()` was still in flight, the recreated `MainActivity.onStart()` checked `consumePendingShareJoinOutcome()` while still `null`, and when the call finished moments later nothing notified the active `MainActivity`.
- **Resolution:** Added `SyncStatusListener.onShareJoinOutcomeReady()` and pushed unconsumed outcomes live from `AndroidSyncController` to the active `MainActivity`; covered by `AndroidSyncPass2Test`.

### BUG-AND-24 — Android `MainActivity.launchGoogleSignIn()` removing `signOut()` prevents switching Google accounts via `Reconnect Drive`

- **Status:** Verified
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/MainActivity.java`, `AndroidOAuthTokenProvider.java`, `SettingsDialog.java`
- **Root Cause / Notes:** Removing `signInClient.signOut()` fixed cancel behavior (`BUG-AND-14`), but let `GoogleSignInClient.getSignInIntent()` silently reuse the cached account without showing the picker when reconnecting.
- **Resolution:** Called `signInClient.signOut()` before launching the picker when sync is already enabled so users can switch accounts, while falling back to saved `connectedEmail` in `AndroidOAuthTokenProvider` if the picker is cancelled; covered by `AndroidSyncPass2Test`.

### BUG-AND-25 — Android `CompletedLogDialog` hardcodes `320dp` `ListView` height inside a non-scrolling `LinearLayout`

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/CompletedLogDialog.java`
- **Root Cause / Notes:** Fixed `320dp` `ListView` height could exceed landscape or compact phone viewports and clip buttons.
- **Resolution:** Replaced fixed `320dp` height with `(MATCH_PARENT, WRAP_CONTENT, 1f)` weighted layout params; covered by `AndroidPass3Test`.

### BUG-AND-26 — Android `ProjectsDialog` still offers `"Share Project"` for the reserved `General` project

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/ProjectsDialog.java` (`showProjectActions`)
- **Root Cause / Notes:** Tapping `"General"` offered `"Share Project"` and opened the email prompt only to fail asynchronously because `SeedData.GENERAL_PROJECT_ID` cannot be shared.
- **Resolution:** Added `ProjectsDialog.actionOptionsFor(Project)` omitting `"Share Project"` for `SeedData.GENERAL_PROJECT_ID`; covered by `AndroidPass3Test`.

### BUG-AND-27 — `ChecklistSectionAdapter` renders duplicate `"Uncategorized"` section cards when orphaned tasks span multiple deleted categories

- **Status:** Verified
- **Severity:** Low
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/ChecklistSectionAdapter.java` (`submitData`)
- **Root Cause / Notes:** Each missing `categoryId` bucket emitted its own `"Uncategorized"` `HeaderItem`.
- **Resolution:** Consolidated all orphaned tasks from deleted categories into a single `"Uncategorized"` (`"__uncategorized__"`) card; covered by `ChecklistSectionAdapterTest`.

### BUG-AND-28 — Android rotation draft recovery omits unsaved inputs in `CategoriesDialog`, `RecurringTasksDialog`, `TemplatesDialog`, and `ProjectsDialog.showSharePrompt`

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `CategoriesDialog.java`, `RecurringTasksDialog.java`, `TemplatesDialog.java`, `ProjectsDialog.java`, `MainActivity.java`
- **Root Cause / Notes:** Sub-dialogs returned only `kindBundle(...)` without form field values/draft items, so screen rotation dropped back to the parent list and discarded typed inputs.
- **Resolution:** Persisted form field draft `Bundle`s and implemented `showFromDraft(...)` across all four dialogs wired into `MainActivity.restoreDialogDraft`; covered by `AndroidPass3Test`.

### DESIGN-01 — Light canvas color mismatch (`#F5F7FA` vs `#EBF0F5`)

- **Status:** Verified
- **Severity:** Low
- **Area:** Design / Architecture
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `docs/DESIGN.md` (`§6.0`), `ThemeManager.java`, `android-app/src/main/res/values/colors.xml`
- **Root Cause / Notes:** `DESIGN.md §6.0` referenced `#F5F7FA` while Desktop and Android implemented `#EBF0F5`.
- **Resolution:** Aligned `docs/DESIGN.md §6.0` with `#EBF0F5`; verified in `./ci.sh`.

### DESIGN-02 — Upload-only-if-changed & per-file `SchemaVersionException` isolation not implemented

- **Status:** Verified
- **Severity:** Medium
- **Area:** Design / Architecture
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `docs/DESIGN.md` (`§5.3`), `PersonalSyncSupport.java`, `SharedProjectSync.java`, `DriveSyncEngine.java`
- **Root Cause / Notes:** Unchanged collections were re-uploaded and a `SchemaVersionException` on one file aborted syncing other files.
- **Resolution:** Skipped uploading unchanged JSON payloads and isolated per-file `SchemaVersionException` handling; covered by `SyncCoreGapCoverageTest` and `SyncCorePass2PersonalTest`.

### DESIGN-03 — `DESIGN.md §3.3`/`§3.4` signatures vs codebase (`undoCompletion(receipt)` / editable `nextRunDate`)

- **Status:** Verified
- **Severity:** Low
- **Area:** Design / Architecture
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `docs/DESIGN.md` (`§3.3`, `§3.4`), `ChecklistService.java`, `RecurringTaskInput.java`
- **Root Cause / Notes:** Method signatures documented in `DESIGN.md` diverged slightly from implemented service/input types.
- **Resolution:** Synchronized `docs/DESIGN.md` method signatures with `ChecklistService` and `RecurringTaskInput`; verified in `./ci.sh`.

### DESIGN-04 — Dialog & Help parity differences

- **Status:** Verified
- **Severity:** Low
- **Area:** Design / Architecture
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** Desktop & Android `HelpAboutDialog`, `SettingsDialog`, Desktop dialogs, `LogExporter.java`, `docs/DESIGN.md`
- **Root Cause / Notes:** Desktop `HelpAboutDialog` lacked "Open Log File", non-Task Desktop dialogs lacked `setDefaultButton`, Android `SettingsDialog` lacked `Sync Now` & folder/time details, Android `HelpAboutDialog` omitted test OSS notices, and `LogExporter.toMarkdown` usage differed from docs.
- **Resolution:** Aligned Desktop and Android dialog/help capabilities and updated `DESIGN.md`; verified in `./ci.sh`.

### DESIGN-05 — Repository layout & CI/CD details (`DESIGN.md §1.3`, `§7.2`, `§7.3`)

- **Status:** Verified
- **Severity:** Low
- **Area:** Build / CI
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `docs/DESIGN.md`, `snap/snapcraft.yaml`, `.github/workflows/release.yml`, `desktop-app/build.gradle`
- **Root Cause / Notes:** `snap/snapcraft.yaml` did not exist yet, `DESIGN.md §1.3` omitted newer helper/config files, and `.github/workflows/release.yml` Windows job skipped `:desktop-app:test`.
- **Resolution:** Created `snap/` packaging, updated `DESIGN.md` file tree/CI notes, and added `:desktop-app:test` to the Windows release workflow job; verified in `./ci.sh`.

### DESIGN-06 — Stale version strings, test counts & missing file/button entries in docs & `snapcraft.yaml`

- **Status:** Verified
- **Severity:** Low
- **Area:** Design / Architecture
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `docs/REQUIREMENTS.md`, `docs/DESIGN.md`, `docs/TEST_PLAN.md`, `docs/TRACEABILITY_MATRIX.md`, `docs/TODO.md`, `LogExporter.java`
- **Root Cause / Notes:** Documentation version badges, test counts, and file listings lagged recent fixes, and `LogExporter.toMarkdown` emitted UTC timestamps unlike CSV local timestamps.
- **Resolution:** Aligned `LogExporter.toMarkdown` timestamp formatting with CSV and refreshed all doc versions, counts, and listings; verified in `./ci.sh`.

### DESIGN-07 — `docs/DESIGN.md §5.4` omits `AuthTokenProvider.invalidateAccessToken(String)` & `throws SyncException`, and docs claim `.bak` recovery not yet implemented

- **Status:** Verified
- **Severity:** Low
- **Area:** Design / Architecture
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `docs/DESIGN.md` (`§5.4`), `docs/TODO.md`
- **Root Cause / Notes:** The `AuthTokenProvider` snippet in `DESIGN.md §5.4` omitted `throws SyncException` and `invalidateAccessToken(String)`, and `.bak` recovery was documented before `BUG-CORE-26` implemented it.
- **Resolution:** Updated `DESIGN.md §5.4` to match `AuthTokenProvider.java` and implemented `.bak` recovery in `BUG-CORE-26`; verified in `./ci.sh`.

### TEST-CORE-01 — `DriveHttpClient` & `DriveIoSupport` test gaps

- **Status:** Verified
- **Severity:** Medium
- **Area:** Tests / QA
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/test/java/com/gavel/checklist/core/sync/`
- **Root Cause / Notes:** Missing coverage for `nextPageToken` pagination, query escaping, `404`/`403`/`500`/blank-token errors, `RemoteConflictException` exhaustion (`MAX_UPLOAD_ATTEMPTS`), and missing/null JSON fields.
- **Resolution:** Added comprehensive tests in `SyncCoreGapCoverageTest` and `SyncCoreRobustnessTest`; verified in `./ci.sh`.

### TEST-CORE-02 — `SharedProjectSync` & `SharedPartitionSync` test gaps

- **Status:** Verified
- **Severity:** Medium
- **Area:** Tests / QA
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/test/java/com/gavel/checklist/core/sync/`
- **Root Cause / Notes:** Missing coverage for syncing shared `RecurringTask`/`TaskTemplate`/`Note`, conflict retry on non-Task shared partitions, URL `#fragment`/`?id=`/`invalid` cases, collaborator collision not renaming owner `project.json`, remote `project.deleted = true`, and multi-shared/mixed templates.
- **Resolution:** Added `SharedProjectEdgeCasesTest` and `SyncCoreGapPart2Test` backed by `SharedDriveTestDispatcher`; verified in `./ci.sh`.

### TEST-CORE-03 — `WaterfallValidator`, `ChecklistService`, `RecurrenceEngine`, `LogExporter` & `SyncMerger` test gaps

- **Status:** Verified
- **Severity:** Medium
- **Area:** Tests / QA
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/test/java/com/gavel/checklist/core/service/`
- **Root Cause / Notes:** Missing coverage for `moveCategoryEarlier`/`moveCategoryLater`/`insertCategoryBefore`/`detachCategory`, filtered `listTasksFiltered`/`listNotesFiltered`, `undoLastCompletion` with deleted category/project, `DAILY`/`BIWEEKLY`/`QUARTERLY`/leap-year `2024->2028` recurrence, `SyncMerger` category dedup & fan-in tie-breakers, and `LogExporter` file export edge cases.
- **Resolution:** Added `ServiceAndModelGapTest` and expanded `WaterfallValidatorTest`, `RecurrenceEngineTest`, and `LogExporterTest`; verified in `./ci.sh`.

### TEST-CORE-04 — Pass-2 uncovered `:sync-core` paths

- **Status:** Verified
- **Severity:** Medium
- **Area:** Tests / QA
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `sync-core/src/test/java/com/gavel/checklist/core/sync/`
- **Root Cause / Notes:** Needed tests for consecutive multi-step `undoLastCompletion()`, collaborator items uploaded under name-matched categories & completed on owner, sharing `SeedData.GENERAL_PROJECT_ID`, `SchemaVersionException` on `tasks.json`/`recurring-tasks.json` with due recurrence, concurrent `createProject`/`renameProject`/`leaveSharedProject` during `syncNow()`, corrupt ISO date strings in `JsonStore`, DST/year-boundary recurrence & undo, waterfall boundary/cycle errors, and 90-day tombstone pruning.
- **Resolution:** Added `SyncCorePass2PersonalTest` (`4` tests) and `SyncCorePass2SharedTest` (`4` tests); verified in `./ci.sh`.

### TEST-DESK-01 — `DesktopSyncController`, `DesktopOAuthTokenProvider`, `AppPaths`, `ThemeManager` & UI test gaps

- **Status:** Verified
- **Severity:** Medium
- **Area:** Tests / QA
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `desktop-app/src/test/java/com/gavel/checklist/desktop/`
- **Root Cause / Notes:** Missing tests for single-flight `followUpSyncPending` coalescing, `connectDrive`, `shareProject`, `joinSharedProject`, `midnightTimer`, env-var OAuth fallback, `AppPaths` Linux/Windows resolution, `ResponsiveHeader` `< 860px` collapse, `CategorySectionPanel` click/hover/shortcut focus, and Swing dialog workflows.
- **Resolution:** Added `DesktopSyncControllerTest`, `AppPathsTest`, `DesktopPanelsTest`, `DesktopUiSupportTest`, and `CompletedLogFilterHelperTest`; verified in `./ci.sh`.

### TEST-DESK-02 — Pass-2 uncovered `:desktop-app` paths

- **Status:** Verified
- **Severity:** Medium
- **Area:** Tests / QA
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `desktop-app/src/test/java/com/gavel/checklist/desktop/`
- **Root Cause / Notes:** Needed tests for `disconnectDrive()` vs `SyncWorker.done()` race, `shutdown()` flushing debounced edits & worker timeout, `periodicTimer`, `SettingsDialog` `windowClosing` cleanup, `MainFrame` shortcuts/live re-theming, `ProjectsDialog` async sharing/button visibility, due-date pill rendering in `CategorySectionPanel`, `DesktopOAuthTokenProvider` refresh flow, and Desktop dialog CRUD workflows.
- **Resolution:** Added `DesktopPass2UiTest` and expanded `DesktopSyncControllerTest`; verified in `./ci.sh`.

### TEST-AND-01 — `DriveSyncWorker`, `AndroidOAuthTokenProvider`, `AndroidSyncController` & Robolectric UI test gaps

- **Status:** Verified
- **Severity:** Medium
- **Area:** Tests / QA
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/test/java/com/gavel/checklist/android/`
- **Root Cause / Notes:** Missing coverage for `DriveSyncWorker.doWork()` (`retry` vs `success`), `AndroidOAuthTokenProvider` `IOException` vs `GoogleAuthException`, `AndroidSyncController` banner states & midnight rollover, `ChecklistSectionAdapter` due badges/collapse/row clicks, Activity rotation lifecycle, SAF cancel/error paths, and CRUD workflows across all 9 Android dialogs.
- **Resolution:** Added `AndroidSyncBugFixesTest`, `ChecklistSectionAdapterTest`, `AndroidDialogsTest`, and `AndroidRemainingDialogsTest`; verified in `./ci.sh`.

### TEST-AND-02 — Pass-2 uncovered `:android-app` paths

- **Status:** Verified
- **Severity:** Medium
- **Area:** Tests / QA
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `android-app/src/test/java/com/gavel/checklist/android/`
- **Root Cause / Notes:** Needed tests for `AndroidSyncController` `followUpSyncPending` during `runSharedAction`/`runBlockingSyncForWorker`, `DriveSyncWorker.doWork()`, `AndroidOAuthTokenProvider.isConfigured()`/`disconnect()`/`recordConnectedAccount()`/blank token, `MainActivity` `spinner_category_filter`/`suppressStartSyncOnce`/`SIGN_IN_CANCELLED`/`writeExportUri`/`onSyncStatusChanged`, `ChecklistSectionAdapter` orphaned tasks & urgency badges, and remaining CRUD paths across all 9 Android dialogs.
- **Resolution:** Added `AndroidSyncPass2Test` and `AndroidUiPass2Test`; verified in `./ci.sh`.

### TEST-PASS3-01 — Pass-3 uncovered paths across all three modules

- **Status:** Verified
- **Severity:** Medium
- **Area:** Tests / QA
- **Found In:** `v0.1.4`
- **Fixed In:** `v0.1.5`
- **Location:** `SyncCorePass3Test`, `DesktopOAuthTokenProviderTest`, `DesktopSyncPass3Test`, `DesktopPass2UiTest`, `ProjectsDialogGuardTest`, `AndroidSyncPass2Test`, `ChecklistSectionAdapterTest`, `AndroidPass3Test`
- **Root Cause / Notes:** Needed regression tests for `JsonStore` `.bak` fallback recovery (`BUG-CORE-26`), `SyncMerger.deduplicateProjects` private-vs-shared name collision (`BUG-CORE-27`), `updateRecurringTask` `customIntervalDays` & past-`startDate` frequency edits (`BUG-CORE-28`), `deleteTask` purging `undoStack` (`BUG-CORE-29`), `SharedCategorySync` remapping uploaded `nextCategoryId` (`BUG-CORE-30`), `DesktopOAuthTokenProvider.invalidateAccessToken` on 401 (`BUG-DESK-19`), `DesktopSyncController` epoch guards (`BUG-DESK-20`), Desktop orphan task display (`BUG-DESK-22`), `ProjectsDialog` disabling Share on `General` (`BUG-DESK-23`), Android live post-rotation `AsyncShareJoinOutcome` delivery (`BUG-AND-23`), `CompletedLogDialog` flexible height (`BUG-AND-25`), `ProjectsDialog` omitting Share on `General` (`BUG-AND-26`), consolidated `"Uncategorized"` orphan card (`BUG-AND-27`), and rotation draft recovery (`BUG-AND-28`).
- **Resolution:** Added `SyncCorePass3Test` (`5` tests), `DesktopSyncPass3Test` (`2` tests), `ProjectsDialogGuardTest` (`1` test), `AndroidPass3Test` (`3` tests), and expanded `DesktopOAuthTokenProviderTest`, `DesktopPass2UiTest`, `AndroidSyncPass2Test`, and `ChecklistSectionAdapterTest`; all `123` tests pass in `./ci.sh`.

### BUG-CORE-31 — Non-transitive single-hop `idRemap` in `SyncMerger` orphans entities on 3-way duplicate names

- **Status:** Verified
- **Severity:** High
- **Area:** Core / Sync
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SyncMerger.java` (`deduplicateProjects`, `deduplicateCategories`, `flattenRemap`)
- **Root Cause / Notes:** When 3 devices created the same project/category name (`P1 < P2 < P3`), single-pass remapping recorded `P1 -> P2` and `P2 -> P3`, so single-hop `remapId()` mapped references from `P1` to tombstoned `P2`.
- **Resolution:** Added `flattenRemap(...)` to transitively flatten remap chains in both `deduplicateProjects` and `deduplicateCategories`; covered by `SyncCorePass4Test`.

### BUG-CORE-32 — `ScheduleAndNoteService` persists arbitrary historical `startDate`s exceeding `MAX_CATCH_UP_OCCURRENCES`, bricking launch and sync

- **Status:** Verified
- **Severity:** High
- **Area:** Core / Sync
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/service/ScheduleAndNoteService.java`, `RecurrenceEngine.java`
- **Root Cause / Notes:** Creating or editing a recurring task with a far-past `startDate` persisted without checking `MAX_CATCH_UP_OCCURRENCES`, causing subsequent `initialize()`, midnight rollover, and `syncNow()` to throw `IllegalArgumentException`.
- **Resolution:** Added `RecurrenceEngine.validateCatchUpWindow(...)` and invoked it in `ScheduleAndNoteService.createRecurringTask()` and `computeUpdatedNextRun()`; covered by `SyncCorePass4Test`.

### BUG-CORE-33 — `SharedProjectSync.resolveUniqueLocalName` exceeds `MAX_TITLE_LENGTH` (200 chars) on collision

- **Status:** Verified
- **Severity:** High
- **Area:** Core / Sync
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedProjectSync.java` (`resolveUniqueLocalName`, `isCollisionDisambiguation`, `withBoundedSuffix`)
- **Root Cause / Notes:** Appending disambiguation suffixes to 192–200 character project names exceeded `MAX_TITLE_LENGTH` (200) and crashed `new Project(...)`.
- **Resolution:** Added `withBoundedSuffix(...)` truncating base names to fit `ChecklistConstants.MAX_TITLE_LENGTH` and matched truncated prefixes in `isCollisionDisambiguation(...)`; covered by `SyncCorePass4Test`.

### BUG-CORE-34 — `JsonStore` bypasses `.bak` recovery on 0-byte files and overwrites `.bak` before staging `.tmp`

- **Status:** Verified
- **Severity:** High
- **Area:** Core / Sync
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/storage/JsonStore.java` (`readList`, `parseObjectFile`, `writeAtomic`, `backupTargetIfSafe`)
- **Root Cause / Notes:** 0-byte truncated JSON files bypassed `.bak` recovery, and `writeAtomic` overwrote `.bak` before staging `.tmp`.
- **Resolution:** Treated blank primary files as corrupt when a `.bak` exists so backup recovery runs, and staged `.tmp` before backing up non-empty targets to `.bak`; covered by `SyncCorePass4Test`.

### BUG-CORE-35 — `DriveSyncEngine.executeSinglePass` double-counts `sharedOutcome.filesSynced()`

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/DriveSyncEngine.java` (`executeSinglePass`)
- **Root Cause / Notes:** `filesSynced += sharedOutcome.filesSynced()` ran both before and after `syncPostRecurrenceShared(...)`, double-counting shared files.
- **Resolution:** Removed the duplicate pre-recurrence addition so `sharedOutcome.filesSynced()` is added once; verified in `./ci.sh`.

### BUG-CORE-36 — `DriveHttpClient` omits `'root' in parents` / `orderBy` and leaks `JsonParseException` in `isFolderAlive`

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/DriveHttpClient.java` (`findFolderByName`, `listFileEntries`, `isFolderAlive`, `parseAliveFolder`)
- **Root Cause / Notes:** `findFolderByName` omitted `'root' in parents`, `findFolderByName`/`listFileEntries` omitted `orderBy=createdTime asc`, and `isFolderAlive` leaked unchecked `JsonParseException`.
- **Resolution:** Added `'root' in parents`, `orderBy=createdTime asc`, full list iteration for non-null IDs, and `JsonParseException -> SyncException` wrapping in `parseAliveFolder`; covered by `SyncCorePass4Test`.

### BUG-CORE-37 — Moving an entity from Private to Shared emits no personal tombstone, letting a second device resurrect it

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/PersonalSyncSupport.java`, `SyncCollections.java`
- **Root Cause / Notes:** Private → Shared moves dropped the item from personal Drive without emitting a tombstone, allowing a second personal device to re-upload its stale private copy.
- **Resolution:** Added `tombstoneFn` to `SyncCollections.EntitySyncSpec` and emitted remote-only personal tombstones in `PersonalSyncSupport.filterMovedRemotePrivate(...)` without overwriting local shared items; covered by `SyncCorePass4Test`.

### BUG-CORE-38 — `SharedCategorySync.syncSharedCategories` ping-pongs `categories.json` uploads across different local orderings

- **Status:** Verified
- **Severity:** Low
- **Area:** Core / Sync
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedCategorySync.java` (`syncSharedCategories`, `canonicalOrder`)
- **Root Cause / Notes:** Local category ordering differences made `mergedRemote.equals(remoteCats)` false on alternating collaborator syncs.
- **Resolution:** Sorted merged remote categories canonically by `Category::id` before comparing and uploading; covered by `SyncCorePass4Test`.

### BUG-CORE-39 — `ScheduleAndNoteService.validateNoteLinks` rejects blank-string `projectId`/`categoryId` normalized to `null` by `Note`

- **Status:** Verified
- **Severity:** Low
- **Area:** Core / Sync
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/service/ScheduleAndNoteService.java` (`validateNoteLinks`)
- **Root Cause / Notes:** `validateNoteLinks` checked `!= null` without `!isBlank()`.
- **Resolution:** Added `!isBlank()` guards to `validateNoteLinks`; covered by `SyncCorePass4Test`.

### BUG-DESK-24 — `DesktopOAuthTokenProvider.getAccessToken()` misclassifies transient network `IOException`s as `AuthException`

- **Status:** Verified
- **Severity:** High
- **Area:** Desktop UI
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/sync/DesktopOAuthTokenProvider.java` (`getAccessToken`, `isAuthRejection`)
- **Root Cause / Notes:** All token-refresh `IOException`s were wrapped as `AuthException`, flipping the Desktop status banner to `"Sign-in expired"` when offline.
- **Resolution:** Updated `getAccessToken()` to throw `AuthException` only for OAuth `TokenResponseException` or HTTP 400/401/403 `HttpResponseException` and `SyncException` for transient transport `IOException`s; covered by `DesktopPass4Test`.

### BUG-DESK-25 — `DesktopSyncController` / `DesktopSyncWorkers` clear `syncInFlight` prematurely and drop `followUpSyncPending` on stale epoch

- **Status:** Verified
- **Severity:** High
- **Area:** Desktop UI
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/sync/DesktopSyncController.java`, `DesktopSyncWorkers.java`
- **Root Cause / Notes:** Non-sync background workers cleared `syncInFlight`, and stale-epoch sync workers returned before calling `continueFollowUpIfPending()`.
- **Resolution:** Tracked `activeSyncWorker` separately from non-sync workers (`onWorkerDone(worker, isSyncWorker)`) and ensured `completeSyncWorker` always runs `continueFollowUpIfPending()` in `finally` unless shutting down; covered by `DesktopPass4Test`.

### BUG-DESK-26 — `snap/snapcraft.yaml` omits `network-bind` plug, breaking Desktop loopback OAuth inside strict Snap

- **Status:** Verified
- **Severity:** High
- **Area:** Build / CI
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `snap/snapcraft.yaml` (`apps.cascade-checklist.plugs`)
- **Root Cause / Notes:** `LocalServerReceiver` binds a local loopback port on `127.0.0.1`, which requires `network-bind` under strict Snap confinement.
- **Resolution:** Added `- network-bind` to `apps.cascade-checklist.plugs` in `snap/snapcraft.yaml`; verified in `./ci.sh`.

### BUG-DESK-27 — `HelpAboutDialog.openLogFile()` checks `checklist.log` instead of active rotating `checklist.log.0`

- **Status:** Verified
- **Severity:** Low
- **Area:** Desktop UI
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/HelpAboutDialog.java`, `DiagnosticLogManager.java`
- **Root Cause / Notes:** `FileHandler` with `count = 3` writes `checklist.log.0`, so checking `checklist.log` always fell back to the directory (or failed if `logs/` did not exist yet).
- **Resolution:** Extracted `DiagnosticLogManager.resolveActiveLogFile(Path)` and used it in `HelpAboutDialog.openLogFile()` with an existence guard; covered by `DesktopPass4Test`.

### BUG-AND-29 — `NotesDialog.showNoteActions` combines `.setMessage()` and `.setItems()`, hiding Edit/Delete on Android

- **Status:** Verified
- **Severity:** Critical
- **Area:** Android UI
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/NotesDialog.java` (`showNoteActions`)
- **Root Cause / Notes:** `AlertController.setupContent()` skips attaching `mListView` whenever `mMessage != null`, hiding `"Edit Note"` and `"Delete Note"` on real Android devices.
- **Resolution:** Replaced `.setItems(...)` with `.setPositiveButton("Edit", ...)`, `.setNeutralButton("Delete", ...)`, and `.setNegativeButton("Back", ...)` alongside `.setMessage(note.content())`; covered by `AndroidPass4Test`.

### BUG-AND-30 — `HelpAboutDialog.show` combines `.setMessage()` and `.setItems()`, hiding all Help/About options on Android

- **Status:** Verified
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/HelpAboutDialog.java` (`show`)
- **Root Cause / Notes:** Combining `.setMessage(summary)` and `.setItems(options, ...)` hid all 5 Help/About menu options on real Android devices.
- **Resolution:** Replaced `.setMessage()` + `.setItems()` with a scrollable custom `LinearLayout` via `.setView(...)` containing the summary `TextView` and clickable action `Button`s; covered by `AndroidPass4Test` and `AndroidRemainingDialogsTest`.

### BUG-AND-31 — Uncaught `IllegalArgumentException` crashes Android on orphaned task completion, double-tap, or sync-removed delete

- **Status:** Verified
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `MainActivity.java`, `TaskEditorDialog.java`, `NotesDialog.java`, `TemplatesDialog.java`, `RecurringTasksDialog.java`
- **Root Cause / Notes:** Action handlers caught only `IOException`, allowing `IllegalArgumentException` on missing/deleted entities or categories to crash the main thread.
- **Resolution:** Caught `IllegalArgumentException | IOException` across all 6 handlers, showed `DialogUiSupport.showError(...)`, and refreshed UI state cleanly; verified in `./ci.sh`.

### BUG-AND-32 — `AndroidSyncController.runSharedAction()` races `runCoalescedSyncLoop()` on shared `syncInFlight` boolean

- **Status:** Verified
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/sync/AndroidSyncController.java`
- **Root Cause / Notes:** `runCoalescedSyncLoop()` finishing while a shared action was queued/running cleared `syncInFlight` and `followUpSyncPending`.
- **Resolution:** Separated `foregroundSyncInFlight`, `workerSyncInFlight`, and `sharedActionsInFlight` under `syncStateLock` so `isSyncInFlight()` and follow-up dispatch remain race-free; verified in `./ci.sh`.

### BUG-AND-33 — Rotating during in-flight Share/Join restores non-busy prompt and stacks outcome dialog on top

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `ProjectsDialog.java`, `MainActivity.java` (`deliverPendingShareJoinOutcome`)
- **Root Cause / Notes:** Restored Share/Join prompts did not reflect `isShareOrJoinInFlight()`, and `deliverPendingShareJoinOutcome()` did not dismiss existing dialogs before showing the result.
- **Resolution:** Applied busy state on restore when `syncController.isShareOrJoinInFlight()` is true and called `DialogUiSupport.dismissAll(this)` in `deliverPendingShareJoinOutcome()`; verified in `./ci.sh`.

### BUG-AND-34 — `CompletedLogDialog` filters with stale `projectId` on year switch and caches failed `IOException` queries

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/CompletedLogDialog.java` (`show`)
- **Root Cause / Notes:** Switching years rebuilt `projSpinner` to `"All Projects"` without re-reading the effective selection, and cached `lastQueryKey[0]` before `listCompletedLogs(year)` succeeded.
- **Resolution:** Re-read `effectiveProjectId` after `refreshProjectSpinner(...)` and updated `lastQueryKey[0]` only after `listCompletedLogs(year)` succeeded; covered by `AndroidPass4Test`.

### BUG-AND-35 — Rotation draft recovery drops Project/Category in `NotesDialog` and loses unsaved template in `TemplatesDialog.showItemEditor`

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.5`
- **Fixed In:** `v0.1.6`
- **Location:** `NotesDialog.java`, `TemplatesDialog.java`
- **Root Cause / Notes:** `NotesDialog` editor drafts omitted `projectId`/`categoryId`, and `TemplatesDialog.showItemEditor` did not persist the parent `TemplateDraft`.
- **Resolution:** Persisted `noteProjId`/`noteCatId` in `NotesDialog` drafts and reused `buildTemplateDraftBundle(...)` in `TemplatesDialog.showItemEditor`; covered by `AndroidPass4Test`.

### BUG-AND-36 — Bundle full third-party open-source licenses and add in-app license viewer

- **Status:** Verified
- **Severity:** Medium
- **Area:** Build / CI
- **Found In:** `v0.1.6`
- **Fixed In:** `v0.1.7`
- **Location:** `build.gradle`, `android-app/build.gradle`, `desktop-app/build.gradle`, `THIRD_PARTY_NOTICES.md`, `config/licenses/APACHE-2.0.txt`, Android & Desktop `HelpAboutDialog`
- **Root Cause / Notes:** Distributed binaries lacked bundled full Apache 2.0 / MIT / Android SDK license texts and POM-verified runtime dependency attributions, and `HelpAboutDialog` used a static summary.
- **Resolution:** Added POM-verified `generateThirdPartyNotices`, `syncThirdPartyNotices`, and `verifyThirdPartyNotices` tasks bundling `third_party_notices.txt` into Android assets and Desktop resources (excluding test-only libraries), updated Android and Desktop `HelpAboutDialog` to display the bundled notices, and added automated assertions in `AndroidRemainingDialogsTest` and `DesktopUiSupportTest`.

### BUG-DESK-28 — Task row Project column too narrow (~7 chars truncated)

- **Status:** Verified
- **Severity:** Medium
- **Area:** Desktop UI
- **Found In:** `v0.1.6`
- **Fixed In:** `v0.1.7`
- **Location:** `desktop-app/.../ui/TaskRowSupport.java`, `android-app/src/main/res/values/dimens.xml`, `android-app/src/main/res/values-w520dp/dimens.xml`
- **Root Cause / Notes:** Fixed `PROJECT_COL_WIDTH = 104` on Desktop and `col_project_width = 84dp` on Android truncated project pills after ~7 characters, and `wrapFixedCell` did not clamp overlong `JLabel` widths cleanly.
- **Resolution:** Doubled Desktop `TaskRowSupport.PROJECT_COL_WIDTH` from `104` to `208` and clamped overlong `JLabel` preferred width in `wrapFixedCell` so long names ellipsize inside the pill; widened Android `col_project_width` to `116dp` in portrait (`col_due_width` `74dp`) and `168dp` (2× `84dp`) in `values-w520dp`. Verified in `DesktopPanelsTest` and `ChecklistSectionAdapterTest`.

### BUG-CORE-41 — Remember last created task's Project and Category for the current session when creating new tasks

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.7`
- **Fixed In:** `v0.1.8`
- **Location:** `TaskLifecycleService.java`, `ChecklistService.java`, Desktop `TaskDialog.java` / `MainFrame.java`, Android `TaskEditorDialog.java` / `MainActivity.java`
- **Resolution:** Added session-scoped `lastCreatedProjectId`/`lastCreatedCategoryId` tracking in `TaskLifecycleService` and `ChecklistService.resolveNewTaskProjectId` / `resolveNewTaskCategoryId` (falling back to active filters before the first task or if a remembered item is deleted), wired into Desktop `TaskDialog.TaskDefaults` and Android `TaskEditorDialog.showForNew`. Verified in `ChecklistServiceTest`, `DesktopPanelsTest`, and `AndroidDialogsTest`.

### BUG-AND-37..44 — Convert Android secondary management popups to full-screen Material Activities

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.7`
- **Fixed In:** `v0.1.8`
- **Location:** `android-app/.../ui/screens/*`, `MainActivityDialogRouter.java`, `AndroidManifest.xml`
- **Resolution:** Added `BaseScreenActivity` and full-screen Material Activities for all 8 menu destinations (`RecurringTasksActivity` grouped by Category cards + filters, `NotesActivity` with inline filter bar, `CompletedLogActivity` with Year/Project filters + SAF export, `TemplatesActivity` + `TemplateDetailActivity`, `CategoriesActivity` with live Waterfall Progression header, `ProjectsActivity` with `[Shared]` badges + Share/Join/Leave, `SettingsActivity`, and `HelpAboutActivity` + `TextViewerActivity`). Verified in `MainActivityTest`, `AndroidScreensTest`, `AndroidScreensPart2Test`, and `UiMockupTest.renderRecurringTasksScreenMockup`.

### REQ-01 — Contradictions & unimplemented claims in `REQUIREMENTS.md` and `PRIVACY_POLICY.md`

- **Status:** Verified
- **Severity:** Medium
- **Area:** Requirements / Spec
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `docs/REQUIREMENTS.md`, `docs/PRIVACY_POLICY.md`
- **Resolution:** Updated `REQUIREMENTS.md` and `PRIVACY_POLICY.md` to document `nextCategoryId = null` shared category imports, remove the unimplemented Drive folder picker mention, align Android full-screen screen wording, document waterfall create-only insert + no-fan-in linear-chain rules, and document `project.json` + collaborator-shared `CascadeChecklist - <ProjectName>` Drive folders.

### REQ-02 — Unspecified behavioral rules for New Task session defaults, Shared Project lifecycle, and Recurring parity

- **Status:** Verified
- **Severity:** Medium
- **Area:** Requirements / Spec
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `docs/REQUIREMENTS.md`, `docs/DESIGN.md`
- **Resolution:** Documented active-filter precedence over session New Task defaults (with Edit/Delete/Template Apply leaving defaults unchanged), `General` share ban, shared-project Leave/owner-leave private-copy recovery, mixed-project template partitioning, `MAX_CATCH_UP_OCCURRENCES = 2,000`, `nextRunDate` edit behavior, unconditional 15-minute `WorkManager` sync, and Desktop/Android Recurring Tasks parity.

### REQ-03 — Restricted `drive` scope vs. public Google Play Store CASA audit and `targetSdk 34` policy gap

- **Status:** Verified
- **Severity:** Medium
- **Area:** Requirements / Spec
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `docs/REQUIREMENTS.md`, `docs/PLAY_STORE_RELEASE.md`, `README.md`
- **Resolution:** Deferred public Google Play Store publication and documented GitHub Releases / GCP Testing mode distribution under `https://www.googleapis.com/auth/drive`.

### DESIGN-08 — Stale `DESIGN.md`, `REQUIREMENTS.md`, `TEST_PLAN.md`, and `TRACEABILITY_MATRIX.md` references after `v0.1.7`–`v0.1.8`

- **Status:** Verified
- **Severity:** Low
- **Area:** Design / Architecture
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `docs/DESIGN.md`, `docs/REQUIREMENTS.md`, `docs/TEST_PLAN.md`, `docs/TRACEABILITY_MATRIX.md`
- **Resolution:** Updated version headers to `v0.1.9`, synchronized `DESIGN.md` §1.3 repository layout and §3/§5/§6 design details (`SharedProjectRecovery`, `RecurringSectionPanel`, `ui/screens/*`, Option C portrait layout, `DesktopOAuthTokenProvider` disconnect guard), and updated `TRACEABILITY_MATRIX.md` Android screen references and test counts.

### BUG-CORE-42 — `TaskLifecycleService` `lastCreatedProjectId`/`lastCreatedCategoryId` lack thread-safe publication and retain stale IDs on delete/leave

- **Status:** Verified
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/service/TaskLifecycleService.java`, `sync-core/src/main/java/com/gavel/checklist/core/service/ChecklistService.java`
- **Resolution:** Replaced mutable fields with `volatile LastCreatedDefaults` record, updated `ChecklistService.resolveNewTaskProjectId`/`resolveNewTaskCategoryId` to prioritize active main-screen filters over session defaults with null-safe list guards, and cleared matching remembered IDs in `deleteProject`, `leaveSharedProject`, and `deleteCategory`. Verified in `ChecklistServiceTest` and `SyncCoreGapCoverageTest`.

### BUG-CORE-43 — Copy shared project and its items into a private project for the current user when owner leaves or Drive folder access is revoked/trashed

- **Status:** Verified
- **Severity:** High
- **Area:** Core / Sync
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedProjectRecovery.java`, `SharedProjectSync.java`, `DriveSyncEngine.java`, `DriveHttpClient.java`, `SyncException.java`, `DriveTransportSupport.java`
- **Resolution:** Added HTTP status propagation, `DriveHttpClient.inspectFolder`, `SharedProjectRecovery.copySharedProjectToPrivate`, and `notifyOwnerLeaving`, converting shared projects into private projects on owner leave or HTTP 403/404/trashed/deleted-descriptor responses with personal follow-up sync upload. Verified in `SharedProjectEdgeCasesTest` and `SyncCoreGapCoverageTest`.

### BUG-DESK-29 — Fixed `PROJECT_COL_WIDTH = 208` crushes Task title to `0px` and misaligns headers at minimum window width (`380×320`)

- **Status:** Verified
- **Severity:** High
- **Area:** Desktop UI
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/TaskRowSupport.java`, `CategorySectionPanel.java`, `MainFrame.java`
- **Resolution:** Added responsive `projectColWidthFor(int)` (`112px` for `<560px`, `208px` wide), locked header `minimumSize` for fixed columns to match row cells, and added a resize listener in `MainFrame`. Verified in `DesktopPanelsTest` and `DesktopUiMockupTest`.

### BUG-DESK-30 — `DesktopOAuthTokenProvider` retains legacy `"desktop-user"` credential / races `disconnect()`; `SettingsDialog` blocks re-consent on upgrade

- **Status:** Verified
- **Severity:** Medium
- **Area:** Desktop UI
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/sync/DesktopOAuthTokenProvider.java`, `DesktopSyncSupport.java`, `DesktopSyncController.java`, `SettingsDialog.java`, `ProjectsDialog.java`
- **Resolution:** Cleared legacy `"desktop-user"` credential key, added `disconnectGeneration` guard and `hasStoredCredential()`, exposed `needsReauthentication()` with `"Reconnect Google Drive"` UX in `SettingsDialog`, and wired owner-leave notification in `ProjectsDialog.leaveSelected()`.

### BUG-DESK-31 — Desktop `HelpAboutDialog` documents wrong-case log filename `Completed-<Year>.json`

- **Status:** Verified
- **Severity:** Low
- **Area:** Desktop UI
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/HelpAboutDialog.java`
- **Resolution:** Fixed `Completed-<Year>.json` to `completed-<Year>.json` and exposed `quickHelpText()`.

### BUG-DESK-32 — Upgrade Desktop `RecurringTasksDialog` to collapsible Category cards with Project/Category filters for parity with Android

- **Status:** Verified
- **Severity:** Medium
- **Area:** Desktop UI
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/RecurringSectionPanel.java`, `WrapLayout.java`, `RecurringTasksDialog.java`
- **Resolution:** Added `RecurringSectionPanel` and upgraded `RecurringTasksDialog` to collapsible Category cards (sharing persisted collapsed state with `MainFrame`) with Project/Category filters and `NEXT RUN | FREQUENCY | SCHEDULE` alignment. Verified in `DesktopPanelsTest` and `DesktopUiMockupTest`.

### BUG-AND-45 — `CompletedLogActivity` infinite reload/re-layout loop, rotation spinner mismatch, and large export payload in `Bundle`

- **Status:** Verified
- **Severity:** Critical
- **Area:** Android UI
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.8`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/screens/CompletedLogActivity.java`, `BaseScreenActivity.java`
- **Resolution:** Added `lastQueryKey` / `loadedYear` deduplication and `reloadYearEntries()` split in `CompletedLogActivity.java`, preserved selected year/project IDs across rotation via lightweight `Bundle` keys, and replaced raw `pendingExportPayload` in `outState` with a lightweight `ExportRequest(json, year, projectId)` record.

### BUG-AND-46 — `ProjectsActivity` Share success reopens legacy `ProjectsDialog` popup and loses Share Result on rotation

- **Status:** Verified
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/ProjectsDialogSupport.java`, `MainActivityDialogRouter.java`, `ProjectsActivity.java`
- **Resolution:** Rendered standalone Share Result dialog without reopening legacy `ProjectsDialog` and persisted/restored `ShareProjectResult` draft fields across rotation in `ProjectsActivity`.

### BUG-AND-47 — `CategoriesCardAdapter` hides Detach on waterfall chain tails and leaves Move Up/Down enabled on invalid nodes

- **Status:** Verified
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/screens/CategoriesCardAdapter.java`
- **Resolution:** Computed `incomingIds` so Detach shows on waterfall chain tails (`nextCategoryId == null` with incoming link) and `↑`/`↓` enablement matches valid predecessor/successor links. Verified in `AndroidAuditFixesTest`.

### BUG-AND-48 — `RecurringSectionAdapter` & `RecurringTasksActivity` column header misalignment, broken card borders, wrong `"task"` badge, dropped orphans, and unpersisted collapse state

- **Status:** Verified
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `android-app/src/main/res/layout/item_recurring_header.xml`, `item_recurring_row.xml`, `strings.xml`, `RecurringSectionAdapter.java`, `RecurringTasksActivity.java`
- **Resolution:** Aligned 3 columns (`NEXT RUN | FREQUENCY | SCHEDULE` with Project pill below title), applied `bg_card`/`bg_card_top`/`bg_card_middle`/`bg_card_bottom`, added `plurals/schedule_count`, added `"Uncategorized"` orphan card, and shared `preferences().toggleCategoryCollapsed(...)` with `MainActivity`.

### BUG-AND-49 — `TemplateDetailActivity` applies stale saved template, silently discards unsaved edits on Back, and loses item editor on rotation

- **Status:** Verified
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/screens/TemplateDetailActivity.java`, `TemplatesDialogSupport.java`, `TemplatesApplySupport.java`
- **Resolution:** Added dirty check + Back/Up discard confirmation, saved unsaved changes before Apply, and restored item editor drafts across rotation. Verified in `AndroidAuditFixesTest`.

### BUG-AND-50 — Android Recurring Tasks & Notes edit dialogs lack a Delete action (undocumented long-press only)

- **Status:** Verified
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/RecurringTasksDialog.java`, `RecurringDialogSupport.java`, `NotesDialog.java`
- **Resolution:** Added Delete neutral button with confirmation dialog to standalone Recurring Tasks and Notes edit dialogs.

### BUG-AND-51 — `CategoriesActivity.promptInsertDirection` leaks unmanaged `AlertDialog` on rotation

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/screens/CategoriesActivity.java`
- **Resolution:** Wrapped `promptInsertDirection` in `DialogUiSupport.showManaged`.

### BUG-AND-52 — `TextViewerActivity` passes diagnostic log body through `Intent` extras (`TransactionTooLargeException` risk) and reads log on UI thread

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/app/DiagnosticLogManager.java`, `TextViewerActivity.java`, `HelpAboutActivity.java`
- **Resolution:** Added `MAX_TAIL_CHARS = 32_768` cap in `DiagnosticLogManager`, passed `Source` enum in `Intent` extras, and loaded `DIAGNOSTIC_LOG` on a background thread with `isFinishing()/isDestroyed()` guard.

### BUG-AND-53 — `ProjectsCardAdapter` hides Delete for `General` project (parity regression) and leaves Share enabled when Drive sync is off

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/screens/ProjectsCardAdapter.java`
- **Resolution:** Allowed Delete on unreferenced `General` project and disabled Share when Drive sync is off.

### BUG-AND-54 — Android secondary screen sync lifecycle gaps (lost `WorkManager` promotion on background, no live sync refresh, switch-account sign-out race, duplicate cold-start work)

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/sync/AndroidSyncController.java`, `AndroidSyncSupport.java`, `BaseScreenActivity.java`, `MainActivity.java`, `SettingsActivity.java`, `MainActivityDialogRouter.java`
- **Resolution:** Added `AtomicInteger activeScreenCount`, secondary screen sync listener refresh, `markSecondaryEdit()` triggering full Drive sync on Back to `MainActivity` only when edits were made, removed duplicate cold-start `refreshAll()`, and added `reconcileCancelledSwitchSignIn`.

### BUG-AND-55 — `item_category_manage_card.xml` clips `↑`/`↓` arrows inside `48dp` Material3 buttons (`padding` not zeroed)

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `android-app/src/main/res/layout/item_category_manage_card.xml`
- **Resolution:** Added `android:padding="0dp"`, `android:insetTop="0dp"`, `android:insetBottom="0dp"`, and `android:minWidth="0dp"` to `button_cat_up` and `button_cat_down`.

### BUG-AND-56 — Portrait phone (`360dp`) Task title column squeezed by `116dp` fixed Project column; filter spinners truncate `"All Projects"`/`"All Categories"` and differ across screens

- **Status:** Verified
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `android-app/src/main/res/layout/item_task_row.xml`, `layout-w520dp/item_task_row.xml`, `item_category_header.xml`, `layout-w520dp/item_category_header.xml`, `ChecklistSectionAdapter.java`, `spinner_filter_item.xml`, `activity_list_screen.xml`
- **Resolution:** Implemented Option C metadata sub-line below full-width Task title on portrait (`<520dp`) while preserving multi-column horizontal layout on `w520dp+`, added `spinner_filter_item.xml`, and unified `activity_list_screen.xml` 2dp divider.

### BUG-AND-57 — Unconstrained pill rows in `item_note_card.xml`/`item_completed_log_row.xml`, empty subtitle gap, missing `[Shared]` badges in secondary filters, and deleted-entity edit draft fallback

- **Status:** Verified
- **Severity:** Low
- **Area:** Android UI
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `android-app/src/main/res/layout/item_note_card.xml`, `item_completed_log_row.xml`, `BaseScreenActivity.java`, `NotesDialogSupport.java`, `CompletedLogDialog.java`, `TaskEditorDialog.java`, `NotesDialog.java`, `RecurringTasksDialog.java`, `CategoriesDialogSupport.java`, `ProjectsActivity.java`
- **Resolution:** Converted pill rows to `ChipGroup` wrapping, set `View.GONE` when `emptySubtitleRes == 0`, added `" [Shared]"` badges to secondary Project filters, and added deleted-entity draft restore Toast guards.

### TEST-UI-01 — Missing UI mockup snapshots for Desktop UI (Android 11-screen suite added)

- **Status:** Verified
- **Severity:** Low
- **Area:** Tests / QA
- **Found In:** `v0.1.8`
- **Fixed In:** `v0.1.9`
- **Location:** `desktop-app/src/test/java/com/gavel/checklist/desktop/ui/DesktopUiMockupTest.java`
- **Resolution:** Added `DesktopUiMockupTest` generating `desktop_main_wide.png`, `desktop_main_narrow.png`, and `desktop_recurring_cards.png` alongside the 16 Android mockups.

### BUILD-01 — Update copyright year for 2027 across LICENSE, Spotless/CI header gates, source/doc files, and Help/About UI

- **Status:** Verified
- **Severity:** Low
- **Area:** Build / CI
- **Found In:** `v0.1.9`
- **Fixed In:** `main`
- **Location:** `LICENSE`, `build.gradle`, `ci.sh`, `.github/workflows/ci.yml`, `.github/workflows/release.yml`, `desktop-app/.../HelpAboutDialog.java`, `android-app/.../HelpAboutDialog.java`, `THIRD_PARTY_NOTICES.md`, `docs/CODING_STANDARDS.md`, `docs/IMPLEMENTATION_PLAN.md`, and all tracked source/doc/config headers
- **Resolution:** Updated `Copyright (c) 2026 John J. Gavel` to `Copyright (c) 2026-2027 John J. Gavel` across `LICENSE`, `build.gradle` Spotless headers & notice generators, `ci.sh`/`.github/workflows/{ci,release}.yml` header checks, Desktop & Android Help/About strings, `docs/CODING_STANDARDS.md`, `docs/IMPLEMENTATION_PLAN.md`, `THIRD_PARTY_NOTICES.md`, and all tracked Java, Gradle, and non-Java files via `spotlessApply` and header sweep.

### REQ-04 — Mixed-project template sync requirement contradicts `SyncCollections.isSingleSharedTemplate`

- **Status:** Verified
- **Severity:** High
- **Area:** Requirements / Spec
- **Found In:** `v0.1.9`
- **Fixed In:** `main`
- **Location:** `docs/REQUIREMENTS.md`, `docs/DESIGN.md`
- **Resolution:** Updated `REQUIREMENTS.md` §3.1 and `DESIGN.md` §5.5 to codify `SyncCollections.isSingleSharedTemplate`: only templates whose items all belong to a single shared project sync into that shared folder, while mixed-project templates remain solely in personal `/GavelChecklistData/templates.json`.

### REQ-05 — `REQUIREMENTS.md` §4 & `TEST_PLAN.md` §2.3 still specify horizontal `DUE | PROJECT | TASK` rows on Android portrait and simplify `RecurringTask` `nextRunDate` rules

- **Status:** Verified
- **Severity:** Medium
- **Area:** Requirements / Spec
- **Found In:** `v0.1.9`
- **Fixed In:** `main`
- **Location:** `docs/REQUIREMENTS.md`, `docs/DESIGN.md`, `docs/TEST_PLAN.md`
- **Resolution:** Updated `REQUIREMENTS.md` §4 and `TEST_PLAN.md` §2.3 to reflect Option C two-line task rows on narrow Android portrait screens (`< 520dp`) vs. horizontal `DUE | PROJECT | TASK` rows on `>= 520dp` and Desktop, and documented `WEEKDAYS` weekend-to-Monday `initialNextRunDate` and `nextRunOnOrAfter` frequency-only edit recalculation in `REQUIREMENTS.md` §2.4 and `DESIGN.md` §3.4.

### REQ-06 — Stale release/packaging metadata (`release.yml` version stamping, `README.md` `.deb` name, `snapcraft.yaml`, `PRIVACY_POLICY.md` collaborator email disclosure)

- **Status:** Verified
- **Severity:** Medium
- **Area:** Requirements / Spec
- **Found In:** `v0.1.9`
- **Fixed In:** `main`
- **Location:** `docs/REQUIREMENTS.md`, `docs/DESIGN.md`, `docs/PRIVACY_POLICY.md`, `README.md`, `snap/snapcraft.yaml`, `.github/workflows/release.yml`
- **Resolution:** Bumped `snap/snapcraft.yaml` to `0.1.9`, added tag-matches-`gradle.properties`/`snapcraft.yaml` verification to `.github/workflows/release.yml`, fixed `.deb` filename and `docs/TEST_PLAN.md` entry in `README.md`, disclosed collaborator email Permissions API submission in `PRIVACY_POLICY.md`, and updated CI/CD & packaging details in `REQUIREMENTS.md` §6 and `DESIGN.md` §7.

### DESIGN-09 — `TRACEABILITY_MATRIX.md` §2 contains 3 nonexistent/stale symbol names and 4 wrong test counts; `TEST_PLAN.md` misses `v0.1.9` checks

- **Status:** Verified
- **Severity:** High
- **Area:** Design / Architecture
- **Found In:** `v0.1.9`
- **Fixed In:** `main`
- **Location:** `docs/TRACEABILITY_MATRIX.md`, `docs/TEST_PLAN.md`
- **Resolution:** Fixed `AndroidSyncController.disableDriveSync`, `ValidationUtils.requireNoteContent`, `MainActivityTest.templatesDialog_newTemplateAddReorderEditAndSave_succeedsWithoutCrash`, and all 4 test counts in `TRACEABILITY_MATRIX.md` §2, and added Recurring card/filter and Owner-Leave/Revoked-Folder Recovery checks to `TEST_PLAN.md`.

### DESIGN-10 — `DESIGN.md` retains stale class/theme/build details across §1.2–§7.3

- **Status:** Verified
- **Severity:** Medium
- **Area:** Design / Architecture
- **Found In:** `v0.1.9`
- **Fixed In:** `main`
- **Location:** `docs/DESIGN.md`
- **Resolution:** Synchronized `DESIGN.md` §1.2–§7.3 with `v0.1.9` classes, `Theme.Material3.DayNight.NoActionBar`, `SharedCategorySync`, `DriveIoSupport.uploadJsonWithRetry`, `CompletionReceipt.logYear`, reject-only newline validation, `*.tmp`-before-`.bak` write ordering, `third_party_notices.txt`, `:android-app` Checkstyle/PMD/SpotBugs/JaCoCo/`verifyThirdPartyNotices`/`-PrequireReleaseSigning=true`, and deferred Play Store note.

### BUG-CORE-44 — Owner-leave recovery (`deleted` `project.json` descriptor) silently skips copying collaborator entities and permanently deletes local data

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** Critical
- **Area:** Core / Sync
- **Found In:** `v0.1.9`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedProjectSync.java:155-159, 212-227`, `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedProjectRecovery.java:101-131`, `sync-core/src/main/java/com/gavel/checklist/core/sync/DriveSyncEngine.java:183, 208-215`
- **Expected:** When the owner uploads `deleted = true` to `project.json`, the collaborator's local shared project and all its tasks, recurring tasks, notes, templates, and logs are copied into a new private project.
- **Actual:** `SharedProjectSync.resolveDescriptor()` merges the remote `deleted = true` descriptor and immediately writes `deleted = true` to local `projects.json` before `SharedProjectRecovery.convertToPrivate()` runs. `copySharedProjectToPrivate()` then calls `findProject()` which requires `!p.deleted()`, returns `null`, and exits without copying anything; `DriveSyncEngine` then schedules a follow-up pass where `cleanupDeletedSharedProjects()` permanently wipes all local items for that project.
- **Root Cause / Notes:** `resolveDescriptor()` persisted `deleted = true` prematurely before checking whether the project was active locally and needed private-copy conversion.
- **Decision:** Option A: Leaving a shared project presents two choices — **"Unshare (Keep Private Copy)"** vs. **"Leave & Remove Locally"**. If the caller owns the Drive folder, either option sends a best-effort remote tombstone notification (warning briefly if offline) so collaborators automatically recover a private copy too.
- **Resolution:** Updated `SharedProjectSync.resolveDescriptor` to return a `DescriptorResolution(normalized, localCopy, remoteDeleted)` so remote `deleted=true` triggers `SharedProjectRecovery.copySharedProjectToPrivate` before cleanup.

### BUG-CORE-45 — Revoked/trashed shared Drive folder bypasses private-copy recovery when collaborator created any file inside the folder

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** High
- **Area:** Core / Sync
- **Found In:** `v0.1.9`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedProjectSync.java:142-167`
- **Expected:** Revoking collaborator access or trashing the shared Drive folder triggers private-copy recovery even if the collaborator created files (e.g., `notes.json`, `completed-<YYYY>.json`) inside the folder.
- **Actual:** Google Drive `listFileEntries(folderId)` returns HTTP 200 containing the collaborator-owned files without `project.json`, bypassing both the 403/404 `catch` and `remoteFiles.isEmpty() && !inspectFolder(folderId).accessible()`. `syncProjectDescriptor()` then tries `createJsonFileWithMeta` for `project.json` against the revoked/trashed folder and fails with HTTP 403/404 outside recovery.
- **Root Cause / Notes:** Folder accessibility was only checked when `remoteFiles.isEmpty()`, not when `project.json` is absent or when descriptor/partition sync hits 403/404.
- **Resolution:** Updated `SharedProjectSync.isFolderInaccessible` to check `!remoteFiles.containsKey("project.json")` and handle 403/404 `SyncException`s during descriptor/partition sync to trigger private-copy recovery.

### BUG-CORE-46 — `SharedProjectRecovery.notifyOwnerLeaving()` uses raw `now` (clock-skew/tie overwrites deletion) and lacks `syncMonitor` coordination

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** High
- **Area:** Core / Sync
- **Found In:** `v0.1.9`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedProjectRecovery.java:74-99`, `sync-core/src/main/java/com/gavel/checklist/core/sync/DriveSyncEngine.java:107-116`, `sync-core/src/main/java/com/gavel/checklist/core/sync/SyncMerger.java:323-328`
- **Expected:** Owner-leave descriptor upload uses a strictly newer timestamp than any remote/local descriptor and coordinates with `DriveSyncEngine`'s `syncMonitor` so a concurrent `syncNow()` cannot convert the owner's own project to private.
- **Actual:** `notifyOwnerLeaving()` sets `updatedAt = now` without comparing against remote `project.json` (ties/clock skew favor non-deleted in `SyncMerger.mergeById`), and `notifyOwnerLeavingSharedProject()` runs outside `syncMonitor`, racing concurrent `syncNow()` passes.
- **Root Cause / Notes:** Unlike `SharedProjectSync.computeJoinTimestamp()`, `notifyOwnerLeaving()` did not clamp `updatedAt` past remote timestamps or serialize with `syncMonitor`.
- **Resolution:** Updated `SharedProjectRecovery.notifyOwnerLeaving` to clamp `deleteStamp` past remote/local `updatedAt`, return `boolean` notification status, and coordinate `leaveOrUnshareSharedProject` / `notifyOwnerLeavingSharedProject` under `DriveSyncEngine` `syncMonitor`.

### BUG-CORE-47 — Post-recovery personal follow-up sync skipped on coalesced retries, stale `sharedProjectIds` in recurrence, and random UUIDs on two-device recovery

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** Medium
- **Area:** Core / Sync
- **Found In:** `v0.1.9`
- **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/DriveSyncEngine.java:184-196, 208-215`, `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedProjectRecovery.java:101-131`
- **Expected:** Follow-up personal sync always runs after private-copy conversion (even during coalesced retries), `runRecurrenceAndUpload()` excludes converted projects or waits for personal sync, and two collaborator devices recovering offline produce deterministic IDs without duplicating items.
- **Actual:** `markSyncPendingIfConverted()` skips follow-up when `coalescedRetry` is true; `sharedProjectIds` is captured before `syncAllSharedProjects()`; and `copySharedProjectToPrivate()` generates `UUID.randomUUID()` IDs for copied entities.
- **Root Cause / Notes:** Follow-up sync flag and `sharedProjectIds` snapshot were not updated after mid-pass conversion, and recovery did not use deterministic UUIDs.
- **Decision:** Use deterministic UUIDs (e.g., `UUID.nameUUIDFromBytes("private-copy:" + sharedProjectId + ":" + oldId)`) in `SharedProjectRecovery.copySharedProjectToPrivate()` so two personal devices recovering offline merge cleanly without duplicating items.
- **Resolution:** Used deterministic UUIDs (`private-copy:<sharedProjectId>:<kind>:<oldId>`) with `upsertById` de-duplication, set `conversionFollowUpUsed` in `DriveSyncEngine`, and skipped recurrence on conversion follow-up passes.

### BUG-DESK-33 — `DesktopOAuthTokenProvider.connectInteractive()` fails to re-authenticate revoked or 7-day-expired refresh tokens

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** High
- **Area:** Desktop UI
- **Found In:** `v0.1.9`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/sync/DesktopOAuthTokenProvider.java:173-204`
- **Expected:** Clicking **Reconnect Google Drive** clears any cached revoked/expired credential for `USER_KEY` and launches the browser OAuth consent flow.
- **Actual:** `connectInteractive()` calls `AuthorizationCodeInstalledApp.authorize(USER_KEY)` without deleting the cached `USER_KEY` credential first, so `authorize()` returns the stale cached credential immediately without opening the browser, causing an endless `AUTH_REQUIRED` loop.
- **Root Cause / Notes:** `AuthorizationCodeInstalledApp` only launches the browser when `StoredCredential` has no refresh token for `USER_KEY`.
- **Resolution:** Cleared `USER_KEY`, `LEGACY_USER_KEY`, and `invalidatedToken` in `DesktopOAuthTokenProvider.connectInteractive` before `authorize(USER_KEY)`.

### BUG-DESK-34 — `SettingsDialog.applyLiveStatus()` ignores `needsReauthentication()` and `connectDrive()` overwrites `lastBannerState` to `LOCAL_ONLY` on failed/cancelled reconnect

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** High
- **Area:** Desktop UI
- **Found In:** `v0.1.9`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/SettingsDialog.java:99-109`, `desktop-app/src/main/java/com/gavel/checklist/desktop/sync/DesktopSyncController.java:114-118, 192-212`
- **Expected:** Live `AUTH_REQUIRED` updates enable `"Reconnect Google Drive"` in `SettingsDialog`, and cancelling/failing a reconnect when sync is already enabled preserves `AUTH_REQUIRED` rather than reverting `lastBannerState` to `LOCAL_ONLY`.
- **Actual:** `SettingsDialog.applyLiveStatus()` leaves `connectBtn` disabled whenever `isSyncEnabled()` is true, and `DesktopSyncController.connectDrive()` calls `notifyStatus(LOCAL_ONLY, "Local-only")` on error even when `isSyncEnabled()` is true.
- **Root Cause / Notes:** `applyLiveStatus()` was not updated alongside `refreshState()`, and `connectDrive()` assumed initial setup failure rather than reconnect failure.
- **Resolution:** Updated `SettingsDialog.applyLiveStatus` for `needsReauthentication()` and preserved `AUTH_REQUIRED` in `DesktopSyncController.connectDrive` when sync is already enabled.

### BUG-DESK-35 — `ProjectsDialog.leaveSelected()` executes blocking Google Drive HTTPS calls synchronously on the Swing EDT

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** High
- **Area:** Desktop UI
- **Found In:** `v0.1.9`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/ProjectsDialog.java:328-337`, `desktop-app/src/main/java/com/gavel/checklist/desktop/sync/DesktopSyncController.java:122-127`
- **Expected:** Leaving a shared project runs `notifyOwnerLeavingSharedProject` on a background `SwingWorker` (like `shareProject`/`joinSharedProject`) so the Desktop UI never freezes.
- **Actual:** `ProjectsDialog.leaveSelected()` calls `syncController.leaveSharedProject(projectId)` directly on the Swing EDT, performing up to 3 blocking OkHttp requests synchronously.
- **Root Cause / Notes:** `leaveSelected()` was wired synchronously instead of using `runBackground()`.
- **Resolution:** Implemented Option A 3-button Unshare/Leave prompt in `ProjectsDialog` and executed `DesktopSyncController.leaveSharedProject` asynchronously off the Swing EDT.

### BUG-DESK-36 — Uncaught `IllegalArgumentException` leaks to Swing EDT on Desktop task complete/delete/undo and secondary dialog deletes

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** High
- **Area:** Desktop UI
- **Found In:** `v0.1.9`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/MainFrame.java:318-350`, `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/NotesDialog.java:310-321`, `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/RecurringTasksDialog.java:340-353`, `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/TemplatesDialog.java:355-370`
- **Expected:** Completing an orphaned task or deleting/undoing an entity removed by background sync catches `IllegalArgumentException`, displays a user-friendly error, and refreshes the UI.
- **Actual:** `MainFrame` (`completeTaskDirect`, `deleteSelectedTask`, `performUndo`) and `NotesDialog`/`RecurringTasksDialog`/`TemplatesDialog` delete handlers only catch `IOException` (plus `IllegalStateException` on undo), letting `IllegalArgumentException` escape uncaught onto the Swing EDT.
- **Root Cause / Notes:** Missing `IllegalArgumentException` catch parity with Android (`BUG-AND-31`).
- **Resolution:** Caught `IllegalArgumentException | IOException` across `MainFrame` task mutations and `NotesDialog`/`RecurringTasksDialog`/`TemplatesDialog` delete handlers.

### BUG-DESK-37 — Desktop `RecurringTasksDialog` does not share or persist collapsed Category state with `MainFrame`

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** Medium
- **Area:** Desktop UI
- **Found In:** `v0.1.9`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/RecurringTasksDialog.java:62, 267-274`, `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/MainFrameChrome.java:203-207`
- **Expected:** Desktop `RecurringTasksDialog` reads and persists collapsed category IDs via `DesktopSettings` shared with `MainFrame`.
- **Actual:** `RecurringTasksDialog` uses a dialog-local ephemeral `Set<String> collapsedCategoryIds = new HashSet<>()` that resets whenever the dialog closes.
- **Root Cause / Notes:** `MainFrameChrome` did not pass `DesktopSettings` / persistence callback into `RecurringTasksDialog`.
- **Decision:** Confirmed: Desktop `RecurringTasksDialog` must share persisted `collapsedCategoryIds` with `MainFrame` via `DesktopSettings`, matching Android `RecurringTasksActivity`.
- **Resolution:** Shared persisted `DesktopSettings.collapsedCategoryIds()` between `MainFrame` and `RecurringTasksDialog`.

### BUG-DESK-38 — `RecurringSectionPanel` title clicks swallowed by `ToolTipManager`, long titles compress columns, and filter changes leave hidden schedules selected

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** Medium
- **Area:** Desktop UI
- **Found In:** `v0.1.9`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/RecurringSectionPanel.java:187-240`, `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/RecurringTasksDialog.java:210-225`
- **Expected:** Clicking anywhere on a recurring schedule row (including its title) selects it, long titles ellipsize without compressing `NEXT RUN`/`FREQUENCY` columns, and filtering out a selected schedule clears `selectedScheduleId`.
- **Actual:** `titleLabel.setToolTipText(...)` causes `ToolTipManager` to swallow clicks when the mouse listener is only on `row` (not attached recursively via `TaskRowSupport.attachRowMouseListener`), missing `minimumSize(0, ROW_HEIGHT)` shrinks fixed columns on long titles, and `refreshList()` does not clear `selectedScheduleId` when filtered out.
- **Root Cause / Notes:** `RecurringSectionPanel` omitted recursive mouse listeners, `minimumSize(0, ROW_HEIGHT)`, and selection pruning on filter.
- **Resolution:** Attached recursive mouse listeners via `TaskRowSupport.attachRowMouseListener`, added `minimumSize(0, ...)` on `RecurringSectionPanel` title/column labels, and cleared hidden selection on filter.

### BUG-AND-58 — Activity transition `onStop()` clobbers live `SyncStatusListener`/`secondaryListener` and double-dispatches callbacks

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.9`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/sync/AndroidSyncController.java:93-102, 326`, `android-app/src/main/java/com/gavel/checklist/android/sync/AndroidSyncSupport.java:43-64`, `android-app/src/main/java/com/gavel/checklist/android/ui/screens/BaseScreenActivity.java:71-87`, `ProjectsActivity.java:39-55`, `SettingsActivity.java:69-92`, `MainActivity.java:108-126`
- **Expected:** Returning from `ProjectsActivity`/`SettingsActivity` to `MainActivity` or navigating between two secondary screens (`TemplatesActivity <-> TemplateDetailActivity`, `HelpAboutActivity <-> TextViewerActivity`) keeps the active screen's sync listener registered without double-dispatching.
- **Actual:** Because `B.onStart()` runs before `A.onStop()`, unconditional `setListener(null)` / `setSecondaryListener(null)` in `onStop()` wipes the newly active screen's listener, freezing `MainActivity`'s sync banner and dropping live updates; rotating `ProjectsActivity`/`SettingsActivity` registers the same instance in both slots, firing `refreshContent()` twice per event.
- **Root Cause / Notes:** Listener clear calls in `onStop()` were not identity-checked (`clearListener(this)`).
- **Resolution:** Replaced single/secondary listener slots in `AndroidSyncController` with `CopyOnWriteArraySet<SyncStatusListener>` (`addListener`/`removeListener`) and removed duplicate overrides.

### BUG-AND-59 — Uncaught `IllegalArgumentException` crash on Delete inside `v0.1.9` Notes and Recurring Tasks edit dialogs

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.9`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/NotesDialog.java:354-364`, `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/RecurringDialogSupport.java:53-61`
- **Expected:** Deleting a Note or Recurring Task from its edit dialog catches `IllegalArgumentException | IOException` and refreshes the UI if the item was concurrently removed by sync.
- **Actual:** Both `v0.1.9` neutral `"Delete"` handlers catch only `IOException`, crashing on `IllegalArgumentException`.
- **Root Cause / Notes:** Regression of `BUG-AND-31` in the new `BUG-AND-50` Delete handlers.
- **Resolution:** Caught `IllegalArgumentException | IOException` in `NotesDialog` and `RecurringDialogSupport` neutral Delete handlers.

### BUG-AND-60 — Owner-leave race in `AndroidSyncSupport.runLeaveShared` and missing busy-state / `isContextAlive` guards in `ProjectsDialogSupport`

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.9`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/sync/AndroidSyncSupport.java:120-141`, `AndroidSyncController.java:287-295`, `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/ProjectsDialogSupport.java:74-109`
- **Expected:** `runLeaveShared` keeps `notifyOwnerLeavingSharedProject` and `leaveSharedProject` under the same `engineLock` + `SyncSlotTracker` slot, and `ProjectsDialogSupport` guards against double-taps and destroyed Activity callbacks.
- **Actual:** `runLeaveShared` releases `engineLock` between remote tombstone upload and local `leaveSharedProject`, allowing a concurrent worker/sync to clone the owner's own project into a private copy; `confirmLeave()` also dismisses without disabling row buttons or checking `isContextAlive` on `onSuccess`.
- **Root Cause / Notes:** Remote notification and local deletion were not executed atomically under sync slot coordination.
- **Resolution:** Executed `leaveOrUnshareSharedProject` atomically under `engineLock` + `SyncSlotTracker` and added Option A 3-button prompt, double-tap guard, `isContextAlive` check, and offline notice in `ProjectsDialogSupport`.

### BUG-AND-61 — `SyncSlotTracker` non-atomic loop exit can drop coalesced follow-up syncs and `tryBeginWorker()` allows overlapping workers

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.9`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/sync/SyncSlotTracker.java:27-55`, `android-app/src/main/java/com/gavel/checklist/android/sync/AndroidSyncController.java:191-199`
- **Expected:** `shouldContinueCoalescedLoop()` clears `foregroundSyncInFlight` atomically when returning `false`, and `tryBeginWorker()` checks `workerSyncInFlight`.
- **Actual:** A sync request arriving between `shouldContinueCoalescedLoop()` returning `false` and `finishForeground()` sets `followUpSyncPending = true` which `finishForeground()` then overwrites to `false`; `tryBeginWorker()` omits `workerSyncInFlight`, allowing periodic and immediate `DriveSyncWorker` instances to overlap.
- **Root Cause / Notes:** Check-and-clear of `foregroundSyncInFlight` was split across two synchronized calls, and `tryBeginWorker()` omitted `workerSyncInFlight`.
- **Resolution:** Cleared `foregroundSyncInFlight = false` atomically inside `SyncSlotTracker.shouldContinueCoalescedLoop(false)` and checked `workerSyncInFlight` in `tryBeginWorker()`.

### BUG-AND-62 — `TemplateDetailActivity` loses saved `existing` template ID on rotation after `Apply`

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** High
- **Area:** Android UI
- **Found In:** `v0.1.9`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/screens/TemplateDetailActivity.java:43, 96-130, 207-232`
- **Expected:** Rotating `TemplateDetailActivity` after **Apply** saves a brand-new template preserves `existing.id()` so subsequent Save/Apply updates the existing template.
- **Actual:** `onSaveInstanceState()` saves `STATE_TPL_NAME` and `STATE_TPL_ITEMS_JSON` but not `existing.id()`, so after rotation `existing` reverts to `null` and subsequent Save/Apply fails with a duplicate template name error.
- **Root Cause / Notes:** `EXTRA_TEMPLATE_ID` from the launch `Intent` remained `null` after inline save during **Apply**.
- **Resolution:** Persisted `STATE_EXISTING_TEMPLATE_ID` in `TemplateDetailActivity.onSaveInstanceState` and restored `existing` across rotation.

### BUG-AND-63 — Background resume onto a secondary screen skips Drive sync, and `triggerSyncNow()` does not clear `pendingSecondaryEdits`

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.9`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/sync/AndroidSyncController.java:106-114, 179-189`, `android-app/src/main/java/com/gavel/checklist/android/ui/screens/BaseScreenActivity.java:71-78`
- **Expected:** Resuming the app from background while on a secondary screen triggers Drive sync, and manual/debounced sync clears `pendingSecondaryEdits` so returning to `MainActivity` does not run a redundant sync.
- **Actual:** `BaseScreenActivity.onStart()` passes `triggerSyncOnForeground = false`, skipping resume sync when `wasBg` is true; `triggerSyncNow()` leaves `pendingSecondaryEdits = true`.
- **Root Cause / Notes:** `onActivityStart` ignored `wasBg` when `triggerSyncOnForeground` was `false`.
- **Resolution:** Triggered `onForegroundStart(true)` on background resume in `AndroidSyncController.onActivityStart` and cleared `pendingSecondaryEdits = false` in `triggerSyncNow()`.

### BUG-AND-64 — `SettingsActivity.onStart()` unconditionally calls `reconcileIfSignedOut()`, silently disabling Drive sync on scope upgrade or expired auth

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.9`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/screens/SettingsActivity.java:69-84`, `android-app/src/main/java/com/gavel/checklist/android/sync/AndroidOAuthTokenProvider.java:97-101, 142-155`
- **Expected:** Opening `SettingsActivity` with an expired token or `v0.1.6` `drive.file` token preserves `syncEnabled` and lets the user reconnect instead of silently disabling sync.
- **Actual:** `SettingsActivity.onStart()` unconditionally calls `reconcileIfSignedOut()`, which disables Drive sync and clears `connectedEmail` whenever `isConfigured()` is `false`.
- **Root Cause / Notes:** `reconcileIfSignedOut()` was intended only for cancelled switch-account flows, not normal `SettingsActivity.onStart()`.
- **Resolution:** Removed unconditional `reconcileIfSignedOut()` from `SettingsActivity.onStart()`, keeping it only for cancelled switch-account flows.

### BUG-AND-65 — Rotation drops delivered `ShareProjectResult` dialog on `MainActivity` and dismisses **Apply Template** dialog

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.9`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/MainActivityDialogRouter.java:132-160, 306-322`, `ProjectsDialog.java:113-134`, `TemplatesActivity.java:25-53`, `TemplateDetailActivity.java:174-182`, `TemplatesApplySupport.java:26-66`
- **Expected:** Rotating `MainActivity` restores a delivered `ShareProjectResult` dialog without opening legacy `ProjectsDialog`, and rotating `TemplatesActivity`/`TemplateDetailActivity` restores the **Apply Template** dialog with its selected Override Project.
- **Actual:** `ProjectsDialog.restoreSubDialogFromDraft()` ignores `shareResultFolderId` and opens legacy `ProjectsDialog`; `TemplatesApplySupport` omits `templateId`/`overrideProjectId` from its draft bundle and `TemplatesActivity` never restores dialog drafts.
- **Root Cause / Notes:** Draft restoration missed standalone `ShareProjectResult` on `MainActivity` and `TemplatesApplySupport` state.
- **Resolution:** Restored `"share_result"` directly in `MainActivityDialogRouter` and persisted/restored `applyTemplateId`/`applyOverrideProjectId` in `TemplatesApplySupport`/`TemplatesActivity`/`TemplateDetailActivity`.

### BUG-AND-66 — Disabled `Undo`/`Sync Now` toolbar icons render at 100% opacity, and `CategoriesActivity` `↑`/`↓` buttons are 12dp taller than sibling buttons

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.9`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/MainActivityDialogRouter.java:222-235`, `android-app/src/main/res/layout/item_category_manage_card.xml:56-90`
- **Expected:** Disabled `Undo` and `Sync Now` toolbar icons appear dimmed (`~38%` alpha), and `↑`/`↓` buttons align vertically with sibling `Edit`/`Insert` buttons.
- **Actual:** Confirmed in `main_populated_tasks.png` and `categories_screen.png`: disabled toolbar icons render at full opacity, and `button_cat_up`/`down` have `insetTop/Bottom="0dp"` while sibling `OutlinedButton` views keep Material 3's default `6dp` insets.
- **Root Cause / Notes:** `updateToolbarMenuState()` did not dim icon alpha, and `item_category_manage_card.xml` removed insets only on the arrow buttons.
- **Resolution:** Dimmed disabled `Undo`/`Sync Now` toolbar icons (`alpha = 97`) in `MainActivityDialogRouter` and removed `insetTop/Bottom="0dp"` from `button_cat_up/down` in `item_category_manage_card.xml`.

### BUG-AND-67 — Fixed narrow columns truncate 6 of 10 Recurring Frequency pills (`84dp`) and risk clipping `w520dp` Due Dates (`74dp`)

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.9`
- **Location:** `android-app/src/main/res/layout/item_recurring_header.xml:94-101`, `item_recurring_row.xml:33-49`, `values/dimens.xml:5`, `layout-w520dp/item_task_row.xml:32-44`
- **Expected:** All 10 `UiFormatters.FREQUENCY_LABELS` strings fit cleanly in Recurring rows, and `w520dp` Due Date pills have headroom for larger system font scales.
- **Actual:** `84dp` container (`70dp` inner width) truncates 6 frequency labels (`"Weekdays (Mon-Fri)"`, `"Bi-monthly (2m)"`, `"Quarterly (3m)"`, `"Semi-annual (6m)"`, `"Annual (Yearly)"`, `"Every N days"`), and `col_due_width = 74dp` leaves only ~4dp headroom for `"12/30/2026"` with `6dp` horizontal padding.
- **Root Cause / Notes:** Fixed pixel/dp column widths sized too tightly for longest labels and font scaling.
- **Resolution:** Added concise `UiFormatters.frequencyPillLabel`, widened Recurring Frequency column/container to `96dp`, and set `values-w520dp/dimens.xml` `col_due_width` to `88dp`.

### BUG-AND-68 — Android UI/accessibility polish from mockups (Dark Mode button contrast, button wrapping, touch targets, margins, and Quick Help parity)

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** Low
- **Area:** Android UI
- **Found In:** `v0.1.9`
- **Location:** `android-app/src/main/res/values-night/themes.xml:5`, `values-night/colors.xml:6`, `item_template_card.xml:53-84`, `item_template_item_row.xml:39-60`, `activity_main.xml:72-110`, `activity_list_screen.xml:59-80`, `item_category_header.xml:47`, `item_recurring_header.xml:47`, `item_category_manage_card.xml:23`, `item_project_card.xml:23`, `item_template_card.xml:24`, `strings.xml`
- **Expected:** Dark Mode `OutlinedButton`/dialog text meets WCAG AA (`4.5:1`), `item_template_card.xml` buttons wrap cleanly, touch targets meet `48dp`, title `TextView`s keep `layout_marginEnd="8dp"` before pills, `item_template_item_row.xml` `↑`/`↓` buttons use `cornerRadius="8dp"`, and Quick Help notes owner-leave private-copy recovery.
- **Actual:** Dark Mode `colorPrimary = @color/accent` yields `3.55:1` text contrast on `#26292E` instead of `@color/accent_text` (`5.76:1`); `item_template_card.xml` uses a non-wrapping `LinearLayout`; filter spinners/checkbox are `40dp`/`44dp`; titles lack `layout_marginEnd`; `item_template_item_row.xml` renders circular `↑`/`↓` buttons; and `help_about_screen.png` splits `(/GavelChecklistData/)` across lines.
- **Root Cause / Notes:** Minor visual and accessibility polish items identified across the 16 rendered mockups.
- **Decision:** Apply `@color/accent_text` (`#60A5FA`, `5.76:1` contrast) to Dark Mode `OutlinedButton` and dialog action text while keeping filled brand buttons `@color/accent` (`#4682B4`).
- **Resolution:** Applied `@color/accent_text` (`#60A5FA`) to Dark Mode `OutlinedButton` and AlertDialog buttons, switched `item_template_card.xml` actions to `ChipGroup`, set `48dp` filter touch targets, added `8dp` title end margins, added `cornerRadius="8dp"` on template item arrows, and updated Quick Help.

### BUG-AND-69 — `TextViewerActivity` reads `Source.LICENSES` synchronously on UI thread and dead legacy popup dialog code remains in `src/main`

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** Low
- **Area:** Android UI
- **Found In:** `v0.1.9`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/screens/TextViewerActivity.java:69-77, 100-135`, `MainActivity.java:53, 72-82, 360-385`, `MainActivityDialogRouter.java:132-166`, `ui/dialogs/{Projects,Categories,Templates,CompletedLog,Settings,HelpAbout}Dialog.java`
- **Expected:** `TextViewerActivity` loads `Source.LICENSES` off the UI thread (removing dead code) and unreachable legacy popup list classes / unused `MainActivity` SAF & Sign-In launchers are cleaned up.
- **Actual:** `TextViewerActivity.loadFromSource()` reads `third_party_notices.txt` synchronously on the UI thread (making `if (source == Source.LICENSES)` inside `readSourceAsync()` unreachable), and 6 legacy popup-list dialogs plus unused `MainActivity` launchers remain in `src/main`.
- **Root Cause / Notes:** Incremental `v0.1.8`–`v0.1.9` full-screen migrations left legacy dialog classes and launchers behind.
- **Decision:** Remove the 6 unreachable legacy Android full-list popup dialog classes (and unused `MainActivity` SAF/Sign-In launchers), migrating/pruning legacy popup tests as needed.
- **Resolution:** Loaded `TextViewerActivity` `Source.LICENSES` asynchronously, removed unused `MainActivity` SAF/Sign-In launchers, extracted shared helpers into Activities, and deleted the 6 unreachable legacy popup dialog classes.

### TEST-UI-02 — `DesktopUiMockupTest` renders bare section panels instead of full window/dialog chrome; `UiMockupTest` row snippets use stale sample formatting

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** Low
- **Area:** Tests / QA
- **Found In:** `v0.1.9`
- **Location:** `desktop-app/src/test/java/com/gavel/checklist/desktop/ui/DesktopUiMockupTest.java`, `android-app/src/test/java/com/gavel/checklist/UiMockupTest.java`
- **Expected:** Desktop mockup snapshots cover full `MainFrame` / `RecurringTasksDialog` chrome (toolbar, filters, status bar) and `UiMockupTest` row/header snippets match current styling.
- **Actual:** `DesktopUiMockupTest` renders only isolated `CategorySectionPanel`/`RecurringSectionPanel` instances without window chrome, toolbar, or filter bars.
- **Root Cause / Notes:** Initial `TEST-UI-01` implementation focused on panel cards rather than full-window frames.
- **Resolution:** Added full-frame `desktop_frame_wide.png` and `desktop_frame_narrow.png` renders in `DesktopUiMockupTest` and updated `UiMockupTest` sample header/row formatting.

### BUG-DESK-39 — No immediate visual progress feedback when clicking Sync (`MainFrame` & `SettingsDialog`)

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** Medium
- **Area:** Desktop UI
- **Found In:** `v0.1.9`
- **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/MainFrame.java`, `MainFrameChrome.java`, `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/SettingsDialog.java`, `desktop-app/src/main/java/com/gavel/checklist/desktop/sync/DesktopSyncSupport.java`
- **Expected:** Clicking `Sync` / `Sync Now` immediately updates the button label to `"Syncing..."` (disabled), shows a compact indeterminate `JProgressBar` in the bottom status bar while syncing, and formats completion timestamps with seconds so rapid manual syncs visibly confirm completion.
- **Actual:** The button label stays `"Sync"`, no progress bar is shown, and `HH:mm` timestamps do not visibly change on repeat syncs within the same minute.
- **Root Cause / Notes:** `MainFrameChrome`/`SettingsDialog` only toggle button enablement without changing button text or showing an in-progress indicator, and `DesktopSyncSupport` formats sync completion timestamps without seconds.
- **Decision:** Visual progress bar/spinner + `"Syncing..."` button label + timestamp with seconds (no popup/toast notifications).
- **Resolution:** Added indeterminate `JProgressBar` in `MainFrameChrome` status bar, `"Syncing..."` button text in `MainFrame` and `SettingsDialog`, and `HH:mm:ss` completion timestamps in `DateFormats`.

### BUG-AND-70 — No immediate visual progress feedback when tapping Sync (`MainActivity` & `SettingsActivity`)

- **Status:** Verified
- **Fixed In:** `main`
- **Severity:** Medium
- **Area:** Android UI
- **Found In:** `v0.1.9`
- **Location:** `android-app/src/main/java/com/gavel/checklist/android/MainActivity.java`, `MainActivityDialogRouter.java`, `android-app/src/main/res/layout/activity_main.xml`, `android-app/src/main/java/com/gavel/checklist/android/ui/screens/SettingsActivity.java`, `android-app/src/main/java/com/gavel/checklist/android/sync/AndroidSyncSupport.java`
- **Expected:** Tapping `Sync` immediately shows a slim indeterminate `LinearProgressIndicator` (`3dp`, `SteelBlue`) below the top toolbar, swaps the toolbar Sync icon for a small spinning `ProgressBar` (`actionView`) while in flight, updates the `SettingsActivity` `Sync Now` button text to `"Syncing..."` (disabled), and formats completion timestamps with seconds so fast manual syncs visibly confirm completion.
- **Actual:** Tapping Sync gives no visible toolbar/progress feedback (compounded by `BUG-AND-58` and `BUG-AND-66`), and `HH:mm` timestamps do not visibly change on repeat syncs within the same minute.
- **Root Cause / Notes:** `MainActivity` only changes the bottom status dot/text (which can be dropped by `BUG-AND-58`) without a top progress bar or toolbar spinner, `SettingsActivity` keeps `"Sync Now"` text unchanged, and `AndroidSyncSupport` formats timestamps as `HH:mm`.
- **Decision:** Visual progress bar/spinner only (no Toast) + `"Syncing..."` Settings button label + timestamp with seconds.
- **Resolution:** Added `3dp` top `LinearProgressIndicator` (`@+id/progress_sync`), `24dp` toolbar Sync `ProgressBar` `actionView`, `"Syncing..."` button text in `SettingsActivity`, and `HH:mm:ss` timestamps in `AndroidSyncSupport`.

<!--
