<!-- Copyright (c) 2026-2027 John J. Gavel | SPDX-License-Identifier: MIT -->

# Checklist — Software Coding Standards

Engineering standards for all Java, Android, and build/CI code in `/home/user/Android/Checklist`.

---

## 1. Automated Formatting & Static Checks
All code must pass local `./ci.sh` and GitHub Actions CI before being considered done:
- **Formatting & Java/Gradle Headers:** **Spotless** with **Google Java Format** + `licenseHeader` (`./gradlew spotlessApply` to format; `./gradlew spotlessCheck` enforced in CI).
  - 2-space indentation, 100-character line limit, sorted imports, no wildcard (`*`) imports.
- **Style, Size & Javadoc:** **Checkstyle** (`checkstyleMain`, `checkstyleTest`) — enforces method LOC (`≤ 40`), file LOC (`≤ 400`), parameter count (`≤ 5`), naming, Javadoc on public `sync-core` APIs, no magic numbers, and no empty `catch` blocks across all modules (`:sync-core`, `:desktop-app`, and `:android-app`).
- **Complete Javadoc Generation:** `./gradlew generateJavadoc` (wired into `./ci.sh` and GitHub Actions CI) generates per-module (`sync-core/build/docs/javadoc/`, `desktop-app/build/docs/javadoc/`, `android-app/build/docs/javadoc/`) and unified complete HTML Javadocs (`build/docs/javadoc/index.html`) with `-Xdoclint:all,-missing` and `-Werror` so malformed HTML or broken references fail the build.
- **Complexity & Nesting:** **PMD** (`pmdMain`, `pmdTest`) — enforces cyclomatic complexity (`≤ 10`) and nesting depth (`≤ 3`) across all modules.
- **Static Bug Analysis:** **SpotBugs** (`spotbugsMain`, `spotbugsTest`) — zero unresolved findings across all modules.
- **Compiler Warnings:** `-Xlint:deprecation`, `-Xlint:unchecked`, and `-Werror` enabled across all modules.
- **Module Boundary:** `sync-core` test / **ArchUnit** check — fails if `sync-core` imports Swing, AWT UI, or Android packages.
- **Non-Java Copyright Headers:** `./ci.sh` & `ci.yml` verify `Copyright (c) 2026-2027 John J. Gavel` on authored `.md`, `.sh`, `.yml`, and `.xml` files.
- **Android Lint:** `./gradlew :android-app:lint` — zero lint errors.
- **Spellcheck:** `codespell` — zero typos across source code, comments, XML, and `docs/`.

---

## 2. Architecture & Module Boundaries
- **`sync-core`:** Pure Java 21 only—**never** import `javax.swing.*`, `java.awt.*` UI classes, or `android.*`.
- **UI modules (`desktop-app`, `android-app`):** Handle UI rendering, user input, OS paths, OAuth UI flows, and background threading (`SwingWorker` / `ExecutorService`). Keep all domain rules (sorting, waterfall validation, recurrence, templates, sync merge, export) inside `sync-core`.
- **Theme centralization:** Never hardcode `#4682B4` (`SteelBlue`) across UI files—reference `ThemeManager` (`desktop-app`) or `@color/accent` (`android-app`).

---

## 3. Naming, Size & Complexity
- **Packages:** Lowercase (`com.gavel.checklist.core.*`, `.desktop.*`, `.android.*`).
- **Types (`class`, `interface`, `enum`):** `PascalCase` (e.g., `DriveSyncEngine`, `RecurrenceFrequency`).
- **Methods & variables:** `camelCase` (e.g., `undoLastCompletion`, `nextRunDate`).
- **Constants (`static final`):** `UPPER_SNAKE_CASE` (e.g., `MAX_NOTE_LENGTH = 500`).
- **Lines of Code (LOC) bounds:**
  - **Methods:** Target **≤ 40 lines** (split larger methods into focused, well-named helpers).
  - **Classes / Files:** Target **≤ 300–400 lines** (split large UI dialogs or services by responsibility rather than creating god classes).
- **Complexity & nesting bounds:**
  - **Cyclomatic complexity:** Keep **≤ 10** per method (prefer enums, lookup maps, and small helpers over long `if/else if` chains).
  - **Nesting depth:** Keep **≤ 3 levels** using early returns / guard clauses.
  - **Parameter count:** Keep **≤ 5 parameters** per method (group related inputs into a small record/request object when needed).
  - **No magic numbers or hardcoded keys:** Extract repeated thresholds and identifiers (`90` days, `500` chars, `50` undo entries, `/GavelChecklistData/`, JSON filenames) into named `static final` constants.
  - **No duplicated logic:** Extract shared helpers instead of copying blocks across methods or classes.

