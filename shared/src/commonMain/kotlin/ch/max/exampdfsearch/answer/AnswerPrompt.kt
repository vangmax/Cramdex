package ch.max.exampdfsearch.answer

/** The instruction for the model (R2, R3). Pure Kotlin, so it is tested without the model. */
object AnswerPrompt {
    const val MAX_WORDS = 80

    fun build(question: String, sources: List<AnswerSource>): String = buildString {
        append("Answer the question in at most $MAX_WORDS words, using only the texts below. ")
        append("After each statement write the number of the text it comes from in brackets, like [2]. ")
        append("If the texts do not contain the answer, write exactly: ${AnswerParser.NOT_FOUND}.\n\n")
        sources.forEach { append("Text ${it.number}:\n${it.text.trim()}\n\n") }
        append("Question: ${question.trim()}")
    }
}
