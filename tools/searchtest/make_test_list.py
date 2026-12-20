#!/usr/bin/env python3
"""Builds app/src/androidTest/assets/search_test_list.json from the questions below.

Each expected entry is a "group": one page that answers the question, plus all copies of the same page in other PDFs
(the lecture notes part1 contain the Week PDFs; the 2025 "blank" slides are the 2026 slides without handwriting).
A group counts as found if any of its pages is found. Copies are found automatically with pdftotext.

Usage: python3 tools/searchtest/make_test_list.py test-pdfs app/src/androidTest/assets/search_test_list.json
"""
import json, os, re, subprocess, sys

PDF_DIR, OUT = sys.argv[1], sys.argv[2]

# (id, query, kind, [expected "file.pdf#page" (1-based), "?" suffix = unsure], note)
Q = [
 ("ofdm", "OFDM", "acronym", ["Course_Week6-7.pdf#12", "Course_Week6-7.pdf#14", "Course_Week6-7.pdf#15", "Course_Week6-7.pdf#23",
   "Course_Slides_Lecturer_2026_06.pdf#11", "Course_Slides_Lecturer_2026_06.pdf#13", "Course_Slides_Lecturer_2026_06.pdf#16",
   "Course_Slides_Lecturer_2026_07.pdf#2", "Course_Slides_Lecturer_2026_07.pdf#3", "Course_Slides_Lecturer_2026_07.pdf#24",
   "exercise6_OFDM.pdf#1", "main.pdf#6"], "core OFDM pages; ~136 pages contain the word, these are the ones that explain it"),
 ("ofdm-tf", "OFDM time and frequency", "figure", ["Course_Slides_Lecturer_2026_07.pdf#2", "Course_Slides_Lecturer_2026_06.pdf#20?",
   "Course_Slides_Lecturer_2026_06.pdf#10?", "Course_Week6-7.pdf#14?"],
   "the owner's missing page: slide 'Review of channel access methods' with OFDM/OFDMA drawn over time and frequency (text only in the picture)"),
 ("cdma", "CDMA", "acronym", ["Course_Week5.pdf#1", "Course_Week5.pdf#6", "Course_Week5.pdf#11", "Course_Slides_Lecturer_2026_05.pdf#28",
   "Course_Slides_Lecturer_2026_05.pdf#29", "exercise5_CDMA.pdf#1", "main.pdf#4?"], ""),
 ("papr", "PAPR", "acronym", ["Course_Week6-7.pdf#22", "Course_Slides_Lecturer_2026_07.pdf#16", "Course_Slides_Lecturer_2026_07.pdf#19",
   "Course_Slides_Lecturer_2026_07.pdf#21", "exercise7_OFDM.pdf#2", "solutions12_OFDM.pdf#3", "Course_Week8.pdf#27?"], ""),
 ("mrc", "MRC", "acronym", ["Course_Week7.pdf#6", "Course_Week7.pdf#7", "Course_Slides_Lecturer_2026_07.pdf#38", "main.pdf#8?"],
   "MRC is written only in the notes; the slide says 'Maximum-ratio combining'"),
 ("cic", "CIC filter", "keyword", ["Course_Week1-2.pdf#22", "Course_Week1-2.pdf#23", "Course_Week1-2.pdf#24",
   "Course_Slides_Lecturer_2026_02.pdf#15", "exercise2_digital.pdf#1", "solutions2_digital.pdf#3", "Formula_Sheet.pdf#6?"], ""),
 ("alias", "What is aliasing and how can it be avoided?", "question", ["Course_Week1-2.pdf#17", "Formula_Sheet.pdf#1", "Formula_Sheet.pdf#5",
   "main.pdf#1", "Course_Slides_Lecturer_2026_02.pdf#8?", "Course_Week1-2.pdf#22?"], ""),
 ("slow", "what happens when the sampling rate is too low", "paraphrase", ["Course_Week1-2.pdf#17", "Formula_Sheet.pdf#1",
   "Course_Slides_Lecturer_2026_02.pdf#8?", "main.pdf#1?"], "no keyword 'aliasing' in the query"),
 ("zif-dc", "Why is DC offset a problem in a zero-IF receiver?", "question", ["Course_Slides_12_ZeroIF_LowIF.pdf#13",
   "Course_Slides_12_ZeroIF_LowIF.pdf#14", "Course_Slides_12_ZeroIF_LowIF.pdf#15", "Course_Slides_12_ZeroIF_LowIF.pdf#18", "main.pdf#14?"], ""),
 ("lowif", "How does a low-IF receiver separate the image signal?", "question", ["Course_Slides_12_ZeroIF_LowIF.pdf#20",
   "Course_Slides_12_ZeroIF_LowIF.pdf#21", "Course_Slides_12_ZeroIF_LowIF.pdf#22", "Course_Slides_12_ZeroIF_LowIF.pdf#24",
   "Course_Slides_12_ZeroIF_LowIF.pdf#25", "main.pdf#15?"], ""),
 ("zif-vs-lowif", "advantages of low-IF compared to zero-IF", "question", ["Course_Slides_12_ZeroIF_LowIF.pdf#19", "Course_Slides_12_ZeroIF_LowIF.pdf#29",
   "Course_Slides_12_ZeroIF_LowIF.pdf#10?", "main.pdf#15?"], ""),
 ("image", "image frequency in a superheterodyne receiver", "keyword", ["Course_Slides_11_RecieverArchitecture.pdf#13",
   "Course_Slides_11_RecieverArchitecture.pdf#14", "Course_Slides_11_RecieverArchitecture.pdf#15", "Course_Slides_11_RecieverArchitecture.pdf#12",
   "11_Exercise_2022.pdf#1?", "11_Solution_HS_2020.pdf#2?"], ""),
 ("lms", "How does the LMS algorithm update the filter coefficients?", "question", ["Course_Week3.pdf#18", "Signal_Processing_2.pdf#3",
   "Course_Slides_Lecturer_2026_04.pdf#3", "solutions3_adaptive_filters_1.pdf#3", "exercise3_adaptive_filters_1.pdf#2?", "Course_Slides_Lecturer_2026_04.pdf#7?"], ""),
 ("mu", "step size and convergence of an adaptive filter", "paraphrase", ["Course_Week3.pdf#18", "solutions3_adaptive_filters_1.pdf#3",
   "exercise3_adaptive_filters_1.pdf#2", "Course_Week3.pdf#11?"], ""),
 ("rls", "RLS algorithm forgetting factor", "keyword", ["Course_Week3.pdf#19", "Course_Week3.pdf#20", "Course_Week3.pdf#21",
   "Course_Slides_Lecturer_2026_04.pdf#6?", "Signal_Processing_2.pdf#3?"], ""),
 ("kalman", "Kalman filter prediction and update", "keyword", ["Course_Week3.pdf#23", "Course_Week3.pdf#24", "Course_Slides_Lecturer_2026_04.pdf#16",
   "Course_Slides_Lecturer_2026_04.pdf#18", "exercise4_adaptive_filters_2.pdf#2", "Signal_Processing_2.pdf#4?"], ""),
 ("gold", "Gold codes cross-correlation", "keyword", ["Course_Week5.pdf#13", "Course_Week5.pdf#14", "Course_Slides_Lecturer_2026_05.pdf#25",
   "Course_Slides_Lecturer_2026_05.pdf#26"], ""),
 ("nearfar", "several users at different distances from the base station drown each other out", "paraphrase", ["Course_Week5.pdf#6",
   "Course_Week5.pdf#14", "Course_Slides_Lecturer_2026_05.pdf#28", "Course_Week5.pdf#4?"], "near-far problem without the words"),
 ("cp", "Why does OFDM use a cyclic prefix?", "question", ["Course_Week6-7.pdf#18", "Course_Week6-7.pdf#19", "Course_Slides_Lecturer_2026_06.pdf#24",
   "Course_Slides_Lecturer_2026_06.pdf#26", "Course_Slides_Lecturer_2026_06.pdf#22", "main.pdf#7?"], ""),
 ("waterfill", "waterfilling power allocation", "keyword", ["Course_Week6-7.pdf#20", "Course_Week6-7.pdf#21", "Course_Slides_Lecturer_2026_07.pdf#8",
   "exercise7_OFDM.pdf#1", "solutions12_OFDM.pdf#1", "Course_Slides_Lecturer_2026_07.pdf#5?"], ""),
 ("cohbw", "coherence bandwidth and delay spread", "keyword", ["Course_Week6-7.pdf#6", "Course_Week6-7.pdf#9", "Course_Slides_Lecturer_2026_06.pdf#4",
   "Course_Slides_Lecturer_2026_06.pdf#3?", "exercise6_OFDM.pdf#1?"], ""),
 ("doppler", "Doppler spread and coherence time of a moving receiver", "question", ["Course_Week6-7.pdf#7", "Course_Week6-7.pdf#8",
   "Course_Slides_Lecturer_2026_06.pdf#4", "Course_Week6-7.pdf#9?"], ""),
 ("viterbi", "Viterbi algorithm", "keyword", ["Course_Week8.pdf#4", "Course_Week8.pdf#5", "Course_Week9.pdf#1", "Course_Slides_Lecturer_2026_08.pdf#12",
   "main.pdf#9?"], ""),
 ("tcm", "set partitioning in trellis-coded modulation", "keyword", ["Course_Week8.pdf#18", "Course_Week8.pdf#19", "Course_Week8.pdf#20",
   "Course_Slides_Lecturer_2026_09.pdf#12", "exercise8_TCM.pdf#1?", "main.pdf#11?"], ""),
 ("diversity", "selection diversity compared to maximum-ratio combining", "question", ["Course_Week7.pdf#2", "Course_Week7.pdf#6",
   "Course_Week7.pdf#9", "Course_Slides_Lecturer_2026_07.pdf#33", "Course_Slides_Lecturer_2026_07.pdf#38", "Course_Slides_Lecturer_2026_07.pdf#39"], ""),
 ("beam", "How does a phased array steer its beam?", "question", ["Course_Week10.pdf#5", "Course_Week10.pdf#6", "Course_Slides_10_Smart Antenna Systems_2026.pdf#7",
   "Course_Slides_10_Smart Antenna Systems_2026.pdf#8", "Course_Slides_10_Smart Antenna Systems_2026.pdf#9", "Course_Week10.pdf#1?"], ""),
 ("matched", "matched filter maximizes the SNR", "keyword", ["Course_Week3.pdf#2", "Course_Week3.pdf#3", "Course_Slides_Lecturer_2026_03.pdf#9",
   "main.pdf#2?"], ""),
 ("de-abtast", "Abtasttheorem", "german", ["Formula_Sheet.pdf#1", "Course_Week1-2.pdf#17?", "Course_Slides_Lecturer_2026_02.pdf#8?"],
   "German word; English pages only count if the search crosses languages"),
 ("de-poly", "Polyphasenzerlegung", "german", ["Formula_Sheet.pdf#5"], ""),
 ("de-linphase", "Wann ist ein FIR-Filter linearphasig?", "german", ["Formula_Sheet.pdf#3", "exercise2_digital.pdf#1?", "Course_Slides_Lecturer_2026_02.pdf#12?"], ""),
 # No answer in the PDFs: the right result is an empty list (or only a clear "nothing found").
 ("none-jpeg", "JPEG image compression with the discrete cosine transform", "none", [], "not in the course"),
 ("none-qkd", "quantum key distribution", "none", [], "not in the course"),
 ("none-ldpc", "LDPC code belief propagation decoding", "none", [], "not in the course (convolutional and TCM codes only)"),
 ("none-heat", "How does a heat pump work?", "none", [], "off topic"),
 ("none-bread", "banana bread recipe", "none", [], "off topic"),
]

