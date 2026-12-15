# Exam PDF Search

Native Android app for one tablet (Samsung Galaxy Tab S9, landscape). It searches through the owner's own PDFs during an exam, without internet.

- Read `REQUIREMENTS.md` before you write code. It is the source of truth for behaviour.
- Look at every image in `ui/screenshots/` before you build a screen. They are the source of truth for layout. `ui/source/*.dc.html` holds the same design as HTML: take exact sizes, colours and texts from there. These files are a drawing, not app code. Do not use them in a WebView.
- Work through the phases in section 10 in order. Stop after each phase, say how to test it on the tablet, and wait for the owner's OK.
- Library and model names in section 8 are starting points. Check their current documentation and versions before you add them. If one does not fit, propose another and say why.
- Search, import and viewing must work in flight mode. Never add analytics, accounts or cloud services.
- App texts are in simple English. Do not use the word "AI" in the app.
- Write unit tests for name cleaning, ranking and synonym search. Run all tests before you say that a phase is done.
