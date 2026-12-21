<!-- Copyright (c) 2026 John J. Gavel | SPDX-License-Identifier: MIT -->

# Checklist (`Cascade Checklist`)

Cross-platform **Cascade Checklist** application (Android `com.gavel.checklist` + Desktop for Linux and Windows) written in Java with local-first storage and optional Google Drive synchronization.

## Download & Install

Pre-built packages are published on the [**GitHub Releases**](https://github.com/johngavel/CheckList/releases/latest) page:

| Platform | Package | Install / Run |
| :--- | :--- | :--- |
| **Linux (Ubuntu / Debian x64)** | `cascade-checklist_<version>-1_amd64.deb` | Download the `.deb` and run:<br>`sudo apt install ./cascade-checklist_*.deb` |
| **Windows (x64)** | `Cascade Checklist-<version>.exe` or `.msi` | Download either installer and run it (no separate Java install required). |
| **Cross-platform JAR** | `checklist-desktop.jar` | Requires Java 17+: `java -Xms32m -Xmx128m -jar checklist-desktop.jar` |
| **Android (8.0+ / API 26+)** | `checklist-android.apk` | Download onto your device and open to sideload (allow *Install unknown apps*), or run `adb install -r checklist-android.apk`. |

*(Official **Google Play**, **Microsoft Store**, and **Ubuntu Snap Store** releases are planned after v1.0.0 stabilization — see `docs/PLAY_STORE_RELEASE.md` and `docs/IMPLEMENTATION_PLAN.md`.)*

### Optional Google Drive Sync
Cascade Checklist works offline out of the box with local JSON files and never requires an account to run. To enable two-way sync via `/GavelChecklistData/` in your Google Drive, configure a Google Cloud OAuth Client (`drive.file` scope) per `docs/DESIGN.md` and connect in **Settings**.

### Building From Source
Run the full local check and package suite on Linux:
```bash
./ci.sh
```
Outputs are written to `dist/` (`checklist-desktop.jar`, `cascade-checklist_*.deb`, and `checklist-android.apk`). On Windows, build native `.exe`/`.msi` installers with:
```bat
gradlew.bat :desktop-app:jpackageWindows
```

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
- `android-app/` — Android application (`com.gavel.checklist`, Java / Android SDK)

## License
Licensed under the [MIT License](LICENSE).
