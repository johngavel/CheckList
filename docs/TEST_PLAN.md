<!-- Copyright (c) 2026-2027 John J. Gavel | SPDX-License-Identifier: MIT -->

# Checklist — End-to-End Acceptance Test Plan (`v1.0.0`)

Manual acceptance checklist executed during **Phase 5** before tagging `v1.0.0` and publishing via `.github/workflows/release.yml`.

---

## 1. Prerequisites & Credentials Setup

- [x] **Google Cloud Project (`Cascade Checklist`):**
  - Created or selected one Google Cloud Project with the **Google Drive API** enabled (`https://www.googleapis.com/auth/drive` scope).
  - Configured OAuth Consent Screen (External / Testing with your Google account and any collaborators as Test Users for private/unverified testing; full verification in Phase 6).
- [x] **Desktop OAuth Client ID (`Desktop app`):**
  - Created a **Desktop app** OAuth Client ID and downloaded its client JSON to:
    - **Ubuntu:** `~/.local/share/gavel-checklist/oauth-client.json`
    - **Windows:** `%LOCALAPPDATA%\GavelChecklist\oauth-client.json` *(optional override; `./ci.sh` / `.github/workflows/release.yml` also bundle it at build time via `DESKTOP_OAUTH_CLIENT_JSON` or local `oauth-client.json`)*
- [x] **Android OAuth Client ID (`Android`):**
  - Package name: `com.gavel.checklist`
  - Signing certificate SHA-1 (`release.jks`): `B9:64:F9:DF:ED:C3:C7:83:BE:5A:56:A1:07:BC:2F:89:82:D2:E6:37`
- [x] **GitHub Actions Release Secrets (for signed APK & bundled Desktop OAuth in Releases):**
  - Add `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`, and `DESKTOP_OAUTH_CLIENT_JSON` under **GitHub Repo → Settings → Secrets and variables → Actions**.
- [x] **Clean `./ci.sh` build:**
  - Verified `./ci.sh` exits `0` (`v0.1.9`) with `dist/checklist-desktop.jar`, `dist/cascade-checklist_*.deb` (`dpkg-deb -I` valid), and signed `dist/checklist-android.apk` (`apksigner verify` SHA-1 match).

---

## 2. Installer & Platform Smoke Verification

### 2.1 Desktop Linux (`.deb`)
- [x] Install `sudo apt install ./dist/cascade-checklist_*.deb`.
- [x] Launch **Cascade Checklist** from the application launcher/terminal and confirm the checklist icon displays in both the launcher and Ubuntu dock (`StartupWMClass=cascade-checklist`).
- [x] Confirm `Help / About` shows `Cascade Checklist v<appVersion>+<buildNumber>`, MIT License, **Get Android App** link, Open Source Licenses, Quick Help (including **How to Share a Project**), and Diagnostic Log viewer.
- [x] Resize down to quarter-screen (`Menu ▾` collapses cleanly `< 860px`, paired Project/Category filters stay intact), close normally (`×`), and verify size & screen position restore on relaunch.

