<!-- Copyright (c) 2026-2027 John J. Gavel | SPDX-License-Identifier: MIT -->

# Privacy Policy — Cascade Checklist

*Effective Date: 2026*

**Cascade Checklist** ("the App") is developed by **John J. Gavel**. Your privacy is respected by design: the App has **no developer-operated backend servers, no analytics, no advertising, and no tracking**.

---

## 1. Data Stored Locally
All tasks, projects, categories, recurring schedules, templates, notes, and yearly completion logs are stored locally on your device. If you do not connect Google Drive, no data ever leaves your device.

## 2. Google Drive Synchronization (Optional)
If you choose to connect your Google account to enable synchronization:
- **Scope Requested:** The App requests the **`https://www.googleapis.com/auth/drive`** OAuth scope so it can sync your personal `/GavelChecklistData/` folder and also read/write shared project folders created by collaborators. The App never reads, modifies, or deletes any other files in your Google Drive.
- **Data Transmitted:** Only your Checklist JSON data files (`projects.json`, `categories.json`, `tasks.json`, `recurring-tasks.json`, `templates.json`, `notes.json`, and `completed-<YYYY>.json` in your personal folder, plus `project.json`, `categories.json`, `tasks.json`, `recurring-tasks.json`, `templates.json`, `notes.json`, and `completed-<YYYY>.json` inside collaborator-shared project folders) are synced directly between your device and Google Drive.
- **Authentication Tokens:** OAuth tokens are stored locally on your device solely to maintain Google Drive access and are never shared with third parties.
- **Collaborator Permissions:** When you choose **Share Project** and enter a collaborator's email address, the App sends that email to Google Drive's Permissions API (`sendNotificationEmail=true`) to grant writer access to that shared project folder and shares that project's JSON files with your invited collaborator.

## 3. Data Sharing & Third Parties
The App does **not** sell, rent, or share your data with any third parties (shared project folders are shared only with collaborators you explicitly invite via Google Drive).

## 4. Data Retention & Deletion
You are in full control of your data:
- Disconnect Google Drive in **Settings** at any time to stop syncing and clear local OAuth tokens.
- Delete `/GavelChecklistData/` (and any shared `CascadeChecklist - <ProjectName>` folders you created) from your Google Drive, or uninstall the App, to remove your data.

## 5. Contact
Questions about this Privacy Policy can be directed to **John J. Gavel** via [https://github.com/johngavel/CheckList](https://github.com/johngavel/CheckList).
