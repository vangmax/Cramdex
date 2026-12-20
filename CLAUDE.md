# Cramdex

Android app for one tablet (Samsung Galaxy Tab S9, landscape), plus a desktop version for Windows and Linux (macOS as a pre-release) from the same code (REQUIREMENTS.md section 12). It searches through the owner's own PDFs during an exam, without internet.

- Read `REQUIREMENTS.md` before you write code. It is the source of truth for behaviour.
- Look at every image in `ui/screenshots/` before you build a screen. They are the source of truth for layout. `ui/source/*.dc.html` holds the same design as HTML: take exact sizes, colours and texts from there. These files are a drawing, not app code. Do not use them in a WebView.
- The phases in section 10 are done. Work in the steps the owner approves. Stop after each step, say how to test it on the tablet (and on the PC for desktop changes), and wait for the owner's OK.
- Read `docs/architecture.md` and `docs/development.md` before changing code. Keep them, `README.md` and `CHANGELOG.md` up to date.
- Library and model names in section 8 are starting points. Check their current documentation and versions before you add them. If one does not fit, propose another and say why.
- Search, import and viewing must work in flight mode. Never add analytics, accounts or cloud services.
- App texts are in simple English. Do not use the word "AI" in the app.
- Write unit tests for name cleaning, ranking and synonym search. Run all tests before you say that a phase is done.
