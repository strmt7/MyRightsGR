package gr.myrights.retrieval

import gr.myrights.domain.CatalogPackage
import java.text.Normalizer
import kotlin.math.ln

object GreekTextNormalizer {
    private val diacriticsRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val nonWordRegex = Regex("[^\\p{L}\\p{Nd}]+")

    private val greeklishMap = listOf(
        "kataggelia" to "καταγγελια",
        "katagelia" to "καταγγελια",
        "tilepikoinonies" to "τηλεπικοινωνιες",
        "tilepikoinonia" to "τηλεπικοινωνια",
        "logariasmos" to "λογαριασμος",
        "logariasmo" to "λογαριασμος",
        "ypanaxorisi" to "υπαναχωρηση",
        "epanaxorisi" to "υπαναχωρηση",
        "elattomatiko" to "ελαττωματικο",
        "eggyisi" to "εγγυηση",
        "xalase" to "χαλασε",
        "epistrofi" to "επιστροφη",
        "parapono" to "παραπονο",
        "katastima" to "καταστημα",
        "syndromi" to "συνδρομη",
        "efarmogi" to "εφαρμογη",
        "trapeza" to "τραπεζα",
        "daneio" to "δανειο",
        "asfaleia" to "ασφαλεια",
        "asfalistiki" to "ασφαλιστικη",
        "energeia" to "ενεργεια",
        "revma" to "ρευμα",
        "ydrefsi" to "υδρευση",
        "nero" to "νερο",
        "ergasia" to "εργασια",
        "misthos" to "μισθος",
        "apolysh" to "απολυση",
        "apolysi" to "απολυση",
        "dedomena" to "δεδομενα",
        "prosopika" to "προσωπικα",
        "diagrafi" to "διαγραφη",
        "dema" to "δεμα",
        "kouriyer" to "courier",
        "kourier" to "courier",
        "ptisi" to "πτηση",
        "akyrosi" to "ακυρωση",
        "dimosio" to "δημοσιο",
        "eforia" to "εφορια",
        "prostimo" to "προστιμο",
        "syntaxi" to "συνταξη",
        "enstasi" to "ενσταση",
        "trofima" to "τροφιμα",
        "apati" to "απατη",
        "kindynos" to "κινδυνος",
        "epeigon" to "επειγον",
        "apeilei" to "απειλη"
    )

    private val stopwords = setOf(
        "και", "το", "τη", "την", "του", "της", "των", "τα", "οι", "να", "με", "σε", "για", "απο",
        "στο", "στη", "στην", "στον", "ενα", "μια", "που", "πως", "μου", "σου", "εχω", "θελω",
        "the", "and", "for", "with", "from", "that", "this", "have", "want", "my", "to", "in", "of", "on", "a", "an"
    )

    fun normalize(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        val stripped = diacriticsRegex.replace(decomposed, "")
        var lowered = stripped.lowercase().replace('ς', 'σ')
        for ((lat, gr) in greeklishMap) {
            if (lowered.contains(lat)) {
                lowered = "$lowered $gr"
            }
        }
        return nonWordRegex.replace(lowered, " ").trim()
    }

    fun tokenize(input: String): List<String> =
        normalize(input)
            .split(" ")
            .filter { it.length >= 2 && it !in stopwords }
}

object EmergencyDetector {
    private val emergencyTokens = setOf(
        "112", "100", "166", "199", "επειγον", "επειγουσα", "κινδυνος", "αμεσος", "απειλη", "απειλουν",
        "βια", "χτυπαει", "φωτια", "αιμορραγια", "ασθενοφορο", "αυτοκτονια", "ληστεια", "δηλητηριαση",
        "emergency", "danger", "assault", "violence", "threat", "fire", "bleeding", "ambulance",
        "suicide", "robbery", "poisoning", "kindynos", "epeigon", "apeilei", "fotia"
    )

    fun isEmergency(rawText: String): Boolean {
        val tokens = GreekTextNormalizer.tokenize(rawText).toSet()
        return tokens.any { it in emergencyTokens }
    }
}

/**
 * Pure-Kotlin local BM25 ranker + Reciprocal Rank Fusion (RRF) ready for
 * combining with optional future on-device embeddings (zero network calls).
 */
class LocalBm25Retriever(catalog: CatalogPackage) {
    private data class Doc(val id: String, val tokens: List<String>, val freqs: Map<String, Int>)

    private val docs: List<Doc> = catalog.procedures.map { proc ->
        val raw = buildString {
            append(proc.titleEl).append(' ')
            append(proc.titleEn).append(' ')
            append(proc.summaryEl).append(' ')
            append(proc.summaryEn).append(' ')
            append(proc.keywords.joinToString(" "))
        }
        val tokens = GreekTextNormalizer.tokenize(raw)
        val freqs = tokens.groupingBy { it }.eachCount()
        Doc(proc.id, tokens, freqs)
    }

    private val avgDocLen: Double = if (docs.isEmpty()) 1.0 else docs.map { it.tokens.size }.average()
    private val docFreq: Map<String, Int> = buildMap {
        for (doc in docs) {
            for (term in doc.freqs.keys) {
                put(term, (get(term) ?: 0) + 1)
            }
        }
    }

    fun search(query: String, k1: Double = 1.5, b: Double = 0.75): Map<String, Double> {
        val qTokens = GreekTextNormalizer.tokenize(query).distinct()
        if (qTokens.isEmpty() || docs.isEmpty()) return emptyMap()

        val n = docs.size.toDouble()
        val scores = mutableMapOf<String, Double>()

        for (doc in docs) {
            var score = 0.0
            val dl = doc.tokens.size.toDouble()
            for (term in qTokens) {
                val tf = doc.freqs[term]?.toDouble() ?: continue
                val df = docFreq[term]?.toDouble() ?: continue
                val idf = ln((n - df + 0.5) / (df + 0.5) + 1.0)
                val num = tf * (k1 + 1.0)
                val den = tf + k1 * (1.0 - b + b * dl / avgDocLen)
                score += idf * (num / den)
            }
            if (score > 0.0) scores[doc.id] = score
        }
        return scores
    }

    fun reciprocalRankFusion(rankings: List<List<String>>, k: Int = 60): Map<String, Double> {
        val fused = mutableMapOf<String, Double>()
        for (list in rankings) {
            list.forEachIndexed { idx, id ->
                fused[id] = (fused[id] ?: 0.0) + 1.0 / (k + idx + 1)
            }
        }
        return fused
    }
}