---

## 4. Copyright Header, Javadoc & Comments
- **Copyright header (all authored project files):** Every authored file in the repository includes the MIT copyright header using its native comment syntax (enforced on Java/Gradle files by Spotless; excludes generated wrapper scripts and JSON files, which do not support comments):
  - **Java (`.java`) & Gradle (`.gradle`):**
    ```java
    /*
     * Copyright (c) 2026-2027 John J. Gavel
     * SPDX-License-Identifier: MIT
     */
    ```
  - **Shell (`ci.sh`, `update-deps.sh`), YAML (`.yml`), Properties, `.codespellrc`:**
    ```sh
    # Copyright (c) 2026-2027 John J. Gavel
    # SPDX-License-Identifier: MIT
    ```
  - **XML (`.xml`) & Markdown (`.md`):**
    ```xml
    <!-- Copyright (c) 2026-2027 John J. Gavel | SPDX-License-Identifier: MIT -->
    ```
- **Javadoc (`/** ... */`):** Required on all `public` classes, interfaces, records, enums, and methods in `sync-core` (especially `ChecklistService`, `WaterfallValidator`, `RecurrenceEngine`, `LogExporter`, `DriveSyncEngine`, and `AuthTokenProvider`), plus concise class-level Javadoc on UI classes. Follow Google/Oracle Javadoc conventions: start with a third-person summary fragment (*"Returns..."*, *"Validates..."*) and document `@param`, `@return`, `@throws`, units, and nullability contracts.
- **Implementation comments (`//`):** Explain *why* a non-obvious decision, sync/waterfall invariant, or platform quirk exists—never restate *what* self-evident code does.
  - **No commented-out dead code:** Delete obsolete code instead of commenting it out (rely on Git history).
  - **Actionable `TODO`s only:** Tie any temporary `TODO` to a bug ID or milestone (e.g., `// TODO(BUG-012): ...`) and never leave vague orphan `TODO`s.
  - **Keep comments fresh:** Update or delete affected comments in the same commit that changes behavior; avoid decorative ASCII banner dividers.

---

## 5. Nullability, Immutability, Error Handling, Concurrency & Data Integrity
- **Immutability & Nullability:** Prefer immutable Java `record`s and `final` fields by default; validate public method arguments at entry (`Objects.requireNonNull`, non-blank checks, single-line checks, 200/500 char bounds) and throw clear `IllegalArgumentException` or domain exceptions; return empty collections (`List.of()`) instead of `null` and annotate nullable parameters/returns consistently.
- **Error handling:** Never leave empty `catch` blocks—recover explicitly, log with context, or wrap in a specific domain exception (`IOException`, `IllegalArgumentException`, `SyncException`) rather than catching/throwing generic `Exception` or `Throwable`. In UI handlers invoking domain services, catch `IllegalArgumentException` alongside `IOException` so stale or invalid state surfaces cleanly instead of crashing the main thread.
- **UI thread & lifecycle discipline:**
  - Never run Google Drive HTTP calls or heavy file I/O on the Swing Event Dispatch Thread (EDT) or Android Main Thread; always marshal UI updates back via `SwingUtilities.invokeLater` / `runOnUiThread`.
  - Survive Android screen rotation and process death cleanly (`onSaveInstanceState` for small keys/IDs only—never pass large payloads in `Bundle` to avoid `TransactionTooLargeException`).
  - Never hold `Activity` or `View` references in `static` fields or app singletons; always unregister sync/UI listeners and release native/bitmap resources in `onStop` / `onDestroy` / `finally`.
- **Collections:** Return unmodifiable or defensive copies (`List.copyOf(...)`) rather than exposing internal mutable lists.
- **Date & Time:** Always use `java.time` (`Instant` in UTC for timestamps, `LocalDate` for dates, `ZoneId.systemDefault()` only at display/evaluation boundaries). Never use legacy `java.util.Date` or `Calendar`.
- **Resource & File I/O:** Always use `try`-with-resources for streams/readers/locks, UTF-8 encoding (`StandardCharsets.UTF_8`), and atomic writes (`*.tmp` + `.bak`) via `JsonStore`.

---

