<!-- Copyright (c) 2026 John J. Gavel | SPDX-License-Identifier: MIT -->

# Cascade Checklist — Open Bugs, Design Mismatches & Test Gaps Tracker

> Updated after Pass-2 comprehensive codebase review against [docs/REQUIREMENTS.md](docs/REQUIREMENTS.md) and [docs/DESIGN.md](docs/DESIGN.md) (`Build: 0.1.4+90`, `87/87` automated tests passing; Pass 1 fixed, Pass 2 items open below).
> Legend: `[ ]` Open | `[x]` Fixed & Verified & Unit Tested

---

## 1. `:sync-core` Bugs & Edge Cases

### Critical / High
- [x] **BUG-CORE-01 — Owner shared project renamed by collaborator collision**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedProjectSync.java` (`prepareJoin`, `computeJoinTimestamp`, `syncProjectDescriptor`)
  - **Detail:** When Collaborator B has a private project with the same name, `prepareJoin` renames B's local copy (`"<Name> (Shared)"`) with `joinedAt = now > remote.updatedAt()`. `syncProjectDescriptor` then uploads `normalized` with `joinedAt` to the shared folder's `project.json`, overwriting the owner's project name.
- [x] **BUG-CORE-02 — Moving an item from shared back to private resurrects across collaborators**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedPartitionSync.java` (`syncPartition`, `mergeAndSavePartition`, `filterCrossPartitionMoves`)
  - **Detail:** Removing a task from a shared folder's `tasks.json` without a transfer marker/tombstone lets Collaborator B's `SyncMerger.mergeById(localSlice, remoteSlice)` keep B's old copy and re-upload it into the shared folder.
- [x] **BUG-CORE-03 — Mixed private/shared & multi-shared `TaskTemplate` sync gaps**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SyncCollections.java` (`templateSpec`), `SharedPartitionSync.java` (`templatesSpec`)
  - **Detail:** A template mixing private and shared items syncs shared items to `/GavelChecklistData/`, while a template spanning two different shared projects (`S1` + `S2`) is excluded from personal sync and both shared folders.
- [x] **BUG-CORE-04 — Second personal device leaks left shared items to personal Drive**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/service/CatalogAndWaterfallService.java` (`leaveSharedProject`), `DriveSyncEngine.java` (`activeSharedProjectIds`), `SharedProjectSync.java` (`syncSharedProject`)
  - **Detail:** When Device 2 pulls `Project(deleted = true)` after Device 1 called `leaveSharedProject` (or when owner remotely deletes `project.json`), `activeSharedProjectIds` skips deleted projects, causing Device 2's remaining local items for that project to be treated as private and uploaded to `/GavelChecklistData/`.

### Medium / Low
- [x] **BUG-CORE-05 — Recurrence conflict reconcilers run unlocked on stale pre-HTTP snapshots**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/PersonalSyncSupport.java` (`reconcilePrivateRecurrenceTasks`, `reconcilePrivateRecurringSchedules`)
  - **Detail:** Does not execute inside `io.runLocked(...)`, reload local lists, or run `LocalRepository.prune(...)`.
- [x] **BUG-CORE-06 — `executeSinglePass` shared-project error isolation & stale `sharedTimes` / missed shared `nextRunDate` upload**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/DriveSyncEngine.java` (`executeSinglePass`, `syncAllSharedProjects`), `PersonalSyncSupport.java` (`uploadPrivateRecurrence`)
  - **Detail:** One inaccessible shared folder (403/404) aborts `runRecurrenceAndUpload` and `saveSyncState`; `sharedTimes` snapshot can overwrite a concurrent `leaveSharedProject`; advancing a shared `RecurringTask` with `generated == 0` does not upload updated `nextRunDate` in the same pass; `uploadPrivateRecurrence` uploads personal files even when only shared schedules changed.
- [x] **BUG-CORE-07 — Coalesced `syncNow()` waiters swallow active-thread sync errors**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/DriveSyncEngine.java` (`syncNow`, `waitUntilIdle`)
  - **Detail:** If the active thread fails with `AuthException`/`SyncException`/`SchemaVersionException`, waiting callers return `SyncResult(..., 0, 0, true)` instead of surfacing the failure.
- [x] **BUG-CORE-08 — `TaskLifecycleService.undoLastCompletion` wedges `undoStack` on missing project/category**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/service/TaskLifecycleService.java` (`undoLastCompletion`)
  - **Detail:** Deleting an unreferenced previous category, finishing and deleting its project, or calling `leaveSharedProject` leaves an un-undoable receipt stuck at the top of `undoStack`.
- [x] **BUG-CORE-09 — Null/missing JSON fields leak unchecked `NullPointerException`**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/storage/JsonStore.java` (`parseListJson`, `readObject`), `DriveHttpClient.java` (`executeJson`)
  - **Detail:** Missing/null fields in malformed JSON cause NPEs inside record compact constructors or null Gson returns instead of `IOException`/`SyncException`.
- [x] **BUG-CORE-10 — `SyncMerger` private-vs-shared project dedup & category fan-in validation gaps**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SyncMerger.java` (`deduplicateProjects`, `normalizeCategoryLinks`)
  - **Detail:** `deduplicateProjects` can merge a private and shared project with identical lowercase names; `normalizeCategoryLinks` does not resolve duplicate active `nextCategoryId` fan-in targets produced offline.
- [x] **BUG-CORE-11 — `SharedProjectSync` category tombstone, duplicate-UUID, URL `#fragment`, and `prepareShare` lock gaps**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedProjectSync.java` (`prepareShare`, `parseFolderUrlToken`, `importMissingCategories`, `syncSharedCategories`)
  - **Detail:** Locally tombstoned category matching remote shared ID stays `deleted = true`; matching-name custom UUIDs can duplicate into shared `categories.json` once collaborator creates tasks; `#fragment` / `*_id=` URL edge cases; `prepareShare` loads/saves projects in separate locks across network `createFolder`.
