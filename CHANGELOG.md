# Changelog

## Unreleased

- README with real pictures of the app (made from a made-up demo course, `tools/demo-pdfs`, by `ReadmeShotsCheck`),
  a download table and badges. Social preview picture for GitHub (`branding/social-preview.png`).

## 1.0 (2026-12-20)

First release: Android, Windows and Linux; macOS as a pre-release (not tested).

### Step 7: packages and releases
- GitHub Actions on github.com (`.github/workflows/release.yml`) tests and builds the signed Android APK, the Windows
  `.msi`, the Linux `.deb` and AppImage, and the macOS `.dmg` (Apple silicon). A tag `v<version>` makes the release
  for Android, Windows and Linux and a separate macOS pre-release, all with the same version number.
- Android release key (new, outside the repository); the release APK cannot replace a debug install.
- The repository moved to github.com (public). Its history was rewritten without the school email and with neutral
  names for the owner's PDFs; a private, git-ignored list maps them for the checks.
- Desktop packages: menu entry and shortcut, Windows install without administrator rights, licence, and the Java
  modules from `suggestRuntimeModules`. The Linux window class is now `cramdex-Cramdex`, the name of the .deb's launcher
  file, so the icon also shows for the installed app.

### Clean-up before 1.0
- One version number for Android and the desktop: `appVersion` in `gradle.properties`, now `1.0` (Android
  `versionCode` 10000, so it installs over the old 0.1 and keeps the data).
- The step 1 check program `tools/desktop-spike` is removed; the desktop app replaced it (code in commit `f3673cf`).
- Compiler warnings fixed: unused `runCatching` results (now `quietly`), the old `java.net.URL` constructors in the
  model download, expect/actual classes allowed by a compiler flag, and the deprecated Compose Gradle shortcuts
  replaced by entries in the version catalog. The desktop UI tests use the new `v2.runDesktopComposeUiTest`.
  Left on purpose: the text fields still use the `String` version of `BasicTextField` (the move to `TextFieldState`
  would touch the search field right before the release) and one warning inside the PDFium library for Android.
- README, architecture, development and REQUIREMENTS (new section 12) describe the desktop version.

### Changed
- The project is now called **Cramdex** (app name, Gradle project, repository).
- Repository clean-up: unused code removed, compiler warnings fixed, the tablet measuring checks moved to
  `androidTest/.../checks` (Gradle's connected tests skip them), and the docs rewritten (README, architecture, development).
- MIT license added.

### Desktop version (in progress)
- Step 1: check of PDFium, Tesseract OCR and both models on a Linux PC, on the GPU and the CPU (`tools/desktop-spike`, removed later,
  `docs/measurements/desktop-spike.md`).
- Step 2: new `shared/` module (Kotlin Multiplatform, targets Android and desktop JVM) with all code that has no
  Android types, including the search index and the model code, and its 193 unit tests. The Android app depends on it
  and works as before.
- Step 3: the database (Room in driver mode), import, the indexer, the background job bodies and all screens moved to
  `shared/`, behind small platform interfaces. Android keeps its WorkManager job names, so nothing changes on the
  tablet. New `desktopApp/` module: the same app in a desktop window on Linux and Windows, with PDFium, Tesseract OCR,
  system file dialogs and engines 1 and 2. On a Linux PC, 53 PDFs (936 pages, 192 read by OCR) are ready in 87 s.
- On the PC a right click on a project in the menu shows "Rename" and "Delete", like a long press on the tablet.
  It also works with a mouse on the tablet.
- Step 4: engines 3 and 4 on the PC. Each model tries the graphics card first and uses the processor when it fails;
  the choice is kept after a restart (`GpuChoice`), also when the model library stops the app while loading on the
  graphics card. Settings then says so and offers "Try the graphics card again". The answer model now reads page
  pictures on the processor too. On the Linux PC (Radeon 680M) the search quality matches the tablet on the GPU and
  on the CPU (`docs/measurements/desktop-engines.md`).
- The shared module compiles against Android API 37.1 like the app (Compose 1.13 needs it).
- Step 5: the desktop window can be made as small as 480 x 560. Below 1000 dp the menu lies over the content and the
  search column is narrower; below 720 dp the results and the open PDF take turns ("Back to results"), "Add or label
  PDFs" puts the folders above the PDFs and Settings uses one column. The tablet looks as before.
- Step 6: app icon from design 1 "C-lens": Android adaptive icon (with a themed one-colour layer), the desktop window
  icon, and `.png`/`.ico`/`.icns` for the Linux, Windows and macOS packages. All made from `branding/cramdex-icon.svg`
  by `tools/icon/make_icons.py`. On Linux the window class is `cramdex-Cramdex` and `./gradlew :desktopApp:installLinuxLauncher`
  installs a launcher, so GNOME shows the icon.
- The search column's width can be dragged at its divider, on the PC and on the tablet. It is kept after a restart;
  a double-click or double-tap on the divider brings back the normal width (owner's wish).
- Texts on the desktop say "computer" and "Click" instead of "tablet" and "Tap". The top bar says "Cramdex" (not the
  old name) when no project is open.

### Fixed
- Dark mode did nothing on the PC: the desktop window was drawn without the app theme. Both platforms now use the
  same `CramdexApp` (theme, light or dark, dark PDF pages) around the screens.
- The app stopped (abort inside LiteRT-LM, on the GPU and the CPU) when a prompt held a character outside Unicode's
  basic plane, for example the math letters `𝑥 𝜔` of a formula on a slide, or an emoji in a question. Text for the
  models now goes through `ModelInput.clean`: math letters become plain letters, other such characters are left out.
  Found on the desktop (12 ZeroIF LowIF, page 9). Only the desktop library (`litertlm-jvm`) stops; the Android one
  reads such characters (checked on the Tab S9). The cleaning is in the shared code; search quality on the tablet is
  unchanged (E1, E2, E3c same numbers).

## 0.1 (development builds, December 2026)

Everything below was built in phases and tested on a Galaxy Tab S9.

- **Phase 1, base:** projects, import of files and folders, short display names, labels and folder labels,
  viewer with tabs. PDFium chosen over Android's PdfRenderer (see `docs/measurements/pdf-library-test.md`).
- **Phase 2, search:** FTS5 index (bundled SQLite), OCR for pages without text (ML Kit), synonym list, typo help,
  ranking with a label bonus, highlights, previous and next hit, label filters.
- **Phase 3, comfort:** Settings, light and dark mode, dark PDF pages, bookmarks, ZIP import, Wikipedia button, `.tex` attachments.
- **Phase 4, meaning search:** model download with resume, passages, EmbeddingGemma vectors, combined ranking.
- **Phase 5, written answers:** Gemma 4 E2B on the GPU, answer written word by word with page references, stop button.
- **Search fix (steps 0 to 5):** a test list with 35 questions; highlight fix for rotated pages; stop words and a z-score
  gate; Gemma reads pictures of pages with little text; Gemma checks the best pages; the answer uses only checked pages.
  Engine 3 went from P@5 0.487 / MRR 0.711 to P@5 0.567 / MRR 0.835 (see `docs/measurements/search-test-list.md`).
- **New engine set:** 1 normal search with synonyms, 2 RAG search without a model, 3 checked RAG search, 4 written answer.
- **Synonym list from the PDFs:** the answer model suggests groups; the owner picks them with check boxes.
