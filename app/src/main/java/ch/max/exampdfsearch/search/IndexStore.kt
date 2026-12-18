package ch.max.exampdfsearch.search

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteException
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import ch.max.exampdfsearch.meaning.PassageVector
import ch.max.exampdfsearch.meaning.VectorMatrix
import ch.max.exampdfsearch.meaning.VectorMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.concurrent.ConcurrentHashMap

enum class PageSource { TEXT, OCR, TEX }

/** A recognised word of a scanned page: where it is in the page text, and where on the page. */
data class OcrWord(val start: Int, val end: Int, val rect: NormRect)

/** The text of one page of the index. */
data class PageText(val pdfId: Long, val page: Int, val text: String)

/** What the index knows about a page. */
data class PageInfo(val source: PageSource, val hardToRead: Boolean)

/**
 * The search index of ONE project: a SQLite file with an FTS5 table (one row per page), the recognised words of scanned
 * pages, and the list of all words (for typo correction). Separate from the main database, so the index can change
 * without a migration of the app's tables.
 *
 * Uses the SQLite that comes with the app (androidx.sqlite bundled), because the SQLite of Android has no FTS5.
 * One connection writes and one reads (WAL mode), each used by one thread at a time, so a search never waits for the
 * reading of PDFs for long.
 */
class IndexStore(private val file: File) {
    private class Connections(val write: SQLiteConnection, val read: SQLiteConnection)

    private val connections: Connections by lazy { open() }
    private val writeLock = Any()
    private val readLock = Any()

    private val versionFlow = MutableStateFlow(0)

    /** Changes whenever pages are added or removed, so a search can run again with the new pages. */
    val version: StateFlow<Int> get() = versionFlow

    @Volatile private var vocabularyCache: Pair<Int, Vocabulary>? = null

    private val vectorVersion = MutableStateFlow(0)
    @Volatile private var matrixCache: Pair<Int, VectorMatrix>? = null

    private fun open(): Connections {
        file.parentFile?.mkdirs()
        val driver = BundledSQLiteDriver()
        val write = driver.open(file.absolutePath)
        write.query("PRAGMA journal_mode = WAL") { }
        write.exec("PRAGMA synchronous = NORMAL")
        write.exec(
            "CREATE VIRTUAL TABLE IF NOT EXISTS page_fts USING fts5(text, pdf_id UNINDEXED, page UNINDEXED, " +
                "tokenize = 'porter unicode61 remove_diacritics 2')",
        )
        write.exec(
            "CREATE TABLE IF NOT EXISTS page_info(pdf_id INTEGER NOT NULL, page INTEGER NOT NULL, source TEXT NOT NULL, " +
                "hard INTEGER NOT NULL, fts_rowid INTEGER NOT NULL, PRIMARY KEY(pdf_id, page))",
        )
        write.exec(
            "CREATE TABLE IF NOT EXISTS ocr_words(pdf_id INTEGER NOT NULL, page INTEGER NOT NULL, start INTEGER NOT NULL, " +
                "end_ INTEGER NOT NULL, l REAL NOT NULL, t REAL NOT NULL, r REAL NOT NULL, b REAL NOT NULL)",
        )
        write.exec("CREATE INDEX IF NOT EXISTS ocr_words_page ON ocr_words(pdf_id, page)")
        write.exec("CREATE TABLE IF NOT EXISTS vocab(word TEXT PRIMARY KEY NOT NULL) WITHOUT ROWID")
        // Meaning search (phase 4): one vector per passage, and a mark for pages whose passages are done.
        write.exec(
            "CREATE TABLE IF NOT EXISTS passage_vec(pdf_id INTEGER NOT NULL, page INTEGER NOT NULL, n INTEGER NOT NULL, " +
                "vec BLOB NOT NULL, PRIMARY KEY(pdf_id, page, n)) WITHOUT ROWID",
        )
        write.exec("CREATE TABLE IF NOT EXISTS passage_done(pdf_id INTEGER NOT NULL, page INTEGER NOT NULL, PRIMARY KEY(pdf_id, page)) WITHOUT ROWID")
        return Connections(write, driver.open(file.absolutePath))
    }

    // Small helpers: values are bound by position, never put into the SQL text.