- [x] **BUG-CORE-12 — `DriveHttpClient` duplicate filenames, folder search pagination, HTTP timeouts & null revision check**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/DriveHttpClient.java` (`findFolderByName`, `listFileEntries`, `updateJsonFileChecked`)
- [x] **BUG-CORE-13 — `RecurrenceEngine` lacks iteration cap for extreme historical `startDate`**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/service/RecurrenceEngine.java` (`appendDueInstances`)

---

## 2. `:desktop-app` Bugs & Edge Cases

### High
- [x] **BUG-DESK-01 — `DesktopSyncController.connectDrive` sets `OFFLINE` on error and flashes `SYNCED` before first sync**
  - **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/sync/DesktopSyncController.java` (`connectDrive`, `runBackground`, `BackgroundTaskWorker`)
  - **Detail:** Failed OAuth sets `OFFLINE` instead of `LOCAL_ONLY`, successful connect flashes `SYNCED` before `triggerSyncNow()` runs, and Share/Join errors collapse `AuthException`/`SchemaVersionException` into `OFFLINE`.
- [x] **BUG-DESK-02 — `DesktopSyncController.shutdown()` EDT blocking, daemon leak & post-dispose `done()` callbacks**
  - **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/sync/DesktopSyncController.java` (`shutdown`, `activeWorker`), `MainFrame.java` (`shutdownAndExit`)
  - **Detail:** Can block EDT up to 5s, releases `.lock` while background `CompletableFuture` may still write on timeout, uses a single `activeWorker` slot across concurrent workers, and lacks a `shuttingDown` guard in `done()`. Also `isSyncEnabled()` performs disk reads on the EDT.
- [x] **BUG-DESK-03 — `Enter` & `Delete` shortcuts blocked by toolbar focus; `upcomingCheck` fires task shortcuts**
  - **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/CategorySectionPanel.java` (`wireRowMouseEvents`), `TaskRowSupport.java` (`isInteractiveControlFocused`), `MainFrameChrome.java` (`registerShortcuts`)
  - **Detail:** Clicking a task row never focuses the row/list, leaving focus on toolbar buttons/combos so `Enter`/`Delete` are suppressed; `isInteractiveControlFocused()` also omits `JCheckBox`.
- [x] **BUG-DESK-04 — `CategorySectionPanel` collapse click jitter/right-click & stuck `checkBtn` hover**
  - **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/CategorySectionPanel.java` (`createHeaderPanel`, `wireRowMouseEvents`), `TaskRowSupport.java` (`attachRowMouseListener`)

### Medium / Low
- [x] **BUG-DESK-05 — `CategoriesDialog.createNewCategory()` overwrites cleared fields with old selection**
  - **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/CategoriesDialog.java` (`createNewCategory`, `insertRelative`, `refreshAll`)
- [x] **BUG-DESK-06 — `CompletedLogDialog` empty `yearCombo`, unrestricted empty export & active-only project filter**
  - **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/CompletedLogDialog.java` (`loadFilters`, `export`)
- [x] **BUG-DESK-07 — `SettingsDialog` OAuth cancel/disposal leaks & stale `Sync Now` status**
  - **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/SettingsDialog.java` (`connectDrive`, `refreshState`), `DesktopOAuthTokenProvider.java`
- [x] **BUG-DESK-08 — `NotesDialog`, `RecurringTasksDialog` & `TemplatesDialog` minor UX quirks**
  - **Location:** `NotesDialog.java` (`populateCombos` redundant reloads), `RecurringTasksDialog.java` (`clearEditor` resets interval to `1` instead of `DEFAULT_CUSTOM_DAYS = 14`), `TemplatesDialog.java` (no "New / Clear" button; direct deletes lack confirmation across management dialogs).
- [x] **BUG-DESK-09 — `Main` installs log handler before acquiring lock; `applicationDefaultJvmArgs` misses `--add-opens`**
  - **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/Main.java` (`launchGui`, `configureLinuxDesktopWmClass`), `desktop-app/build.gradle`

---

## 3. `:android-app` Bugs & Edge Cases

### High
- [x] **BUG-AND-01 — `AndroidOAuthTokenProvider` misclassifies transient `IOException` as `AuthException`**
  - **Location:** `android-app/src/main/java/com/gavel/checklist/android/sync/AndroidOAuthTokenProvider.java` (`getAccessToken`)
  - **Detail:** Network `IOException` during `GoogleAuthUtil.getToken` throws `AuthException`, flipping UI to `"Auth Required"` and causing `DriveSyncWorker` to return `Result.success()` instead of `Result.retry()`. Also missing `GoogleAuthUtil.clearToken` on HTTP 401 and null `account.getAccount()` handling.
- [x] **BUG-AND-02 — Unmanaged `AlertDialog` leaks on rotation & stopped-Activity `showError` / SAF cancel leaks**
  - **Location:** `android-app/src/main/java/com/gavel/checklist/android/MainActivity.java`, `DialogUiSupport.java`, all 9 dialog classes
  - **Detail:** Static `AlertDialog` builders leak on rotation/theme change; `MainActivity` detaches listener in `onDestroy()` instead of `onStop()`; `DialogUiSupport.showError`/`confirmDelete`/`showDatePicker` omit `isContextAlive` guards; cancelled SAF `writeExportUri(null)` fails to clear `pendingExportPayload`.
