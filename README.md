<!-- Copyright (c) 2026 John J. Gavel | SPDX-License-Identifier: MIT -->

# Checklist (`Cascade Checklist`)

Cross-platform **Cascade Checklist** application (Android `com.gavel.checklist` + Desktop) written in Java with Google Drive synchronization.

## Project Structure

- `docs/` — Requirements and architecture/design documentation
  - `docs/REQUIREMENTS.md` — Functional and non-functional requirements
  - `docs/DESIGN.md` — System architecture, data model, sync protocol, and UI design
  - `docs/CODING_STANDARDS.md` — Java, Android, formatting, testing, and security standards
  - `docs/IMPLEMENTATION_PLAN.md` — Phased plan covering CI/CD tools, coding, testing, and deployment
  - `docs/PLAY_STORE_RELEASE.md` — Guide for publishing `android-app` to the Google Play Store
  - `docs/PRIVACY_POLICY.md` — App privacy policy (local-first + `drive.file` scope)
  - `docs/CHEATSHEET.md` — Build, test, signing, Git, and GitHub Release command reference
  - `docs/TODO.md` — Local task list, planned changes, and backlog
- `sync-core/` — Shared pure-Java library (data model, local storage, Google Drive API v3 sync engine)
- `desktop-app/` — Desktop Java application (Linux & Windows, Swing + FlatLaf)
- `android-app/` — Android application (Java / Android SDK)

## License
Licensed under the [MIT License](LICENSE).
