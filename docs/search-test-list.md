# Search test list (step 0 of the search fix)

A fixed list of questions about the course PDFs, with the pages that should be found. It measures every change of the
search on the owner's real project 1 on the tablet, so a change is kept only if the numbers get better.

- Machine-readable list: `app/src/androidTest/assets/search_test_list.json`
- Made by: `python3 tools/searchtest/make_test_list.py test-pdfs app/src/androidTest/assets/search_test_list.json`
  (questions and pages are in the script; it adds the copies of each page automatically, see below)
- Run on the tablet (reads only, keeps the owner's data):
  ```
  export ANDROID_SERIAL=R52W701VYCW
  ./gradlew installDebug installDebugAndroidTest
  adb -s R52W701VYCW logcat -c
  adb -s R52W701VYCW shell "am instrument -w -e class ch.max.exampdfsearch.meaning.SearchEvalCheck ch.max.exampdfsearch.test/androidx.test.runner.AndroidJUnitRunner"
  adb -s R52W701VYCW logcat -d -s SearchEval:I
  ```
  Options: `-e only ofdm,cdma` (question ids), `-e engines 3,2`. A JSON copy of the results is written to
  `/sdcard/Android/data/ch.max.exampdfsearch/files/check/search_eval_e3.json` (and `_e2`).
  Never use `connectedDebugAndroidTest`: it uninstalls the app and deletes the PDFs and models.

## How it is scored

- Each expected entry is a **group**: one page plus its copies. The lecture notes "part1" contain the Week PDFs
  (Week1-2 +0, Week3 +24, Week5 +48, Week6-7 +69, Week7 +92, Week8 +101, Week9 +130 pages), and the 2025 "blank"
  slides are the 2026 slides without handwriting. Finding any page of a group counts.
- **P@5**: of the first 5 results, how many are in any expected group (sure or unsure). Always divided by 5.
- **R@20**: of the *sure* groups, how many are found in the first 20 results. (R@60 = whole shown list, also logged.)
- **first**: rank of the first expected page (`-` = none in the list); MRR in the summary.
- **No-answer questions** (kind `none`): number of pages shown. The right answer is 0.
- Engine 3 is run exactly like `MainViewModel.withMeaning` (keyword hits + meaning hits, `Ranker.rankMixed`, label bonus, cap `RankingConfig.MAX_RESULTS`: 60 until step 1, 200 since).
  Engine 2 (keywords only) is shown for comparison.

## Unsure expectations: please check (owner)

Entries marked **?** in the table are my guess from the PDF text; they count for P@5 but not for R@20. Please check
especially:
- `ofdm-tf`: is Slides 2026_07 p2 ("Review of channel access methods", OFDM/OFDMA drawn over time and frequency) the page
  you meant? Also possible: Slides 2026_06 p20 (pilot tones, subcarrier index over time), p10/p15 (construction of the
  multicarrier signal).
- `ofdm`: only the pages that *explain* OFDM are expected (136 pages contain the word).
- German questions: should English pages (e.g. Week1-2 p17 for "Abtasttheorem") also count?
- `mrc`: the slide 2026_07 p38 says "Maximum-ratio combining" but not "MRC".

## Baseline (2026-12-18, Tab S9, project 1 with 53 PDFs / 936 pages, current app)

    E3 SUMMARY 30 answerable: P@5=0.487 R@20=0.707 R@60=0.811 MRR=0.711; 5 no-answer questions: 51.8 pages shown on average (meaning-only 8.4); avg 91 ms per search
    E2 SUMMARY 30 answerable: P@5=0.413 R@20=0.581 R@60=0.651 MRR=0.658; 5 no-answer questions: 51.8 pages shown on average (meaning-only 0.0); avg 11 ms per search

| | Engine 3 (RAG, pages) | Engine 2 (keywords) |
|---|---|---|
| P@5 (30 questions) | 0.487 | 0.413 |
| R@20 (sure groups) | 0.707 | 0.581 |
| R@60 | 0.811 | 0.651 |
| MRR | 0.711 | 0.658 |
| Pages shown for the 5 no-answer questions (should be 0) | 51.8 on average (8.4 found only by meaning) | 51.8 |
| Time per search (model loaded) | 91 ms | 11 ms |

What the baseline shows:
- **No-answer questions show 19 to 60 pages.** Causes: (1) when not all words are found, the keyword search falls back to
  *any* word (`OR`), so "quantum key distribution" finds every page with "key" or "distribution" (68 pages);
  (2) typo correction changes unknown words into real ones ("bread" → "read", "banana" → "banara"), and the last word
  is a prefix ("recipe"* matches "reciprocity"); (3) the meaning gate is too low: "quantum key distribution" has best cosine
  0.735 > 0.66, so 16 meaning-only pages are shown; (4) stop words are search words ("and", "with", "the").
- **"OFDM time and frequency" finds nothing useful** (0 / 0): the right slide has its words only in a picture.
- Question-style queries lose the main page: "What is aliasing and how can it be avoided?" misses Week1-2 p17 (the
  page on alias-free sampling) in the top 20: no page has all 9 words, so the keyword part falls back to "any word"
  (what OR is OR aliasing OR and OR how ...), and the meaning scores of the top 40 pages are close together.
- German single words work by keyword (first hit is right) but engine 3 then adds 39-40 unrelated meaning-only pages.

## Progress per step

| Step | E3 P@5 | E3 R@20 | E3 R@60 | E3 MRR | No-answer: pages shown (meaning-only) | Notes |
|---|---|---|---|---|---|---|
| Baseline | 0.487 | 0.707 | 0.811 | 0.711 | 51.8 (8.4) | cap 60 |
| 1: rotation fix, cap 200 | 0.487 | 0.707 | 0.846 | 0.711 | 143.8 (16.2) | all 136 OFDM pages shown; the cap was hiding junk of the keyword OR fallback, which step 2 removes |
| 2: question words, z gate | 0.527 | 0.717 | 0.758 | 0.810 | 1.8 (0.0) | small words out, no prefix, no OR fallback (3+ words: most of the words), meaning-only pages need z >= 3.5 |
| 3: page pictures read | 0.513 | 0.753 | 0.816 | 0.831 | 2.0 (0.0) | 467 of 936 pages read by Gemma (picture text column + extra passage); "OFDM time and frequency" finds the owner's slide at rank 2 (was 133) |
| 4: page check (Gemma, bonus 0.4) | 0.567 | 0.764 | 0.827 | 0.835 | 1.6 (0.0) | 20 best pages checked in 2 groups of 10, about 2.5 s more per search (4 s in the app); engine "3c" of SearchEvalCheck |

Step 2 lost some right pages from longer lists (alias, rls, gold, diversity, tcm: R@60 lower): their pages have neither
all words nor z >= 3.5. The checker of step 4 should look at a wider set of candidates and win them back.
The z numbers per question are logged as `Z <kind> <id>: ...` lines by SearchEvalCheck (+ = expected page, k = has the words).

Step 3 on the tablet (2026-12-18): reading the 467 pictures took about 4.8 s per page, all 936 pages with pictures and
meaning data were done in about 45 minutes (18:25 to 19:11), so about 40-50 minutes per 1000 pages, a bit above the
30 minute goal. Engines 1 and 2 do not search the picture text.

Step 4 (2026-12-19): the checker sees the best text passage and the picture text of each page. Measured variants:
chosen pages always first (P@5 0.560, MRR 0.818), bonus 0.2 (0.547 / 0.834), bonus 0.4 (0.567 / 0.835). The checker
(Gemma 4 E2B, list of 10) still misses some right pages: the owner's OFDM slide (2025_07 p2) is not chosen for
"OFDM time and frequency" and falls from rank 2 to 14. Pages with most of the words are dropped only when the checker
chooses no page at all. Run with `-e engines 3c` (and `-e bonus 0.2` to try another bonus).

Step 5 (2026-12-19): the written answer uses only the pages the checker chose (at most 4). If it chose none, the
answer is "Not found in your PDFs" at once, without the model, and the line "Written from these pages" is not shown.
Checked in the app: "How does a heat pump work?" gives "Not found" (the checker chose none of the 2 pages), "What is
the cyclic prefix in OFDM used for?" gives a right answer from Week6-7 p19, LectureNotes p88 and Slides 2025_06 p24.

Step 1 also fixed the yellow marks on turned slide pages (`pdf/PageRotation.kt`, check `TextBoxCheck#rotatedSlideWordStaysOnOneLine`
passes on the tablet). The suspected second highlight problem (main p8, solutions11 p1) is not real: the page text and the index
text are the same (`TextBoxCheck#textDiff`), the box count is one higher only at the end, so the marks fit.

## The list and the baseline per question

| id | query | kind | expected pages (copies in brackets; **?** = unsure) | engine 3: P@5 / R@20 / first hit | engine 2 |
|---|---|---|---|---|---|
| ofdm | OFDM — core OFDM pages; ~136 pages contain the word, these are the ones that explain it | acronym | Week6-7 p12 (LectureNotes 2026 part1 p81)<br>Week6-7 p14 (LectureNotes 2026 part1 p83)<br>Week6-7 p15 (LectureNotes 2026 part1 p84)<br>Week6-7 p23 (LectureNotes 2026 part1 p92)<br>Slides_Lecturer_2026_06 p11 (Slides_Lecturer_2025_06_blank p10)<br>Slides_Lecturer_2026_06 p13 (Slides_Lecturer_2025_06_blank p12)<br>Slides_Lecturer_2026_06 p16 (Slides_Lecturer_2025_06_blank p15)<br>Slides_Lecturer_2026_07 p2 (Slides_Lecturer_2025_07_blank p2)<br>Slides_Lecturer_2026_07 p3 (Slides_Lecturer_2025_07_blank p3)<br>Slides_Lecturer_2026_07 p24 (Slides_Lecturer_2025_07_blank p24)<br>exercise6_OFDM p1<br>main p6 | 1.00 / 0.58 / 1 | 0.00 / 0.50 / 6 |
| ofdm-tf | OFDM time and frequency — the owner's missing page: slide 'Review of channel access methods' with OFDM/OFDMA drawn over time and frequency (text only in the picture) | figure | Slides_Lecturer_2026_07 p2 (Slides_Lecturer_2025_07_blank p2)<br>Slides_Lecturer_2026_06 p20 (Slides_Lecturer_2025_06_blank p19) **?**<br>Slides_Lecturer_2026_06 p10 (Slides_Lecturer_2026_06 p15, Slides_Lecturer_2025_06_blank p9, Slides_Lecturer_2025_06_blank p14) **?**<br>Week6-7 p14 (LectureNotes 2026 part1 p83) **?** | 0.00 / 0.00 / - | 0.00 / 0.00 / - |
| cdma | CDMA | acronym | Week5 p1 (LectureNotes 2026 part1 p49)<br>Week5 p6 (LectureNotes 2026 part1 p54)<br>Week5 p11 (LectureNotes 2026 part1 p59)<br>Slides_Lecturer_2026_05 p28<br>Slides_Lecturer_2026_05 p29<br>exercise5_CDMA p1<br>main p4 **?** | 0.20 / 0.67 / 1 | 0.60 / 0.67 / 1 |
| papr | PAPR | acronym | Week6-7 p22 (LectureNotes 2026 part1 p91)<br>Slides_Lecturer_2026_07 p16 (Slides_Lecturer_2025_07_blank p16)<br>Slides_Lecturer_2026_07 p19 (Slides_Lecturer_2025_07_blank p19)<br>Slides_Lecturer_2026_07 p21 (Slides_Lecturer_2025_07_blank p21)<br>exercise7_OFDM p2<br>solutions12_OFDM p3<br>Week8 p27 (LectureNotes 2026 part1 p128) **?** | 1.00 / 0.83 / 1 | 1.00 / 0.83 / 1 |
| mrc | MRC — MRC is written only in the notes; the slide says 'Maximum-ratio combining' | acronym | Week7 p6 (LectureNotes 2026 part1 p98)<br>Week7 p7 (LectureNotes 2026 part1 p99)<br>Slides_Lecturer_2026_07 p38 (Slides_Lecturer_2025_07_blank p38)<br>main p8 **?** | 0.60 / 0.67 / 1 | 1.00 / 0.67 / 1 |
| cic | CIC filter | keyword | Week1-2 p22 (LectureNotes 2026 part1 p22)<br>Week1-2 p23 (LectureNotes 2026 part1 p23)<br>Week1-2 p24 (LectureNotes 2026 part1 p24)<br>Slides_Lecturer_2026_02 p15 (Slides_Lecturer_2025_02_blank p15)<br>exercise2_digital p1<br>solutions2_digital p3<br>Formula_Sheet p6 **?** | 0.60 / 1.00 / 1 | 0.40 / 1.00 / 1 |
| alias | What is aliasing and how can it be avoided? | question | Week1-2 p17 (LectureNotes 2026 part1 p17)<br>Formula_Sheet p1<br>Formula_Sheet p5<br>main p1<br>Slides_Lecturer_2026_02 p8 (Slides_Lecturer_2025_02_blank p8) **?**<br>Week1-2 p22 (LectureNotes 2026 part1 p22) **?** | 0.00 / 0.00 / 11 | 0.00 / 0.25 / 9 |
| slow | what happens when the sampling rate is too low — no keyword 'aliasing' in the query | paraphrase | Week1-2 p17 (LectureNotes 2026 part1 p17)<br>Formula_Sheet p1<br>Slides_Lecturer_2026_02 p8 (Slides_Lecturer_2025_02_blank p8) **?**<br>main p1 **?** | 0.00 / 0.50 / 9 | 0.00 / 0.50 / 7 |
| zif-dc | Why is DC offset a problem in a zero-IF receiver? | question | Slides_12_ZeroIF_LowIF p13<br>Slides_12_ZeroIF_LowIF p14<br>Slides_12_ZeroIF_LowIF p15<br>Slides_12_ZeroIF_LowIF p18<br>main p14 **?** | 0.60 / 1.00 / 1 | 0.80 / 1.00 / 1 |
| lowif | How does a low-IF receiver separate the image signal? | question | Slides_12_ZeroIF_LowIF p20<br>Slides_12_ZeroIF_LowIF p21<br>Slides_12_ZeroIF_LowIF p22<br>Slides_12_ZeroIF_LowIF p24<br>Slides_12_ZeroIF_LowIF p25<br>main p15 **?** | 0.80 / 0.60 / 1 | 0.40 / 0.60 / 1 |
| zif-vs-lowif | advantages of low-IF compared to zero-IF | question | Slides_12_ZeroIF_LowIF p19<br>Slides_12_ZeroIF_LowIF p29<br>Slides_12_ZeroIF_LowIF p10 **?**<br>main p15 **?** | 0.60 / 1.00 / 1 | 0.60 / 1.00 / 1 |
| image | image frequency in a superheterodyne receiver | keyword | Slides_11_RecieverArchitecture p13<br>Slides_11_RecieverArchitecture p14<br>Slides_11_RecieverArchitecture p15<br>Slides_11_RecieverArchitecture p12<br>11_Exercise_2022 p1 **?**<br>11_Solution_HS_2020 p2 **?** | 0.60 / 0.75 / 3 | 0.20 / 0.00 / 3 |
| lms | How does the LMS algorithm update the filter coefficients? | question | Week3 p18 (LectureNotes 2026 part1 p42)<br>Signal_Processing_2 p3<br>Slides_Lecturer_2026_04 p3 (Slides_Lecturer_2025_04_blank p3)<br>solutions3_adaptive_filters_1 p3<br>exercise3_adaptive_filters_1 p2 **?**<br>Slides_Lecturer_2026_04 p7 (Slides_Lecturer_2025_04_blank p7) **?** | 0.80 / 0.75 / 1 | 0.80 / 0.75 / 1 |
| mu | step size and convergence of an adaptive filter | paraphrase | Week3 p18 (LectureNotes 2026 part1 p42)<br>solutions3_adaptive_filters_1 p3<br>exercise3_adaptive_filters_1 p2<br>Week3 p11 (LectureNotes 2026 part1 p35) **?** | 0.20 / 0.67 / 5 | 0.60 / 1.00 / 1 |
| rls | RLS algorithm forgetting factor | keyword | Week3 p19 (LectureNotes 2026 part1 p43)<br>Week3 p20 (LectureNotes 2026 part1 p44)<br>Week3 p21 (LectureNotes 2026 part1 p45)<br>Slides_Lecturer_2026_04 p6 (Slides_Lecturer_2025_04_blank p6) **?**<br>Signal_Processing_2 p3 **?** | 0.40 / 0.67 / 2 | 0.00 / 0.00 / - |
| kalman | Kalman filter prediction and update | keyword | Week3 p23 (LectureNotes 2026 part1 p47)<br>Week3 p24 (LectureNotes 2026 part1 p48)<br>Slides_Lecturer_2026_04 p16 (Slides_Lecturer_2025_04_blank p16)<br>Slides_Lecturer_2026_04 p18 (Slides_Lecturer_2025_04_blank p18)<br>exercise4_adaptive_filters_2 p2<br>Signal_Processing_2 p4 **?** | 0.20 / 0.60 / 2 | 0.20 / 0.00 / 2 |
| gold | Gold codes cross-correlation | keyword | Week5 p13 (LectureNotes 2026 part1 p61)<br>Week5 p14 (LectureNotes 2026 part1 p62)<br>Slides_Lecturer_2026_05 p25<br>Slides_Lecturer_2026_05 p26 | 0.60 / 0.75 / 1 | 0.60 / 0.75 / 1 |
| nearfar | several users at different distances from the base station drown each other out — near-far problem without the words | paraphrase | Week5 p6 (LectureNotes 2026 part1 p54)<br>Week5 p14 (LectureNotes 2026 part1 p62)<br>Slides_Lecturer_2026_05 p28<br>Week5 p4 (LectureNotes 2026 part1 p52) **?** | 0.40 / 0.67 / 4 | 0.60 / 0.67 / 1 |
| cp | Why does OFDM use a cyclic prefix? | question | Week6-7 p18 (LectureNotes 2026 part1 p87)<br>Week6-7 p19 (LectureNotes 2026 part1 p88)<br>Slides_Lecturer_2026_06 p24 (Slides_Lecturer_2025_06_blank p23)<br>Slides_Lecturer_2026_06 p26 (Slides_Lecturer_2026_07 p4, Slides_Lecturer_2025_06_blank p25, Slides_Lecturer_2025_07_blank p4)<br>Slides_Lecturer_2026_06 p22 (Slides_Lecturer_2025_06_blank p21)<br>main p7 **?** | 0.60 / 0.60 / 3 | 0.60 / 0.60 / 3 |
| waterfill | waterfilling power allocation | keyword | Week6-7 p20 (LectureNotes 2026 part1 p89)<br>Week6-7 p21 (LectureNotes 2026 part1 p90)<br>Slides_Lecturer_2026_07 p8 (Slides_Lecturer_2025_07_blank p8)<br>exercise7_OFDM p1<br>solutions12_OFDM p1<br>Slides_Lecturer_2026_07 p5 (Slides_Lecturer_2025_07_blank p5) **?** | 0.40 / 0.60 / 1 | 0.40 / 0.40 / 3 |
| cohbw | coherence bandwidth and delay spread | keyword | Week6-7 p6 (LectureNotes 2026 part1 p75)<br>Week6-7 p9 (LectureNotes 2026 part1 p78)<br>Slides_Lecturer_2026_06 p4 (Slides_Lecturer_2025_06_blank p4)<br>Slides_Lecturer_2026_06 p3 (Slides_Lecturer_2025_06_blank p3) **?**<br>exercise6_OFDM p1 **?** | 0.60 / 0.67 / 2 | 0.40 / 0.33 / 2 |
| doppler | Doppler spread and coherence time of a moving receiver | question | Week6-7 p7 (LectureNotes 2026 part1 p76)<br>Week6-7 p8 (LectureNotes 2026 part1 p77)<br>Slides_Lecturer_2026_06 p4 (Slides_Lecturer_2025_06_blank p4)<br>Week6-7 p9 (LectureNotes 2026 part1 p78) **?** | 0.40 / 0.33 / 2 | 0.00 / 0.00 / - |
| viterbi | Viterbi algorithm | keyword | Week8 p4 (LectureNotes 2026 part1 p105)<br>Week8 p5 (LectureNotes 2026 part1 p106)<br>Week9 p1 (LectureNotes 2026 part1 p131)<br>Slides_Lecturer_2026_08 p12<br>main p9 **?** | 0.60 / 1.00 / 1 | 0.40 / 1.00 / 1 |
| tcm | set partitioning in trellis-coded modulation | keyword | Week8 p18 (LectureNotes 2026 part1 p119)<br>Week8 p19 (LectureNotes 2026 part1 p120)<br>Week8 p20 (LectureNotes 2026 part1 p121)<br>Slides_Lecturer_2026_09 p12<br>exercise8_TCM p1 **?**<br>main p11 **?** | 0.60 / 1.00 / 1 | 0.60 / 0.75 / 3 |
| diversity | selection diversity compared to maximum-ratio combining | question | Week7 p2 (LectureNotes 2026 part1 p94)<br>Week7 p6 (LectureNotes 2026 part1 p98)<br>Week7 p9 (LectureNotes 2026 part1 p101)<br>Slides_Lecturer_2026_07 p33<br>Slides_Lecturer_2026_07 p38 (Slides_Lecturer_2025_07_blank p38)<br>Slides_Lecturer_2026_07 p39 (Slides_Lecturer_2025_07_blank p39) | 0.80 / 0.83 / 1 | 1.00 / 0.83 / 1 |
| beam | How does a phased array steer its beam? | question | Week10 p5<br>Week10 p6<br>Slides_10_Smart Antenna Systems_2026 p7<br>Slides_10_Smart Antenna Systems_2026 p8<br>Slides_10_Smart Antenna Systems_2026 p9<br>Week10 p1 **?** | 0.20 / 0.80 / 2 | 0.20 / 1.00 / 1 |
| matched | matched filter maximizes the SNR | keyword | Week3 p2 (LectureNotes 2026 part1 p26)<br>Week3 p3 (LectureNotes 2026 part1 p27)<br>Slides_Lecturer_2026_03 p9 (Slides_Lecturer_2025_03_blank p8)<br>main p2 **?** | 1.00 / 0.67 / 1 | 0.60 / 0.33 / 1 |
| de-abtast | Abtasttheorem — German word; English pages only count if the search crosses languages | german | Formula_Sheet p1<br>Week1-2 p17 (LectureNotes 2026 part1 p17) **?**<br>Slides_Lecturer_2026_02 p8 (Slides_Lecturer_2025_02_blank p8) **?** | 0.20 / 1.00 / 1 | 0.20 / 1.00 / 1 |
| de-poly | Polyphasenzerlegung | german | Formula_Sheet p5 | 0.20 / 1.00 / 1 | 0.20 / 1.00 / 1 |
| de-linphase | Wann ist ein FIR-Filter linearphasig? | german | Formula_Sheet p3<br>exercise2_digital p1 **?**<br>Slides_Lecturer_2026_02 p12 (Slides_Lecturer_2025_02_blank p12) **?** | 0.40 / 1.00 / 2 | 0.00 / 0.00 / - |
| none-jpeg | JPEG image compression with the discrete cosine transform — not in the course | none | — (nothing) |  |  |
| none-qkd | quantum key distribution — not in the course | none | — (nothing) |  |  |
| none-ldpc | LDPC code belief propagation decoding — not in the course (convolutional and TCM codes only) | none | — (nothing) |  |  |
| none-heat | How does a heat pump work? — off topic | none | — (nothing) |  |  |
| none-bread | banana bread recipe — off topic | none | — (nothing) |  |  |
