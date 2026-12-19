package ch.max.exampdfsearch.ui.main

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ch.max.exampdfsearch.AppSettings
import ch.max.exampdfsearch.data.BookmarkRepository
import ch.max.exampdfsearch.data.TexRepository
import ch.max.exampdfsearch.search.TexPages
import ch.max.exampdfsearch.data.PdfStatus
import ch.max.exampdfsearch.data.LabelRepository
import ch.max.exampdfsearch.data.ProjectRepository
import ch.max.exampdfsearch.data.TabRepository
import ch.max.exampdfsearch.pdf.PdfSession
import ch.max.exampdfsearch.pdf.PdfSessions
import ch.max.exampdfsearch.data.palette
import ch.max.exampdfsearch.domain.FolderNode
import ch.max.exampdfsearch.domain.effectiveLabelId
import ch.max.exampdfsearch.importer.ImportController
import ch.max.exampdfsearch.importer.ImportRepository
import ch.max.exampdfsearch.answer.AnswerService
import ch.max.exampdfsearch.answer.AnswerSource
import ch.max.exampdfsearch.answer.AnswerSources
import ch.max.exampdfsearch.meaning.MeaningHit
import ch.max.exampdfsearch.meaning.MeaningProgress
import ch.max.exampdfsearch.meaning.MeaningService
import ch.max.exampdfsearch.meaning.ModelManager
import ch.max.exampdfsearch.meaning.ModelState
import ch.max.exampdfsearch.meaning.Passages
import ch.max.exampdfsearch.search.AbbreviationFinder
import ch.max.exampdfsearch.search.AbbreviationSuggestion
import ch.max.exampdfsearch.search.HighlightRects
import ch.max.exampdfsearch.search.IndexStores
import ch.max.exampdfsearch.search.NormRect
import ch.max.exampdfsearch.search.PageSource
import ch.max.exampdfsearch.search.RankedHit
import ch.max.exampdfsearch.search.Ranker
import ch.max.exampdfsearch.search.RankingConfig
import ch.max.exampdfsearch.search.SearchEngine
import ch.max.exampdfsearch.search.SearchOutcome
import ch.max.exampdfsearch.search.SearchService
import ch.max.exampdfsearch.search.SynonymList
import ch.max.exampdfsearch.search.SynonymRepository
import ch.max.exampdfsearch.search.Words
import ch.max.exampdfsearch.ui.theme.LabelPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.withContext
import ch.max.exampdfsearch.ui.theme.LabelPresets
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class MainViewModel(
    private val repo: ProjectRepository,
    private val labelRepo: LabelRepository,
    private val imports: ImportRepository,
    private val importController: ImportController,
    private val tabRepo: TabRepository,
    private val sessions: PdfSessions,
    private val searchService: SearchService,
    private val synonymRepo: SynonymRepository,
    private val indexes: IndexStores,
    private val settings: AppSettings,
    private val bookmarkRepo: BookmarkRepository,
    private val texRepo: TexRepository,
    private val meaning: MeaningService,
    private val modelManager: ModelManager,
    private val meaningProgress: MeaningProgress,
    private val app: ch.max.exampdfsearch.ExamPdfApp,
    private val answers: AnswerService,
    private val answerModelManager: ModelManager,
) : ViewModel() {

    private fun <T> Flow<T>.hold(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    /** null while the database is still loading, so the screen does not flash an empty state. */
    val projects: StateFlow<List<ProjectUi>?> =
        repo.observeProjects().map { list -> list.map { ProjectUi(it.id, it.name, SearchEngine.of(it.engine)) } }.hold(null)

    /** The last opened project (P3); falls back to the first project if it was deleted. */
    val currentProject: StateFlow<ProjectUi?> =
        combine(projects, repo.observeLastProjectId()) { all, last -> all?.let { l -> l.find { it.id == last } ?: l.firstOrNull() } }
            .hold(null)

    val labels: StateFlow<List<LabelUi>> = currentProject.flatMapLatest { p ->
        if (p == null) flowOf(emptyList()) else repo.observeLabels(p.id).map { l -> l.map { LabelUi(it.id, it.name, it.palette()) } }
    }.hold(emptyList())

    /** Folders and PDFs of the current project, with effective labels and status texts. */
    val files: StateFlow<FilesState> = currentProject.flatMapLatest { p ->
        if (p == null) flowOf(FilesState())
        else combine(repo.observePdfs(p.id), repo.observeFolders(p.id), labels) { pdfs, folders, labels ->
            val nodes = folders.associate { it.id to FolderNode(it.parentId, it.labelId) }
            val byId = labels.associateBy { it.id }

            val children = folders.groupBy { it.parentId }.mapValues { (_, l) -> l.sortedBy { it.name.lowercase() } }
            val ordered = ArrayList<Pair<ch.max.exampdfsearch.data.FolderEntity, Int>>()
            fun walk(parent: Long?, depth: Int) {
                for (f in children[parent].orEmpty()) { ordered += f to depth; walk(f.id, depth + 1) }
            }
            walk(null, 0)
            val countByFolder = pdfs.filter { it.status != PdfStatus.DUPLICATE }.groupingBy { it.folderId }.eachCount()

            FilesState(
                folders = ordered.map { (f, depth) ->
                    FolderUi(f.id, f.name, depth, f.labelId, byId[effectiveLabelId(null, f.id, nodes)], countByFolder[f.id] ?: 0)
                },
                pdfs = pdfs.map { pdf ->
                    FilePdfUi(
                        id = pdf.id, folderId = pdf.folderId, name = pdf.displayName, originalName = pdf.originalName,
                        ownLabelId = pdf.labelId, label = byId[effectiveLabelId(pdf.labelId, pdf.folderId, nodes)],
                        pages = pdf.pageCount, status = pdf.status, searchable = pdf.indexDone, hasTex = pdf.hasTex,
                        statusText = statusText(pdf.status, pdf.statusDetail, pdf.indexDone, pdf.indexedPages, pdf.pageCount),
                    )
                },
            )
        }
    }.hold(FilesState())

    /** The PDFs the menu lists: only the ones that can be opened. */
    val pdfs: StateFlow<List<PdfUi>> = files.map { s ->
        s.pdfs.filter { it.status == PdfStatus.READY }.map { PdfUi(it.id, it.name, it.label) }
    }.hold(emptyList())

    /** Open tabs of the current project, left to right (V2). */
    val tabs: StateFlow<List<TabUi>> = currentProject.flatMapLatest { p ->
        if (p == null) flowOf(emptyList())
        else combine(tabRepo.observe(p.id), files) { tabs, f ->
            tabs.mapNotNull { t ->
                f.pdfs.find { it.id == t.pdfId }?.let { pdf -> TabUi(t.id, t.pdfId, pdf.name, pdf.label?.palette, t.page, t.zoom, t.active) }
            }
        }
    }.hold(emptyList())

    /** Opens the PDF in its tab, or switches to the tab if it is open already. [page] is 0-based. */
    fun openPdf(pdfId: Long, page: Int? = null) {
        val project = currentProject.value ?: return
        viewModelScope.launch { tabRepo.open(project.id, pdfId, page) }
    }

    fun selectTab(tab: TabUi) {
        val project = currentProject.value ?: return
        viewModelScope.launch { tabRepo.select(project.id, tab.id) }
    }

    fun closeTab(tab: TabUi) {
        viewModelScope.launch {
            tabRepo.close(tab.id)
            sessions.close(tab.pdfId)
        }
    }

    fun saveView(tabId: Long, page: Int, zoom: Float) { viewModelScope.launch { tabRepo.saveView(tabId, page, zoom) } }

    suspend fun openSession(pdfId: Long): PdfSession? = sessions.get(pdfId)

    override fun onCleared() { sessions.closeAll() }

    // ---------------------------------------------------------------- Search (phase 2)

    val query = MutableStateFlow("")
    /** The engine of the current project (P2). The choice is saved with the project. */
    val engine: StateFlow<SearchEngine> = currentProject.map { it?.engine ?: SearchEngine.NORMAL_SEARCH }.distinctUntilChanged().hold(SearchEngine.NORMAL_SEARCH)
    private val filterLabelId = MutableStateFlow<Long?>(null)

    /** The label filter (S4); null = "All". A deleted label counts as "All". */
    val filter: StateFlow<Long?> = combine(filterLabelId, labels) { id, l -> id?.takeIf { x -> l.any { it.id == x } } }.hold(null)

    fun setQuery(text: String) { query.value = text }
    fun setEngine(e: SearchEngine) {
        if (!e.isAvailable(modelManager.state.value.installed, answerModelManager.state.value.installed)) return // M2: only after the download
        currentProject.value?.let { p -> viewModelScope.launch { repo.setEngine(p.id, e.number) } }
    }

    private class Submitted(val text: String, val nonce: Int)
    private val submitted = MutableStateFlow(Submitted("", 0))

    /** The Search button and the search key of the keyboard (S1). Engines 2 to 4 wait for it. */
    fun submitSearch() { submitted.value = Submitted(query.value.trim(), submitted.value.nonce + 1) }

    /** Engines that the owner can pick now: 3 and 4 need both models (M2). */
    val availableEngines: StateFlow<List<SearchEngine>> = combine(modelManager.state, answerModelManager.state) { m, a -> SearchEngine.entries.filter { it.isAvailable(m.installed, a.installed) } }
        .distinctUntilChanged().hold(SearchEngine.entries.filter { !it.usesModels })

    val modelState: StateFlow<ModelState> = modelManager.state
    val answerModelState: StateFlow<ModelState> = answerModelManager.state

    init {
        // Engines 3 and 4 load their models while the owner types, so the first search is quick (the answer model takes
        // about 12 s), and free the answer model again when another engine is chosen. Engines 1 and 2 load nothing (S6).
        viewModelScope.launch(Dispatchers.IO) {
            combine(engine, modelManager.state, answerModelManager.state) { e, m, a -> Triple(e, m.installed, a.installed) }.distinctUntilChanged().collect { (e, m, a) ->
                if (e.usesModels && m) meaning.warmUp()
                // Search fix step 4: engines 3 and 4 both use the answer model to check the pages.
                answers.wanted = e.usesModels && m && a
                if (answers.wanted) answers.warmUp() else answers.release()
            }
        }
    }
    fun downloadAnswerModel() = answerModelManager.start()
    fun pauseAnswerModelDownload() = answerModelManager.pause()
    fun deleteAnswerModel() { viewModelScope.launch(Dispatchers.IO) { app.deleteAnswerModel() } }
    fun downloadModel() = modelManager.start()
    fun pauseModelDownload() = modelManager.pause()
    fun deleteModel() { viewModelScope.launch(Dispatchers.IO) { app.deleteModel() } }

    /** How far the pages of the current project are prepared for meaning search (M3), or null. */
    val prepareProgress: StateFlow<ch.max.exampdfsearch.meaning.PrepareProgress?> =
        combine(currentProject, meaningProgress.progress) { p, m -> p?.let { m[it.id] } }.hold(null)

    /** How far the page pictures of the current project are read (search fix step 3), or null. */
    val pictureProgress: StateFlow<ch.max.exampdfsearch.meaning.PrepareProgress?> =
        combine(currentProject, app.pictureProgress.progress) { p, m -> p?.let { m[it.id] } }.hold(null)
    fun setFilter(labelId: Long?) { filterLabelId.value = labelId }

    private val synonymRefresh = MutableStateFlow(0)

    /** The synonym list of the current project as text, one group per line (Y1). */
    val synonymText: StateFlow<String> = combine(currentProject, synonymRefresh) { p, _ -> p }
        .map { p -> if (p == null) "" else withContext(Dispatchers.IO) { synonymRepo.load(p.id) } }
        .hold("")

    fun saveSynonyms(text: String) {
        val project = currentProject.value ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { synonymRepo.save(project.id, text) }
            synonymRefresh.value++
        }
    }

    /** Adds the groups of an imported file (Y2) to the list. Lines that are already there are not added twice. */
    fun importSynonyms(text: String) {
        val have = synonymText.value.lines().map { it.trim() }.toSet()
        val added = text.lines().map { it.trim() }.filter { it.isNotEmpty() && it !in have }
        if (added.isNotEmpty()) saveSynonyms((synonymText.value.trim() + "\n" + added.joinToString("\n")).trim())
    }

    /** Abbreviations found in the PDFs that the list does not have yet (Y3). The owner accepts them one by one. */
    suspend fun abbreviationSuggestions(): List<AbbreviationSuggestion> {
        val project = currentProject.value ?: return emptyList()
        return withContext(Dispatchers.Default) {
            AbbreviationFinder.suggest(indexes.get(project.id).allTexts().asSequence(), SynonymList.parse(synonymText.value))
        }
    }

    private val lineBreaks = Regex("\\s+")

    private data class PdfCtx(val name: String, val label: LabelUi?, val labelPosition: Int?)
    private data class SearchInput(val project: ProjectUi?, val text: String, val engine: SearchEngine, val filter: Long?, val nonce: Int = 0)
    private data class SearchEnv(val synonyms: SynonymList, val pdfs: Map<Long, PdfCtx>, val indexVersion: Int)

    /** Name, label and label position of every PDF that can be opened. Only changes when one of these changes. */
    private val searchContext: Flow<Map<Long, PdfCtx>> = combine(files, labels) { f, l ->
        val position = l.mapIndexed { i, x -> x.id to i }.toMap()
        f.pdfs.filter { it.status == PdfStatus.READY }.associate { it.id to PdfCtx(it.name, it.label, it.label?.let { x -> position[x.id] }) }
    }.distinctUntilChanged()

    /** Changes when pages are added to the index, so results grow while PDFs are still being read. */
    private val indexVersion: Flow<Int> = currentProject.flatMapLatest { p -> if (p == null) flowOf(0) else indexes.get(p.id).version }

    private val typedQuery: Flow<String> = query.debounce { if (it.isBlank()) 0L else RankingConfig.TYPING_PAUSE_MS }.distinctUntilChanged()

    /** The text to search for: what is typed (engine 1), or what was sent with the Search button (engines 2 to 4). */
    private val searchText: Flow<Pair<String, Int>> = combine(typedQuery, query, submitted, engine) { typed, now, sent, e ->
        if (e.startsOnButton) (if (now.isBlank()) "" else sent.text) to sent.nonce else typed to 0
    }.distinctUntilChanged()

    val searchState: StateFlow<SearchUiState> = combine(
        combine(currentProject, searchText, engine, filter) { p, q, e, f -> SearchInput(p, q.first, e, f, q.second) },
        combine(synonymText.map { SynonymList.parse(it) }, searchContext, indexVersion) { s, c, v -> SearchEnv(s, c, v) },
    ) { input, env -> input to env }
        .transformLatest { (input, env) ->
            val project = input.project
            if (project == null || input.text.isBlank()) { emit(SearchUiState(query = input.text)); return@transformLatest }
            val keyword = withContext(Dispatchers.Default) { keywordSearch(input, env, project) }
            // Engines 1 and 2 use no model: the pages with the words are the result.
            if (!input.engine.usesModels) { emit(toUi(input, project, env, keyword.first, keyword.second, null)); return@transformLatest }
            // Engines 3 and 4: the pages with the words come at once, the pages by meaning a moment later.
            emit(toUi(input, project, env, keyword.first, keyword.second, "Looking for pages with the same meaning…"))
            val withMeaning = withContext(Dispatchers.Default) { withMeaning(input, project, env, keyword.first) }
            // Search fix step 4: the answer model checks the best pages. Until then the list by words and meaning is shown.
            val found = withMeaning.found
            if (found == null || !answers.modelInstalled) { emit(withMeaning.state); return@transformLatest }
            emit(withMeaning.state.copy(notice = "Checking which pages fit your question…", answer = null))
            emit(withContext(Dispatchers.Default) { withCheck(input, project, env, keyword.first, found, withMeaning.state) })
        }
        .hold(SearchUiState())

    private fun allowedPdfs(input: SearchInput, env: SearchEnv): Set<Long>? =
        input.filter?.let { id -> env.pdfs.filterValues { it.label?.id == id }.keys }

    private fun keywordSearch(input: SearchInput, env: SearchEnv, project: ProjectUi): Pair<SearchOutcome, List<RankedHit>> {
        val started = System.nanoTime()
        val outcome = searchService.search(project.id, input.text, input.engine, env.synonyms, allowedPdfs(input, env))
        val ranked = Ranker.rank(outcome.hits) { env.pdfs[it]?.labelPosition }.filter { it.hit.pdfId in env.pdfs }.take(RankingConfig.MAX_RESULTS)
        android.util.Log.i("Search", "\"${input.text}\" (engine ${input.engine.number}): ${ranked.size} hits in ${(System.nanoTime() - started) / 1_000_000} ms")
        return outcome to ranked
    }

    /** Engines 3 and 4: mixes the keyword hits with the pages found by meaning. If meaning search cannot run, the keyword hits stay and a line says why (R6). */
    /** The result of engines 3 and 4 before the check, and the pages found by meaning (null if meaning search did not run). */
    private class MeaningStep(val state: SearchUiState, val found: List<MeaningHit>?)

    private fun withMeaning(input: SearchInput, project: ProjectUi, env: SearchEnv, outcome: SearchOutcome): MeaningStep {
        val started = System.nanoTime()
        val store = indexes.get(project.id)
        return try {
            val found = meaning.search(project.id, input.text, allowedPdfs(input, env)).filter { it.pdfId in env.pdfs }
            val ranked = Ranker.rankMixed(outcome.hits, found, { env.pdfs[it]?.labelPosition }) { m -> meaningSnippet(store.pageText(m.pdfId, m.page), store.pictureText(m.pdfId, m.page), m) }
                .filter { it.hit.pdfId in env.pdfs }.take(RankingConfig.MAX_RESULTS)
            android.util.Log.i("Search", "\"${input.text}\" (engine ${input.engine.number}): ${ranked.size} hits with meaning in ${(System.nanoTime() - started) / 1_000_000} ms")
            val request = if (input.engine == SearchEngine.ANSWER_SEARCH) answerRequest(input, env, store, ranked, found) else null
            MeaningStep(toUi(input, project, env, outcome, ranked, preparingNotice(store), request), found)
        } catch (e: Throwable) {
            val ranked = Ranker.rank(outcome.hits) { env.pdfs[it]?.labelPosition }.filter { it.hit.pdfId in env.pdfs }.take(RankingConfig.MAX_RESULTS)
            MeaningStep(toUi(input, project, env, outcome, ranked, (e as? ch.max.exampdfsearch.meaning.MeaningUnavailable)?.message ?: "Meaning search did not work. The pages with your words are shown."), null)
        }
    }

    private fun preparingNotice(store: ch.max.exampdfsearch.search.IndexStore): String? {
        val (done, total) = store.vectorProgress()
        return if (done < total) "Meaning search is still preparing the pages ($done of $total). Some pages may be missing." else null
    }

    private val checkedSearch = ch.max.exampdfsearch.answer.CheckedSearch(ch.max.exampdfsearch.answer.PageChecker(answers))

    /** Search fix step 4: the best pages are checked by the answer model. If that cannot run, the list before stays (R6). */
    private suspend fun withCheck(input: SearchInput, project: ProjectUi, env: SearchEnv, outcome: SearchOutcome, found: List<MeaningHit>, before: SearchUiState): SearchUiState {
        val store = indexes.get(project.id)
        return try {
            val result = checkedSearch.run(input.text, outcome.hits, found, store, { env.pdfs[it]?.labelPosition }) { m ->
                meaningSnippet(store.pageText(m.pdfId, m.page), store.pictureText(m.pdfId, m.page), m)
            }
            val ranked = result.ranked.filter { it.hit.pdfId in env.pdfs }.take(RankingConfig.MAX_RESULTS)
            android.util.Log.i("Search", "\"${input.text}\" (engine ${input.engine.number}): checked ${result.checked}, chose ${result.chosen?.size}, ${ranked.size} hits in ${result.ms} ms")
            val forAnswer = AnswerSources.pagesForAnswer(ranked, result.chosen) { it.hit.pdfId to it.hit.page }
            val request = if (input.engine == SearchEngine.ANSWER_SEARCH) answerRequest(input, env, store, forAnswer, found) else null
            toUi(input, project, env, outcome, ranked, preparingNotice(store), request)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            android.util.Log.w("Search", "page check failed: ${e.message}")
            before.copy(notice = "The pages could not be checked. They are shown as found.")
        }
    }

    /** The 3 to 5 best pages with one passage each (R2). Pages of a .tex file have no page number, so they are not used. */
    private fun answerRequest(input: SearchInput, env: SearchEnv, store: ch.max.exampdfsearch.search.IndexStore, ranked: List<RankedHit>, found: List<MeaningHit>): AnswerRequest {
        val passageOf = found.associate { (it.pdfId to it.page) to it.passage }
        val sources = ArrayList<AnswerSource>()
        val refs = HashMap<Int, AnswerRefUi>()
        for (r in ranked) {
            if (sources.size >= AnswerSources.MAX_SOURCES) break
            if (TexPages.isTex(r.hit.page)) continue
            val ctx = env.pdfs[r.hit.pdfId] ?: continue
            val text = AnswerSources.bestPassage(input.text, store.pageText(r.hit.pdfId, r.hit.page) ?: continue, passageOf[r.hit.pdfId to r.hit.page], store.pictureText(r.hit.pdfId, r.hit.page)) ?: continue
            val n = sources.size + 1
            sources += AnswerSource(n, r.hit.pdfId, r.hit.page, text.replace(lineBreaks, " "))
            refs[n] = AnswerRefUi(n, r.hit.pdfId, r.hit.page, ctx.name, ctx.label)
        }
        return AnswerRequest(input.text, sources, refs)
    }

    private val stopCount = MutableStateFlow(0)

    /** Stop button of the written answer (R4). The words written so far stay. */
    fun stopAnswer() { stopCount.value++ }

    /** The written answer of the current search, word by word (R1). A new search replaces it and stops the writing (R4). */
    val answer: StateFlow<AnswerUi?> = searchState.map { it.answer }.distinctUntilChanged()
        .flatMapLatest { request ->
            if (request == null) flowOf(null)
            else {
                val startStops = stopCount.value
                AnswerStream.run(request, stopCount.filter { it != startStops }.map { }) { prompt -> answers.answer(prompt) }
                    .catch { e -> android.util.Log.w("Answer", "no answer: ${e.message}") }
                    .flowOn(Dispatchers.Default)
            }
        }
        .hold(null)

    /** A page named by the answer: opens it like a result (R2). */
    fun openSource(ref: AnswerRefUi) {
        currentHit.value = ref.pdfId to ref.page
        openPdf(ref.pdfId, ref.page)
        jump.value = JumpRequest(ref.pdfId, ref.page, ++jumpCounter)
    }

    private fun meaningSnippet(pageText: String?, picture: String, m: MeaningHit): String =
        pageText?.let { Passages.ofPage(it, picture).getOrNull(m.passage) }?.replace(lineBreaks, " ")?.take(220)?.let { if (it.length == 220) "$it…" else it }.orEmpty()

    private fun toUi(input: SearchInput, project: ProjectUi, env: SearchEnv, outcome: SearchOutcome, ranked: List<RankedHit>, notice: String?, answer: AnswerRequest? = null): SearchUiState {
        val store = indexes.get(project.id)
        return SearchUiState(
            query = input.text,
            results = ranked.map { r ->
                val ctx = env.pdfs.getValue(r.hit.pdfId)
                val info = store.pageInfo(r.hit.pdfId, r.hit.page)
                SearchResultUi(
                    pdfId = r.hit.pdfId, name = ctx.name, label = ctx.label, page = r.hit.page, snippet = Words.pieces(r.hit.snippet).map { it.copy(text = it.text.replace(lineBreaks, " ")) },
                    bySynonym = r.hit.bySynonym, fromScan = info?.source == PageSource.OCR, hardToRead = info?.hardToRead == true,
                    fromTex = TexPages.isTex(r.hit.page), byMeaning = r.hit.byMeaning, byPicture = r.hit.byPicture,
                )
            },
            corrections = outcome.corrections, match = outcome.match, projectId = project.id, notice = notice, answer = answer,
        )
    }

    /** "Reading PDFs: 12 of 53 ready", or null when everything is in the index. */
    val readingNote: StateFlow<String?> = files.map { f ->
        val readable = f.pdfs.count { it.status == PdfStatus.READY }
        val done = f.readyCount
        val waiting = f.pdfs.count { it.status == PdfStatus.QUEUED || it.status == PdfStatus.COPYING }
        if (readable == done && waiting == 0) null else "Reading PDFs: $done of ${readable + waiting} ready. More pages are found while this goes on."
    }.distinctUntilChanged().hold(null)

    // Part B (2026-12-19): the synonym list made by the answer model.

    private val suggestionStore = ch.max.exampdfsearch.answer.SynonymSuggestionStore(app.filesDir)
    private val suggestionRefresh = MutableStateFlow(0)

    /** What the synonym dialog shows about the suggestions of the answer model. */
    val synonymGen: StateFlow<SynonymGenUi> =
        combine(currentProject, answerModelManager.state.map { it.installed }.distinctUntilChanged(), suggestionRefresh) { p, m, _ -> p to m }
            .flatMapLatest { (p, model) ->
                if (p == null) flowOf(SynonymGenUi.Idle(null))
                else androidx.work.WorkManager.getInstance(app).getWorkInfosForUniqueWorkFlow(ch.max.exampdfsearch.answer.SynonymWorker.name(p.id)).map { infos ->
                    val info = infos.lastOrNull()
                    val running = info != null && !info.state.isFinished
                    val saved = withContext(Dispatchers.IO) { suggestionStore.load(p.id) }
                    when {
                        running -> SynonymGenUi.Running(
                            info!!.progress.getInt(ch.max.exampdfsearch.answer.SynonymWorker.KEY_DONE, 0),
                            info.progress.getInt(ch.max.exampdfsearch.answer.SynonymWorker.KEY_TOTAL, 0),
                        )
                        saved != null -> SynonymGenUi.Ready(saved.lines)
                        !model -> SynonymGenUi.NeedsModel
                        else -> SynonymGenUi.Idle(
                            if (info?.state == androidx.work.WorkInfo.State.FAILED) info.outputData.getString(ch.max.exampdfsearch.answer.SynonymWorker.KEY_ERROR) ?: "The list could not be made." else null,
                        )
                    }
                }
            }
            .distinctUntilChanged().hold(SynonymGenUi.Idle(null))

    fun startSynonymSuggestions() {
        val p = currentProject.value ?: return
        if (!answerModelManager.state.value.installed) return
        viewModelScope.launch(Dispatchers.IO) {
            suggestionStore.answerOffer(p.id)
            ch.max.exampdfsearch.answer.SynonymWorker.start(app, p.id)
            suggestionRefresh.value++
        }
    }

    fun stopSynonymSuggestions() {
        val p = currentProject.value ?: return
        ch.max.exampdfsearch.answer.SynonymWorker.stop(app, p.id)
    }

    /** The owner added the chosen suggestions, or discarded them. */
    fun clearSynonymSuggestions() {
        val p = currentProject.value ?: return
        viewModelScope.launch(Dispatchers.IO) { suggestionStore.clear(p.id); suggestionRefresh.value++ }
    }

    /** "Not now" on the offer after the import. */
    fun dismissSynonymOffer() {
        val p = currentProject.value ?: return
        viewModelScope.launch(Dispatchers.IO) { suggestionStore.answerOffer(p.id); suggestionRefresh.value++ }
    }

    /**
     * The offer after the import ("Create a synonym list from your PDFs?"), or null: shown once per project, when all
     * PDFs are read, the list is empty and no suggestions are there or being made.
     */
    val synonymOffer: StateFlow<SynonymOfferUi?> = combine(
        combine(currentProject, readingNote, files) { p, note, f -> Triple(p, note, f.readyCount) },
        synonymText, synonymGen, suggestionRefresh,
    ) { (p, note, ready), text, gen, _ ->
        if (p == null || note != null || ready == 0 || text.isNotBlank()) return@combine null
        if (gen !is SynonymGenUi.Idle && gen !is SynonymGenUi.NeedsModel) return@combine null
        if (withContext(Dispatchers.IO) { suggestionStore.offerAnswered(p.id) }) null else SynonymOfferUi(needsModel = gen is SynonymGenUi.NeedsModel)
    }.distinctUntilChanged().hold(null)

    // Open a result and walk through the results (S5, V3).

    private val currentHit = MutableStateFlow<Pair<Long, Int>?>(null)
    val jump = MutableStateFlow<JumpRequest?>(null)
    private var jumpCounter = 0L

    /** Index of the open result in the result list, and what "Previous hit" and "Next hit" can do. */
    val hitNav: StateFlow<HitNav> = combine(searchState, currentHit) { s, hit ->
        val i = hit?.let { (pdf, page) -> s.results.indexOfFirst { it.pdfId == pdf && it.page == page } }?.takeIf { it >= 0 }
        HitNav(canPrevious = i != null && i > 0, canNext = s.results.isNotEmpty() && (i == null || i < s.results.lastIndex), current = i)
    }.hold(HitNav())

    fun openResult(index: Int) {
        val r = searchState.value.results.getOrNull(index) ?: return
        currentHit.value = r.pdfId to r.page
        // A hit in a .tex file has no page: the PDF opens where it was, or on the first page.
        val page = if (TexPages.isTex(r.page)) 0 else r.page
        openPdf(r.pdfId, page)
        jump.value = JumpRequest(r.pdfId, page, ++jumpCounter)
    }

    fun nextHit() { val n = hitNav.value; openResult(if (n.current == null) 0 else n.current + 1) }
    fun previousHit() { hitNav.value.current?.let { openResult(it - 1) } }
    fun consumeJump(nonce: Long) { if (jump.value?.nonce == nonce) jump.value = null }

    /**
     * Rectangles to mark on a page for the words of the current search (V3). The index says which characters of the page
     * text match; the boxes of those characters come from the PDF (or from the stored OCR words for scanned pages).
     */
    suspend fun highlights(pdfId: Long, page: Int): List<NormRect> = withContext(Dispatchers.Default) {
        if (TexPages.isTex(page)) return@withContext emptyList()
        val state = searchState.value
        val match = state.match ?: return@withContext emptyList()
        val store = indexes.get(state.projectId ?: return@withContext emptyList())
        val (plain, ranges) = Words.matchRanges(store.highlighted(pdfId, page, match) ?: return@withContext emptyList())
        if (ranges.isEmpty()) return@withContext emptyList()
        if (store.pageInfo(pdfId, page)?.source == PageSource.OCR) {
            val words = store.ocrWords(pdfId, page)
            ranges.flatMap { r -> words.filter { it.start <= r.last && it.end > r.first }.map { it.rect } }
        } else {
            val text = sessions.get(pdfId)?.pageText(page) ?: return@withContext emptyList()
            if (!Words.sameText(text.text, plain)) emptyList()
            else HighlightRects.merge(text.boxes.map { NormRect(it.left, it.top, it.right, it.bottom) }, ranges)
        }
    }

    // ---------------------------------------------------------------- Comfort (phase 3)

    val appearance = settings.appearance
    fun setDark(dark: Boolean) = settings.setDark(dark)
    fun setDarkPdfPages(on: Boolean) = settings.setDarkPdfPages(on)

    /** Bookmarks of the current project, in the order they were made (V4). */
    val bookmarks: StateFlow<List<BookmarkUi>> = currentProject.flatMapLatest { p ->
        if (p == null) flowOf(emptyList())
        else combine(bookmarkRepo.observe(p.id), files) { list, f ->
            list.mapNotNull { b -> f.pdfs.find { it.id == b.pdfId }?.let { BookmarkUi(b.id, b.pdfId, it.name, it.label, b.page) } }
        }
    }.hold(emptyList())

    /** Bookmarks or removes the bookmark of a page. [page] is 0-based. */
    fun toggleBookmark(pdfId: Long, page: Int) {
        val project = currentProject.value ?: return
        viewModelScope.launch { bookmarkRepo.toggle(project.id, pdfId, page) }
    }

    fun removeBookmark(id: Long) { viewModelScope.launch { bookmarkRepo.remove(id) } }

    fun openBookmark(b: BookmarkUi) {
        openPdf(b.pdfId, b.page)
        jump.value = JumpRequest(b.pdfId, b.page, ++jumpCounter)
    }

    /** Attaches the text of a .tex file to a PDF (I8). */
    fun attachTex(pdfId: Long, text: String) {
        viewModelScope.launch {
            val n = texRepo.attach(pdfId, text)
            if (n > 0 && (app.modelFiles.installed() || app.answerModelFiles.installed())) currentProject.value?.let { ch.max.exampdfsearch.meaning.MeaningWorker.schedule(app, it.id) }
            importMessage.value = if (n == 0) "That .tex file has no text to search." else "The .tex file is attached. Its text can be found now."
        }
    }

    fun removeTex(pdfId: Long) { viewModelScope.launch { texRepo.remove(pdfId) } }

    fun importZip(uri: Uri) {
        val project = currentProject.value ?: return
        importMessage.value = "Unpacking the ZIP file…"
        viewModelScope.launch { importMessage.value = importController.importZip(project.id, uri).message }
    }

    // Folder shown on "Add or label PDFs".
    private val selectedFolder = MutableStateFlow<Long?>(null)
    val selectedFolderId: StateFlow<Long?> = combine(selectedFolder, files) { id, f ->
        if (f.folders.any { it.id == id }) id else f.folders.firstOrNull()?.id
    }.hold(null)

    /** Result of the last import, shown above the PDF table. */
    val importMessage = MutableStateFlow<String?>(null)

    fun createProject(name: String) { viewModelScope.launch { repo.createProject(name) } }
    fun renameProject(id: Long, name: String) { viewModelScope.launch { repo.renameProject(id, name) } }
    fun selectProject(id: Long) { importMessage.value = null; filterLabelId.value = null; viewModelScope.launch { repo.selectProject(id) } }
    fun deleteProject(id: Long) { viewModelScope.launch { repo.deleteProject(id) } }

    fun selectFolder(id: Long) { selectedFolder.value = id }

    fun importFolder(uri: Uri) {
        val project = currentProject.value ?: return
        importMessage.value = "Looking for PDFs in the folder…"
        viewModelScope.launch { importMessage.value = importController.importFolder(project.id, uri).message }
    }

    /** Single files go into the folder that is open on the screen. */
    fun importFiles(uris: List<Uri>) {
        val project = currentProject.value ?: return
        val folder = selectedFolderId.value
        viewModelScope.launch { importMessage.value = importController.importFiles(project.id, folder, uris).message }
    }

    /** Problem of the last label change ("name already used"), shown in the label dialog. */
    val labelMessage = MutableStateFlow<String?>(null)

    fun addLabel(name: String) {
        val project = currentProject.value ?: return
        val preset = LabelPresets.firstUnused(labels.value.map { it.palette })
        viewModelScope.launch {
            val id = labelRepo.add(project.id, name, preset.palette)
            labelMessage.value = if (id == null) NAME_PROBLEM else null
        }
    }

    fun renameLabel(id: Long, name: String) {
        viewModelScope.launch { labelMessage.value = if (labelRepo.rename(id, name)) null else NAME_PROBLEM }
    }

    fun moveLabel(id: Long, delta: Int) { viewModelScope.launch { labelRepo.move(id, delta) } }
    fun recolourLabel(id: Long, preset: LabelPreset) { viewModelScope.launch { labelRepo.recolour(id, preset.palette) } }
    fun deleteLabel(id: Long) { viewModelScope.launch { labelRepo.delete(id) } }
    fun clearLabelMessage() { labelMessage.value = null }

    fun renamePdf(id: Long, name: String) { viewModelScope.launch { imports.renamePdf(id, name) } }
    fun setPdfLabel(id: Long, labelId: Long?) { viewModelScope.launch { imports.setPdfLabel(id, labelId) } }
    fun setFolderLabel(id: Long, labelId: Long?) { viewModelScope.launch { imports.setFolderLabel(id, labelId) } }
    fun removePdf(id: Long) { viewModelScope.launch { imports.removePdf(id) } }

    private fun statusText(status: PdfStatus, detail: String?, indexDone: Boolean, indexedPages: Int, pages: Int) = when (status) {
        PdfStatus.QUEUED -> "Waiting"
        PdfStatus.COPYING -> "Copying…"
        PdfStatus.READY -> when {
            indexDone -> "Ready"
            indexedPages == 0 -> "Waiting to be read"
            else -> "Reading page ${(indexedPages + 1).coerceAtMost(pages)} of $pages"
        }
        PdfStatus.DAMAGED -> "Cannot open: ${detail?.lowercase() ?: "damaged file"}"
        PdfStatus.PASSWORD_PROTECTED -> "Cannot open: password protected"
        PdfStatus.DUPLICATE -> "Skipped. ${detail ?: "Already in this project"}"
    }

    private companion object {
        const val NAME_PROBLEM = "That name is empty or already used by another label."
    }
}