    private fun SQLiteStatement.bindAll(args: Array<out Any?>) {
        args.forEachIndexed { i, a ->
            when (a) {
                null -> bindNull(i + 1)
                is Int -> bindLong(i + 1, a.toLong())
                is Long -> bindLong(i + 1, a)
                is Float -> bindDouble(i + 1, a.toDouble())
                is Double -> bindDouble(i + 1, a)
                is ByteArray -> bindBlob(i + 1, a)
                else -> bindText(i + 1, a.toString())
            }
        }
    }

    private fun SQLiteConnection.exec(sql: String, vararg args: Any?) {
        prepare(sql).use { it.bindAll(args); it.step() }
    }

    private fun <T> SQLiteConnection.query(sql: String, vararg args: Any?, row: (SQLiteStatement) -> T): List<T> =
        prepare(sql).use { st ->
            st.bindAll(args)
            buildList { while (st.step()) add(row(st)) }
        }

    private fun <T> read(block: SQLiteConnection.() -> T): T = synchronized(readLock) { connections.read.block() }

    private inline fun <T> write(block: SQLiteConnection.() -> T): T = synchronized(writeLock) {
        val c = connections.write
        c.exec("BEGIN")
        try {
            c.block().also { c.exec("COMMIT") }
        } catch (e: Throwable) {
            runCatching { c.exec("ROLLBACK") }
            throw e
        }
    }

    /** Puts the text of one page into the index. A page that is already there is replaced. */
    fun addPage(pdfId: Long, page: Int, text: String, source: PageSource = PageSource.TEXT, hardToRead: Boolean = false, words: List<OcrWord> = emptyList()) {
        write {
            removePage(pdfId, page)
            exec("INSERT INTO page_fts(text, pdf_id, page) VALUES (?, ?, ?)", text, pdfId, page)
            val rowid = query("SELECT last_insert_rowid()") { it.getLong(0) }.single()
            exec("INSERT INTO page_info VALUES (?, ?, ?, ?, ?)", pdfId, page, source.name, if (hardToRead) 1 else 0, rowid)
            for (w in words) exec("INSERT INTO ocr_words VALUES (?, ?, ?, ?, ?, ?, ?, ?)", pdfId, page, w.start, w.end, w.rect.left, w.rect.top, w.rect.right, w.rect.bottom)
            for (word in Words.split(text).toSet()) if (word.length >= 2) exec("INSERT OR IGNORE INTO vocab(word) VALUES (?)", word)
        }
        vectorVersion.value++
        versionFlow.value++
    }

    private fun SQLiteConnection.removePage(pdfId: Long, page: Int) {
        query("SELECT fts_rowid FROM page_info WHERE pdf_id = ? AND page = ?", pdfId, page) { it.getLong(0) }
            .forEach { exec("DELETE FROM page_fts WHERE rowid = ?", it) }
        exec("DELETE FROM page_info WHERE pdf_id = ? AND page = ?", pdfId, page)
        exec("DELETE FROM ocr_words WHERE pdf_id = ? AND page = ?", pdfId, page)
        dropVectors(pdfId, page)
    }

    private fun SQLiteConnection.dropVectors(pdfId: Long, page: Int) {
        exec("DELETE FROM passage_vec WHERE pdf_id = ? AND page = ?", pdfId, page)
        exec("DELETE FROM passage_done WHERE pdf_id = ? AND page = ?", pdfId, page)
    }

    /** Removes all pages of a PDF. */
    fun removePdf(pdfId: Long) {
        write {
            query("SELECT fts_rowid FROM page_info WHERE pdf_id = ?", pdfId) { it.getLong(0) }.forEach { exec("DELETE FROM page_fts WHERE rowid = ?", it) }
            exec("DELETE FROM page_info WHERE pdf_id = ?", pdfId)
            exec("DELETE FROM ocr_words WHERE pdf_id = ?", pdfId)
            exec("DELETE FROM passage_vec WHERE pdf_id = ?", pdfId)
            exec("DELETE FROM passage_done WHERE pdf_id = ?", pdfId)
        }
        vectorVersion.value++
        versionFlow.value++
    }

