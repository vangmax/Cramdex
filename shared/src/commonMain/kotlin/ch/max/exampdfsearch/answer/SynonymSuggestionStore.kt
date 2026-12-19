package ch.max.exampdfsearch.answer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File

/**
 * The synonym suggestions of one project, kept in the project folder until the owner adds or discards them, so they
 * survive closing the app. [done] is false while the answer model is still writing them.
 */
data class SynonymSuggestions(val done: Boolean, val lines: List<String>)

/** `synonym_suggestions.json` in the project folder: `{"done": true, "lines": ["...", ...]}`. */
class SynonymSuggestionStore(private val filesDir: File) {
    private fun file(projectId: Long) = File(filesDir, "projects/$projectId/synonym_suggestions.json")
    private fun offerFile(projectId: Long) = File(filesDir, "projects/$projectId/synonym_offer_done")

    fun load(projectId: Long): SynonymSuggestions? = runCatching {
        val f = file(projectId)
        if (!f.exists()) return null
        val o = Json.parseToJsonElement(f.readText()).jsonObject
        SynonymSuggestions(o.getValue("done").jsonPrimitive.boolean, o.getValue("lines").jsonArray.map { it.jsonPrimitive.content })
    }.getOrNull()

    fun save(projectId: Long, s: SynonymSuggestions) {
        val f = file(projectId)
        f.parentFile?.mkdirs()
        val tmp = File(f.path + ".tmp")
        tmp.writeText(buildJsonObject { put("done", s.done); put("lines", JsonArray(s.lines.map { JsonPrimitive(it) })) }.toString())
        tmp.renameTo(f)
    }

    fun clear(projectId: Long) { file(projectId).delete() }

    /** True once the owner answered the offer after the import (create or not now), so it is not shown again. */
    fun offerAnswered(projectId: Long): Boolean = offerFile(projectId).exists()

    fun answerOffer(projectId: Long) {
        offerFile(projectId).apply { parentFile?.mkdirs(); writeText("1") }
    }
}
