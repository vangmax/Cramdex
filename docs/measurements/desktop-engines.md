# Engines 3 and 4 on a PC, GPU and CPU (desktop step 4, 2026-12-20)

**PC:** HP EliteBook, AMD Ryzen 9 PRO 6950HS (16 threads), Radeon 680M (integrated, Vulkan), 30 GB RAM, Linux.
**Data:** a copy of the owner's desktop data folder: the same 53 PDFs (936 pages) as on the tablet, imported and
prepared on this PC (192 pages read by Tesseract, 433 page pictures read by Gemma on the GPU).
**List:** the tablet's 35-question test list (`search-test-list.md`): 30 questions with an answer, 5 without.
**Checks:** `desktopApp/.../SearchEvalCheck.kt` (quality and speed) and `GpuFallbackCheck.kt` (the GPU-then-CPU rule).

## Search quality

| Engine | Where | P@5 | R@20 | R@60 | MRR | Pages shown, no-answer questions | Time per search |
|---|---|---|---|---|---|---|---|
| 1 | PC (no model) | 0.447 | 0.553 | 0.686 | 0.675 | 137.4 | 0.08 s |
| 2 | PC (no model) | 0.473 | 0.714 | 0.792 | 0.650 | 1.8 | 0.14 s |
| 3 without page check | PC, GPU | 0.533 | 0.759 | 0.824 | 0.858 | 1.8 | 0.14 s |
| 3 without page check | PC, CPU | 0.540 | 0.759 | 0.824 | 0.858 | 1.8 | 0.16 s |
| **3** (with page check) | PC, GPU | 0.593 | 0.767 | 0.833 | 0.864 | 1.4 | 2.5 s |
| **3** (with page check) | PC, CPU | 0.593 | 0.788 | 0.847 | 0.882 | 1.4 | 9.9 s |
| 1 | Tab S9 | 0.467 | | | 0.684 | 137.4 | |
| 2 | Tab S9 | 0.473 | | | 0.672 | | |
| **3** (with page check) | Tab S9, GPU | 0.613 | 0.724 | 0.816 | 0.889 | 1.6 | 2.9 s |

- The PC is as good as the tablet. The small gap is already there in engine 1, which uses no model. It comes from the
  OCR: Tesseract on the PC and ML Kit on the tablet read the 192 scanned pages a little differently.
- GPU and CPU give the same quality. The vectors differ in the last digits, so the page check said yes or no
  differently on 8 of 35 questions, 4 better and 4 worse. That is noise, not a difference between GPU and CPU.
- Engine 4 shows the same pages as engine 3 (same numbers) and then writes the answer.

## Written answers (engine 4), 31 answers

| | GPU | CPU |
|---|---|---|
| First word | 0.7 s | 3.2 s |
| Whole answer | 2.3 s | 5.0 s |
| Whole search with the answer | 4.6 s | 14.3 s |
| "Not found in your PDFs" | 1 | 1 |

## Models and preparing the pages

| | GPU | CPU |
|---|---|---|
| Meaning model, load | 1.4 to 1.5 s | 0.7 to 0.9 s |
| Answer model, load (with picture part) | 3.6 to 4.1 s | 2.4 to 2.7 s |
| 64 passages to vectors | 12.5 s (0.20 s each) | 37 s (0.58 s each) |
| One page picture (12 ZeroIF LowIF, page 9) | 4.8 s | 10.3 s |
| Short text reply (60 words) | 2.2 s | 1.4 to 1.7 s |
| Whole project, meaning data | 160 s (measured, step 3) | about 8 minutes (estimate from the passages) |
| Whole project, 433 page pictures | 31 minutes (measured, step 3) | about 75 minutes (estimate) |

On the CPU the page pictures are read too: the answer model now loads its picture part on the CPU when the GPU does
not work. Before step 4 it was then loaded without it, and engine 4 read no pictures on such a PC.

## GPU-then-CPU rule (`GpuFallbackCheck`)

1. GPU hidden (`VK_ICD_FILENAMES=/nonexistent.json`), fresh settings: both models fail on the GPU with a normal error,
   load on the CPU and save `gpu_off_meaning` and `gpu_off_answer`. The page picture with the formula is read on the CPU.
   A new start uses the CPU at once.
2. GPU visible again: the CPU choice is kept after the restart. "Try the graphics card again" loads both on the GPU.
3. Process killed with `kill -9` while the meaning model loaded on the GPU (to stand for a stop inside the library):
   `gpu_loading_meaning=true` was on disk, and the next start used the CPU for the meaning model only.
4. Tab S9: both models load on the GPU as before. The marks are written and removed, nothing is marked as failed, and
   the tablet's check gives the same numbers as before (P@5 0.613, MRR 0.889).

Not tested: Windows (DirectX 12), NVIDIA and Intel GPUs, and a PC whose GPU fails in a way other than "no adapter".