- [x] **BUG-AND-03 — `MainActivity.onStart()` triggers Drive sync on every rotation, SAF return & Reconnect Sign-In**
  - **Location:** `android-app/src/main/java/com/gavel/checklist/android/MainActivity.java` (`onStart`), `SettingsDialog.java`, `AndroidOAuthTokenProvider.java`
  - **Detail:** **"Reconnect Drive"** syncs with the old account on `onStart()` and launches `GoogleSignIn` without calling `signOut()` first.
- [x] **BUG-AND-04 — `AndroidSyncController` worker/share `syncInFlight` gap & `disableDriveSync()` banner race**
  - **Location:** `android-app/src/main/java/com/gavel/checklist/android/sync/AndroidSyncController.java` (`runBlockingSyncForWorker`, `runSharedAction`, `disableDriveSync`, `executeSingleForegroundSync`)
- [x] **BUG-AND-05 — `ChecklistSectionAdapter` midnight `DiffUtil` bug & broken bottom/side card borders**
  - **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/ChecklistSectionAdapter.java` (`TaskItem`, `DiffUtil.Callback`), `item_category_header.xml`, `item_task_row.xml`
- [x] **BUG-AND-06 — `themes.xml` M3 purple dialog surfaces & white status bar icons on white bar**
  - **Location:** `android-app/src/main/res/values/themes.xml`
  - **Detail:** `Theme.Material3.DayNight.NoActionBar` lacks M3 surface/container color overrides (dialogs show default Material purple buttons/highlights) and lacks `android:windowLightStatusBar="true"` for light mode.

### Medium / Low
- [x] **BUG-AND-07 — `TaskEditorDialog` Neutral `"Delete"` dismisses editor before confirmation**
  - **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/TaskEditorDialog.java` (`setNeutralButton`)
- [x] **BUG-AND-08 — Android `TemplatesDialog` missing `"Cancel"`, missing item reorder & uncaught `IllegalArgumentException` in Apply**
  - **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/TemplatesDialog.java` (`showTemplateEditor`, `showApplyDialog`)
- [x] **BUG-AND-09 — Android `ProjectsDialog` async dismiss-before-error, unguarded `Join Shared` & copy-retrigger**
  - **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/ProjectsDialog.java` (`showSharePrompt`, `showJoinPrompt`, `showShareResult`, `confirmDelete`, `confirmLeave`, `wrapInScroll`)
- [x] **BUG-AND-10 — Android `CompletedLogDialog` unscrolled `ListView`, empty export, triple load & active-only projects**
  - **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/CompletedLogDialog.java`
- [x] **BUG-AND-11 — Android `CategoriesDialog` signed sort-order keypad, reopen on error & missing `wrapInScroll` (`CategoriesDialog`/`NotesDialog`)**
  - **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/CategoriesDialog.java`, `NotesDialog.java`

---

## 4. Design Mismatches (`DESIGN.md` vs Codebase)

- [x] **DESIGN-01 — Light canvas color mismatch (`#F5F7FA` vs `#EBF0F5`)**
  - **Locations:** `docs/DESIGN.md` (`§6.0`), `ThemeManager.java:33`, `android-app/src/main/res/values/colors.xml`
- [x] **DESIGN-02 — Upload-only-if-changed & per-file `SchemaVersionException` isolation not implemented**
  - **Locations:** `docs/DESIGN.md` (`§5.3`), `PersonalSyncSupport.java`, `SharedProjectSync.java`, `DriveSyncEngine.java`
- [x] **DESIGN-03 — `DESIGN.md §3.3`/`§3.4` signatures vs codebase (`undoCompletion(receipt)` / editable `nextRunDate`)**
  - **Locations:** `docs/DESIGN.md` (`§3.3`, `§3.4`), `ChecklistService.java`, `RecurringTaskInput.java`
- [x] **DESIGN-04 — Dialog & Help parity differences**
  - **Detail:** Desktop `HelpAboutDialog` has no external "Open Log File" button and non-Task Desktop dialogs lack `setDefaultButton`; Android `SettingsDialog` lacks `Sync Now` & folder/time details; Android `HelpAboutDialog` omits JUnit 4/Robolectric/ArchUnit notices; `LogExporter.toMarkdown`/`exportMarkdown` is unused by both UIs.
- [x] **DESIGN-05 — Repository layout & CI/CD details (`DESIGN.md §1.3`, `§7.2`, `§7.3`)**
  - **Detail:** `snap/snapcraft.yaml` not yet created; `§1.3` omits several helper/config files (`PersonalSyncSupport`, `TRACEABILITY_MATRIX.md`, `suppressions.xml`, `dimens.xml`, `xml/*`); Checkstyle/PMD/SpotBugs skip `:android-app`; `release.yml` Windows job skips `:desktop-app:test`; MSI filename includes a space (`Cascade Checklist-<ver>.msi`).

---

## 5. Automated Test Coverage Gaps