### 2.2 Desktop Windows (`.exe` / `.msi`)
- [x] Copy/build Windows installer (`gradlew.bat :desktop-app:jpackageWindows`), install `Cascade Checklist-<version>.exe` (or `.msi`), and launch from the Start Menu.
- [x] Verify Light/Dark theme switch persists across restart and `%LOCALAPPDATA%\GavelChecklist\` holds state files cleanly.

### 2.3 Android App (Physical Android Device)
- [ ] Download `checklist-android.apk` from [GitHub Releases](https://github.com/johngavel/CheckList/releases/latest) onto the Android device (allow *Install unknown apps*) or install over USB with `adb install -r checklist-android.apk`.
- [ ] Launch **Cascade Checklist**, inspect Light/Dark cards, SteelBlue accents, Option C two-line task rows on portrait phones (`< 520dp`) and horizontal `DUE | PROJECT | TASK` rows on wider (`>= 520dp`) screens, red/amber due pills, Project chips, `Upcoming (7d)` filter, `+` FAB (verify New Task pre-selects active filters then remembers the last created task's Project/Category in-session), full-screen overflow screens (Recurring Tasks, Notes, Templates + Template Detail, Categories, Projects, Completed Log, Settings, Help / About), and `TextViewerActivity` (**Open Source Licenses**, **Quick Help**, **Diagnostic Log**).

---

## 3. Core Workflow Verification (Offline-First)

- [ ] **Waterfall Progression:** Create a custom 3-stage waterfall chain (`Draft → Review → Done`) via `Categories & Waterfall` (**Insert Before/After**, **Move Earlier/Later**, **Detach**), create a task in `Draft`, complete it twice, confirm advancement (`Draft → Review → Done`) and final removal on third completion.
- [ ] **Undo Completion:** Click **Undo** after finishing the final stage; confirm task returns to the open list in its prior Category and its completion log entry disappears from **Completed Log**.
- [ ] **Delete vs Complete:** Delete an open task and confirm it vanishes from the open list without adding a row to **Completed Log**.
- [ ] **Recurring Tasks:** Create a schedule (`Daily`, `WEEKDAYS`, or `CUSTOM_DAYS`) with `startDate <= today`, verify collapsible Category cards, Project/Category filters, and aligned `NEXT RUN | FREQUENCY | SCHEDULE` columns on both Desktop and Android, trigger refresh/midnight catch-up, and verify open tasks appear with no due date without duplicates.
- [ ] **Templates & Apply Override:** Create a brand-new template (via full-screen `TemplatesActivity` / `TemplateDetailActivity` on Android), tap `+` / **Add Item** to add 2+ items with due-date offsets, edit an existing item, reorder items (`↑`/`↓`), delete an item, save the template, apply it with an **Override Project**, and verify all spawned tasks receive the overridden Project.
- [ ] **Upcoming (7d) Filter:** Create tasks due today, `+20d`, and with **no due date**; toggle **Upcoming (7d)** on Desktop and Android and confirm undated tasks remain visible while `+20d` tasks are hidden.
- [ ] **Notes Scoping & Limit:** Create stand-alone, project-only, and project+category notes; verify live `X / 500` counter, filtering (including `None / Stand-alone`), and sorting.
- [ ] **Completed Log Export:** Filter **Completed Log** by Year and Project, then export both **CSV** and **JSON** on Desktop and Android (via Storage Access Framework).

---

## 4. Live Cross-Device Google Drive Sync (`/GavelChecklistData/`)

- [x] **Connect Desktop:** Open **Settings → Connect Google Drive**, complete loopback OAuth consent, verify status reads `Synced at <time>` and `/GavelChecklistData/` appears in Google Drive with synced JSON files.
- [ ] **Connect Android:** Open **Settings → Connect Drive**, select the Google account, grant `drive`, verify sync pulls all Desktop projects, categories, tasks, notes, templates, recurring schedules, and logs.
- [ ] **Two-Way Sync & Debounce:** Create/edit/complete a task on Android, wait ~6–10 seconds (or tap `Sync Now`), then click `Sync` on Desktop (or wait for 5-min timer) and verify exact state match.
- [ ] **Undo Sync Propagation:** Complete a task on Desktop → sync → click **Undo** on Desktop → sync → confirm Android shows the task restored and the tombstone removed the entry from Android's Completed Log (also verify restarting either app clears the in-memory undo stack while keeping the synced tombstone intact).
- [ ] **Disconnect & Early-Close Sync Resilience:**
  - Make an edit on Desktop and close within `< 6s` (debounce window) and verify changes flush or reconcile cleanly without data loss.
  - Edit on Android, immediately background/swipe away within `< 6s`, and verify WorkManager/next launch reconciles the edit cleanly to Drive.
  - Click **Disconnect** in **Settings** on Desktop and Android, confirm local tasks/notes/logs remain intact while sync reverts to `Local-only`, then reconnect.
- [ ] **Offline Resilience & Conflict Resolution:** Disconnect network on one device, make edits on both devices (editing different fields/records and the same task at different timestamps), reconnect, sync both, and verify no data loss and **newer `updatedAt` wins** cleanly.
- [ ] **Two-User Shared Project Spaces (Two Separate Google Accounts):**
  - **Prerequisites:** Both Google accounts are added under **Test users** on the OAuth Consent Screen (while in Testing mode) and connected in **Settings** on separate Desktop/Android devices.
  - **Share Project (User A):** Open **Projects**, select a project, click **Share...** / **Share Project**, enter User B's Google email (or copy the Drive folder link/ID), confirm `[Shared]` indicator appears, and verify User A's *private* projects/tasks stay isolated in `/GavelChecklistData/`.
  - **Join Shared Project (User B):** Open **Projects → Join Shared... / Join Shared**, paste the shared folder link or ID, verify the shared project (`[Shared]`) and its tasks/categories appear on User B without exposing User A's private tasks (and custom categories map by name or auto-import cleanly).
  - **Two-User Collaboration & Concurrent Edits:** Complete/add/edit tasks in the shared project from both accounts (including near-simultaneous edits), sync both, and confirm changes converge cleanly with completion logs preserved.
  - **Leave Shared Project (User B):** Select the shared project on User B and click **Leave Shared** / **Leave Shared Project**; verify the shared project and its local tasks are removed from User B while User A's Drive folder and tasks remain intact.
  - **Owner-Leave / Revoked-Folder Recovery:** Have User A leave or revoke/trash the shared Drive folder while User B has local items in that shared project; sync User B and verify User B's local shared project automatically converts into a new private project copy without losing tasks, recurring tasks, templates, notes, or logs.

---

## 5. Post-Test Cleanup (Reset Before Daily Use)
To avoid carrying synthetic test projects, tasks, and completion logs into real usage (and to prevent an older client from re-uploading deleted test data):
- [ ] **Close both apps** (or click **Disconnect** in **Settings** on both Desktop and Android first).
- [ ] **Reset Google Drive:** Delete (or empty) the `/GavelChecklistData/` folder in Google Drive (and empty Drive Trash if you want a clean slate).
- [ ] **Reset local app data (preserve `oauth-client.json` if desired):**
  - **Ubuntu Desktop:** Remove test JSON/logs/settings in `~/.local/share/gavel-checklist/` (`rm -rf ~/.local/share/gavel-checklist/{projects,categories,tasks,recurring-tasks,templates,notes,completed-*,sync-state,desktop-settings}.json* ~/.local/share/gavel-checklist/logs`).
  - **Windows Desktop:** Remove those same test JSON/log files in `%LOCALAPPDATA%\GavelChecklist\` (keeping `oauth-client.json`).
  - **Android:** **Clear Storage** in Android App Info for **Cascade Checklist** (or uninstall & reinstall `checklist-android.apk`).
- [ ] **Verify fresh state:** Launch one client cleanly (confirming only seeded `General` + `High/Medium/Low Priority` exist), reconnect Drive, then launch/connect the second client.

---

## 6. Sign-Off
- [ ] All sections above verified cleanly (`v1.0.0` ready to bump in `gradle.properties`, update `CHANGELOG.md`, and push `git tag v1.0.0`).