    /** Removes the text of an attached .tex file (pages below 0, see [TexPages]). */
    fun removeTex(pdfId: Long) {
        write {
            query("SELECT fts_rowid FROM page_info WHERE pdf_id = ? AND page < 0", pdfId) { it.getLong(0) }.forEach { exec("DELETE FROM page_fts WHERE rowid = ?", it) }
            exec("DELETE FROM page_info WHERE pdf_id = ? AND page < 0", pdfId)
            exec("DELETE FROM passage_vec WHERE pdf_id = ? AND page < 0", pdfId)
            exec("DELETE FROM passage_done WHERE pdf_id = ? AND page < 0", pdfId)
        }
        vectorVersion.value++
        versionFlow.value++
    }

    fun pageInfo(pdfId: Long, page: Int): PageInfo? =
        read { query("SELECT source, hard FROM page_info WHERE pdf_id = ? AND page = ?", pdfId, page) { PageInfo(PageSource.valueOf(it.getText(0)), it.getLong(1) == 1L) }.firstOrNull() }

    fun pageCount(pdfId: Long): Int = read { query("SELECT COUNT(*) FROM page_info WHERE pdf_id = ?", pdfId) { it.getLong(0).toInt() }.single() }

    /** Scanned pages of a PDF with poor recognition, for a "hard to read" note. */
    fun hardToReadPages(pdfId: Long): Int = read { query("SELECT COUNT(*) FROM page_info WHERE pdf_id = ? AND hard = 1", pdfId) { it.getLong(0).toInt() }.single() }

    /**
     * Pages that match an FTS5 [match] expression, best first. Only pages of [pdfIds] if given. Score: higher is better.
     * [RawHit.bySynonym] is left false; the caller decides which pages were found only by synonyms.
     */
    fun search(match: String, pdfIds: Set<Long>? = null, limit: Int = RankingConfig.CANDIDATES): List<RawHit> {
        if (pdfIds != null && pdfIds.isEmpty()) return emptyList()
        val filter = if (pdfIds == null) "" else " AND pdf_id IN (${pdfIds.joinToString(",")})"
        val sql = "SELECT pdf_id, page, snippet(page_fts, 0, char(1), char(2), '…', 24), -bm25(page_fts) FROM page_fts " +
            "WHERE page_fts MATCH ?$filter ORDER BY bm25(page_fts) LIMIT $limit"
        return try {
            read { query(sql, match) { RawHit(it.getLong(0), it.getLong(1).toInt(), it.getText(2), it.getDouble(3)) } }
        } catch (e: SQLiteException) {
            emptyList() // a query the index cannot read finds nothing
        }
    }

    /** All pages that match an FTS5 [match] expression, without score or snippet (fast). Only pages of [pdfIds] if given. */
    fun pagesWith(match: String, pdfIds: Set<Long>? = null): Set<Pair<Long, Int>> {
        if (pdfIds != null && pdfIds.isEmpty()) return emptySet()
        val filter = if (pdfIds == null) "" else " AND pdf_id IN (${pdfIds.joinToString(",")})"
        return try {
            read { query("SELECT pdf_id, page FROM page_fts WHERE page_fts MATCH ?$filter", match) { it.getLong(0) to it.getLong(1).toInt() } }.toHashSet()
        } catch (e: SQLiteException) {
            emptySet()
        }
    }

    /** The text of a page with the matches of [match] marked with [Words.START] and [Words.END], or null if the page is not indexed. */
    fun highlighted(pdfId: Long, page: Int, match: String): String? = try {
        read {
            query("SELECT highlight(page_fts, 0, char(1), char(2)) FROM page_fts WHERE page_fts MATCH ? AND pdf_id = ? AND page = ?", match, pdfId, page) { it.getText(0) }.firstOrNull()
        }
    } catch (e: SQLiteException) {
        null
    }

    fun ocrWords(pdfId: Long, page: Int): List<OcrWord> =
        read {
            query("SELECT start, end_, l, t, r, b FROM ocr_words WHERE pdf_id = ? AND page = ? ORDER BY start", pdfId, page) {
                OcrWord(it.getLong(0).toInt(), it.getLong(1).toInt(), NormRect(it.getDouble(2).toFloat(), it.getDouble(3).toFloat(), it.getDouble(4).toFloat(), it.getDouble(5).toFloat()))
            }
        }

    /** All words found in the PDFs. Kept in memory until the index changes. */
    fun vocabulary(): Vocabulary {
        val v = versionFlow.value
        vocabularyCache?.let { if (it.first == v) return it.second }
        return Vocabulary(read { query("SELECT word FROM vocab") { it.getText(0) } }).also { vocabularyCache = v to it }
    }

