package ch.max.exampdfsearch.answer

/** The model of engine 4: Gemma 4 E2B (REQUIREMENTS section 8). Public download, no account. Measured in docs/measurements/answer-model-test.md. */
object AnswerModel {
    const val TITLE = "Gemma 4 E2B"
    const val FILE_NAME = "gemma-4-E2B-it.litertlm"
    const val URL = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"
    /** Exact size of the file, used to check that the download is complete. */
    const val SIZE_BYTES = 2_481_831_936L
    /** Text the model reads and writes in one answer, in tokens. */
    const val CONTEXT_TOKENS = 4096
    /** Safety limit for one answer. 80 words are about 130 tokens, formulas need more. */
    const val MAX_OUTPUT_TOKENS = 320
    /** Free memory the model needs to load (it uses about 2.3 GB while loaded). */
    const val MIN_FREE_BYTES = 2_600_000_000L
}

/** What the written answer is based on: one passage of one page (R2). [number] is the number the answer uses as reference. */
data class AnswerSource(
    val number: Int,
    val pdfId: Long,
    /** 0-based page. */
    val page: Int,
    val text: String,
)
