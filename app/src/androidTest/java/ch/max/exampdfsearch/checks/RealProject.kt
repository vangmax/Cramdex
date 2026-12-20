package ch.max.exampdfsearch.checks

import androidx.test.platform.app.InstrumentationRegistry
import ch.max.exampdfsearch.data.create
import androidx.room.useReaderConnection
import ch.max.exampdfsearch.meaning.*

import android.content.Context
import ch.max.exampdfsearch.data.AppDatabase
import ch.max.exampdfsearch.search.IndexStores
import ch.max.exampdfsearch.search.RankedHit
import ch.max.exampdfsearch.search.Ranker
import ch.max.exampdfsearch.search.RankingConfig
import ch.max.exampdfsearch.search.SearchEngine
import ch.max.exampdfsearch.search.SearchOutcome
import ch.max.exampdfsearch.search.SearchService
import ch.max.exampdfsearch.search.SynonymList

/**
 * Helper for manual checks on the owner's real project (only reads): PDF names, label positions, and engine 3 run the
 * same way as MainViewModel.withMeaning (keyword hits + meaning hits, Ranker.rankMixed, cap at MAX_RESULTS).
 */
class RealProject(ctx: Context, val projectId: Long = 1) {
    val stores = IndexStores(ctx.filesDir)
    val store = stores.get(projectId)

    /**
     * The repository uses neutral names for the owner's PDFs (test list, docs). The git-ignored asset
     * private_pdf_names.json maps each real file name to its neutral name; without it the real names are used.
     */
    private val neutral: Map<String, String> = runCatching {
        val o = org.json.JSONObject(InstrumentationRegistry.getInstrumentation().context.assets.open("private_pdf_names.json").bufferedReader().readText())
        o.keys().asSequence().associateWith { o.getString(it) }
    }.getOrDefault(emptyMap())

    /** pdfId to original file name (neutral, see above), and pdfId to label position (null without label). */
    val names = HashMap<Long, String>()
    val labelPos = HashMap<Long, Int?>()

    init {
        val db = AppDatabase.create(ctx)
        kotlinx.coroutines.runBlocking {
            db.useReaderConnection { c ->
                c.usePrepared(
                    "SELECT p.id, p.originalName, l.position FROM pdf_files p LEFT JOIN labels l ON l.id = p.labelId WHERE p.projectId = $projectId",
                ) { st ->
                    while (st.step()) {
                        names[st.getLong(0)] = neutral[st.getText(1)] ?: st.getText(1)
                        labelPos[st.getLong(0)] = if (st.isNull(2)) null else st.getInt(2)
                    }
                }
            }
        }
        db.close()
    }

    fun idOf(fileName: String): Long? = names.entries.firstOrNull { it.value == fileName }?.key

    fun short(pdfId: Long): String = (names[pdfId] ?: "pdf$pdfId").removeSuffix(".pdf").replace("Course_", "").replace("Course ", "")

    class Engine3(val outcome: SearchOutcome, val meaning: List<MeaningHit>, val ranked: List<RankedHit>, val all: List<RankedHit>, val ms: Long)

    /** Engine 3 exactly as the app runs it (no label filter, empty synonym list as on the tablet). */
    fun engine3(service: MeaningService, q: String): Engine3 {
        val t0 = System.nanoTime()
        val outcome = SearchService(stores).search(projectId, q, SearchEngine.RAG_CHECKED, SynonymList.EMPTY, null)
        val found = service.search(projectId, q, null)
        val all = Ranker.rankMixed(outcome.hits, found, { labelPos[it] }) { "" }
        return Engine3(outcome, found, all.take(RankingConfig.MAX_RESULTS), all, (System.nanoTime() - t0) / 1_000_000)
    }

    /** Engine 3 with the page check of search fix step 4, as MainViewModel.withCheck runs it. */
    fun engine3Checked(service: MeaningService, checked: ch.max.exampdfsearch.answer.CheckedSearch, q: String): Engine3 {
        val t0 = System.nanoTime()
        val outcome = SearchService(stores).search(projectId, q, SearchEngine.RAG_CHECKED, SynonymList.EMPTY, null)
        val found = service.search(projectId, q, null)
        val all = kotlinx.coroutines.runBlocking { checked.run(q, outcome.hits, found, store, { labelPos[it] }) { "" } }.ranked
        return Engine3(outcome, found, all.take(RankingConfig.MAX_RESULTS), all, (System.nanoTime() - t0) / 1_000_000)
    }

    /** Engine 1 (normal search) or 2 (RAG search, no model) as the app runs it. */
    fun keywordOnly(q: String, engine: SearchEngine = SearchEngine.NORMAL_SEARCH): List<RankedHit> {
        val outcome = SearchService(stores).search(projectId, q, engine, SynonymList.EMPTY, null)
        return Ranker.rank(outcome.hits) { labelPos[it] }.take(RankingConfig.MAX_RESULTS)
    }

    fun engine2(q: String): List<RankedHit> = keywordOnly(q)
}
