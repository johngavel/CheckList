<!-- Copyright (c) 2026 John J. Gavel | SPDX-License-Identifier: MIT -->

# Checklist — TODO & Change Tracker

Local task list and backlog for the **Cascade Checklist** project.

## Next Up — Tooling & Environment Setup
*(Already installed on Ubuntu 26.04.1: `git`, `curl`, `unzip`, `dpkg-deb`)*

- [x] **OpenJDK 21 & `fakeroot`**, **`codespell`**, and **Gradle** installed
- [x] **Android SDK Command-Line Tools + Platform 34 / 36 + Build Tools 34.0.0 / 36.0.0** installed on Ubuntu (`~/Android/Sdk`)
- [ ] **Android 14 Emulator (`checklist_api34`) on Windows host** (install Android Studio / Windows SDK + `system-images;android-34;google_apis;x86_64` and create `checklist_api34` AVD for APK testing)
- [x] **Local `local.properties`** (gitignored, at `/home/user/Android/Checklist/local.properties`)
- [x] **Persistent Android signing keystore** generated at `~/.config/checklist-signing/release.jks`
- [x] **Local `keystore.properties`** (gitignored, at `/home/user/Android/Checklist/keystore.properties`)

## Requirements & Design
- [x] Define v1 checklist and item fields
- [x] Define Google Drive sync behavior and conflict resolution
- [x] Choose Desktop UI toolkit (Swing)

## `sync-core`
- [x] Initialize Gradle multi-module build (`settings.gradle`, `build.gradle`, Gradle 9.6.0 Wrapper)
- [ ] Add system-level tests (two-device sync simulation, Desktop `--smoke-test`, Android Robolectric UI tests, and `docs/TEST_PLAN.md`) — *`TwoDeviceSyncSimulationTest`, `--smoke-test`, ArchUnit, and Robolectric skeleton wired; full Desktop/Android UI & `TEST_PLAN.md` in Phases 3–5*
- [x] Set up local CI/CD (`./ci.sh`, `./update-deps.sh`, Spotless + `licenseHeader`, Checkstyle, PMD, SpotBugs, Android Lint, header check, `codespell`, Shadow fat-JAR, `jpackage`, signed release APK with persistent keystore, and `dist/` artifact packaging)
- [x] Add GitHub Actions CI workflow (`.github/workflows/ci.yml` mirroring local verification on `push` to `main`) and tag-triggered release workflow (`.github/workflows/release.yml` for Ubuntu `.deb`, Windows `.exe` & `.msi`, fat-JAR, and Android `.apk`)
- [x] Implement domain models (`Project`, `Category`, `Task`, `CompletedLogEntry`, `RecurringTask`, `TaskTemplate`, `TemplateItem`, `Note`)
- [x] Implement services (`ChecklistService`, `WaterfallValidator`, `RecurrenceEngine`, `LogExporter`) with concise Javadoc on public APIs
- [x] Implement local JSON storage repository (`JsonStore` atomic writes + `.bak` recovery, `schemaVersion: 1` wrapper, deterministic `SeedData`)
- [x] Implement Google Drive API v3 sync engine (`DriveSyncEngine`, `DriveHttpClient`, `AuthTokenProvider`)
- [x] Add unit tests for models, waterfall/sort-order, recurrence, templates, notes, storage, and sync/conflict logic

## `desktop-app`
- [x] Set up `ThemeManager` (FlatLaf Light/Dark + `SteelBlue` `#4682B4` accent) and `SteelBlue` app icons (`icon.png`, `icon.ico`)
- [x] Build `MainFrame` (responsive quarter-screen layout with compact `Menu ▾`, `VectorIcons`/`NavIcons`, paired `Project`/`Category` filters, `Upcoming (7d)`, collapsible Category cards, `Due Date | Project | Task` pills, and whole-row selection/unselection highlighting)
- [x] Build dialogs (Task, Notes with `X / 500` counter, Templates + Apply/Override, Recurring, Projects, Categories + Waterfall Progression, Completed Log + Year/Project filter + Export, Settings, Help / About with open-source licenses & quick help)
- [x] Wire midnight recurrence/date re-evaluation, single-instance `.lock`, rotating diagnostic logging, keyboard shortcuts, persisted UI/collapse state, graceful shutdown sync flush, `--smoke-test` flag, `SwingWorker` background sync, and Desktop OAuth 2.0 flow

## `android-app`
- [x] Set up Android module (`minSdk 26`, `targetSdk 34`), `SteelBlue` Day/Night theme/colors, adaptive launcher icon, vector drawables, and persistent release keystore
- [x] Build `MainActivity` (Project, Category & `Upcoming (7d)` filters, rounded collapsible Category `RecyclerView` with due/project pills, tap to Edit, check-circle Complete, long-press/editor Delete, Undo/Sync, `Notes` with filters/`X / 500`, `Templates`, `Recurring`, `Projects`, `Categories` + Insert/Reorder/Detach/Waterfall Progression, `Completed Log` + CSV/JSON Export, Settings with Light/Dark/System toggle, `Help / About` + Diagnostic Log)
- [x] Wire Google Sign-In (`drive.file`), `AndroidSyncController` + 15-min `WorkManager`, rotating `logs/checklist.log`, offline storage, midnight rollover refresh, and Robolectric UI/unit tests *(Windows-host `checklist_api34` emulator live verification in Phase 5)*

## Release & Polish
- [ ] Add `CHANGELOG.md`, single-source versioning (`appVersion` / `versionCode` in `gradle.properties`), and auto-incrementing build numbers (`build-number.properties` locally, `GITHUB_RUN_NUMBER` in GitHub Actions)
- [ ] *(Public Release)* Publish to **Google Play Store** ([PLAY_STORE_RELEASE.md](PLAY_STORE_RELEASE.md): `.aab`, Play App Signing SHA-1, OAuth verification, hosted [PRIVACY_POLICY.md](PRIVACY_POLICY.md), graphics, closed test)
- [ ] *(Public Release)* Publish `desktop-app` to **Microsoft Store** (Windows `.msi`/MSIX + Privacy Policy) and **Ubuntu Snap Store** (`snap/snapcraft.yaml`)

## Ideas / Future
- [ ] **Two-User Shared Project Spaces (v2):** Per-project sharing via dedicated Google Drive shared folders (`Project.sharedFolderId`, `schemaVersion: 2`), `drive.file`-compatible **Share / Join / Leave Shared Project** flows, category/waterfall alignment, optimistic concurrency upload checks, and in-app Help / About sharing guide (see [REQUIREMENTS.md §3.1](REQUIREMENTS.md#31-two-user-shared-project-spaces-planned--v2) & [DESIGN.md §5.5](DESIGN.md#55-two-user-shared-project-spaces-planned--v2)).
- [ ] *(Add new ideas or changes here)*

## Hypothetical
- [ ] **Arduino / MCU To-Do Server & Display (Direct Google Drive + `LibraryV2.0`):** New `/home/user/Arduino` project using `LibraryV2.0` (e.g., `GavelServerStandard` web UI for full task management) + an attached screen showing today's to-do list, authenticating directly with Google Drive via OAuth2/HTTPS to read/write `/GavelChecklistData/` JSON files.

## Done
- [x] Finalize [DESIGN.md](DESIGN.md)
- [x] Finalize [REQUIREMENTS.md](REQUIREMENTS.md)
- [x] Create `/home/user/Checklist` directory structure and initial docs
- [x] Initialize local Git repository and push to GitHub
- [x] Add `Checklist` to `/home/user/local/bin/repository.sh`
