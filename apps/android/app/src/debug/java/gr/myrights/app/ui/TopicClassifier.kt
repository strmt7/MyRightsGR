package gr.myrights.app.ui

import gr.myrights.retrieval.EmergencyDetector
import gr.myrights.retrieval.GreekTextNormalizer
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Fit one prototype per topic and writing system from synthetic phrases only.
 * A query is never added to the training set. Results are suggestions for
 * confirmation, with no power to select a procedure, deadline or fact.
 */
internal class TopicClassifier private constructor(
    private val weights: Map<String, Double>,
    private val profiles: Map<String, List<Map<String, Double>>>
) {
    fun suggest(message: String): String? {
        if (message.isBlank() || message.length > 500 || EmergencyDetector.isEmergency(message)) return null
        val tokens = features(message)
        if (tokens.size < 5) return null
        val query = vector(tokens, weights)
        val scores = profiles.mapValues { (_, variants) ->
            variants.maxOf { profile -> query.entries.sumOf { (term, value) -> value * (profile[term] ?: 0.0) } }
        }.entries.sortedByDescending { it.value }
        val best = scores[0]
        if (best.value < 0.19 || best.value - scores[1].value < 0.14) return null
        return best.key
    }

    companion object {
        private fun features(phrase: String): Set<String> = buildSet {
            for (word in GreekTextNormalizer.normalize(phrase).split(' ')) {
                if (word.length < 3) continue
                val padded = "^" + word + "$"
                for (length in 3..5) for (start in 0..padded.length - length) {
                    add(padded.substring(start, start + length))
                }
            }
        }

        // Include unseen terms in the query norm. A stray known fragment in
        // otherwise unrelated text must not count as a perfect match.
        private fun vector(tokens: Set<String>, weights: Map<String, Double>): Map<String, Double> {
            val entries = tokens.sorted().associateWith { weights[it] ?: 3.0 }
            val norm = sqrt(entries.values.sumOf { it * it })
            return entries.mapValues { it.value / norm }
        }

        // Each record names the topic and language explicitly. Languages may
        // have unequal sample counts. Repeated records cannot add voting weight.
        fun train(rows: List<String>): TopicClassifier {
            val groups = mutableMapOf<String, MutableMap<String, MutableSet<String>>>()
            for (row in rows) {
                val fields = row.split('|').map(String::trim)
                require(fields.size >= 3 && fields.none(String::isBlank))
                val key = fields[0]
                val variant = fields[1]
                val tokens = groups.getOrPut(key) { mutableMapOf() }
                    .getOrPut(variant) { mutableSetOf() }
                fields.drop(2).forEach { phrase ->
                    val terms = features(phrase)
                    require(terms.isNotEmpty())
                    tokens.addAll(terms)
                }
            }
            require(groups.size >= 2)
            val counts = groups.values.flatMap { it.values.flatten().distinct() }.groupingBy { it }.eachCount()
            val weights = counts.mapValues { (_, count) -> 1.0 + ln((groups.size + 1.0) / (count + 1.0)) }
            val profiles = groups.mapValues { (_, variants) -> variants.values.map { vector(it, weights) } }
            return TopicClassifier(weights, profiles)
        }
    }
}
