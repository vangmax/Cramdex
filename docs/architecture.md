# Architecture

Cramdex is written in Kotlin with Jetpack Compose. The package is `ch.max.exampdfsearch` (it kept the old name so the
installed app and its data stay in place). A desktop version (Windows, Linux, macOS) is being built.

## Modules

| Module | What is in it |
|---|---|
| `shared/` | Kotlin Multiplatform library with two targets, `android` and `jvm` (desktop). Holds almost everything: the Room database (driver mode), import, the indexer, search and ranking, the FTS5 index, the model code, the background job bodies (`AppContainer`), and all Compose screens with `MainViewModel`. Compose Multiplatform 1.13; the app font is a Compose resource. |
| `app/` | The Android app: `AndroidPlatform` (PDFium wrapper, ML Kit OCR, the system file picker through content URIs, SharedPreferences), `AndroidJobs` (WorkManager workers that call the shared job bodies), `AndroidPlatformUi`, `MainActivity`. |
| `desktopApp/` | Cramdex for Windows, Linux and macOS: `DesktopPlatform` (PDFium through Java's Foreign Function API, Tesseract OCR, plain file paths, a properties file), `DesktopJobs` (coroutines), `DesktopPlatformUi` (system file dialogs), and the window (`Main.kt`). |
| `tools/desktop-spike/` | The desktop check from plan step 1 (not part of the build). |

Both targets are JVMs, so `shared/src/commonMain` may use JDK classes (`java.io.File`, `java.util.zip`, ...).
LiteRT-LM has the same Kotlin API on Android (`litertlm-android`) and on the desktop (`litertlm-jvm`): the shared code
is compiled against the desktop artifact (`compileOnly`) and each target runs with its own one. The shared code logs
through `AppLog`. Android sends it to logcat with the same tags as before (`AndroidLogSink`); the desktop prints it.

### What each platform gives (`shared/.../platform/Platform.kt`)

| Interface | Android | Desktop |
|---|---|---|
| `Platform` | private app storage, `AppDatabase.create` with `AndroidSQLiteDriver` | data folder (below), `BundledSQLiteDriver` |
| `PdfEngine` | `PdfiumEngine` (io.legere:pdfiumandroid) | `PdfiumDesktopEngine` (pdfium-binaries through FFM; one lock for all documents) |
| `OcrEngine` | ML Kit, Latin script | Tesseract 5 (bytedeco), English and German "fast" data; confidence divided by 100 |
| `SourceAccess` | content URIs, persistable read permission until copied | file paths |
| `KeyValueStore` | SharedPreferences `settings` | `settings.properties` |
| `Jobs` | WorkManager, same job names and worker classes as before | coroutines, one job per name; what is left runs again at the next start |
| `PlatformUi` | activity result launchers, network callback, back gesture | `FileDialog` / `JFileChooser`, browser; always "online" |

Page pictures are Compose `ImageBitmap`s on both platforms (`toPng()` and `release()` are `expect` functions).
The worker classes on Android keep their old names, because WorkManager stores them with saved jobs.
Every long press in the shared screens also reacts to a right click (`ui/components/RightClick.kt`,
`Modifier.onRightClick`), so the PC needs no extra menu. Today that is the project row in the menu (Rename, Delete).

## Packages

| Package | What is in it |
|---|---|
| (root) | `AppContainer` (creates and holds all services, lazily, and the job bodies), `AppSettings` (light/dark), `quietly` helper; on Android `ExamPdfApp` and `MainActivity` |
| `data` | Room database: projects, labels, folders, PDFs, tabs, bookmarks, app state; migrations 1 to 5; repositories |
| `domain` | `LabelResolver`: the label a PDF really has (its own, else its folder's) |
| `importer` | Folder and ZIP scanning, display names (`DisplayNameMaker`), folder labels, copy and hash in the background (`ImportProcessor`) |
| `pdf` | `PdfEngine` interface (page drawing, text with a box per character), page rotation math, open sessions with a picture cache |
| `ocr` | `OcrEngine`, for pages with almost no text (ML Kit on Android, Tesseract on the desktop) |
| `search` | The FTS5 index per project (`IndexStore`), reading PDFs into it (`IndexProcessor`), query building, typo help, synonyms, passages, ranking, `RankingConfig` |
| `meaning` | Model download (`ModelManager`, `ModelDownloader`), `Embedder` (EmbeddingGemma through LiteRT-LM), passage vectors |
| `answer` | Gemma 4 E2B: written answers (`AnswerService`), page check (`PageCheck`, `CheckedSearch`), reading page pictures (`PictureReader`), synonym suggestions (`SynonymSuggestionStore`) |
| `platform` | The interfaces each platform fills in (table above) |
| `ui` | Compose screens (shared): `main` (search column, viewer pane, menu, dialogs, `MainViewModel`), `files` (Add or label PDFs), `settings`, `viewer`, `components`, `theme` |

Most rules are kept in pure Kotlin objects with no Android types (for example `DisplayNameMaker`, `QueryBuilder`,
`Ranker`, `PassageSearch`, `PageCheck`, `AnswerParser`, `SynonymGenerator`, `ViewerMath`), so most unit tests are in
`shared/src/jvmTest` and run on the PC. `desktopApp/src/test` tests PDFium and Tesseract on the PC.

## Data on the tablet and the PC

Everything is in the app's private storage (`filesDir`) on the tablet. On the PC the same layout is in
`~/.local/share/Cramdex` (Linux), `%LOCALAPPDATA%\Cramdex` (Windows) or `~/Library/Application Support/Cramdex`
(macOS); `CRAMDEX_HOME` sets another folder.

```
app database (Room)            projects, labels, folders, PDFs, tabs, bookmarks
projects/<id>/pdfs/            the copied PDFs (the originals are never touched)
projects/<id>/index.db         FTS5 search index of the project (a separate SQLite file, bundled SQLite)
projects/<id>/synonyms.txt     the owner's synonym list
projects/<id>/synonym_suggestions.json   model suggestions waiting for review
models/                        the two downloaded models (*.litertlm)
```

`index.db` holds `page_fts` (page text and picture text), `page_info`, `ocr_words` (word boxes of OCR pages),
`vocab` (for typo help), `passage_fts` and `passage_rows` (60-word passages for engines 2 to 4), `passage_vec` and
`passage_done` (meaning vectors), and `picture_done`. It is built with plain SQL because Room supports only FTS3/4,
and Android's own SQLite has no FTS5. Because it is a separate file, changing it never needs a Room migration.

## Import and reading

1. **Pick:** `ImportController` takes what the system picker returns. `SourceAccess.scanTree` walks folders, `ZipImport` unpacks ZIP files.
2. **Queue:** `ImportRepository` writes one "queued" row per PDF at once, with folder, display name and label, so the names show right away.
3. **Copy:** `ImportWorker` (WorkManager, so it survives a restart) copies each PDF while computing its SHA-256,
   skips duplicates, and checks with `PdfProbe` that it opens (damaged and password-protected files get a message).
4. **Index:** `IndexProcessor` reads every page with PDFium. A page with fewer than 25 letters is drawn and read with ML Kit OCR.
5. **Models (optional):** once both models are present, `MeaningWorker` makes vectors for new pages, then lets
   `PictureReader` have Gemma describe pages with little text (stored as "picture text"), then makes vectors for those too.

## Search

```
query ──► QueryBuilder (words, stop words, typos, synonyms, FTS5 syntax)
            │
            ├─ engine 1: page_fts ──► Ranker ──────────────────────────────┐
            └─ engines 2-4: passage_fts ──► PassageSearch (BM25 x cover²)  │
                    │                                                      │
                    └─ engines 3-4: + meaning hits (Embedder, cosine,      │
                       z-score gate) ──► CheckedSearch: Gemma checks the   │
                       best 20 pages, checked pages get a bonus            │
                                                                           ▼
                                                     label bonus, filters, result list
                                                                           │
                                     engine 4: AnswerService writes from the checked pages
```

- `SearchService` runs the index part; `MainViewModel` puts the steps together and keeps the screen state.
- All tuning numbers (weights, gates, bonuses, limits) are in `search/RankingConfig.kt`.
- Engines 1 and 2 never load a model. If a model is missing, low on memory or fails, engines 3 and 4 fall back to
  engine 2 and show a short message.
- Highlights: the viewer marks the same FTS5 match in the page text and maps it to character boxes (PDF text) or word
  boxes (OCR pages), turned for rotated pages by `PageRotation`.

## Models

| | Meaning model | Answer model |
|---|---|---|
| Model | EmbeddingGemma 2 text 270M | Gemma 4 E2B (instruction tuned) |
| Size | about 165 MB | about 2.5 GB |
| Used for | passage and question vectors | page check, written answers, picture text, synonym suggestions |
| Runtime | LiteRT-LM, GPU with CPU fallback | LiteRT-LM, GPU with CPU fallback, loaded with vision (on the CPU too) |

Both are downloaded in Settings with resume and an exact size check, then work offline.

**GPU or CPU (`meaning/GpuChoice.kt`).** Each model tries the GPU first: Vulkan on Linux, DirectX 12 on Windows (Mac not
tested) and the tablet GPU on Android, so it does not depend on the card maker. If loading or running on the GPU throws, the
model uses the CPU and `GpuChoice` saves that in the settings store (`gpu_off_meaning`, `gpu_off_answer`), so the
next start does not try the GPU again. Some GPU failures stop the whole process inside the native library instead of
throwing. So `gpu_loading_<model>` is saved before a GPU load and removed after it; if it is still there at the next
start, that start uses the CPU. Settings then says the models use the processor and offers "Try the graphics card
again" (`AppContainer.tryGpuAgain`). On Android the settings are written with `commit()` so the mark is on disk
before a possible stop.
**Release order matters:** always close the answer model before the meaning model. The other order crashes the Adreno
GPU driver on the Tab S9 (`ExamPdfApp.deleteModel`).

## Screens

The layout follows the drawings in `ui/screenshots/` and `ui/source/*.dc.html` (sizes, colours and texts are taken from
there). Landscape only. The search column is 388 dp wide and always visible; the menu (264 dp) pushes the content to
the right. All colours are in `ui/theme/Tokens.kt`; label colours have a contrast of at least 4.5:1 (`ContrastTest`).

**Smaller windows (desktop, `ui/main/WidthClass.kt`).** The tablet in landscape is about 1080 dp wide and always gets
the layout above. A desktop window can be made as small as 480 x 560:

| Window width | Main screen | Add or label PDFs | Settings |
|---|---|---|---|
| 1000 dp and more | as on the tablet | as on the tablet | two columns |
| 720 to 999 dp | menu lies over the content (click beside it to close); search column 340 dp | folders 220 dp, buttons below the text | two columns |
| below 720 dp | one pane: the results, or the open PDF with "Back to results" | folders above the PDFs | one column |

**Search column width.** On the tablet and in wide and medium windows, the divider between the search column and the
PDF can be dragged (`ui/components/ResizeHandle.kt`, an invisible 12 dp grip over the line; a left-right arrow pointer
on the PC). The column stays between 300 dp and the window width minus 360 dp for the PDF. The width is saved in the
app settings (`searchWidthDp`, `AppSettings`); a double-click or double-tap goes back to the layout's own width.

The PDF table needs 640 dp and scrolls sideways when it has less. The viewer's buttons already scroll sideways.

**Words.** `platform/DeviceWords` gives "tablet"/"Tap" on Android and "computer"/"Click" on the desktop; shared texts
use it instead of writing the tablet words. A right click does what a long press does (`ui/components/RightClick.kt`).
