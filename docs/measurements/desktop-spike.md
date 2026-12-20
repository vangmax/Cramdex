# Desktop check (plan step 1, 2026-12-19)

The goal was to check, before the real work starts, that every part of Cramdex that is tied to Android has a desktop
version that works. The check program was `tools/desktop-spike` (removed in the clean-up before 1.0; it is in commit `f3673cf`). Its code lives on in `desktopApp/`.

PC: Linux (Ubuntu), AMD Ryzen with Radeon 680M (integrated GPU), 16 threads, 30 GB RAM, Java 25.
Windows and macOS were not tested yet.

## Results

| Part | Android | Desktop choice | Result on Linux |
|---|---|---|---|
| PDF text and boxes | PDFium (pdfiumandroid) | the same PDFium (pdfium-binaries, chromium/8206), called through Java's Foreign Function API | all 53 test PDFs open, 936 pages, text of all pages in 2.9 s, page picture 1600 px in 70-90 ms, turned pages (/Rotate) drawn upright |
| OCR | ML Kit | Tesseract 5.5.3 (`org.bytedeco:tesseract`, natives for Windows, Linux, macOS), `deu+eng` fast data | OFDM slide (Lecturer 2026_07 p2): 60 words in 0.9 s, word boxes and confidence; "OFDM" and "OFDMA" read |
| Models | `litertlm-android` 0.20.1 | `litertlm-jvm` 0.20.1 (same Kotlin API; natives for Windows x64, Linux x64/arm64, macOS arm64) | both models load and run, see below |
| GPU | OpenCL/GPU delegate | WebGPU through Dawn: Vulkan on Linux, D3D12 or Vulkan on Windows, Metal on macOS (not tied to one card maker) | works on the AMD Radeon 680M |

### Models

| | GPU (Radeon 680M) | CPU |
|---|---|---|
| EmbeddingGemma: one ~200-word passage | 0.20 s | 0.39 s |
| EmbeddingGemma: batch of 8 | 1.5 s | 3.3 s |
| Gemma 4 E2B with vision: load | 6.0 s | 4.0 s |
| Gemma: two-sentence text answer | 1.5 s | 2.0 s |
| Gemma: picture text of one slide | 3.8 s | 7.1 s |
| Gemma: memory of the process | 0.95 GB | 2.4 GB |

The cosines are the same on GPU and CPU (0.785/0.791 for an OFDM passage, 0.640/0.634 for an unrelated one).

### GPU fallback

With Vulkan hidden (`VK_ICD_FILENAMES=/nonexistent.json`) the GPU start fails with a normal Java exception
(`LiteRtLmJniException ... No adapters found`), so the app can catch it, switch to the CPU and remember that.
It does not crash the process.

## Notes for the next steps

- The FFM binding needs `--enable-native-access=ALL-UNNAMED`. C `unsigned long` is 32 bits on Windows and 64 on
  Linux/macOS (`FPDFBitmap_FillRect`, `FPDF_GetLastError`).
- The desktop finds 212 pages with fewer than 25 letters (the tablet OCRs 187). The difference is probably the U+FFFE
  glyphs from PDFium. Check this with `Words.sameText` when the indexer is shared.
- Tesseract reads figure labels as noise ("f fi f f a"). The ML Kit text on the tablet is also noisy. Gemma picture
  text stays the main source for slides.
- The litertlm-jvm jar is 120 MB because it holds all platforms. The installers should keep only the native library
  of their own OS.

## Run it again

```
cd tools/desktop-spike
./fetch-native.sh linux-x64          # or win-x64 / mac-arm64
../../gradlew -p . installDist
build/install/desktop-spike/bin/desktop-spike pdf ../../test-pdfs
build/install/desktop-spike/bin/desktop-spike ocr <file.pdf> <page>
build/install/desktop-spike/bin/desktop-spike embed gpu|cpu
build/install/desktop-spike/bin/desktop-spike answer gpu|cpu <file.pdf>
```

The models are read from `~/.local/share/Cramdex/models/`.
