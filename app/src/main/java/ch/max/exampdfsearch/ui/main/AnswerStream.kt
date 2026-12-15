package ch.max.exampdfsearch.ui.main

import ch.max.exampdfsearch.answer.AnswerParser
import ch.max.exampdfsearch.answer.AnswerPrompt
import ch.max.exampdfsearch.answer.AnswerUnavailable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transformWhile

/** Turns the text of the model into the answer of the screen (R1 to R4, R6). No Android classes, so it is tested on the PC. */
object AnswerStream {
    private sealed interface Step {
        class Text(val text: String) : Step
        data object Done : Step
        data object Stop : Step
        class Failed(val error: Throwable) : Step
    }

    /**
     * [write] gives the text so far for a prompt. [stops] emits when the owner presses Stop. Ends when the text is complete,
     * too long, stopped or failed. Collecting is cancelled by a new search, which also stops the model (R4).
     */
    fun run(request: AnswerRequest, stops: Flow<Unit>, write: (String) -> Flow<String>): Flow<AnswerUi> {
        if (request.sources.isEmpty()) return flowOf(AnswerUi("${AnswerParser.NOT_FOUND}.", emptyList(), writing = false, notFound = true))
        val valid = request.sources.map { it.number }.toSet()
        var last = ""
        fun ui(raw: String, writing: Boolean, stopped: Boolean = false): Pair<AnswerUi, Boolean> {
            val p = AnswerParser.parse(raw, valid)
            return AnswerUi(p.text, p.refs.mapNotNull { request.refs[it] }, writing && !p.cut, stopped, p.notFound) to p.cut
        }
        val writer = flow<Step> {
            // A failure is a step like the others, so the text written before it is not lost.
            try {
                emitAll(write(AnswerPrompt.build(request.question, request.sources)).map { Step.Text(it) })
                emit(Step.Done)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                emit(Step.Failed(e))
            }
        }
        return merge(writer, stops.map { Step.Stop })
            .transformWhile { step ->
                when (step) {
                    is Step.Text -> { last = step.text; val (u, cut) = ui(last, writing = true); emit(u); !cut && !u.notFound }
                    Step.Done -> { emit(ui(last, writing = false).first); false }
                    Step.Stop -> { emit(ui(last, writing = false, stopped = true).first); false }
                    is Step.Failed -> {
                        emit(ui(last, writing = false).first.copy(error = (step.error as? AnswerUnavailable)?.message ?: "The written answer did not work."))
                        false
                    }
                }
            }
            .onStart { emit(AnswerUi("", emptyList(), writing = true)) }
    }
}
