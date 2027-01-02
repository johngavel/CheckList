<!-- Copyright (c) 2026-2027 John J. Gavel | SPDX-License-Identifier: MIT -->

# Checklist — Requirements

> Status: **v0.1.9 Active (Phase 5 Acceptance)** — `sync-core`, `desktop-app`, and `android-app` implemented & verified; Phase 5 physical Android device & cross-device Drive acceptance in progress (paired with `DESIGN.md`).

## 1. Overview & Goals
- **Problem Statement:** Many tasks go through multiple stages before they are truly done, recurring tasks must happen reliably on schedule, and at the end of the year it should be easy to review everything you have worked on.
- **Purpose:** **Cascade Checklist** — a personal, cross-platform task, recurring-workflow, and short-notes application running on **Android** (`com.gavel.checklist`) and **Desktop (Linux & Windows)** (Java), with optional **Google Drive** synchronization.
- **Main Repository:** GitHub — [https://github.com/johngavel/CheckList](https://github.com/johngavel/CheckList) (`git@github.com:johngavel/CheckList.git`).
- **Goals:**
  - **Multi-stage workflow:** Model tasks across global waterfall categories so each completed step logs progress and advances automatically until final completion.
  - **Reliable repetition:** Automate scheduled recurring tasks (including catch-up for missed days and midnight rollover) and reusable task templates.
  - **Year-end visibility:** Record every completed step in a yearly log viewable by year and project, and exportable for personal use.
  - **Shared core:** Keep all domain, storage, and sync logic in a single pure-Java core (`sync-core`) shared by Desktop and Android.
  - **Offline-first & transparent sync:** Work seamlessly without an internet connection or Drive setup, and sync cleanly to a visible `/GavelChecklistData/` folder in Google Drive when connected.
- **Non-Goals (v1):**
  - Real-time sub-second multi-user collaboration, user roles, or team workspaces (asynchronous two-user sharing is supported via **Shared Project Spaces**; see §3.1).
  - Web or iOS clients.

## 2. Domain Model & Core Features

### 2.1 Projects
- Tasks are organized under **Projects** (create, rename, delete; single-line names).
- **Unique names:** Project names must be unique (case-insensitive; duplicate names are not allowed).
- **Deletion rule:** A Project cannot be deleted if any open task, active recurring task, active template item, or active note is assigned to it.
- **Default initial project:** `General` (seeded on first launch when no projects exist; `General` cannot be shared).

### 2.2 Global Categories & Waterfall Links
- **Categories** are **global** across all projects. Users can **create, edit** (rename, sort order, and next waterfall link), and **delete** Categories.
- **Unique names:** Category names must be unique (case-insensitive; single-line; duplicate names are not allowed).
- **Default initial categories:** `High Priority`, `Medium Priority`, and `Low Priority` (seeded on first launch when no categories exist).
- Each Category has a numeric **sort/priority order** (`sortOrder`, lower number = higher priority) for ordering categories in the task list.
- Each Category may optionally link to a **next Category** (`nextCategoryId`), forming a waterfall pipeline (e.g., `Design → Implement → Test`).
- **Waterfall & sort-order enforcement:** Waterfall links must be acyclic, strictly follow `sortOrder` (`category.sortOrder < nextCategory.sortOrder`), and form linear chains (no fan-in: at most one category may link to a given `nextCategoryId`).
- **Inserting, re-sorting & detaching in a waterfall:** Users can insert a new category before or after an existing category in a chain, **re-sort (move earlier/later)** categories within a waterfall chain (automatically updating `nextCategoryId` links and `sortOrder` values to keep `sortOrder` strictly increasing), and **detach** a category from a waterfall (bridging `A → C` and setting `B.nextCategoryId = null` without deleting `B` or its tasks).
- **Waterfall progression view:** Users can view the full category waterfall progression (showing linked chains such as `Design → Implement → Test` as well as standalone categories).
- **Deletion rule:** A Category cannot be deleted if any open task, active recurring task, active template item, or active note is assigned to it. Deleting an unused middle Category in a waterfall (`A → B → C`) automatically bridges its link (`A → C`).

### 2.3 Tasks & Waterfall Completion
- Every **Task** is associated with:
  - A **Project**
  - A **Category**
  - A **Title** (single-line; duplicate task titles are allowed; tasks are identified by ID)
  - An optional **Due Date** (date or none)
- **Completing a task:**
  - **Every** completion step is **recorded with a completion timestamp** (including task, project, and completed category) in a **yearly log** keyed by the current year (e.g. `2026`).
  - If the task's current Category has a `nextCategory`, the task **moves to that next Category** (remaining in the open task list).
  - If the task's current Category has **no** `nextCategory`, the task is **completely finished** and **removed from the open task list**.
- **Undo completion:**
  - The user can **undo** an accidental task completion within the current app session (up to 50 entries; the in-memory undo stack clears when the app restarts), which restores the task to its previous Category (and back into the open task list if it had finished) and removes/tombstones the corresponding entry from the yearly completed log so the undo persists across syncs.
- **Editing & deleting a task:**
  - Any task can be edited to change its **Project**, **Category** (allowing manual moves forward/backward or skipping), **Title**, and **Due Date**.
  - **Deleting a task** removes it from the open task list **without** recording it in the yearly completed log (deleting is distinct from completing).
  - **Session defaults for New Task:** Active main-screen Project and Category filters take precedence when opening **New Task**; otherwise **New Task** pre-selects the Project and Category of the last newly created task in the current session (in-memory only, falling back to defaults before the first task is created or if the remembered Project/Category is deleted). Editing, deleting, or applying a template does not alter the remembered defaults.

### 2.4 Recurring Tasks
- A **Recurring Task** template defines:
  - **Title**
  - **Project**
  - **Category**
  - **Start Date** (`LocalDate`)
  - **Frequency:** `Daily`, `Weekdays` (Mon–Fri), `Weekly`, `Bi-weekly`, `Monthly`, `Bi-monthly` (every 2 months), `Quarterly` (every 3 months), `Semi-annual` (every 6 months), `Annual` (yearly), or `Custom` (every `N` days, `N >= 1`)
- Users can create, edit, and delete Recurring Tasks (on creation or `Start Date` edit, `WEEKDAYS` on a weekend advances `nextRunDate` to the following Monday and dates exceeding `MAX_CATCH_UP_OCCURRENCES = 2,000` are rejected; editing `Frequency` or `Custom` interval without changing `Start Date` recalculates `nextRunDate` forward on or after today without historical backfill; editing title, project, or category leaves `nextRunDate` unchanged).
- **Triggering & anchor-day rule:** When a recurring task's scheduled date arrives (`nextRunDate <= today`, evaluated on app launch, after sync, and automatically at **local midnight** if the app stays running), it automatically creates a normal open **Task** (with **no due date**) in the open task list for **each** missed recurrence (capped at `MAX_CATCH_UP_OCCURRENCES = 2,000` per evaluation) and advances `nextRunDate` past today according to its frequency. Month-based schedules (`Monthly`, `Bi-monthly`, `Quarterly`, `Semi-annual`, `Annual`) **preserve the original `Start Date` anchor day**, clamping to the last day of shorter months only when needed (e.g., `Jan 31 → Feb 28/29 → Mar 31`).
- Once created, the generated task behaves like any normal task (can be edited, deleted, or completed through the waterfall).
- **Recurring Tasks View:** Both Desktop and Android display recurring schedules grouped into collapsible Category cards (sharing persisted collapsed category state with the main view) with Project and Category filters and aligned `NEXT RUN | FREQUENCY | SCHEDULE` columns.

### 2.5 Task Templates (Reusable Task Lists)
- Users can create, edit, and delete **Task Templates** (uniquely named, e.g., `Package Arrived`), and add, edit, and delete individual **template items** within a template.
- Each template contains one or more **template items**, where each item specifies:
  - **Title**
  - **Project**
  - **Category**
  - Optional **Due Date offset** (e.g., none, or `N` days from when the template is applied)
- **Applying a template:** Selecting a template and clicking **Apply** creates normal open **Tasks** in the open task list for every item in the template (repeatable as many times as needed), with an option to **override the Project** for all spawned tasks at apply-time.

### 2.6 Notes Section (Short Notes)
- Users can create, edit, and delete short **Notes** with **Content** (multi-line allowed, **maximum 500 characters**, with a live character counter in the UI).
- Each Note can be:
  - **Stand-alone** (no Project and no Category)
  - **Project-only** (associated with a **Project**, no Category)
  - **Project & Category** (associated with both a **Project** and a **Category**; selecting a Category requires selecting a Project, as Category-only notes are not supported)
- Notes are displayed sorted by **Category** (`sortOrder`, then name, with uncategorized/no-category notes sorted after categorized notes), then **Project** (no-project notes after assigned projects), then **Content** (with optional Project/Category filtering, including `None` / stand-alone).

### 2.7 Views & Sorting
- **Open Task List:** Grouped by **Category** (each Category rendered as a **collapsible section** ordered by `sortOrder`, then name), with tasks inside each section sorted by **Due Date** (dated tasks chronologically, followed by tasks with no due date), then **Project**, then **Task title**. Users can filter the open task list by **Project**, **Category** (labels paired with their dropdowns so they stay together on narrow widths), and an **Upcoming (7d)** quick toggle (which shows tasks due today/overdue, within 7 days, or with **no due date**, hiding only tasks due more than 7 days out; no text search in v1). Clicking the check circle completes/advances a task directly; on **Desktop**, clicking a task row selects and highlights it for contextual **Complete**, **Edit**, and **Delete** actions (`Enter` / double-click edits; `Delete` deletes; clicking the selected row again, clicking empty background space, or pressing `Esc` clears selection); on **Android**, tapping a row opens **Edit**, long-pressing (or the editor dialog) provides **Delete**, and overflow menu destinations (Recurring Tasks, Notes, Completed Log, Templates, Categories & Waterfall, Projects, Settings, Help / About) open as full-screen screens with Back navigation (triggering a full Drive sync on return to the main screen only if edits were made).
- **Due date visual cues:**
  - Highlight in **red** if due today or overdue (`dueDate <= today`).
  - Highlight in **yellow** if due within 7 days (`today < dueDate <= today + 7 days`).
- **Yearly Completed Log:** Viewable history of completed tasks grouped/stored by completion year, with a **year selector** and **Project filter** (`All` or specific Project), plus an option to **download/export** the log (CSV or JSON in UI; Markdown also supported in `sync-core`) to a user-chosen location on the device.
- **Help / About:** Accessible view displaying app name (`Cascade Checklist`), version + build number (`v<version>+<buildNumber>`), copyright & MIT license, GitHub repository link, a **"Get Companion App"** link pointing to where to download the other platform (Desktop → Android APK/Play Store; Android → Desktop Linux `.deb`/Snap & Windows `.exe`/`.msi` via GitHub Releases / stores), third-party open-source license notices, a quick-help summary (waterfall completion, due-date colors, keyboard shortcuts, and how to share/join/leave a Shared Project), and a **Diagnostic Log** viewer / copy / share action (`logs/checklist.log`).

## 3. Google Drive Sync Requirements
- **Optional / Manual setup & Disconnect:** Google Drive Sync is **set up manually** by the user (not required on first launch). If sync is not configured, initial and ongoing local-only usage is completely valid; existing local data syncs once Google Drive is connected later. Users may also **Disconnect** Google Drive in Settings at any time to stop syncing and clear local OAuth tokens while keeping all local tasks and history completely intact.
- **Storage location in Drive:** A **visible** dedicated folder `/GavelChecklistData/` in Google Drive so files are easy to locate and back up without colliding with existing folders.
- **Permissions scope:** Request the Google Drive `drive` scope (`https://www.googleapis.com/auth/drive`) so the app can manage its own `/GavelChecklistData/` folder as well as shared project folders created by other users, with Desktop and Android OAuth clients sharing the same Google Cloud Project. The app accesses only `/GavelChecklistData/` and explicitly joined shared project folders.
- **Sync triggers, visual feedback & closed-early handling:**
  - Automatically on **app launch / resume** (when sync is configured and Google Drive is reachable).
  - **Debounced auto-sync** after local edits (after ~5–10 seconds of inactivity).
  - **Periodic background check** every **5 minutes** while open (plus **15-minute `WorkManager`** sync on Android).
  - On-demand via a **manual Sync Now button**.
  - **Immediate visual sync feedback:** Triggering a sync immediately displays a visual progress indicator (indeterminate status-bar progress bar on Desktop; slim `3dp` top progress bar and toolbar spinner on Android), disables the Sync button with `"Syncing..."` text while in flight, and formats completion timestamps with seconds (`HH:mm:ss`) without popup Toasts.
  - **Closing before sync finishes:** Every local edit is saved atomically to disk immediately, so closing early never loses local data. On clean Desktop exit, any pending debounced sync is flushed synchronously before closing (best-effort); on Android (or if an upload is interrupted/offline on either platform), unsynced local changes reconcile automatically on the next app launch/resume or periodic background sync via timestamp merge.
- **Timezones:** Modification and completion timestamps are recorded in **UTC** for timezone-safe cross-device sync, while due dates (`today`), recurring schedules (`local midnight`), and yearly log display/year grouping automatically evaluate against each device's **local system timezone** (no manual timezone setting required).
- **Offline behavior:** If Google Drive is unavailable or offline, all data is stored locally and the app remains fully usable; local changes sync on the next successful sync.
- **Conflict resolution:** **Newer timestamp wins** (per entity: Task, Recurring Task, Template, Note, Project, Category, and Yearly Completed Log entries so Undo deletions propagate cleanly).

### 3.1 Two-User Shared Project Spaces
- **Per-project sharing boundary:** Sharing is scoped to individual **Projects** (leaving personal projects, private notes, templates, and personal logs isolated in `/GavelChecklistData/`; only templates whose items all belong to a single shared project sync into that shared folder, while mixed-project templates stay solely in personal `/GavelChecklistData/templates.json`).
- **Dedicated shared Drive folder:** A shared Project syncs through its own shared Google Drive folder (`sharedFolderId`) rather than `/GavelChecklistData/`, allowing two separate Google accounts to collaborate without exposing private data.
- **Permissions & joining:** The owner creates and shares the project's Drive folder (optionally granting writer permission by email) and provides a share link/folder ID; the collaborator joins via **Projects → Join Shared Project** by pasting the shared folder link or ID (`drive` scope + `supportsAllDrives=true` allow cross-account folder access).
- **Category & waterfall portability:** Shared project folders carry the categories referenced by their tasks; joining or syncing aligns default categories by deterministic `SeedData` ID, matches existing categories by case-insensitive name, and imports any missing shared categories automatically (with `nextCategoryId = null` so existing local waterfall chains are not altered).
- **Concurrent edit safety & recovery:** Sync detects remote file changes between download and upload (`headRevisionId` / `md5Checksum`) and re-merges before retrying so near-simultaneous edits by two users do not overwrite each other. Leaving a shared project presents Option A: **"Unshare (Keep Private Copy)"** (deterministically copying tasks, notes, templates, and logs into a new private project) vs. **"Leave & Remove Locally"** (removing the local subscription without deleting the owner's Drive folder); if the caller owns the Drive folder, either choice sends a best-effort remote tombstone notification (showing a brief offline notice if unreachable) so collaborators automatically recover a private copy too, and revoked/trashed Drive folders trigger automatic private-copy recovery.
- **UI support & In-App Help:** The **Projects** dialog on Desktop and the **Projects** screen on Android add **Share Project**, **Join Shared Project**, and **Leave Shared Project** (**Unshare (Keep Private Copy)** / **Leave & Remove Locally**), plus a **Shared** indicator in project lists and filters. **Help / About** includes a concise **"How to Share a Project"** quick-help guide covering:
  1. **Connect Google Drive:** Both users connect their own Google accounts in **Settings → Google Drive** (personal data stays private in each user's `/GavelChecklistData/`).
  2. **Owner shares a Project:** Open **Projects**, select the project, tap **Share Project**, grant access to the collaborator's Google account (or copy the shared Drive folder link/ID), and send it to the collaborator.
  3. **Collaborator joins:** Open **Projects → Join Shared Project**, paste the shared folder link/ID, and confirm to add the shared project locally.
  4. **Collaborating & leaving:** Edits to tasks, categories, and logs in that project sync automatically on launch, edits, and background sync; choosing **Unshare (Keep Private Copy)** or **Leave & Remove Locally** exits cleanly (and if the owner leaves or revokes folder access, collaborators automatically keep a private copy).

## 4. Platform Requirements
- **Accent color & theming:** Default UI accent color is **`SteelBlue` (`#4682B4`)**, centralized in a single theme configuration per platform so it can be changed easily in the future. Both platforms must support **Light and Dark themes**.
- **Consistent look and feel:** Both `desktop-app` and `android-app` must share a cohesive visual design and full feature parity — matching iconography, soft cool-gray Light mode canvas (`#EBF0F5`), `SteelBlue` accents, rounded Category cards (`<N> tasks` count pills), task rows (`Check Circle | Due Date | Project | Task` horizontally on Desktop and wide Android screens `>= 520dp`, or full-width Task title above a compact Due + Project metadata sub-line hiding undated `—` badges on narrow Android portrait `< 520dp`) with clickable check-circle completion, red/amber due-date urgency pills, neutral Project chips, `Upcoming (7d)` filtering, and equivalent management workflows adapted naturally for desktop vs touch interaction.

### 4.1 Desktop App (`desktop-app`)
- **UI toolkit:** **Swing** with FlatLaf Light/Dark theming, custom vector outline icons (`NavIcons`/`VectorIcons`), and `SteelBlue` app branding
- **Responsive layout & window state:** Resizable down to quarter-screen bounds (`380×320` minimum), collapsing secondary toolbar actions into a compact `Menu ▾` popup on narrow widths, wrapping filters cleanly, and remembering window size, position, theme, and collapsed categories across launches (excluding OS maximized flag)
- **Authentication:** Google OAuth 2.0 desktop loopback flow
- **Target OS:** Linux and Windows

### 4.2 Android App (`android-app`)
- **UI & persisted state:** Material 3 / AppCompat Android Views with matching vector icons, **Light / Dark / System** theme toggle (using `@color/accent_text` `#60A5FA` for Dark Mode outlined/dialog text contrast >= 4.5:1), and persisted theme & collapsed category state across launches (all secondary management views implemented as full-screen Activities)
- **Minimum / target Android API level:** `minSdk 26` (Android 8.0+) / `targetSdk 34` (Android 14)
- **Authentication:** Google Sign-In (`drive` scope)
- **Offline local persistence:** Local JSON/file storage matching `sync-core`

## 5. Non-Functional Requirements
- **Usability:** Ease of use and an intuitive, uncluttered interface—clear labels, minimal clicks for common actions (add, complete, undo), helpful validation messages, and keyboard-friendly dialogs/shortcuts on Desktop.
- **Data integrity:** Atomic local writes with `.bak` recovery copies, `schemaVersion` versioning on JSON data files, single-instance file locking on Desktop, and no silent data loss on sync conflicts.
- **Responsiveness & diagnostics:** Background/non-blocking Google Drive sync and rotating diagnostic logs (excluding OAuth tokens/secrets, capped at 1 MB × 3 files).
- **Memory & data footprint:** Prevent data and memory bloat via automatic 90-day tombstone pruning, lazy-loading past yearly completed logs on demand, bounded text lengths (200 chars for single-line names/titles, 500 chars for notes), and a bounded session undo stack (50 entries).
- **Security:** OAuth tokens stored securely per platform; credentials excluded from version control.
- **Testability:** Core waterfall logic, data model, sync engine, two-device sync simulation, Desktop launch smoke test, Android Robolectric UI tests, and a manual end-to-end acceptance checklist (`docs/TEST_PLAN.md`).

## 6. CI/CD Requirements

### 6.1 Local CI/CD
- **Entry point:** Single local command/script (`./ci.sh` / `./gradlew check`) that runs all verification and packaging steps locally, plus an on-demand maintenance script (`./update-deps.sh`) that updates the Android SDK and reports available Gradle/library dependency updates.
- **Verification on every run:**
  - Compile and run all unit, integration, and system tests (including two-device sync simulation in `sync-core`, Desktop fat-JAR `--smoke-test`, and Android Robolectric UI tests).
  - Run automated code formatting, coding-standard / LOC & complexity checks (Checkstyle `maxWarnings = 0`, PMD), static bug analysis (SpotBugs), copyright header verification, third-party notice verification (`verifyThirdPartyNotices`), Android lint, JaCoCo coverage badge generation (`generateCoverageBadge`), complete HTML Javadoc generation (`generateJavadoc` across `:sync-core`, `:desktop-app`, and `:android-app` with `-Xdoclint:all,-missing` and `-Werror`), and spellcheck.
- **Zero Warnings & Zero Deprecations Gate:**
  - **Build scripts & packaging:** Gradle Groovy build scripts must avoid deprecated DSL syntax (e.g., Gradle 10 assignment deprecations under `--warning-mode all`), and fat-JAR Shadow packaging must explicitly configure per-pattern `DuplicatesStrategy` rules so Kotlin module metadata and service files merge without warnings.
  - **Compiler & static checks:** All modules must compile cleanly with zero `-Xlint:deprecation` or `-Xlint:unchecked` warnings, zero PMD/SpotBugs/Checkstyle warnings, and strict Android Lint enforcement (`warningsAsErrors = true`, intentionally exempting only `OldTargetApi` and `GradleDependency` where SDK/library versions are pinned to the repository's target Android SDK).
- **Auto-incrementing local build number:** Every `./ci.sh` run automatically increments a local gitignored build number (`buildNumber` in `build-number.properties`) appended to the app version (e.g., `0.1.0+<buildNumber>`).
- **Local artifact packaging:** Automatically package distributable build artifacts into a gitignored output directory (`dist/`):
  - **Desktop:** Native `jpackage` package (Ubuntu `.deb` on Linux; Windows `.exe` & `.msi` on Windows) plus runnable fat-JAR (`checklist-desktop.jar`).
  - **Android:** Signed release APK (`checklist-android.apk`) using a persistent personal keystore (kept outside Git) for in-place updates and stable OAuth SHA-1.

### 6.2 GitHub Actions CI/CD
- **Continuous Integration (`.github/workflows/ci.yml`):** Mirrors the local verification checks (unit/integration tests, formatting, Checkstyle, PMD complexity/LOC, static bug analysis, copyright header verification, `verifyThirdPartyNotices`, Android lint with `warningsAsErrors = true`, JaCoCo `generateCoverageBadge` publishing `coverage.json` to the `badges` branch, complete Javadoc generation with `-Xdoclint:all,-missing` and `-Werror`, deprecation/warning-free build execution, and spellcheck) automatically on every `push` to `main`, using GitHub's `github.run_number` as the build number.
- **Release Packaging (`.github/workflows/release.yml`):** Triggered on milestone version tags (e.g., `v1.0.0`), verifies that the pushed tag `v<appVersion>` matches `gradle.properties` (single source of truth) and `snap/snapcraft.yaml`, builds with `-PrequireReleaseSigning=true`, and attaches the **Ubuntu `.deb`**, **Windows `.exe` & `.msi`**, runnable fat-JAR, and **Android `.apk`** to a GitHub Release, stamped with `appVersion` and `github.run_number` (e.g., `1.0.0+<run_number>`).

### 6.3 App Store Distribution (Public Release)
- **Google Play Store (`android-app`):** *(Currently deferred; Android APK builds are distributed via GitHub Releases with Google Drive OAuth in Testing mode.)* When published, publish `Cascade Checklist` (`com.gavel.checklist`) as a signed **`.aab`** with Play App Signing, OAuth verification, hosted Privacy Policy (`docs/PRIVACY_POLICY.md`), Data Safety, and store listing assets.
- **Microsoft Store (`desktop-app` — Windows):** Publish `Cascade Checklist` via Microsoft Partner Center (using a silent-install **`jpackage` `.msi`** via a versioned HTTPS release URL, or MSIX) with the hosted Privacy Policy and store listing assets.
- **Ubuntu Software / Snap Store (`desktop-app` — Linux):** Package and publish `Cascade Checklist` as an Ubuntu **Snap** (`snapcraft.yaml`, alongside the GitHub Release `.deb`) in the Ubuntu Snap Store.
