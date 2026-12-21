# Development

## Setup

- Android Studio (current version) with its bundled JDK. On the command line, point `JAVA_HOME` at it:
  `export JAVA_HOME=~/AndroidStudio/android-studio/jbr`
- A tablet with USB debugging on. With more than one device connected, choose it with `adb -s <serial>` or
  `export ANDROID_SERIAL=<serial>`.
- Only `arm64-v8a` is built (`app/build.gradle.kts`), because the target device is an arm64 tablet.
- **Version number:** `appVersion` in `gradle.properties` (for example `1.0` or `1.0.1`) is the one version of Cramdex.
  The Android app takes its `versionName` from it and `versionCode` = major × 10000 + minor × 100 + patch (a missing
  patch is 0); the release tag is `v<appVersion>`. Inside the desktop packages it has three numbers (`1.0` → `1.0.0`), because MSI needs them.

## Everyday commands

```bash
./gradlew test             # unit tests on the PC (shared, app and desktopApp)
./gradlew installDebug     # build and install on the tablet; app data is kept
./gradlew lintDebug        # Android lint, report in app/build/reports/lint-results-debug.html
```

Run `./gradlew test` before every commit. The unit tests cover display names, folder labels, label inheritance, query
building, ranking, passages, synonyms, the page check, the answer parser, rotation and viewer math, and colour contrast.

## Desktop version