def pages_of(path):
    out = subprocess.run(["pdfinfo", path], capture_output=True, text=True).stdout
    return int(re.search(r"Pages:\s+(\d+)", out).group(1))

def norm(t):
    t = re.sub(r"\s+", " ", t).strip()
    return re.sub(r"\s*\d{1,3}$", "", t)  # slide numbers at the end differ between copies

# The repository uses neutral PDF names. This git-ignored file maps the real file names to them.
PRIVATE = os.path.join(os.path.dirname(os.path.abspath(OUT)), "private_pdf_names.json")
NEUTRAL = json.load(open(PRIVATE)) if os.path.isfile(PRIVATE) else {}

texts, files = {}, {}
for root, _, fs in os.walk(PDF_DIR):
    for real in fs:
        if not real.endswith(".pdf"): continue
        f = NEUTRAL.get(real, real)
        files[f] = os.path.join(root, real)
        for p in range(1, pages_of(files[f]) + 1):
            t = subprocess.run(["pdftotext", "-f", str(p), "-l", str(p), files[f], "-"], capture_output=True, text=True).stdout
            texts[(f, p)] = norm(t)

# The lecture notes part1 are the Week PDFs one after the other (checked with pdftotext): page offsets.
LN = "Course LectureNotes 2026 part1.pdf"
WEEK_OFFSET = {"Course_Week1-2.pdf": 0, "Course_Week3.pdf": 24, "Course_Week5.pdf": 48, "Course_Week6-7.pdf": 69,
               "Course_Week7.pdf": 92, "Course_Week8.pdf": 101, "Course_Week9.pdf": 130}

def copies(f, p):
    found = {(f, p)}
    if f in WEEK_OFFSET: found.add((LN, p + WEEK_OFFSET[f]))
    if f == LN:
        for w, o in WEEK_OFFSET.items():
            if (w, p - o) in texts: found.add((w, p - o))
    for a, b in list(found):
        key = texts[(a, b)]
        if len(key) < 15: continue
        found |= {k for k, v in texts.items() if v[:300] == key[:300] and abs(len(v) - len(key)) < 0.1 * len(key) + 10}
    return sorted(found)

out = []
for qid, q, kind, exp, note in Q:
    groups, unsure = [], []
    for e in exp:
        sure = not e.endswith("?")
        f, p = e.rstrip("?").rsplit("#", 1)
        assert (f, int(p)) in texts, e
        g = [{"file": a, "page": b} for a, b in copies(f, int(p))]
        groups.append({"pages": g, "sure": sure})
    out.append({"id": qid, "query": q, "kind": kind, "expected": groups, "note": note})
os.makedirs(os.path.dirname(OUT), exist_ok=True)
json.dump({"version": 1, "project": 1, "questions": out}, open(OUT, "w"), indent=1, ensure_ascii=False)
print(len(out), "questions,", sum(len(x["expected"]) for x in out), "groups")
