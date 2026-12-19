# Handwriting test (feasibility, PC only)

Question: can the app search the owner's handwritten notes on the scanned "FilledOut" slides?

## How it was tested
- 16 pages from 9 "FilledOut" slide decks (`tools/handwriting-test/`), rendered at 200 dpi.
- The notes are red, so the red ink was cut out of the page (printed text removed), merged into
  131 line pieces, and each piece was read by `microsoft/trocr-base-handwritten` (public model,
  334 M parameters, about 1.3 GB as downloaded) on the PC CPU, 4 threads, greedy decoding.
- Judged by eye on the two pages that were checked closely (page 17 of 2026_01 and page 107 of 2026_04).

## Result
| | |
|---|---|
| Speed on PC | 1.3 s per line piece (131 pieces = 173 s) |
| Plain English words, cleanly cut | mostly right: "kalman gain ( vector )", "a-priori prob ." |
| Words next to arrows or formulas | often wrong or cut: "prediction error = innovation" became "Prediction error simulation"; "subtract a common factor" became "First person" |
| Formulas (`E{e_k|k-1 ...} = 0`, fractions, `10^-6`) | unreadable: output is noise like "0 000000000000000050005000" |
| Made-up text | yes: "Mr. Young", "a member of the House of Representatives" came from ink that was not words |

## Conclusion
- Handwriting search is possible for short English words, but not for formulas.
- The model makes up sentences for ink it cannot read. These would give false search hits.
- Cost to ship it: model 350 MB or more even when shrunk to int8, and a line finder that copes with
  arrows, circles and formulas. Time on the tablet is not measured; it is likely several times the PC time.
  For about 187 handwritten pages (roughly 1500 pieces) that is 30 minutes on the PC and likely hours on the tablet.
- The page numbers and printed text are already searchable. Only the notes are missing.

## Recommendation
Do not build it now. If wanted later: use the red-ink cut, keep only pieces whose output looks like real
words (letters only, known vocabulary), rank them low, and show them as "handwriting, may be wrong".
