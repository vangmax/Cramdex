# Architecture

Cramdex is written in Kotlin with Jetpack Compose. The package is `ch.max.exampdfsearch` (it kept the old name so the
installed app and its data stay in place). A desktop version (Windows, Linux, macOS) is being built.

## Modules

| Module | What is in it |
|---|---|
| `shared/` | Kotlin Multiplatform library with two targets, `android` and `jvm` (desktop). Holds everything with no Android types: query building, ranking, passages, the FTS5 index (`IndexStore`, `androidx.sqlite`, which also runs on the desktop), the model code (`LiteRtEmbedder`, `AnswerService`), page check, picture text rules, display names, ZIP import, model download, viewer math, and `AppLog`. |
| `app/` | The Android app: Room database, import with the system picker and WorkManager, PDFium and ML Kit wrappers, the indexer, and all screens. |
| `tools/desktop-spike/` | The desktop check from plan step 1 (not part of the build). |

Both targets are JVMs, so `shared/src/commonMain` may use JDK classes (`java.io.File`, `java.util.zip`, ...).
LiteRT-LM has the same Kotlin API on Android (`litertlm-android`) and on the desktop (`litertlm-jvm`): the shared code
is compiled against the desktop artifact (`compileOnly`) and each target runs with its own one. The shared code logs
through `AppLog`. Android sends it to logcat with the same tags as before (`AndroidLogSink`, set in `ExamPdfApp`).
The packages below are split across the two modules, with the same package names in both.

## Packages

| Package | What is in it |
|---|---|
| (root) | `ExamPdfApp` (creates and holds all services, lazily), `MainActivity`, `AppSettings` (light/dark), `quietly` helper |
| `data` | Room database: projects, labels, folders, PDFs, tabs, bookmarks, app state; migrations 1 to 5; repositories |
| `domain` | `LabelResolver`: the label a PDF really has (its own, else its folder's) |
| `importer` | System file picker, folder and ZIP scanning, display names (`DisplayNameMaker`), folder labels, copy and hash in the background (`ImportWorker`) |
| `pdf` | `PdfEngine` interface and `PdfiumEngine` (page drawing, text with a box per character), page rotation math, open sessions with a bitmap cache |
| `ocr` | `OcrEngine` and the ML Kit version, for pages with almost no text |
| `search` | The FTS5 index per project (`IndexStore`), reading PDFs into it (`IndexProcessor`), query building, typo help, synonyms, passages, ranking, `RankingConfig` |
| `meaning` | Model download (`ModelManager`, `ModelDownloader`), `Embedder` (EmbeddingGemma through LiteRT-LM), passage vectors, `MeaningWorker` |
| `answer` | Gemma 4 E2B: written answers (`AnswerService`), page check (`PageCheck`, `CheckedSearch`), reading page pictures (`PictureReader`), synonym suggestions (`SynonymWorker`) |
| `ui` | Compose screens: `main` (search column, viewer pane, menu, dialogs, `MainViewModel`), `files` (Add or label PDFs), `settings`, `viewer`, `components`, `theme` |

Most rules are kept in pure Kotlin objects with no Android types (for example `DisplayNameMaker`, `QueryBuilder`,
`Ranker`, `PassageSearch`, `PageCheck`, `AnswerParser`, `SynonymGenerator`, `ViewerMath`), so most unit tests are in
`shared/src/jvmTest` and run on the PC. The few that need Android or Compose types are in `app/src/test`.

## Data on the tablet

Everything is in the app's private storage (`filesDir`):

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

1. **Pick:** `ImportController` takes what the system picker returns. `SourceScanner` walks folders, `ZipImport` unpacks ZIP files.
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
| Runtime | LiteRT-LM, GPU with CPU fallback | LiteRT-LM, GPU, loaded with vision |

Both are downloaded in Settings with resume and an exact size check, then work offline.
**Release order matters:** always close the answer model before the meaning model. The other order crashes the Adreno
GPU driver on the Tab S9 (`ExamPdfApp.deleteModel`).

## Screens

The layout follows the drawings in `ui/screenshots/` and `ui/source/*.dc.html` (sizes, colours and texts are taken from
there). Landscape only. The search column is 388 dp wide and always visible; the menu (264 dp) pushes the content to
the right. All colours are in `ui/theme/Tokens.kt`; label colours have a contrast of at least 4.5:1 (`ContrastTest`).