    /** The text of every indexed page (for abbreviation suggestions). */
    fun allTexts(): List<String> = read { query("SELECT text FROM page_fts") { it.getText(0) } }

    // ---------------------------------------------------------------- Meaning search (phase 4)

    /** Pages (page number and text) that have no passage vectors yet, in the order of the PDFs. At most [limit]. */
    fun pagesWithoutVectors(limit: Int): List<PageText> = read {
        query(
            "SELECT i.pdf_id, i.page, f.text FROM page_info i JOIN page_fts f ON f.rowid = i.fts_rowid " +
                "WHERE NOT EXISTS (SELECT 1 FROM passage_done d WHERE d.pdf_id = i.pdf_id AND d.page = i.page) " +
                "ORDER BY i.pdf_id, i.page LIMIT ?", limit,
        ) { PageText(it.getLong(0), it.getLong(1).toInt(), it.getText(2)) }
    }

    /** Number of pages without vectors, and the number of pages in the index. */
    fun vectorProgress(): Pair<Int, Int> = read {
        val total = query("SELECT COUNT(*) FROM page_info") { it.getLong(0).toInt() }.single()
        val done = query("SELECT COUNT(*) FROM passage_done d JOIN page_info i ON i.pdf_id = d.pdf_id AND i.page = d.page") { it.getLong(0).toInt() }.single()
        done to total
    }

    /**
     * Stores the vectors of one page and marks the page as done. A page with no passages is marked too.
     * If the page text changed meanwhile ([expectedText] differs), nothing is stored and the page stays open.
     */
    fun addVectors(pdfId: Long, page: Int, vectors: List<FloatArray>, expectedText: String? = null): Boolean {
        val stored = write {
            if (expectedText != null) {
                val now = query("SELECT f.text FROM page_info i JOIN page_fts f ON f.rowid = i.fts_rowid WHERE i.pdf_id = ? AND i.page = ?", pdfId, page) { it.getText(0) }.firstOrNull()
                if (now != expectedText) return@write false
            }
            dropVectors(pdfId, page)
            vectors.forEachIndexed { n, v -> exec("INSERT INTO passage_vec VALUES (?, ?, ?, ?)", pdfId, page, n, VectorMath.toBytes(v)) }
            exec("INSERT INTO passage_done VALUES (?, ?)", pdfId, page)
            true
        }
        if (stored) vectorVersion.value++
        return stored
    }

    /** All vectors, in memory until they change. */
    fun vectorMatrix(): VectorMatrix {
        val v = vectorVersion.value
        matrixCache?.let { if (it.first == v) return it.second }
        val list = read { query("SELECT pdf_id, page, n, vec FROM passage_vec ORDER BY pdf_id, page, n") { PassageVector(it.getLong(0), it.getLong(1).toInt(), it.getLong(2).toInt(), VectorMath.fromBytes(it.getBlob(3))) } }
        return VectorMatrix.of(list).also { matrixCache = v to it }
    }

    /** Throws away all vectors, so the pages are prepared again when a model is there. */
    fun clearVectors() {
        write { exec("DELETE FROM passage_vec"); exec("DELETE FROM passage_done") }
        vectorVersion.value++
    }

    /** The text of one indexed page, or null. */
    fun pageText(pdfId: Long, page: Int): String? = read {
        query("SELECT f.text FROM page_info i JOIN page_fts f ON f.rowid = i.fts_rowid WHERE i.pdf_id = ? AND i.page = ?", pdfId, page) { it.getText(0) }.firstOrNull()
    }

    fun close() {
        synchronized(writeLock) { synchronized(readLock) {
            if (file.exists()) runCatching { connections.write.close(); connections.read.close() }
        } }
    }
}

/** One [IndexStore] per project, opened when first needed. */
class IndexStores(private val filesDir: File) {
    private val stores = ConcurrentHashMap<Long, IndexStore>()

    fun get(projectId: Long): IndexStore = stores.getOrPut(projectId) { IndexStore(File(filesDir, "projects/$projectId/index.db")) }

    /** Closes the index of a deleted project. */
    fun forget(projectId: Long) { stores.remove(projectId)?.close() }
}
