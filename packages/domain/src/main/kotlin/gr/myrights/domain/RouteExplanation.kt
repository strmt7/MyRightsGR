package gr.myrights.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/**
 * Reading guidance attached to a failed condition of a single procedure.
 * The answer is a choice ID, never user prose. Required keys select the
 * branch on which the explanation applies. This cannot grant eligibility.
 */
@Serializable
data class RouteExplanation(
    @SerialName("fact_key") val factKey: String,
    val answer: String,
    val requires: List<String>,
    @SerialName("headline_el") val headlineEl: String,
    @SerialName("headline_en") val headlineEn: String,
    @SerialName("reason_el") val reasonEl: String,
    @SerialName("reason_en") val reasonEn: String,
    @SerialName("next_el") val nextEl: String,
    @SerialName("next_en") val nextEn: String,
    @SerialName("source_ids") val sourceIds: List<String>
)

private val choiceId = Regex("[a-z][a-z0-9_]{0,63}")
private fun JsonElement.isDifferentChoice(answer: String) =
    this is JsonPrimitive && this !== JsonNull && choiceId.matches(content) && content != answer

fun ProcedureRecord.validExplanations(): Boolean {
    if (explanations.isEmpty()) return true
    if (explanations.size > 24 || predicates.count { it.factKey == "sector" } != 1) return false
    val keys = mutableSetOf<Pair<String, String>>()
    for (item in explanations) {
        if (item.factKey == "sector" || !choiceId.matches(item.factKey) || !choiceId.matches(item.answer) ||
            !keys.add(item.factKey to item.answer)) return false
        val condition = predicates.singleOrNull { it.factKey == item.factKey } ?: return false
        if (!condition.critical) return false
        val options = when (condition.op) {
            "equals" -> listOf(condition.value)
            "in" -> condition.value as? JsonArray ?: return false
            else -> return false
        }
        if (options.isEmpty() || options.any { !it.isDifferentChoice(item.answer) }) return false
        if (item.requires.distinct().size != item.requires.size || item.requires.any { key ->
                key == item.factKey || key == "sector" || !choiceId.matches(key) ||
                    predicates.singleOrNull { it.factKey == key }?.critical != true
            }) return false
        val ids = item.sourceIds
        if (ids.size !in 1..4 || ids.distinct().size != ids.size || !sourceIds.containsAll(ids)) return false
        fun validText(headline: String, reason: String, next: String): Boolean {
            val parts = listOf(headline, reason, next)
            return headline.length <= 160 && parts.distinct().size == parts.size && parts.none {
                it.isBlank() || it != it.trim() || it.length > 640 || it.any(Char::isISOControl) || "://" in it
            }
        }
        if (!validText(item.headlineEl, item.reasonEl, item.nextEl) ||
            !validText(item.headlineEn, item.reasonEn, item.nextEn)) return false
    }
    return true
}
