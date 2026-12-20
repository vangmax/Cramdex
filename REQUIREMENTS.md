# Cramdex: requirements for version 1

## 1. Goal
The owner is a student. In an exam he types a term, sees the matching PDF pages in seconds and opens the right page with one tap. Some exams forbid WLAN, so everything used during an exam works offline. Import and setup happen at home, with internet.

**Typical project:** 20 to 40 PDFs, 500 to 1000 pages, all in English. Formulas are typeset with LaTeX. Handwriting on slides is not important.

**Not in version 1:** writing or highlighting in PDFs, OneDrive sync, handwriting search, search by formula image, phones, portrait mode, Play Store release.

## 2. Projects
- P1. One project per exam. Create, rename and delete projects. Deleting asks for confirmation.
- P2. Each project has its own PDFs, synonym list, search engine, label order, bookmarks and open tabs.
- P3. On start, the app opens the last project with its last tabs and pages.

## 3. Import
- I1. Import single files, several files, a whole folder with its subfolders, or a ZIP, through the Android system file picker.
- I2. OneDrive: the owner can pick files through the system picker if the OneDrive app offers them there. No Microsoft login in this app. If whole folders cannot be picked there, the owner downloads the folder first and imports it from the tablet.
- I3. Copy every PDF into the app's private storage. The original is never changed and is not needed afterwards.
- I4. Keep the folder structure. If a folder name matches a label (for example "Slides" or "Old exams"), set that label for the folder automatically.
- I5. Reading runs in the background and continues after the app is closed or restarted. Show the progress for each PDF ("Reading page 8 of 20"). PDFs that are ready can be searched at once.
- I6. If the same file is imported twice in one project (same content hash), skip it and say so.
- I7. Damaged or password-protected PDFs show a clear message and do not stop the other files.
- I8. Optional `.tex` import: a `.tex` file can be attached to a PDF. Its text, formulas included, is searchable and a hit opens that PDF. Use SyncTeX or text matching only if it is simple; otherwise open the first page.

### Display names
PDFs often have very long file names. The owner does not need to rename them before import.
- N1. Make a short display name automatically:
  1. Remove the file extension and turn `_` and `-` into spaces.
  2. Remove words that occur in the names of all files of the same folder, if the folder has at least 3 files.
  3. Remove version words such as `v2`, `final`, `copy`. Turn `W03` into `03`.
  4. If the result is empty or already used in this project, keep more of the original name.
- N2. Example: `SP_HS26_W03_Lecture_Slides_Sampling_and_Reconstruction_v2_final.pdf` becomes `03 Sampling and Reconstruction`.
- N3. The owner can change the display name at any time. The original file name stays stored and visible in small text on the "Add or label PDFs" screen.
- N4. Everywhere else the app shows the display name. If it is too long, results show up to 2 lines and tabs cut it with "…".

## 4. Labels
- L1. Default labels, in this order: Formulas, Slides, Script, Exercises, Exams. The owner can add, rename, recolour and delete labels.
- L2. A label can be set for a **whole folder**. All PDFs in it use that label, including PDFs added later.
- L3. A single PDF can have a different label than its folder. "Same as folder" puts it back.
- L4. Every label has a colour with an edge and a lighter fill. The **PDF name is written in the normal text colour inside a rounded box** with this edge (2 dp) and fill, in search results, in the menu, on the "Add or label PDFs" screen and on the page references of written answers. The filter buttons and the line on top of the tabs use the edge colour. The label is also always written as text, so colour is never the only sign.

| Label | Edge, light | Fill, light | Edge, dark | Fill, dark |
|---|---|---|---|---|
| Formulas | `#B3263A` | `#FBE6E9` | `#FF9AA5` | `#4A2229` |
| Slides | `#1B5FB5` | `#E3EDFB` | `#8FC0FF` | `#1E3554` |
| Script | `#17705A` | `#DFF2EC` | `#7FD6BC` | `#1B4036` |
| Exercises | `#7D3BA0` | `#F1E6F7` | `#D9A8F5` | `#3D2A4C` |
| Exams | `#9A5200` | `#FBEBDA` | `#F2B56B` | `#4A3416` |

For new labels, offer 5 more colours with a contrast of at least 4.5:1 in both modes.

## 5. Search
The owner chooses one of four engines in the settings, per project. The default is engine 1. (New order of 2026-12-19: the old engines 1 and 2 are now engine 1.)

| | Name in the app | Finds | Starts |
|---|---|---|---|
| 1 | Normal search with synonyms | Exact words, plurals and small typos, in normal and scanned pages, plus the words of the owner's synonym list | While typing |
| 2 | RAG search, no model | Short passages (about 60 words) ranked by how well and how close together the words fit, in the page text and the picture text. One result per page. No model at search time | On "Search" |
| 3 | RAG search, PDF pages only | Like 2, plus pages with the same meaning, and the answer model checks which pages fit | On "Search" |
| 4 | Full RAG search, written answer | Like 3, plus a short written answer from the checked pages | On "Search" |

