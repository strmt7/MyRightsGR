package gr.myrights.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/**
 * An explanation of a failed condition, or advice on a separate question.
 * [requires] names predicates that must match. [given] selects specific
 * choices within that branch. Neither type of note grants eligibility.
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
    @SerialName("source_ids") val sourceIds: List<String>,
    val given: Map<String, String> = emptyMap()
)

private val choiceId = Regex("[a-z][a-z0-9_]{0,63}")
private fun PredicateRule.choices(): Set<String>? {
    val options = when (op) {
        "equals" -> listOf(value)
        "in" -> value as? JsonArray ?: return null
        else -> return null
    }
    if (options.isEmpty()) return null
    return options.mapTo(mutableSetOf()) {
        if (it !is JsonPrimitive || it === JsonNull || !choiceId.matches(it.content)) return null
        it.content
    }
}

fun ProcedureRecord.validExplanations(): Boolean {
    if (explanations.isEmpty() && advice.isEmpty()) return true
    if (explanations.size > 24 || advice.size > 32 || predicates.count { it.factKey == "sector" } != 1) return false
    val keys = mutableSetOf<Pair<String, String>>()
    val parents = mutableMapOf<Pair<String, String>, RouteExplanation>()
    val prompts = mutableMapOf<String, RouteExplanation>()
    for ((index, item) in (explanations + advice).withIndex()) {
        if (item.factKey == "sector" || !choiceId.matches(item.factKey) || !choiceId.matches(item.answer) ||
            !keys.add(item.factKey to item.answer)) return false
        if (index < explanations.size) {
            val condition = predicates.singleOrNull { it.factKey == item.factKey } ?: return false
            if (!condition.critical || item.given.isNotEmpty() ||
                item.answer in (condition.choices() ?: return false)) return false
        } else {
            // An optional question must not double as a routing requirement.
            // Check the whole ancestry to prevent orphan answers after a correction.
            if (item.factKey in setOf("region", "event_date", "is_emergency") ||
                predicates.any { it.factKey == item.factKey } || item.given.size !in 1..6) return false
            val previous = prompts[item.factKey]
            if (previous != null && (previous.given != item.given || previous.requires != item.requires)) return false
            for ((key, choice) in item.given) {
                if (key == "sector" || key == item.factKey || key in item.requires ||
                    !choiceId.matches(key) || !choiceId.matches(choice)) return false
                val predicate = predicates.singleOrNull { it.factKey == key }
                if (predicate != null) {
                    if (!predicate.critical || choice !in (predicate.choices() ?: return false)) return false
                } else {
                    val parent = parents[key to choice] ?: return false
                    if (!item.requires.containsAll(parent.requires) ||
                        !item.given.entries.containsAll(parent.given.entries)) return false
                }
            }
            parents[item.factKey to item.answer] = item
            prompts[item.factKey] = item
        }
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
