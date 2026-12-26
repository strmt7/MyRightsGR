package gr.myrights.retrieval

import gr.myrights.domain.CatalogPackage
import java.text.Normalizer
import kotlin.math.ln

object GreekTextNormalizer {
    private val diacriticsRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val nonWordRegex = Regex("[^\\p{L}\\p{Nd}]+")

    private val greeklishMap = mapOf(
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
        "ploio" to "πλοιο",
        "karavi" to "καραβι",
        "treno" to "τρενο",
        "leoforeio" to "λεωφορειο",
        "taksidi" to "ταξιδι",
        "taxidiotiko" to "ταξιδιωτικο",
        "enoikio" to "ενοικιο",
        "enoikioy" to "ενοικιο",
        "misthotirio" to "μισθωτηριο",
        "nosokomeio" to "νοσοκομειο",
        "asthenis" to "ασθενης",
        "symvasi" to "συμβαση",
        "eispraktiki" to "εισπρακτικη",
        "ofeili" to "οφειλη",
        "geografikos" to "γεωγραφικος",
        "trapeziki" to "τραπεζικη",
        "kindynos" to "κινδυνος",
        "kindinos" to "κινδυνος",
        "kindinevo" to "κινδυνευω",
        "kindynevo" to "κινδυνευω",
        "fotia" to "φωτια",
        "asthenoforo" to "ασθενοφορο",
        "epeigon" to "επειγον",
        "apeilei" to "απειλη"
    ).mapValues { fold(it.value) }

    private val stopwords = setOf(
        "και", "το", "τη", "την", "του", "της", "των", "τα", "οι", "να", "με", "σε", "για", "απο",
        "στο", "στη", "στην", "στον", "ενα", "μια", "που", "πως", "μου", "σου", "εχω", "θελω",
        "the", "and", "for", "with", "from", "that", "this", "have", "want", "my", "to", "in", "of", "on", "a", "an"
    )

    private fun fold(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        val stripped = diacriticsRegex.replace(decomposed, "")
        return nonWordRegex.replace(stripped.lowercase().replace('ς', 'σ'), " ").trim()
    }

    // One expansion per whole word. Directory searches use alternatives within
    // a word and require a match for every word in the query.
    private val ignored = stopwords.mapTo(hashSetOf(), ::fold)
    fun normalize(input: String): String = fold(input)

    fun matchesDirectory(normalizedEntry: String, normalizedWords: List<String>): Boolean =
        normalizedWords.all { word ->
            word in normalizedEntry || greeklishMap[word]?.let { it in normalizedEntry } == true
        }

    fun tokenize(input: String): List<String> = buildList {
        for (word in fold(input).split(' ')) {
            if (word.length < 2 || word in ignored) continue
            add(word)
            greeklishMap[word]?.let { add(it) }
        }
    }
}

object EmergencyDetector {
    private val urgentWords = GreekTextNormalizer.tokenize(
        "επείγον επείγουσα επείγοντα κίνδυνος κίνδυνο κινδυνεύω κινδυνεύει κινδυνεύουμε " +
            "απειλή απειλεί απειλούν βία χτυπάει χτυπά φωτιά πυρκαγιά αιμορραγία αιμορραγώ " +
            "ασθενοφόρο αυτοκτονία ληστεία δηλητηρίαση πνίγομαι πνίγεται " +
            "emergency danger assault assaulting violence threat threatening fire bleeding ambulance " +
            "suicide suicidal robbery poisoning drowning choking"
    ).toSet()
    private val helpNumbers = setOf("112", "100", "166", "199")
    private val calls = setOf("call", "dial", "καλεσε", "καλεσω", "καλω", "παρε", "τηλεφωνησε")

    // A warning is a prompt for the person, never a diagnosis or a confirmed fact.
    fun isEmergency(rawText: String): Boolean {
        val words = GreekTextNormalizer.tokenize(rawText)
        if (words.any { it in urgentWords }) return true
        if (words.size == 1 && words.first() in helpNumbers) {
            return rawText.none { Character.getType(it) == Character.CURRENCY_SYMBOL.toInt() }
        }
        return words.indices.any { i ->
            words[i] in helpNumbers && (words.getOrNull(i - 1) in calls || words.getOrNull(i - 2) in calls)
        }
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
