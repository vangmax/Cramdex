# Meaning search (engine 3): measurements on the Tab S9

Model: EmbeddingGemma 2 text 270M (`litert-community/embeddinggemma-2-text-270m-litert-lm`, Apache 2.0, 165 MB),
LiteRT-LM 0.20.1, 768 numbers per vector. Data: the owner's 53 PDFs, 936 pages.

| What | Result |
|---|---|
| Download of the model (WLAN) | a few seconds, resumable |
| Preparing all 936 pages (about 2.4 passages per text-heavy page) | 103 s on the GPU |
| One 200-word passage, CPU | 0.8 s (2.5 s if the text has many formulas) |
| One 200-word passage, GPU | 0.12 s |
| Load the model, GPU | 9 s the first time, 5 s later (so the app loads it when engine 3 is chosen) |
| Search: engine 2 hits + question + mix | 66 to 230 ms |
| Memory of the app while the model is loaded | about 0.8 GB (native heap 405 MB) |

## Found while testing
- A 256-word passage with formulas was 573 tokens, above the limit of 512 that I first set. The batch call then
  failed, and preparing stopped at 8 pages. Now the limit is 1024 tokens, and if a batch fails the passages are tried
  one by one (then with half the words), so one bad passage never stops the other pages.
- Cosine scores are close together: real questions peak at 0.77 to 0.81, unrelated ones ("capital of France",
  "banana bread") at 0.61 to 0.63, and the 40th page of a real question is still at 0.72. A scale that starts at 0.35
  made the meaning part almost constant. Now `RankingConfig` uses: nothing is related if the best cosine is below 0.66,
  and the meaning score falls from 1 (best page) to 0 at 0.06 below it. These two numbers can be tuned.
- Title and contents pages ("Part 1 of Lecture Notes") match many questions by meaning, because they mention every topic.

## Example (relative to engine 2, same data)
- "several users sharing the same channel": engine 2 finds the 2 CDMA pages that contain the words; engine 3 adds
  "Many users want the channel…" and "Review of channel access methods" (found by meaning).
- "reduce interference between neighbouring carriers": engine 2 puts trellis-coded modulation pages first (they have the
  word "carrier"); engine 3 puts pages about interference cancellation first.
- "why does the signal fold back": no page says "fold back"; engine 3 does not find aliasing pages in this data set
  (it may have none). The top results are not better than engine 2.

Manual checks on the tablet: `RealModelCheck` and `RealSearchCheck` in `app/src/androidTest/.../meaning/`
(they skip when the model is not there). Run with `adb shell am instrument -w -e class ...` so the app data stays.
