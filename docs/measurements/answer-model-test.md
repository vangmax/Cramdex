# Written answers (engine 4): measurements on the Tab S9

Model: Gemma 4 E2B (`litert-community/gemma-4-E2B-it-litert-lm`, file `gemma-4-E2B-it.litertlm`, 2 481 831 936 bytes,
public download), LiteRT-LM 0.20.1, context 4096 tokens, temperature 0.3. Prompt: 4 real passages of 200 words
(1 025 words) from the owner's PDFs plus the question. Check: `RealAnswerCheck` (skipped when the model is not there).

| | GPU | CPU |
|---|---|---|
| Load the model | 11.7 s (first time) | 3.8 s |
| First word | 1.1 to 2.6 s | 10.3 s |
| Whole answer (24 to 26 words) | 2.4 to 3.8 s | 12.1 s |
| App memory while loaded (PSS) | 2.3 GB | 2.0 GB |
| System memory still free | 2.4 to 2.8 GB | 3.7 GB |

- The whole answer is well below the 10 s goal on the GPU. Pages are visible before that.
- The question "What is the capital of France?" with the same 4 passages gave exactly "Not found in your PDFs." in 1.4 s.
- After closing the engine the memory goes back to 236 MB, so the model can be freed when it is not in use.
- The tablet had only 3 to 4.4 GB free before the load (other apps), so the app must check memory before loading (R6).

## In the app (real run, Tab S9, 53 PDFs)
- Question "what is aliasing and how can it be avoided": pages after 62 to 116 ms, first word after 0.56 s, whole answer after 2.7 s
  (model already loaded). Loading takes 4 s with a warm cache, 12 s the first time; the app loads it when engine 4 is chosen.
- "what is the capital of France": "Not found in your PDFs." (the pages are still shown).
- Works after closing and starting the app in flight mode (Kalman filter question: whole answer in 3.1 s).
- Download of the 2.5 GB file through the app, resume and exact size check: as engine 3 (same code, tested with a local server).
- Quality: statements carry numbers like [1], [2, 4] that open the page. The small model sometimes quotes formulas
  and half sentences from a page ("Kalman-filter procedure 1. set k = 0…"), so the fixed line "Check them before you use it" matters.
