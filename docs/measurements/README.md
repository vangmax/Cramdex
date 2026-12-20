# Measurements

Most were made on the Galaxy Tab S9; the desktop ones on a Linux PC.

Records of tests made while the app was built, all on the owner's real PDFs (53 PDFs, 936 pages).
They explain why the libraries, models and ranking numbers were chosen.

- [pdf-library-test.md](pdf-library-test.md): PDFium against Android's PdfRenderer (phase 1). PDFium chosen for character boxes.
- [meaning-search-test.md](meaning-search-test.md): EmbeddingGemma speed, memory and cosine scale (phase 4).
- [answer-model-test.md](answer-model-test.md): Gemma 4 E2B speed and memory for written answers (phase 5).
- [handwriting-test.md](handwriting-test.md): can handwritten notes be searched? (PC test; not built).
- [search-test-list.md](search-test-list.md): the 35-question test list, how it is scored, and the results of each search fix step.
- [desktop-spike.md](desktop-spike.md): PDFium, Tesseract and both models on a Linux PC with an AMD GPU, GPU and CPU (desktop plan step 1).
- [desktop-engines.md](desktop-engines.md): engines 3 and 4 on the PC, quality and speed on the GPU and the CPU, and the GPU-then-CPU rule (desktop step 4).

**Engine numbers:** these files were written before the new engine set of 2026-12-19. In them, "engine 2" means the
old keyword search and "engine 3" the old meaning search. Today engine 1 is the normal search with synonyms, 2 the RAG
search without a model, 3 the checked RAG search and 4 the written answer (see REQUIREMENTS.md section 5).
