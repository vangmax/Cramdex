package ch.max.exampdfsearch.meaning

import java.io.File

/** The model of engine 3: EmbeddingGemma 2, text only (REQUIREMENTS section 8). Apache 2.0 licence, public download, no account. */
object MeaningModel {
    const val TITLE = "EmbeddingGemma 2 (text)"
    const val FILE_NAME = "embeddinggemma-2-text-270m.litertlm"
    const val URL = "https://huggingface.co/litert-community/embeddinggemma-2-text-270m-litert-lm/resolve/main/embeddinggemma-2-text-270m.litertlm"
    /** Exact size of the file, used to check that the download is complete. */
    const val SIZE_BYTES = 164_626_432L
    /** Numbers in each vector. */
    const val DIMENSION = 768
    /** Longest text the model reads at once, in tokens. Text with formulas has about 2.2 tokens per word, so 250 words can be 600 tokens. */
    const val MAX_TOKENS = 1024

    const val DOCUMENT_PREFIX = "title: none | text: "
    const val QUERY_PREFIX = "task: search result | query: "
}

/** Where the model file lives: inside the app, not in the app file (M1). */
class ModelFiles(filesDir: File, val fileName: String = MeaningModel.FILE_NAME, val expectedSize: Long = MeaningModel.SIZE_BYTES) {
    private val dir = File(filesDir, "models")
    val file = File(dir, fileName)
    /** A download in progress. It stays after an interruption, so the download can continue (M1). */
    val partial = File(dir, "$fileName.part")

    fun installed(expectedSize: Long = this.expectedSize): Boolean = file.isFile && file.length() == expectedSize
    fun partialBytes(): Long = if (partial.isFile) partial.length() else 0L
    fun ensureDir() { dir.mkdirs() }
    fun deleteAll() { file.delete(); partial.delete() }
}
