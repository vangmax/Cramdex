# Cramdex

> **All code in this repository was generated with Claude (Anthropic).**
> None of it was written by me. I wrote the requirements, tested the app on my tablet and decided what to keep.

Cramdex searches your own lecture PDFs during an exam, with no internet needed. It runs on Android tablets and on
Windows and Linux PCs (a macOS version is an untested pre-release). Type a term, see the matching pages within
seconds, and open the right page with one tap or click.

![Search and viewer](ui/screenshots/1-search.png)

*(Design drawing. The real app uses the same layout.)*

## What it does

- **Projects:** one per exam, each with its own PDFs, labels, synonym list and search engine.
- **Import:** single files, whole folders with subfolders, or a ZIP file. Long file names get short display names
  automatically, and folders named "Slides", "Script", "Exams" and so on get their label automatically.
- **Reading:** text pages go straight into a full-text index. Scanned pages and image-only slides are read with
  on-device text recognition (OCR). This runs in the background and continues after a restart.
- **Four search engines**, chosen per project in Settings:
  1. **Normal search with synonyms.** Searches while you type. Finds exact words, plurals, small typos and your synonym groups.
  2. **RAG search, no model.** Ranks short passages by how well and how close together the words fit. Also searches text read from page pictures.
  3. **RAG search, PDF pages only.** Like 2, plus pages with the same meaning. A language model on the device checks which pages really fit.
  4. **Full RAG search, written answer.** Like 3, plus a short written answer with page references you can tap.
- **Viewer:** tabs (one per PDF), zoom, highlighted hits, previous and next hit, bookmarks, and dark mode with optional dark pages.
- **Synonyms:** your own groups (`aliasing = foldover, spectral folding`), abbreviations found in the PDFs, and an
  optional list suggested by the model. Nothing is added until you accept it.
- **Offline:** search, import and viewing all work in flight mode. There are no accounts, no analytics and no cloud services.

Engines 3 and 4 need two models that you download once in Settings (about 165 MB and 2.5 GB). Engines 1 and 2 need no download.

## Requirements

- An Android tablet with Android 13 (API 33) or newer and an arm64 CPU. The app is built and tested on a Samsung Galaxy Tab S9, in landscape.
- For engines 3 and 4: about 3 GB of free storage and 8 GB of RAM or more.

**PC (Windows or Linux, 64-bit x86):**
- 8 GB of RAM or more for engines 3 and 4 (both models together use about 4 GB).
- The models use the graphics card through Vulkan (Linux) or DirectX 12 (Windows), from any maker. If that does not
  work, they use the processor; Settings then says so. Tested on Linux with an AMD Radeon 680M.
- macOS (Apple silicon or Intel): pre-release, built but not tested.

## Install

Download the file for your system from the **Releases** page of this repository; the release notes say which file
to take and how to install it. The macOS version is a separate pre-release and not tested.

## Build from the source code

```bash
git clone https://github.com/vangmax/Cramdex.git
cd Cramdex
export JAVA_HOME=/path/to/android-studio/jbr   # the JDK that comes with Android Studio
./gradlew test installDebug                     # runs the unit tests, then installs on the connected tablet
```

Or open the folder in Android Studio and press Run. More details are in [docs/development.md](docs/development.md).

**PC version from the source code** (JDK 22 or newer, no Android SDK needed):

```bash
./gradlew :desktopApp:run        # Linux and macOS; on Windows: .\gradlew.bat :desktopApp:run
```

The first start downloads PDFium and the OCR data (about 15 MB). The data lives in `~/.local/share/Cramdex` (Linux),
`%LOCALAPPDATA%\Cramdex` (Windows) or `~/Library/Application Support/Cramdex` (macOS). On Linux,
`./gradlew :desktopApp:installLinuxLauncher` once adds Cramdex to the app overview with its icon.
The install packages are built by GitHub Actions (`.github/workflows/release.yml`).

## First use

1. Open the menu (top left), create a project and choose **Add or label PDFs**.
2. Import a folder, files or a ZIP file. Wait until each PDF says it is ready (you can already search the ready ones).
3. Optional: in **Settings**, download the models and choose engine 3 or 4.
4. Before the exam, switch on flight mode and check that a search works.

## Documentation

- [REQUIREMENTS.md](REQUIREMENTS.md): what the app must do (the source of truth for behaviour)
- [docs/architecture.md](docs/architecture.md): how the code is organised and how data flows
- [docs/development.md](docs/development.md): building, testing and measuring on the tablet
- [docs/measurements/](docs/measurements/): speed and quality measurements on the Tab S9 and a Linux PC
- [CHANGELOG.md](CHANGELOG.md): what changed in each version
- `ui/`: the design drawings (screenshots and HTML) the screens were built from

## License

The code is under the [MIT License](LICENSE): use, change and share it freely, as long as you keep the copyright notice.
The Atkinson Hyperlegible font is under the SIL Open Font License ([third_party/](third_party/)).
The downloaded models (EmbeddingGemma, Gemma 4) are not part of this repository and come with their own terms from Google.
