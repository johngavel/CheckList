# Checklist — Requirements

> Status: **Draft** — Fill in and finalize before starting implementation.

## 1. Overview & Goals
- **Purpose:** A cross-platform checklist application running on **Android** and **Linux/Desktop** (Java), with **Google Drive** synchronization.
- **Goals:**
  - Single shared sync/data core in Java (`sync-core`).
  - Offline-first usability on both Android and Desktop.
  - Reliable, transparent sync via Google Drive.
- **Non-Goals (v1):**
  - *(e.g., real-time multi-user collaboration, web app, iOS)*

## 2. Checklist Model & Core Features
- [ ] **Checklist types:** *(e.g., flat to-do lists, reusable checklists with reset/uncheck-all, nested sections/sub-items)*
- [ ] **Item fields:** *(e.g., title, checked state, notes, sort order, timestamps, due date, tags)*
- [ ] **List operations:** *(e.g., create, rename, reorder, duplicate, reset/uncheck all, archive, delete)*

## 3. Google Drive Sync Requirements
- [ ] **Storage location in Drive:** *(e.g., visible `/Checklist/` folder vs. hidden `appDataFolder`)*
- [ ] **Sync triggers:** *(e.g., on app launch, manual sync button, periodic/on-change)*
- [ ] **Offline behavior:** Queue local edits offline and sync when connectivity returns.
- [ ] **Conflict resolution:** *(e.g., last-write-wins per checklist or per item, or keep conflict copy)*

## 4. Platform Requirements
### 4.1 Desktop App (`desktop-app`)
- [ ] UI toolkit: *(JavaFX / Swing)*
- [ ] Authentication: Google OAuth 2.0 desktop flow
- [ ] Target OS: Linux *(Windows/macOS optional)*

### 4.2 Android App (`android-app`)
- [ ] Minimum / target Android API level: *(TBD)*
- [ ] Authentication: Google Sign-In / Credential Manager
- [ ] Offline local persistence (e.g., JSON files / SQLite)

## 5. Non-Functional Requirements
- **Data integrity:** Atomic local writes; no silent data loss on sync conflicts.
- **Security:** OAuth tokens stored securely per platform; no hardcoded client secrets where avoidable.
- **Testability:** Core sync and data logic covered by unit tests in `sync-core`.

## 6. Open Questions
1. What kind of checklists and item fields do you need in v1?
2. Should synced data live in a visible Google Drive folder or hidden `appDataFolder`?
3. Desktop UI preference: JavaFX or Swing?