## 6. UI, Accessibility & UX Standards
- **Touch targets & sizing (Android):** Enforce minimum `48dp × 48dp` interactive touch targets (`dp` for layout dimensions, `sp` for scalable typography) and verify zero mid-word button text wraps at `360dp` portrait width via `UiMockupTest`.
- **Contrast & DayNight theming:** Maintain WCAG AA text/surface contrast in both Light and Dark themes using semantic color tokens (`@color/accent`, `@color/text_primary`, `@color/text_muted` / `ThemeManager`).
- **Localization & TalkBack:** Place Android display text and formatted messages in `res/values/strings.xml` (using `<plurals>` for quantity strings) rather than hardcoded `setText` concatenations; set descriptive `contentDescription` on icon buttons and images.
- **Destructive actions:** Require an explicit confirmation dialog before deleting user data, discarding unsaved changes, or clearing local storage.
- **Dialog composition (`AlertController` safety):** Never combine `.setMessage(...)` and `.setItems(...)` on `MaterialAlertDialogBuilder`—`AlertController.setupContent()` skips attaching `mListView` whenever `mMessage != null`, hiding list items on real devices even though Robolectric's `getListView()` returns the detached view. Use action buttons or a custom scrollable `LinearLayout` via `.setView(...)`.
- **Scrollable dialogs:** Never nest a `ListView` or `RecyclerView` inside a `ScrollView`; use flexible `layout_weight="1"` sizing rather than hardcoded dp heights so landscape/compact screens never clip dialog buttons.
- **Relative-date `DiffUtil` updates:** Whenever a `RecyclerView` adapter displays today-relative dates or urgency cues, include the current `LocalDate` (or urgency bucket) in the `DiffUtil` item record so midnight rollovers rebind affected rows.

---

## 7. Logging, Security & Privacy
- **No `System.out.println` in app code:** Use the rotating diagnostic logger (`logs/checklist.log` on Desktop / app-private logs on Android).
- **Android security posture:** Declare least-privilege permissions only, set `android:allowBackup="false"` with explicit `backup_rules.xml` and `data_extraction_rules.xml`, and specify `android:exported` explicitly on all components.
- **Zero secrets in logs or Git:** Never log OAuth access tokens, refresh tokens, passwords, or `credentials.json` contents; never commit `credentials.json`, `tokens/`, `*.jks`, `keystore.properties`, or `local.properties`.
- **Third-Party Open-Source Licenses:** Every distributed binary (APK/AAB and Desktop JAR/installer) must bundle copyright/`NOTICE` attributions and full license texts (such as Apache License 2.0 §4a/§4d) for all resolved runtime JAR/AAR dependencies (POM-verified at build time into `third_party_notices.txt`, synced/verified against `THIRD_PARTY_NOTICES.md` via `:verifyThirdPartyNotices`, and viewable via the in-app **Help / About → Open Source Licenses** dialog). Do not mix test-only libraries into runtime license notices.

---

## 8. Testing & Coverage Standards
- **Test naming:** Use descriptive JUnit `@DisplayName` or `methodUnderTest_condition_expectedResult`.
- **Deterministic tests:** Inject `Clock` / `LocalDate` in unit tests instead of calling `LocalDate.now()` directly; use JUnit `@TempDir` for filesystem tests and `OkHttp MockWebServer` for Drive API tests.
- **Regression tests & dependency hygiene:** Every bug fix must include an automated regression test; track JaCoCo line coverage across `:sync-core`, `:desktop-app`, and `:android-app`, pin exact dependency versions (no `+` wildcards, checked via `./update-deps.sh`), and maintain zero Gradle deprecation warnings.
- **Headless Android UI mockups:** Maintain `android-app/src/test/java/com/gavel/checklist/UiMockupTest.java` using Robolectric `@GraphicsMode(GraphicsMode.Mode.NATIVE)` (`testOptions.unitTests.includeAndroidResources = true`, `@Config(sdk = 34, qualifiers = "w360dp-h800dp-xxhdpi")`) to render main XML layouts, list-item layouts, and populated `MainActivity` states at `1080×2400` phone width into `android-app/build/mockups/` (ignored by Git) for visual preview in VS Code without KVM or an emulator.
  - Keep `UiMockupTest` up to date whenever adding or reshaping XML layouts or primary UI states, and inspect the generated PNGs after layout edits.
  - Mockups regenerate automatically during `./ci.sh` (when inputs change) or on demand via `./gradlew --no-daemon :android-app:testDebugUnitTest --tests "com.gavel.checklist.UiMockupTest" --rerun-tasks`.
- **No skipped or relaxed assertions:** Fix failing tests or the underlying code—never weaken assertions to pass CI.

---

## 9. Versioning & Commit Hygiene
- **Semantic Versioning (`SemVer`):** Stamp releases as `MAJOR.MINOR.PATCH` (`gradle.properties` `appVersion` + monotonically increasing `versionCode`) and document every release in `CHANGELOG.md`.
- **Conventional Commits:** Keep commits focused on one logical change with a short, imperative subject line (≤ 72 characters) using Conventional Commit prefixes (`feat:`, `fix:`, `chore:`, `docs:`, `refactor:`, `test:`, e.g., `feat: implement WaterfallValidator and unit tests`).