- S1. Engine 1 searches after a 200 ms typing pause. Engines 2 to 4 wait for the Search button or the keyboard's search key.
- S2. A result shows the display name in its coloured box (L4), the page number, the label, and a text passage with the match highlighted. If it was found by a synonym or by meaning, say so.
- S3. One result per page. Several matches on a page are one result.
- S4. A filter row shows "All" and every label. One filter is active at a time.
- S5. Tapping a result closes the keyboard and opens the page in the viewer. The result list stays visible.
- S6. Engines 1 and 2 must never load or call a model. (Engine 2 searches the picture text that the answer model wrote at import, if there is one.)
- S7. "Look up on Wikipedia" opens the search term in the browser. Disable it without a connection, and hide it while the keyboard is open.
- S8. No hits: show what the owner can try next (spelling, other label, other engine).

### Synonym list
- Y1. The owner writes groups of equal words, for example `aliasing = foldover, spectral folding`. A group works in all directions and may contain phrases.
- Y2. Import and export the list as a text file with one group per line, so it can be written on a PC and reused in other projects.
- Y3. The app suggests abbreviations found in the PDFs, for example "Fast Fourier Transform (FFT)". They are added only after the owner accepts them.
- Y4. (2026-12-19) "Create list from PDFs": the answer model suggests groups for the about 150 main terms of the PDFs (abbreviations, firm two-word phrases, other terms; names and everyday words left out), with the German word. English words are kept only if they stand in the PDFs, and full forms only if they fit the letters of the abbreviation. Runs in the background (about 1 minute for 936 pages). The owner picks the groups with check boxes; nothing is added by itself. After an import the app offers it once per project, while the list is empty.

### Ranking
The label order is a **bonus**, not a strict sort: a clearly better match from a lower label still wins.
1. Normalise the scores to 0…1 for each search: keyword score (engine 1: page; engines 2 to 4: best passage, see the table) and, for engines 3 and 4, meaning score.
2. `relevance` = keyword score (engines 1 and 2), or `0.5 * keyword + 0.5 * meaning` (engines 3 and 4). A synonym match counts 0.8 of an exact match.
3. `final = relevance + bonus`, with the bonus by label position: `0.10, 0.075, 0.05, 0.025, 0`. Labels after the fifth get 0.
4. Keep all these numbers as named constants in one file, `RankingConfig.kt`, so the owner can tune them.

The label order can be changed in the settings. Results update at once.

### Full RAG search (engine 4)
- R1. Show the found pages first. The written answer appears above them, word by word, while it is being written.
- R2. Use only the text of the 3 to 5 best passages. Give every statement a page reference. A reference is a button that opens the page.
- R3. At most about 80 words. If the passages do not contain the answer, say "Not found in your PDFs".
- R4. A stop button ends the writing. A new search stops it too.
- R5. Always show: "Written from these pages. Check them before you use it."
- R6. If the model is missing, the memory is too low or it fails, the search still works like engine 2 and a short message explains why.

### Model download
- M1. The models are not part of the app file. The settings offer the download of the meaning model and the answer model separately, with size, progress and resume.
- M2. An engine whose model is missing can be selected only after the download. Engines 1 and 2 need no download; engines 3 and 4 need both models. Deleting a model moves projects on engine 3 or 4 to engine 2.
- M3. After the model for engine 3 is loaded, compute the missing data for all PDFs in the background and show the progress.

## 6. PDF viewer
- V1. Read only. Scroll through the pages, zoom with two fingers and with + and −, go to a page number.
- V2. Tabs: several PDFs open at once, **one tab per PDF**. A hit in an open PDF switches to its tab and jumps to the page. Each tab remembers page and zoom. Tabs scroll sideways if there are many.
- V3. The matching words are highlighted on the page. "Previous hit" and "Next hit" go through the result list.
- V4. Bookmark a page. Bookmarks are listed in the menu under the PDFs.
- V5. Dark mode keeps PDF pages white by default. A setting turns the pages dark.

## 7. Screens
| Image | Screen | Important |
|---|---|---|
| `1-search` | Search and viewer | Search column 388 dp wide, always visible; viewer fills the rest |
| `2-menu-open` | Menu | 264 dp, opened and closed with the top left button; pushes the content to the right; holds projects, PDFs, "Add or label PDFs" and **Settings** |
| `3-typing` | With on-screen keyboard | The content shrinks, the keyboard never covers search field or results |
| `4-dark-mode` | Dark mode | |
| `5-settings` | Settings | Engine, synonyms, label order, light or dark, dark PDF pages; add the model downloads here |
| `6-add-and-label-pdfs` | Add or label PDFs | Folders on the left, PDFs of the chosen folder on the right, label for the whole folder on top |
| `7-full-rag-answer` | Full RAG search | Answer above the results |

