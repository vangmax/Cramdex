#!/bin/sh
# Builds (two LaTeX runs, for the page totals) the made-up demo course (tools/demo-pdfs/out/) used for the README pictures. Needs pdflatex with beamer.
set -e
cd "$(dirname "$0")"
export TEXINPUTS="$PWD/src:"
rm -rf out build && mkdir -p out/Slides out/Script out/Formulas out/Exercises out/Exams build
for f in src/*.tex; do [ "$f" = src/slides-preamble.tex ] && continue; for pass in 1 2; do pdflatex -interaction=batchmode -halt-on-error -output-directory=build "$f" > /dev/null; done; done
mv build/SP_Slides_*.pdf out/Slides/; mv build/Lecture_Script.pdf out/Script/; mv build/Formula_Sheet.pdf out/Formulas/
mv build/Exercise_*.pdf out/Exercises/; mv build/Exam_*.pdf out/Exams/
rm -rf build
find out -name '*.pdf' | sort