Needs JDK 22 or newer (Android Studio's JDK 25 works). The Android SDK is not needed for the desktop app.

```bash
./gradlew :desktopApp:run          # downloads PDFium and the OCR data once (fetchNative), then opens the window
./gradlew :desktopApp:test         # PDFium and Tesseract tests
CRAMDEX_HOME=/tmp/cramdex-test ./gradlew :desktopApp:run   # with an empty data folder
./gradlew :desktopApp:installLinuxLauncher   # Linux, once: "Cramdex" in the app overview and its icon on the window
```

`fetchNative` puts PDFium (pdfium-binaries `chromium/8206`, for this system) and `eng`/`deu` tessdata_fast into
`desktopApp/appResources/` (git-ignored). The packed app gets the same files from there.

Two checks run only when asked, on the PC:

```bash
# Imports a folder like the app does and searches with engines 1 and 2; prints times.
CRAMDEX_TEST_PDFS=$PWD/test-pdfs CRAMDEX_CHECK_HOME=/tmp/ui-home ./gradlew :desktopApp:test --tests '*RealImportCheck*'
# Prepares a data folder (meaning data, page pictures; CRAMDEX_SYNONYMS=1 also the synonym list) on this PC's GPU.
CRAMDEX_PREPARE_HOME=/tmp/copy-of-data ./gradlew :desktopApp:test --tests '*PrepareCheck*'
# Reads single page pictures with Gemma: PICTURE=<pdf id>:<page>, PICTURE_GPU=0 for the CPU.
CRAMDEX_PREPARE_HOME=/tmp/copy-of-data PICTURE=38:9 ./gradlew :desktopApp:test --tests '*PictureCheck*'
# The tablet's search test list on a prepared copy: engines 1, 2, 3, 3c (3 with the page check) and 4 (with timed
# written answers). CRAMDEX_EVAL_CPU=1 runs the models on the CPU. Writes search_eval_<engine>_<gpu|cpu>.json.
CRAMDEX_EVAL_HOME=/tmp/copy-of-data CRAMDEX_EVAL_ENGINES=1,2,3c,4 CRAMDEX_EVAL_OUT=/tmp/eval ./gradlew :desktopApp:test --tests '*SearchEvalCheck*'
# The GPU-then-CPU rule with the real models: first with the GPU hidden, then visible (stop the daemon in between,
# so the test JVM gets the new environment).
./gradlew --stop; VK_ICD_FILENAMES=/nonexistent.json CRAMDEX_FALLBACK_HOME=/tmp/copy-of-data CRAMDEX_FALLBACK_STAGE=hidden ./gradlew :desktopApp:test --rerun --tests '*GpuFallbackCheck*'
./gradlew --stop; CRAMDEX_FALLBACK_HOME=/tmp/copy-of-data CRAMDEX_FALLBACK_STAGE=visible ./gradlew :desktopApp:test --rerun --tests '*GpuFallbackCheck*'
# Screenshots of the main screens at several window sizes (CRAMDEX_UI_SIZES=1400x880,860x700,560x760).
CRAMDEX_UI_HOME=/tmp/ui-home CRAMDEX_SHOTS=/tmp/shots ./gradlew :desktopApp:test --rerun --tests '*LayoutShotsCheck*'
# Clicks through the real screens in a 1400 x 880 scene and saves screenshots (no window needed, works on Wayland).
CRAMDEX_UI_HOME=/tmp/ui-home CRAMDEX_SHOTS=/tmp/shots ./gradlew :desktopApp:test --tests '*DesktopUiCheck*'
```

## App icon

`branding/cramdex-icon.svg` (design 1 "C-lens") is the only source. After changing it, run

```bash
python3 tools/icon/make_icons.py   # needs Inkscape and Pillow
```

It writes the Android adaptive icon (`app/src/main/res/mipmap-*`, with a one-colour layer for themed icons and the
background colour in `values/ic_launcher_background.xml`), `desktopApp/icons/cramdex.png|.ico|.icns` for the packages
and `desktopApp/src/main/resources/cramdex-icon.png` for the window. The results are committed, so builds need neither
tool. The SVG keeps two groups, `background` and `foreground`, on the 108 x 108 grid of an adaptive icon; its comment
lists the rules for a new design.

- Tablet: Samsung's launcher keeps the old icon after an update. `adb -s <tablet> shell am force-stop
  com.sec.android.app.launcher` (or a restart) makes it load the new one.
- Linux (GNOME, KDE): the desktop takes a window's icon from the launcher file whose name or `StartupWMClass`
  matches the window class. `Main.kt` names the class `cramdex-Cramdex` (needs `--add-opens java.desktop/sun.awt.X11`),
  which is the name of the launcher file jpackage puts into the .deb. For `./gradlew :desktopApp:run`,
  `./gradlew :desktopApp:installLinuxLauncher` installs `~/.local/share/applications/cramdex-dev.desktop` and the icon.
  Run it again after changing the icon.

## Tests on the tablet

There are two kinds of instrumented tests in `app/src/androidTest`:

- **Tests** (`data`, `importer`, `search`, `pdf`, `answer`, `meaning/MeaningTest`): use their own temporary folders
  and never read the owner's data. Run them all with `./gradlew connectedDebugAndroidTest`.
  **This uninstalls the app at the end, which deletes the imported PDFs and both models.** Re-import and re-download
  in Settings afterwards.
- **Checks** (`checks/`): measuring tools that read the owner's real project 1 and the downloaded models
  (speed, search quality, text boxes, synonym suggestions). Gradle's connected tests skip this package. Run one by hand,
  which keeps all app data:

```bash
./gradlew installDebug installDebugAndroidTest
adb shell "am instrument -w -e class ch.max.exampdfsearch.checks.SearchEvalCheck \
    ch.max.exampdfsearch.test/androidx.test.runner.AndroidJUnitRunner"
adb logcat -d -s SearchEval:I
```

The search test list (`app/src/androidTest/assets/search_test_list.json`) is generated by
`python3 tools/searchtest/make_test_list.py test-pdfs app/src/androidTest/assets/search_test_list.json`.
How it is scored is in [measurements/search-test-list.md](measurements/search-test-list.md). Keep a search change only
if P@5, R@20 and MRR do not get worse and the no-answer questions still show almost no pages.

## Private names

The owner's PDFs never go into the repository (`test-pdfs/` is git-ignored). Where the repository needs their names
(the search test list, measurement notes, tests), it uses neutral ones ("Course_Week6-7.pdf", "Lecturer 2026 09").
`app/src/androidTest/assets/private_pdf_names.json` (git-ignored) maps each real file name to its neutral name; the
tablet and desktop checks and `tools/searchtest/make_test_list.py` use it, so they still work with the real PDFs.
Do not write real PDF names, people's names or a personal email into the repository; commits use
`vangmax@users.noreply.github.com`.

## Test PDFs

`test-pdfs/` holds the owner's course PDFs. It is git-ignored and must never be committed. A copy is on the tablet in
`Download/test-pdfs` for importing.

## Rules and pitfalls

- `REQUIREMENTS.md` is the source of truth for behaviour, `ui/` for layout. Requirement ids (I5, S6, R2, ...) are
  quoted in code comments.
- Search, import and viewing must work in flight mode. No analytics, accounts or cloud services.
- App texts are in simple English and never use the word "AI".
- All ranking numbers live in `search/RankingConfig.kt`. Change them there and measure with `SearchEvalCheck`.
- Database: change Room tables only with a new migration in `data/Migrations.kt` and a new schema file in
  `app/schemas/` (exported by the build). The search index (`index.db`) changes itself on open (`IndexStore`).
- PDFium returns U+FFFE for unknown glyphs, SQLite stores U+FFFD: compare page text with `Words.sameText`.
- Close the answer model before the meaning model, never the other way round (GPU driver crash).
- Never give LiteRT-LM text with characters outside the BMP (math letters, emoji): the desktop library calls abort(). Use `ModelInput.clean`.
- Gradle does not see environment variables as a change: a check run again with other `CRAMDEX_*` values is skipped
  as up to date. Use `--rerun` (only that task), and read the output in `desktopApp/build/test-results/test/*.xml`.
- A copy of a data folder may link `models` to the real one. Never delete such a copy with a recursive delete that
  follows links (Kotlin's `deleteRecursively`); remove the link first.
- A native abort leaves no Java trace. Run the check with plain `java` (classpath from `./gradlew :desktopApp:printTestClasspath`) under `gdb` to see where it stops.
- Both models loaded together use about 4 GB. The answer service checks free memory before it loads.
- Do not send the Back or Search key over adb while the app is open: it opens the browser.
- Errors in clean-up steps (closing files, models, rollbacks) are ignored with `quietly { }`.

**Social preview** (the picture GitHub shows when the link is shared): `python3 tools/icon/make_social_preview.py`
makes `branding/social-preview.png` (1280 × 640) from the icon; upload it on github.com under Settings → General →
Social preview. Make it again after changing the icon.

## README pictures

The pictures in `docs/images/` come from the real desktop app on a made-up demo course, never from the owner's PDFs.

```bash
tools/demo-pdfs/make_demo_pdfs.sh        # the demo course (LaTeX sources in tools/demo-pdfs/src) into tools/demo-pdfs/out/
H=/tmp/cramdex-demo; mkdir -p $H && ln -s ~/.local/share/Cramdex/models $H/models   # models only linked
CRAMDEX_TEST_PDFS=$PWD/tools/demo-pdfs/out CRAMDEX_CHECK_HOME=$H ./gradlew :desktopApp:test --tests '*RealImportCheck*' --rerun
CRAMDEX_PREPARE_HOME=$H ./gradlew :desktopApp:test --tests '*PrepareCheck*' --rerun
CRAMDEX_README_HOME=$H CRAMDEX_SHOTS=docs/images ./gradlew :desktopApp:test --tests '*ReadmeShotsCheck*' --rerun
```

Stop the Gradle daemon between the steps (`./gradlew --stop`) so the test JVM gets the new environment. The folder
`$H` links the real models: never delete it with `rm -r` while the link is in it.

## Releases

The repository is public on github.com (`origin`, github.com/vangmax/Cramdex), and GitHub Actions there builds all
packages (`.github/workflows/release.yml`). The first copy on the school's GitHub server (remote `zhaw`) is no longer
updated. Every push of `main` runs the tests and builds every package as a trial (Actions → the run → Artifacts).

To release:

1. Set `appVersion` in `gradle.properties`, add the version to `CHANGELOG.md`, commit, and push.
2. Wait until the trial build of that commit is green.
3. `git tag v1.2.3 && git push origin v1.2.3`. The workflow checks that the tag matches `appVersion`, then makes
   the release "Cramdex 1.2.3" (APK, `.msi`, `.deb`, AppImage, `SHA256SUMS.txt`, notes from `.github/release-notes.md`)
   and the pre-release "Cramdex 1.2.3 for macOS (not tested)" (`.dmg`, tag `v1.2.3-macos`).

| Package | Built on | Notes |
|---|---|---|
| Android APK | ubuntu-24.04 | arm64 only; signed with the release key |
| Windows `.msi` | windows-2025 | per-user install, fixed `upgradeUuid` (never change it), not signed |
| Linux `.deb`, AppImage | ubuntu-22.04 | the older system gives the .deb dependency names that also exist on newer ones; the AppImage is `createDistributable` packed by appimagetool (not in the same Gradle call as `packageDeb`) |
| macOS `.dmg` | macos-15 | Apple silicon only (LiteRT-LM has no Intel Mac library), not signed |

**Android release key.** `~/Cramdex-release-key/` on the owner's PC (keystore, password, base64 copy), never in the
repository. **Back it up**: without it no later APK can update an installed release. The workflow gets it from two
repository secrets on github.com: `CRAMDEX_KEYSTORE_BASE64` (the base64 file) and `CRAMDEX_KEYSTORE_PASSWORD`.
A signed APK locally: `CRAMDEX_KEYSTORE=<jks> CRAMDEX_KEYSTORE_PASSWORD=<password> ./gradlew :app:assembleRelease`.
The release APK and the debug build (`installDebug`) have different keys and cannot replace each other.

**Desktop packages locally** need a JDK with `jpackage` (Android Studio's has none):
`CRAMDEX_PACKAGE_JDK=<full JDK 25> ./gradlew :desktopApp:packageDeb` (or `packageMsi`, `packageDmg`). The Java modules
in the package come from `:desktopApp:suggestRuntimeModules`; after new libraries, check that list again.

## Repository layout

```
shared/              code for both platforms: logic, database (schemas/), screens, tests (src/jvmTest)
app/                 the Android app (src/main, src/test, src/androidTest)
desktopApp/          the desktop app (Windows, Linux, macOS)
.github/             the release workflow and the release notes
docs/                architecture, development, measurements, history (the first prompt)
tools/               PC scripts: search test list generator, handwriting test, icon and preview generator, demo PDFs
branding/            the app icon (one SVG; tools/icon/make_icons.py makes all icon files from it)
ui/                  design drawings: screenshots and HTML
third_party/         licences of bundled fonts
REQUIREMENTS.md      the requirements for version 1
CLAUDE.md            short rules for Claude Code, which wrote the code
```