- U1. Landscape only, 1280 x 800 dp. Use the real window size, so it also works if the display scaling is different.
- U2. Font: Atkinson Hyperlegible, packed inside the app. Touch targets at least 44 dp. Text contrast at least 4.5:1.
- U3. Colour is kept for labels and search matches. Everything else is neutral.
- U4. The screenshots were made without the final font, so text can be slightly wider or narrower in the app.

## 8. Technical starting points
| Part | Proposal | Note |
|---|---|---|
| App | Kotlin, Jetpack Compose, minSdk 33 | One module is enough |
| Database | SQLite with FTS5, bundled with the app | The SQLite of Android may lack FTS5. Room's FTS annotations cover FTS3/4 only, so write the FTS5 queries in SQL |
| Plurals and typos | FTS5 `porter` tokenizer; for words without a hit, look for close words in the index (edit distance 1 to 2) | |
| PDF display and text positions | Compare `androidx.pdf` with a PDFium wrapper in phase 1 | Needs text with positions, for highlighting |
| OCR | ML Kit Text Recognition v2, Latin, **bundled** version | Only for pages with almost no text inside. Store word positions and mark pages with poor results as "hard to read" |
| Meaning search | EmbeddingGemma 2, text only, through LiteRT-LM | About 165 MB. Compute page passages at import, only the question during search |
| Vector search | Simple cosine comparison over all passages | With about 1000 pages no vector database is needed |
| Written answers | Gemma 4 E2B through LiteRT-LM | About 2.6 GB. The Tab S9 has 8 or 12 GB RAM, so measure the memory first |
| Background work | WorkManager | |

Split page text into passages of about 150 to 250 words with a small overlap, never across two pages, so that every passage has exactly one page number.

## 9. Speed targets on the Tab S9
Test with 40 PDFs and 1000 pages, in flight mode. These are targets to measure, not measured values.

| What | Target |
|---|---|
| Engines 1 and 2: results visible | under 0.5 s |
| Engine 3: results visible | under 2 s, never over 10 s |
| Engine 4: pages visible | under 2 s |
| Engine 4: complete answer | under 10 s if possible; report the measured time |
| Open a page from a result | under 1 s |

If engine 4 cannot reach 10 s, keep it, show the pages first and tell the owner the measured time.

## 10. Phases
Status 2026-12-19: all 5 phases are built and tested on the tablet, followed by the search fix and the new engine set (see CHANGELOG.md). The ranking now also uses a z-score gate for meaning-only pages and a bonus for pages the answer model checked; all numbers are in `RankingConfig.kt`.

1. **Base:** projects, import from files and folders, display names, labels with folder labels, viewer with tabs. Check PDF libraries on 3 real PDFs of the owner.
2. **Search 1 and 2:** text, OCR, index, synonyms, ranking, highlighting, filters. *From here the app can be used in an exam.*
3. **Comfort:** settings, dark mode, bookmarks, ZIP, Wikipedia button, `.tex`.
4. **Search 3:** model download, passages, meaning search, combined ranking.
5. **Search 4:** written answers with page references. Start with a small speed and memory test on the tablet before building the screen.

## 11. Acceptance tests
1. Import a folder with subfolders "Slides" and "Script" in flight mode. Both get their labels without any typing.
2. Set the label of a folder with 4 PDFs to "Exercises". All 4 change colour, except one that has its own label.
3. The 4 long file names of one lecture series get short, different display names. Renaming one does not change the file.
4. With `aliasing = foldover` in the list, engine 1 finds a page that says only "foldover". Without the list it does not.
5. A scanned PDF without text is found with engine 1.
6. Move "Script" to the first place. With equally good matches, the script now comes first. A much better match from "Exams" still wins.
7. Open 5 hits from 3 PDFs. There are exactly 3 tabs.
8. Close the app while it reads a PDF and open it again. Reading continues.
9. Restart the tablet in flight mode. Engines 1 to 4 all work, if their models were downloaded before.
10. Delete the models. Engines 1 and 2 still work.

## 12. Desktop version
Decided by the owner in December 2026. The tablet rules above stay; this section adds what is different on a PC.

- **Platforms:** Windows and Linux are release 1.0 and tested by the owner. macOS is a pre-release (0.1), built but not
  tested. Android and the desktop share one version number.
- **Same app:** all four engines, the same screens, texts and data model. Words that name the device say "computer"
  and "Click" instead of "tablet" and "Tap".
- **Models:** they try the graphics card first and use the processor when it fails, on any PC, not only one maker.
  The choice is kept; Settings says when the processor is used and offers to try the graphics card again.
- **Mouse:** a right click does what a long press does on the tablet.
- **Window:** can be resized down to 480 × 560. Below 1000 dp the menu lies over the content; below 720 dp only the
  results or the PDF is shown, with "Back to results". The width of the search column can be dragged on both
  platforms and is kept; a double-click or double-tap on the divider resets it.
- **Icon:** design 1 "C-lens" (`branding/cramdex-icon.svg`), on Android and in the desktop window and packages.
- **Offline:** as on the tablet. The only network use is the optional model download and the Wikipedia button.
