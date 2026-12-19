# PDF library test (phase 1)

Date: 2026-12-15. Device: Samsung Galaxy Tab S9 (SM-X710), Android 16. 53 real PDFs (96 MB): lecture slides (LaTeX and image-only),
a formula collection, lecture notes (144 pages), exercises and exams.
Both libraries were run by the hidden test screen (long press on the project name → "Run test") on the first, middle and last page of every PDF.
Raw rows: `adb logcat -s PdfTest` while the test runs.

Candidates:
- **A. Android PdfRenderer** (`android.graphics.pdf.PdfRenderer`, built into Android 15+; no extra library).
- **B. PDFium** through the wrapper `io.legere:pdfiumandroid` 2.0.3 (the renderer of Chrome; adds a native library).

## Result (average over 53 PDFs)

| | A. PdfRenderer | B. PDFium |
|---|---|---|
| PDFs opened without error | 53 / 53 | 53 / 53 |
| Open a PDF (avg / slowest) | 21 / 176 ms | 30 / 190 ms |
| Draw a page 1280 px wide (avg / slowest) | 15 / 55 ms | 14 / 50 ms |
| Draw a page 2560 px wide (avg / slowest) | 22 / 69 ms | 20 / 55 ms |
| Read the text of one page (avg / slowest) | 0.9 / 3 ms | 2.1 / 10 ms |
| Extra native memory after opening (avg / max) | 2 / 17 MB | 18 / 60 MB |
| **Text with positions** | **1 box per page or none** (142 boxes for 125 000 characters) | **one box per character** (129 291 boxes for 129 278 characters) |
| Characters found (same pages) | 124 938 | 129 278 (more on 2 PDFs: 3665 vs 2196, 1695 vs 1176) |

Apk size with PDFium: 57.7 MB (debug build, all CPU types).

## What it means
- **Speed is no difference.** Both draw a page in 14–22 ms; a slow case is 50–70 ms. Opening a 144-page script takes under 0.2 s.
- **Highlighting needs positions.** PdfRenderer's `getTextContents()` gives the text but practically no boxes. It has a separate `searchText(query)` that returns boxes for one typed word,
  which is not enough for synonyms and for hits found in the index. PDFium gives the box of every character, so any hit can be highlighted (REQUIREMENTS: search hits in the viewer).
- **Memory:** PDFium needs about 16 MB more per open PDF (60 MB at most). The tablet has 12 GB, so this is fine.
- **Risk of PDFium:** a small third-party wrapper (one maintainer, newer versions are still alpha). Version 2.0.3 is the last stable one and ran all 53 PDFs without a crash.
- **Not tested:** password-protected PDFs (none available) and damaged PDFs (none in this set). Both libraries throw an exception when a file cannot be opened; the import already handles that.

## Finding for phase 2: 13 of 53 PDFs have no text
Slide decks like `Course_Slides_Lecturer_2025_01_blank.pdf` contain only images (56 images, 0 fonts, 28 pages). Both libraries find only the page number on these slides.
Searching them needs text recognition (OCR) in phase 2. The LaTeX PDFs and the script have a full text layer in both libraries.

## Decision (2026-12-15)
The owner chose **PDFium**. It is as fast as the built-in renderer, and it is the only one that gives positions for highlighting.
The built-in renderer, the test screen and the benchmark code were removed. The viewer and the import (page count, "damaged", "password") all use PDFium through `PdfEngine`.
The test raw data are not kept in the app; the table above is the record.
