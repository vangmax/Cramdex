#!/bin/sh
# Downloads PDFium (pdfium-binaries) and Tesseract language data into native/. Use: ./fetch-native.sh linux-x64|win-x64|mac-arm64
set -e
cd "$(dirname "$0")"
mkdir -p native/pdfium native/tessdata
curl -sSL "https://github.com/bblanchon/pdfium-binaries/releases/download/chromium/8206/pdfium-${1:-linux-x64}.tgz" | tar xz -C native/pdfium
for l in eng deu; do curl -sSL -o native/tessdata/$l.traineddata "https://github.com/tesseract-ocr/tessdata_fast/raw/main/$l.traineddata"; done