- [x] **TEST-CORE-01 — `DriveHttpClient` & `DriveIoSupport`:** `nextPageToken` pagination, query escaping, `404`/`403`/`500`/blank-token errors, `RemoteConflictException` exhaustion (`MAX_UPLOAD_ATTEMPTS`), and missing/null JSON fields.
- [x] **TEST-CORE-02 — `SharedProjectSync` & `SharedPartitionSync`:** Syncing shared `RecurringTask`/`TaskTemplate`/`Note`, conflict retry on non-Task shared partitions, URL `#fragment`/`?id=`/`invalid` cases, collaborator collision not renaming owner `project.json`, remote `project.deleted = true`, and multi-shared/mixed templates.
- [x] **TEST-CORE-03 — `WaterfallValidator`, `ChecklistService`, `RecurrenceEngine`, `LogExporter`, `SyncMerger`:** `moveCategoryEarlier`/`moveCategoryLater`/`insertCategoryBefore`/`detachCategory`, filtered `listTasksFiltered`/`listNotesFiltered`, `undoLastCompletion` with deleted category/project, `DAILY`/`BIWEEKLY`/`QUARTERLY`/leap-year `2024->2028` recurrence, `SyncMerger` category dedup & fan-in tie-breakers, and `LogExporter` file export edge cases.
- [x] **TEST-DESK-01 — `DesktopSyncController`, `DesktopOAuthTokenProvider`, `AppPaths`, `ThemeManager` & UI tests:** Single-flight `followUpSyncPending` coalescing, `connectDrive`, `shareProject`, `joinSharedProject`, `midnightTimer`, env-var OAuth fallback, `AppPaths` Linux/Windows resolution, `ResponsiveHeader` `< 860px` collapse, `CategorySectionPanel` click/hover/shortcut focus, and Swing dialog workflows.
- [x] **TEST-AND-01 — `DriveSyncWorker`, `AndroidOAuthTokenProvider`, `AndroidSyncController` & Robolectric UI flows:** `DriveSyncWorker.doWork()` (`retry` vs `success`), `AndroidOAuthTokenProvider` `IOException` vs `GoogleAuthException`, `AndroidSyncController` banner states & midnight rollover, `ChecklistSectionAdapter` due badges/collapse/row clicks, Activity rotation lifecycle, SAF cancel/error paths, and full CRUD workflows in all 9 Android dialogs.

---

## 6. Pass-2 Audit — Newly Discovered `:sync-core` Bugs & Edge Cases

