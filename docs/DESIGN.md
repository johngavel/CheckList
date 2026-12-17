# Checklist — Architecture & Design

> Status: **Draft** — Update alongside `REQUIREMENTS.md` before coding.

## 1. System Architecture
Multi-module Gradle Java project:

```text
Checklist/
├── docs/           # Requirements and design specs
├── sync-core/      # Pure Java: models, local store, Drive API v3 sync engine
├── desktop-app/    # Desktop UI + desktop OAuth token provider
└── android-app/    # Android UI + Android OAuth token provider
```

## 2. Module Responsibilities
### 2.1 `sync-core` (Pure Java)
- Domain models (`Checklist`, `ChecklistItem`, sync metadata/tombstones).
- Serialization (e.g., JSON via Jackson or Gson).
- Local storage abstraction (`ChecklistRepository`).
- `DriveSyncClient` / `SyncEngine` using Google Drive REST API v3 and an injected `AuthTokenProvider` interface.

### 2.2 `desktop-app`
- Implements `AuthTokenProvider` via `google-oauth-client-jetty` (or loopback HTTP OAuth).
- Implements local storage directory (e.g., `~/.local/share/checklist/`).
- Desktop UI (JavaFX or Swing).

### 2.3 `android-app`
- Implements `AuthTokenProvider` via Google Sign-In / Android Account / Credential Manager.
- Implements local storage in app-private storage (`Context.getFilesDir()` / Room / SQLite).
- Android Activities / Fragments / Views in Java.

## 3. Data Model (Draft)
- `Checklist`: `id` (UUID), `title`, `updatedAt`, `deleted`, `items` (ordered list)
- `ChecklistItem`: `id` (UUID), `text`, `checked`, `notes`, `position`, `updatedAt`, `deleted`

## 4. Google Drive Sync Protocol (Draft)
- Use Drive API v3 (`files.list`, `files.get`, `files.create`, `files.update`, `changes.list`).
- Track Drive `startPageToken` locally for incremental sync.
- Soft-delete (`deleted = true` tombstones) so deletions propagate across devices.

## 5. Build & Tooling
- **JDK:** OpenJDK 17 or 21
- **Build tool:** Gradle (with Gradle Wrapper `./gradlew`)
- **Android:** Android SDK + Android Gradle Plugin (AGP)
