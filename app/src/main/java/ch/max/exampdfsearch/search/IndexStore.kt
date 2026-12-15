package ch.max.exampdfsearch.search

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteException
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.concurrent.ConcurrentHashMap

enum class PageSource { TEXT, OCR, TEX }

/** A recognised word of a scanned page: where it is in the page text, and where on the page. */
data class OcrWord(val start: Int, val end: Int, val rect: NormRect)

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
        versionFlow.value++
    }

    private fun SQLiteConnection.removePage(pdfId: Long, page: Int) {
        query("SELECT fts_rowid FROM page_info WHERE pdf_id = ? AND page = ?", pdfId, page) { it.getLong(0) }
            .forEach { exec("DELETE FROM page_fts WHERE rowid = ?", it) }
        exec("DELETE FROM page_info WHERE pdf_id = ? AND page = ?", pdfId, page)
        exec("DELETE FROM ocr_words WHERE pdf_id = ? AND page = ?", pdfId, page)
    }

    /** Removes all pages of a PDF. */
    fun removePdf(pdfId: Long) {
        write {
            query("SELECT fts_rowid FROM page_info WHERE pdf_id = ?", pdfId) { it.getLong(0) }.forEach { exec("DELETE FROM page_fts WHERE rowid = ?", it) }
            exec("DELETE FROM page_info WHERE pdf_id = ?", pdfId)
            exec("DELETE FROM ocr_words WHERE pdf_id = ?", pdfId)
        }
        versionFlow.value++
    }

    /** Removes the text of an attached .tex file (pages below 0, see [TexPages]). */
    fun removeTex(pdfId: Long) {
        write {
            query("SELECT fts_rowid FROM page_info WHERE pdf_id = ? AND page < 0", pdfId) { it.getLong(0) }.forEach { exec("DELETE FROM page_fts WHERE rowid = ?", it) }
            exec("DELETE FROM page_info WHERE pdf_id = ? AND page < 0", pdfId)
        }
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
