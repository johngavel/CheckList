# Checklist — TODO & Change Tracker

Local task list and backlog for the Checklist project.

## Next Up
- [ ] Install OpenJDK + Gradle + Android SDK on this machine

## Requirements & Design
- [x] Define v1 checklist and item fields
- [x] Define Google Drive sync behavior and conflict resolution
- [x] Choose Desktop UI toolkit (Swing)

## `sync-core`
- [ ] Initialize Gradle multi-module build (`settings.gradle`, `build.gradle`)
- [ ] Implement domain models (`Checklist`, `ChecklistItem`)
- [ ] Implement local JSON storage repository
- [ ] Implement Google Drive API v3 sync engine + `AuthTokenProvider` interface
- [ ] Add unit tests for models, storage, and sync/conflict logic

## `desktop-app`
- [ ] Set up desktop OAuth 2.0 flow
- [ ] Build checklist list/detail UI
- [ ] Wire manual & startup sync

## `android-app`
- [ ] Set up Android module and Google Sign-In / Credential Manager
- [ ] Build checklist list/detail UI
- [ ] Wire offline storage and background/manual sync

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