### Critical / High
- [x] **BUG-CORE-14 — Multi-step Undo broken (`undoLastCompletion()` never pops `CompletionReceipt` on success)**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/service/TaskLifecycleService.java:169-212` (`undoLastCompletion`)
  - **Detail:** Line 175 reads `receipt = undoStack.peek();` and returns `restored` without removing `receipt` from `undoStack` on success (removal only runs in `catch`). Completing 2+ tasks and undoing multiple times repeatedly re-applies only the top receipt and `undoStackSize()` never decreases. Violates `REQUIREMENTS.md §2.3` and `DESIGN.md §3.3`.
- [x] **BUG-CORE-15 — Shared collaborator items created in a name-matched category upload orphaned `categoryId`s**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedCategorySync.java:41-96`, `SharedPartitionSync.java:72-189`
  - **Detail:** Collaborator B (`cB`, matching Owner A's `cA` by name) strips `cB` via `filterDuplicateRemoteNames` so Drive keeps `cA`, while `SharedPartitionSync` only remaps `cA -> cB` on download and never reverse-remaps `cB -> cA` on upload. Items created in `cB` upload with orphaned `cB`, causing `completeTask` failures and missing category groupings on Owner A.
- [x] **BUG-CORE-16 — `SharedProjectSync.syncProjectDescriptor()` overwrites concurrent `leaveSharedProject` and ping-pongs `updatedAt`**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedProjectSync.java:197-260` (`syncProjectDescriptor`, `canonicalizeDescriptorName`)
  - **Detail:** Unconditionally upserts pre-HTTP `localProject` inside `io.runLocked`, reviving a project if `leaveSharedProject` ran mid-sync. Additionally, `canonicalizeDescriptorName` overwrites `localProject.updatedAt` with remote `T0 < T_join`, causing personal `syncProjects` and shared `syncProjectDescriptor` to ping-pong `updatedAt` every sync after a collision rename.
- [x] **BUG-CORE-17 — Sharing/joining `SeedData.GENERAL_PROJECT_ID` converts collaborator's private `General` project and leaks private data**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedProjectSync.java:41-115` (`prepareShare`, `prepareJoin`), `SeedData.java:17`
  - **Detail:** Because `GENERAL_PROJECT_ID` is identical across all installs, joining a shared `General` project replaces User B's local private `General` descriptor with `sharedFolderId` and uploads User B's private tasks/notes/templates/logs to User A's shared folder (`REQUIREMENTS.md §3.1`).
- [x] **BUG-CORE-18 — Post-sync recurrence overwrites remote `SchemaVersionException` `tasks.json` / `recurring-tasks.json`**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/DriveSyncEngine.java:163-176`, `PersonalSyncSupport.java:65-85`, `DriveIoSupport.java:69-98`
  - **Detail:** When `tasks.json` or `recurring-tasks.json` throws `SchemaVersionException` during `syncPersonalEntities`, `runRecurrenceAndUpload` still executes and overwrites the newer-schema file on Drive with `schemaVersion = 2` data if a private recurring task is due (`DESIGN.md §5.3`).

### Medium / Low
- [x] **BUG-CORE-19 — `syncProjects()` & `syncCategories()` conflict retries lose concurrent local catalog edits**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/DriveSyncEngine.java:312-347, 353-388` (`reconcileProjectsOnConflict`, `reconcileCategoriesOnConflict`)
  - **Detail:** Passes stale `resultRef.get().items()` instead of reloading from `repository` inside `io.runLocked`.
- [x] **BUG-CORE-20 — `PersonalSyncSupport.runRecurrenceAndUpload()` skips uploading updated `nextRunDate` when `generatedCount == 0`**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/PersonalSyncSupport.java:65-119` (`runRecurrenceAndUpload`)
- [x] **BUG-CORE-21 — `SharedCategorySync.reconcileCategories()` can create duplicate active category names when reviving a deleted ID**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedCategorySync.java:134-144` (`importMissingCategories`)
- [x] **BUG-CORE-22 — `JsonStore` propagates unchecked `DateTimeParseException` on malformed date/timestamp strings**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/storage/JsonStore.java:88-103, 171-179` (`isJsonPayloadFailure`), `GsonFactory.java:32-40`
- [x] **BUG-CORE-23 — `DriveHttpClient.isFolderAlive()` omits `tokenProvider.invalidateAccessToken` on HTTP 401**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/DriveHttpClient.java:250-277` (`isFolderAlive`)
- [x] **BUG-CORE-24 — `ChecklistService.leaveSharedProject()` discards undo receipts before checking `isShared()`**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/service/ChecklistService.java:67-75`
- [x] **BUG-CORE-25 — `DriveSyncEngine.executeSinglePass()` advances `lastSyncAt` even when `personalOutcome.firstFailure()` failed**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/DriveSyncEngine.java:174-176`

---

## 7. Pass-2 Audit — Newly Discovered `:desktop-app` & Packaging Bugs

### High
- [x] **BUG-DESK-10 — Race between `disconnectDrive()` and in-flight `SyncWorker` corrupts `cachedSyncEnabled` and banner**
  - **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/sync/DesktopSyncController.java:57, 118-130, 253-264, 351-367`, `DesktopSyncWorkers.java:75-113`
  - **Detail:** An in-flight `SyncWorker` completing after `disconnectDrive()` sets `cachedSyncEnabled = true` (even with `syncEnabled = false` on disk and tokens deleted) and overwrites `"Local-only"`, while an error overwrites `"Local-only"` with `AUTH_REQUIRED`/`OFFLINE`.
- [x] **BUG-DESK-11 — Desktop `SettingsDialog` leaks `SyncStatusListener` & pending OAuth socket on title-bar `X` close**
  - **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/SettingsDialog.java:58-88`
  - **Detail:** Uses default `HIDE_ON_CLOSE` and only handles `windowClosed` (never `windowClosing`), so clicking `X` skips `removeStatusListener` and `cancelPendingConnect()`.
- [x] **BUG-DESK-12 — `snap/snapcraft.yaml` has broken Java path, dumps extraneous `dist/` files, and lacks desktop entry**
  - **Location:** `snap/snapcraft.yaml:10, 17, 28-35`
  - **Detail:** `usr/bin/java` does not exist in staged `openjdk-21-jre` without alternatives setup, `source: dist/` dumps `.deb`/`.apk` into the snap, no `desktop:` entry/icon is wired, and description advertises unsupported Markdown UI export.

### Medium / Low
- [x] **BUG-DESK-13 — `DesktopSyncController.shutdown()` touches Swing timers/`midnightTimer` off-EDT & leaves non-daemon exit thread**
  - **Location:** `DesktopSyncController.java:53, 267-296`, `DesktopSyncSupport.java:213-244`, `TaskRowSupport.java:280-292`
  - **Detail:** `shutdownWindowAsync()` stops timers off-EDT; `midnightTimer` is non-volatile; `flushBoundedSyncOnExit` spawns a non-daemon `"checklist-exit-sync"` thread that can keep the JVM alive after window disposal if network I/O stalls past `2.5s`.
- [x] **BUG-DESK-14 — Desktop `ProjectsDialog` `Leave Shared` button misses `revalidate()` & async callbacks corrupt button enablement**
  - **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/ProjectsDialog.java:125-138, 210-230, 266-285`
- [x] **BUG-DESK-15 — Windows `jpackage` installers omit `--win-upgrade-uuid`**
  - **Location:** `desktop-app/build.gradle:148-174` (`registerWindowsInstaller`)
  - **Detail:** Random UpgradeCode per build breaks in-place MSI/EXE upgrades.
- [x] **BUG-DESK-16 — `DesktopOAuthTokenProvider` overlapping connect/cancel, no-browser fallback & token dir unsynchronized**
  - **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/sync/DesktopOAuthTokenProvider.java:79-164`
- [x] **BUG-DESK-17 — `MainFrame.toggleCategoryCollapse()` unnecessarily rebuilds filter combos and loses scroll position**
  - **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/MainFrame.java:207-219, 251-258`
- [x] **BUG-DESK-18 — Silent no-ops and editor reset quirks in Desktop `CategoriesDialog`, `RecurringTasksDialog` & `TemplatesDialog`**
  - **Location:** `CategoriesDialog.java:46-47, 187-227`, `RecurringTasksDialog.java:185-192`, `TemplatesDialog.java:334-364`

---

## 8. Pass-2 Audit — Newly Discovered `:android-app` Bugs

### High
- [x] **BUG-AND-12 — `AndroidSyncController.runSharedAction()` can permanently deadlock `syncInFlight = true`**
  - **Location:** `android-app/src/main/java/com/gavel/checklist/android/sync/AndroidSyncController.java:176-184, 336-364`
  - **Detail:** If `triggerSyncNow()` sets `followUpSyncPending = true` while `runSharedAction` holds `syncInFlight == true`, `runSharedAction`'s `finally` executes `syncInFlight = followUpSyncPending` without clearing `followUpSyncPending` or scheduling `runCoalescedSyncLoop`, permanently locking `syncInFlight = true` and disabling sync actions.
- [x] **BUG-AND-13 — `AndroidSyncController.runBlockingSyncForWorker()` races `syncInFlight` and drops `followUpSyncPending`**
  - **Location:** `android-app/src/main/java/com/gavel/checklist/android/sync/AndroidSyncController.java:176-197, 231-236, 384-420`
  - **Detail:** `runBlockingSyncForWorker()` sets `syncInFlight = true` without checking existing work and its `finally { finishSyncSlot(); }` unconditionally resets both `syncInFlight` and `followUpSyncPending` to `false`.

### Medium / Low
- [x] **BUG-AND-14 — `MainActivity` Reconnect sign-in clears account before cancel check, alerts on `12501`, and can leak `suppressStartSyncOnce`**
  - **Location:** `android-app/src/main/java/com/gavel/checklist/android/MainActivity.java:86-89, 124-130, 466-491`
- [x] **BUG-AND-15 — Orphaned tasks (deleted category) counted in `MainActivity` summary while dropped by `ChecklistSectionAdapter`**
  - **Location:** `UiFormatters.java:90-101`, `ChecklistSectionAdapter.java:76-94`, `MainActivity.java:306-318`
- [x] **BUG-AND-16 — Android dialogs dismiss and lose unsaved edits / in-progress async share/join state on rotation**
  - **Location:** `MainActivity.java:146`, `DialogUiSupport.java:61-73`, all 9 Android dialog classes
- [x] **BUG-AND-17 — Narrow portrait screens clip horizontal button rows in Android `SettingsDialog` & `DialogUiSupport.buildDateRow`**
  - **Location:** `SettingsDialog.java:42-52`, `DialogUiSupport.java:159-190`
- [x] **BUG-AND-18 — `AndroidOAuthTokenProvider.isConfigured()` bypasses injected `accountLookup`**
  - **Location:** `AndroidOAuthTokenProvider.java:90-94`
- [x] **BUG-AND-19 — `DialogUiSupport.TRACKED_DIALOGS` retains dismissed dialog refs until `onDestroy()` & skips `ContextWrapper` unwrap**
  - **Location:** `DialogUiSupport.java:38-59, 111-116`
- [x] **BUG-AND-20 — `item_category_header.xml` left accent bar overlaps 1dp card border & protrudes at `12dp` rounded corners**
  - **Location:** `android-app/src/main/res/layout/item_category_header.xml:12-24`
- [x] **BUG-AND-21 — Sub-dialogs across Android list managers bypass parent `reopenList` on system Back / outside tap**
  - **Location:** `NotesDialog`, `TemplatesDialog`, `ProjectsDialog`, `CategoriesDialog`, `RecurringTasksDialog`, `HelpAboutDialog`
- [x] **BUG-AND-22 — `CompletedLogDialog` embeds `ListView` inside non-nested-scrolling `ScrollView`**
  - **Location:** `CompletedLogDialog.java:72-86`, `DialogUiSupport.java:86-90`

---

## 9. Pass-2 Audit — Docs & Minor Design Drift

- [x] **DESIGN-06 — Stale version strings, test counts & missing file/button entries in docs & `snapcraft.yaml`**
  - **Locations:** `docs/REQUIREMENTS.md:5` (`v0.1.3 Active`), `docs/DESIGN.md:64` (omits `cascade-checklist.desktop`), `docs/TEST_PLAN.md:19, 63`, `docs/TRACEABILITY_MATRIX.md:15, 17` (`48 total` -> `87`), `docs/TODO.md:27, 45, 51`, `LogExporter.java:55-71` (`toMarkdown` emits UTC vs CSV local time).

---

## 10. Pass-2 Audit — Newly Identified Automated Test Gaps

- [x] **TEST-CORE-04 — Uncovered `sync-core` paths:** Consecutive multi-step `undoLastCompletion()`, collaborator items uploaded under name-matched categories & completed on owner, sharing `SeedData.GENERAL_PROJECT_ID`, `SchemaVersionException` on `tasks.json`/`recurring-tasks.json` with due recurrence, concurrent `createProject`/`renameProject`/`leaveSharedProject` during `syncNow()`, corrupt ISO date strings in `JsonStore`, DST/year-boundary recurrence & undo, waterfall boundary/cycle errors, and 90-day tombstone pruning.
- [x] **TEST-DESK-02 — Uncovered `desktop-app` paths:** `disconnectDrive()` vs `SyncWorker.done()` race, `shutdown()` flushing debounced edits & worker timeout, `periodicTimer`, `SettingsDialog` `windowClosing` cleanup, `MainFrame` shortcuts/live re-theming, `ProjectsDialog` async sharing/button visibility, due-date pill rendering in `CategorySectionPanel`, `DesktopOAuthTokenProvider` refresh flow, and Desktop dialog CRUD workflows.
- [x] **TEST-AND-02 — Uncovered `android-app` paths:** `AndroidSyncController` `followUpSyncPending` during `runSharedAction`/`runBlockingSyncForWorker`, `DriveSyncWorker.doWork()`, `AndroidOAuthTokenProvider.isConfigured()`/`disconnect()`/`recordConnectedAccount()`/blank token, `MainActivity` `spinner_category_filter` / `suppressStartSyncOnce` / `SIGN_IN_CANCELLED` / `writeExportUri` with real `Uri` / `onSyncStatusChanged`, `ChecklistSectionAdapter` orphaned tasks & urgency badges, and remaining CRUD paths across all 9 Android dialogs.

---

## 11. Pass-3 Audit — Newly Discovered `:sync-core` Bugs & Edge Cases

### High
- [x] **BUG-CORE-26 — `JsonStore` writes `.bak` backups but never recovers from `.bak` on corrupt primary JSON**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/storage/JsonStore.java:24-25, 49-58, 165-185` (`readList`, `readObject`, `writeAtomic`)
  - **Detail:** `writeAtomic()` copies the prior file to `<name>.bak`, and `docs/TODO.md` / `docs/DESIGN.md` document `.bak` recovery, yet `readList()` and `readObject()` immediately throw `IOException` on malformed/truncated primary JSON instead of attempting fallback recovery from the sibling `.bak` file (while still never masking `SchemaVersionException`).
- [x] **BUG-CORE-27 — `SyncMerger.deduplicateProjects()` allows duplicate active Project names across private vs. shared projects (or two shared projects)**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SyncMerger.java:58-89, 225-228` (`deduplicateProjects`, `projectDedupKey`)
  - **Detail:** `projectDedupKey()` uses `"S:" + sharedFolderId` for shared projects and `"P:" + name.toLowerCase()` for private ones. If Device 1 shares `"Groceries"` while Device 2 offline-creates a private `"Groceries"` (or two distinct shared folders share a name), `syncProjects()` persists both active projects with the same name, violating `REQUIREMENTS.md §2.1` unique-name rules (especially if the shared folder sync fails offline/404 before `SharedProjectSync` disambiguates it).

### Medium
- [x] **BUG-CORE-28 — `ScheduleAndNoteService.updateRecurringTask()` ignores `customIntervalDays` edits and backfills historical dates on frequency changes**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/service/ScheduleAndNoteService.java:70-89` (`updateRecurringTask`)
  - **Detail:** The `nextRunDate` preservation check compares only `startDate` and `frequency`, ignoring `customIntervalDays` edits. Conversely, changing `frequency` on an established schedule whose `startDate` is in the past resets `nextRunDate` back to `initialNextRunDate(input.startDate(), input.frequency())`, causing `generateDueTasks()` to backfill past occurrences (or fail at `MAX_CATCH_UP_OCCURRENCES = 2,000`).
- [x] **BUG-CORE-29 — `TaskLifecycleService.deleteTask()` does not clear `undoStack` receipts for the deleted task, letting Undo resurrect it**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/service/TaskLifecycleService.java:89-103, 185-205` (`deleteTask`, `applyUndo`)
  - **Detail:** Completing a task in stage 1 (advancing to stage 2) and then explicitly deleting the task (`deleteTask`, "without logging completion") leaves the stage-1 receipt on `undoStack`; pressing Undo later invokes `applyUndo()`, resurrecting the deleted task (`deleted = false`) into stage 1.
- [x] **BUG-CORE-30 — `SharedCategorySync` can upload a shared category with `nextCategoryId` pointing to a filtered-out / remapped local category ID**
  - **Location:** `sync-core/src/main/java/com/gavel/checklist/core/sync/SharedCategorySync.java:60-115, 200-220` (`syncSharedCategories`, `filterDuplicateRemoteNames`, `collectProjectCategories`)
  - **Detail:** When Collaborator B's `"Draft"` (`cDraft`, `nextCategoryId = cB`) chains into `"Review"` (`cB`, name-matched to Owner A's `cA`), `filterDuplicateRemoteNames()` omits `cB` from Drive `categories.json` while uploading `cDraft` with dangling `nextCategoryId = cB` instead of remapping `nextCategoryId` via `uploadRemap` (`cB -> cA`) or clearing unuploaded targets.

---

## 12. Pass-3 Audit — Newly Discovered `:desktop-app` & Packaging Bugs

### High
- [x] **BUG-DESK-19 — `DesktopOAuthTokenProvider` does not override `invalidateAccessToken(String)`, making HTTP 401 token invalidation a no-op**
  - **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/sync/DesktopOAuthTokenProvider.java:40-105`, `AuthTokenProvider.java:20`
  - **Detail:** `DesktopOAuthTokenProvider` inherits the default no-op `invalidateAccessToken(String)`. When Drive returns HTTP `401` on a revoked/invalidated access token with remaining local `expiresInSeconds > 60L`, `DriveTransportSupport.invalidateBearer()` has no effect and `getAccessToken()` keeps returning the rejected token without forcing `credential.refreshToken()`.
- [x] **BUG-DESK-20 — `DesktopSyncController.connectDrive()` and `completeBackgroundWorker()` lack `syncEpoch` / shutdown guards**
  - **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/sync/DesktopSyncController.java:180-209, 250-264`, `DesktopSyncWorkers.java:103-117`
  - **Detail:** If `disconnectDrive()` or `shutdown()` runs as `connectInteractive()` finishes, `connectDrive()` still writes `syncEnabled = true`, sets `cachedSyncEnabled = true`, and triggers `triggerSyncNow()`. Similarly, `completeBackgroundWorker()` for `shareProject()`/`joinSharedProject()` does not check `syncEpoch`, so a stale callback finishing after `disconnectDrive()` overwrites `"Local-only"` with `"Synced at ..."`.
- [x] **BUG-DESK-21 — `snap/snapcraft.yaml` specifies invalid `desktop: meta/gui/...` path and overly restrictive `stage:` list for `core22` `openjdk-21-jre`**
  - **Location:** `snap/snapcraft.yaml:18-45`
  - **Detail:** Snapcraft `core22` auto-stages `snap/gui/cascade-checklist.desktop` into `meta/gui/`; specifying `desktop: meta/gui/cascade-checklist.desktop` fails validation because `desktop:` resolves relative to `$CRAFT_PRIME` (where `meta/` does not exist). Additionally, explicit `stage: [jar/checklist-desktop.jar, usr/, lib/, etc/]` can drop `lib64/` or arch-specific JRE files; negative exclusions (`- -*.deb`, `- -*.apk`, `- -*.exe`, `- -*.msi`) safely filter `dist/` without dropping JRE directories.

### Medium
- [x] **BUG-DESK-22 — Desktop `MainFrame.rebuildSections()` drops orphaned tasks (deleted category) while `summaryLabel` counts them**
  - **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/MainFrame.java:217-259` (`refreshBoard`, `rebuildSections`)
  - **Detail:** `TaskFilterHelper.groupTasksByCategory()` retains tasks whose `categoryId` is missing from active `categories`, but `MainFrame.rebuildSections()` iterates only active `categories`. Orphaned tasks are counted in `summaryLabel` while invisible on the canvas (parity gap with Android `BUG-AND-15`).
- [x] **BUG-DESK-23 — Desktop `ProjectsDialog` leaves `Share...` enabled for the non-shareable `General` project**
  - **Location:** `desktop-app/src/main/java/com/gavel/checklist/desktop/ui/dialogs/ProjectsDialog.java:122-141` (`onSelectionChanged`)
  - **Detail:** `SharedProjectSync.prepareShare()` rejects `SeedData.GENERAL_PROJECT_ID` (`BUG-CORE-17`), yet Desktop `ProjectsDialog` still enables `Share...` when `"General"` is selected, prompting for an email and running a background worker only to fail with an error dialog.

---

## 13. Pass-3 Audit — Newly Discovered `:android-app` Bugs

### High
- [x] **BUG-AND-23 — `AndroidSyncController` drops live `AsyncShareJoinOutcome` delivery if Share/Join finishes *after* rotated `MainActivity.onStart()`**
  - **Location:** `android-app/src/main/java/com/gavel/checklist/android/sync/AndroidSyncController.java:336-380`, `MainActivity.java:132-135, 495-518`
  - **Detail:** When `MainActivity` rotates while `shareProject()` or `joinSharedProject()` is still in flight, the recreated `MainActivity.onStart()` checks `consumePendingShareJoinOutcome()` while it is still `null`. When the network call completes moments later, the old dialog callback exits on `!isContextAlive(oldContext)` and nothing pushes the completed outcome to the active `MainActivity` until the app is backgrounded and resumed again.
- [x] **BUG-AND-24 — Android `MainActivity.launchGoogleSignIn()` removing `signOut()` prevents switching Google accounts via `Reconnect Drive`**
  - **Location:** `android-app/src/main/java/com/gavel/checklist/android/MainActivity.java:466-491`, `SettingsDialog.java:46-48`
  - **Detail:** Removing `signInClient.signOut()` fixed cancelling sign-in (`BUG-AND-14`), but when an account is already signed in, `GoogleSignInClient.getSignInIntent()` can silently reuse the cached account without showing the account picker, preventing **Reconnect Drive** from switching Google accounts without disconnecting first.

### Medium / Low
- [x] **BUG-AND-25 — Android `CompletedLogDialog` hardcodes `320dp` `ListView` height inside a non-scrolling `LinearLayout`**
  - **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/CompletedLogDialog.java:70-86`
  - **Detail:** Removing `wrapInScroll()` (`BUG-AND-22`) left `listView` with a fixed `320dp` height; on landscape or compact phone screens, Year/Project spinners plus `320dp` exceed viewport height and clip the bottom of the list or action buttons instead of using flexible `weight = 1` sizing.
- [x] **BUG-AND-26 — Android `ProjectsDialog` still offers `"Share Project"` for the reserved `General` project**
  - **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/dialogs/ProjectsDialog.java:147-167` (`showProjectActions`)
  - **Detail:** Same UX gap as `BUG-DESK-23`: tapping `"General"` offers `"Share Project"` and opens the email prompt only to fail asynchronously because `SeedData.GENERAL_PROJECT_ID` cannot be shared.
- [x] **BUG-AND-27 — `ChecklistSectionAdapter` renders duplicate `"Uncategorized"` section cards when orphaned tasks span multiple deleted categories**
  - **Location:** `android-app/src/main/java/com/gavel/checklist/android/ui/ChecklistSectionAdapter.java:79-96` (`submitData`)
  - **Detail:** Each missing `categoryId` bucket creates its own `"Uncategorized"` `HeaderItem` instead of consolidating all orphaned tasks into a single `"Uncategorized"` section.
- [x] **BUG-AND-28 — Android rotation draft recovery omits unsaved inputs in `CategoriesDialog`, `RecurringTasksDialog`, `TemplatesDialog`, and `ProjectsDialog.showSharePrompt`**
  - **Location:** `CategoriesDialog.java:200-250`, `RecurringTasksDialog.java:155-220`, `TemplatesDialog.java:165-205, 340-395`, `ProjectsDialog.java:240-265`
  - **Detail:** Those sub-dialogs return only `kindBundle(...)` without form field values/draft items, so screen rotation drops back to the parent list and discards typed inputs.

---

## 14. Pass-3 Audit — Docs & Design Drift

- [x] **DESIGN-07 — `docs/DESIGN.md §5.4` omits `AuthTokenProvider.invalidateAccessToken(String)` & `throws SyncException`, and docs claim `.bak` recovery not yet implemented**
  - **Locations:** `docs/DESIGN.md:386-393` (`§5.4 AuthTokenProvider` interface snippet), `docs/TODO.md:30` (`.bak` recovery claim, paired with `BUG-CORE-26`).

---

## 15. Pass-3 Audit — Newly Identified Automated Test Gaps

- [x] **TEST-PASS3-01 — Uncovered Pass-3 paths:** `JsonStore` `.bak` fallback recovery (`BUG-CORE-26`); `SyncMerger.deduplicateProjects` private-vs-shared name collision (`BUG-CORE-27`); `updateRecurringTask` `customIntervalDays` edit & past-`startDate` frequency edit (`BUG-CORE-28`); `deleteTask` purging `undoStack` (`BUG-CORE-29`); `SharedCategorySync` remapping uploaded `nextCategoryId` (`BUG-CORE-30`); `DesktopOAuthTokenProvider.invalidateAccessToken` on 401 (`BUG-DESK-19`); `DesktopSyncController` `connectDrive`/`shareProject` vs `disconnectDrive` epoch guard (`BUG-DESK-20`); Desktop `MainFrame` orphan task display (`BUG-DESK-22`) & `ProjectsDialog` disabling Share on `General` (`BUG-DESK-23`); Android live delivery of `AsyncShareJoinOutcome` post-rotation (`BUG-AND-23`), `CompletedLogDialog` flexible height (`BUG-AND-25`), `ProjectsDialog` omitting Share on `General` (`BUG-AND-26`), consolidated `"Uncategorized"` orphan card (`BUG-AND-27`), and `Categories`/`Recurring`/`Templates` rotation draft recovery (`BUG-AND-28`).
