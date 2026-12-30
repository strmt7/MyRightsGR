package gr.myrights.app.ui

import gr.myrights.domain.ProvisionNote
import gr.myrights.domain.SourceRecord
import gr.myrights.retrieval.GreekTextNormalizer

// This identifies a passage to read. A citation never answers an intake
// question, selects a recipient, or determines which legal rule applies.
internal sealed interface ArticleFocus {
    data class Found(val sourceId: String, val article: String) : ArticleFocus
    data class NotCovered(val article: String, val introducedBy: String? = null) : ArticleFocus
    data class NeedDocument(val article: String) : ArticleFocus
    data class NeedEdition(val article: String) : ArticleFocus
    data object Separate : ArticleFocus
}

private const val numberPart = """([1-9][0-9]{0,3}(?:[Α-Ωα-ω]{1,3}|[A-Za-z]{1,3}|[Аа])?)"""
private val articleMarker = Regex(
    """(?<![\p{L}\d])(?:αρθρο[υν]?|αρθρ|arthr(?:o|ou|on)?|ar8ro|art(?:icle|icolul|icolului)?|neni[t]?|чл(?:ен|ан|ана)?|clan[a]?|madde)\.?\s*""" +
        numberPart + """(?![\p{L}\d]|\s*/\s*\d)"""
)
private val articleAfter = Regex(
    """(?<![\p{L}\d/])""" + numberPart + """\s*\.?\s*madd(?:e|esi|esinde|esini)\b"""
)
private val otherArticle = Regex(
    """^\s*(?:[-‐‑–—,]|\b(?:και|kai|εως|εωσ|ως|ωσ|μεχρι|and|to|through|dhe|si|и|ve|ila)\b)\s*(?:το\s+)?\d"""
)
private val pluralArticles = Regex(
    """(?<!\p{L})(?:αρθρ(?:α|ων)|arthra|articles|nenet|articolele|членове|чланови|maddeler)\s+\d"""
)
private val carryPrefix = "και|για|το|του|τι|λεει|οριζει|με|ενδιαφερει|ισχυει|καλυτερα|εννοω|συγγνωμη|οχι|kai|to|ti|leei|orizei|gia|and|what|about|does|say|the|how|explain|instead|sorry|i|meant|po|per|si|dar|despre|а|и|за|peki".split('|').toSet()
private val carrySuffix = setOf("", "τι λεει", "τι οριζει", "ti leei", "say")

private data class AskedArticle(val number: String, val followUp: Boolean)

private fun requestingArticle(message: String): AskedArticle? {
    // Fold accents without stripping punctuation. A date, range, compound
    // article or second instrument must never turn into the first integer.
    val plain = java.text.Normalizer.normalize(message.lowercase(), java.text.Normalizer.Form.NFD)
        .replace(marks, "")
    if (pluralArticles.containsMatchIn(plain)) return AskedArticle("", false)
    val mentions = (articleMarker.findAll(plain) + articleAfter.findAll(plain)).take(2).toList()
    if (mentions.isEmpty()) return null
    if (mentions.size != 1) return AskedArticle("", false)
    val match = mentions.single()
    val after = plain.substring(match.range.last + 1)
    if (otherArticle.containsMatchIn(after)) return AskedArticle("", false)
    val before = plain.take(match.range.first)
    val carry = GreekTextNormalizer.normalize(before).split(' ').all { it.isBlank() || it in carryPrefix } &&
        GreekTextNormalizer.normalize(after) in carrySuffix
    return AskedArticle(match.groupValues[1].uppercase(), carry)
}

private val marks = Regex("""\p{M}+""")

// Short names are unambiguous in an article request or as the entire
// reply to a clarification. "Does my employer follow GDPR?" stays a
// question about the reader's situation and must not turn into a lookup.
private val shortNames = mapOf(
    "32016R0679" to listOf("GDPR", "ΓΚΠΔ", "GKPD", "RGPD", "ОРЗД"),
    "32022R2065" to listOf("DSA"),
    "32024R1689" to listOf("AI Act")
)

internal fun SourceRecord.shortNamesForSearch(): List<String> = celex?.let(shortNames::get).orEmpty()

private val familiarActs = shortNames.mapValues { (_, names) ->
    val terms = names.joinToString("|") { name ->
        if (' ' in name) name.split(' ').joinToString("""\s+""", transform = { Regex.escape(it) })
        else name.toList().joinToString("""(?:\.\s*)?""") { Regex.escape(it.toString()) }
    }
    Regex("""(?<![\p{L}\d])(?:$terms)(?![\p{L}\d])""", RegexOption.IGNORE_CASE)
}

private fun instrumentReply(message: String) = message.trim().trimEnd('.', ';', ';', '!', '?').trimEnd()

// Carry the article only across an explicit answer about the same EU act.
// An undated "current law" request is not enough to pick an edition.
private val editionLabels = listOf(
    listOf("αρχικό", "το αρχικό", "την αρχική", "αρχικό κείμενο", "το αρχικό κείμενο", "to arxiko",
        "arxiko", "original", "the original", "original text", "the original one", "versioni fillestar",
        "textul inițial", "inițial", "първоначалния текст", "изворни текст", "ilk metin"),
    listOf("ενοποιημένο", "το ενοποιημένο", "την ενοποιημένη", "ενοποιημένο κείμενο",
        "το ενοποιημένο κείμενο", "enopoiimeno", "to enopoiimeno", "consolidated", "the consolidated one",
        "consolidated text", "the consolidated text", "versioni i konsoliduar", "textul consolidat",
        "консолидирания текст", "пречишћени текст", "konsolide metin")
).map { labels -> labels.map(GreekTextNormalizer::normalize).toSet() }

private fun ArticleFocus?.articleNumber() = when (this) {
    is ArticleFocus.Found -> article
    is ArticleFocus.NeedEdition -> article
    is ArticleFocus.NotCovered -> article
    else -> null
}

private fun CitationIndex.editionReply(previous: CitationResult, text: String): CitationResult? {
    if (previous.editionIds.isEmpty()) return null
    val codes = previous.editionIds.mapNotNull { byId[it]?.celex }.distinct()
    val key = GreekTextNormalizer.normalize(text)
    val version = when (key) {
        in editionLabels[0] -> codes.singleOrNull { it.startsWith('3') }
        in editionLabels[1] -> codes.singleOrNull { it.startsWith('0') }
        else -> if (isEuCitation(text)) lookup(text)?.ids?.mapNotNull { byId[it]?.celex }
            ?.distinct()?.singleOrNull() else null
    } ?: return null
    return chooseEdition(previous, version)
}

internal fun CitationIndex.chooseEdition(previous: CitationResult, code: String): CitationResult? {
    val article = previous.focus.articleNumber() ?: return null
    val ids = previous.editionIds.filter { byId[it]?.celex == code }
    if (ids.isEmpty()) return null
    val chosen = CitationResult(ids, emptyList(), publications = 1, editionIds = previous.editionIds)
    return focusOn(chosen, article)
}

internal fun CitationIndex.forConversation(message: String, previous: CitationResult? = null): CitationResult? {
    val request = requestingArticle(message)
    val short = instrumentReply(message)
    if (request == null && previous != null) editionReply(previous, short)?.let { return it }
    val named = familiarActs.filterValues { marker ->
        if (request != null) marker.containsMatchIn(message) else marker.matches(short)
    }.keys
    val direct = lookup(message)
    val result = if (named.isEmpty()) direct else {
        val known = named.mapNotNull { lookup("CELEX $it") }
        val identified = known.singleOrNull()
        if (identified == null || direct != null && (direct.ids.toSet() != identified.ids.toSet() ||
                direct.publications != 1 || direct.missing.isNotEmpty())) {
            return emptyCitation.copy(focus = ArticleFocus.Separate)
        }
        identified
    }
    if (request?.number == "") {
        return (result ?: emptyCitation).copy(focus = ArticleFocus.Separate)
    }
    val pending = when (val focus = previous?.focus) {
        is ArticleFocus.NeedDocument -> focus.article
        else -> null
    }
    // An answer to "Which document?" must name one, not introduce an
    // unrelated case mentioning legislation. Never inherit across a new case.
    val article = request?.number ?: pending?.takeIf {
        result != null && (named.size == 1 || bareInstrument.matches(short) || isEuCitation(short) || isGazetteCitation(short))
    } ?: return result
    val current = result ?: previous?.takeIf {
        request?.followUp == true && it.ids.isNotEmpty() && it.missing.isEmpty() &&
            it.focus != ArticleFocus.Separate
    } ?: return emptyCitation.copy(focus = ArticleFocus.NeedDocument(article))
    return focusOn(current, article)
}

private fun CitationIndex.focusOn(current: CitationResult, article: String): CitationResult {
    if (current.ids.isEmpty()) return current
    val documents = current.ids.mapNotNull { byId[it] }
    // A companion web page about the same Greek law is a reading aid.
    // It does not compete with the original PDF for an article anchor.
    // Keep distinct originals and consolidations separate.
    val statutes = documents.filter {
        it.reuseStatus == "public_domain_statute_reference" && it.contentHash.startsWith("sha256:") &&
            it.url.startsWith("https://api.et.gr/apiLAW/") && lawPrefix.containsMatchIn(it.titleEl)
    }
    val publications = if (statutes.isEmpty()) documents else documents.filterNot {
        it.reuseStatus == "original_summary_link_only" && it.celex == null &&
            it.provisions.isEmpty() && lawPrefix.containsMatchIn(it.titleEl)
    }
    val edition = publications.map { it.url.substringBefore('#') to it.contentHash }.distinct()
    if (current.missing.isNotEmpty() || edition.size != 1 || current.publications != 1) {
        val oneAct = current.publications == 1 && current.missing.isEmpty() && documents.isNotEmpty() &&
            documents.all { it.celex != null } &&
            documents.map { it.celex.orEmpty().drop(1).take(9) }.distinct().size == 1
        return if (oneAct && documents.map { it.celex }.distinct().size > 1)
            current.copy(focus = ArticleFocus.NeedEdition(article), editionIds = current.ids)
        else current.copy(focus = ArticleFocus.Separate, editionIds = emptyList())
    }
    val code = publications.firstOrNull()?.celex
    val versions = if (code != null && code.firstOrNull() in listOf('0', '3')) {
        byId.values.filter { record ->
            val other = record.celex
            other != null && other.firstOrNull() in listOf('0', '3') && other.drop(1).take(9) == code.drop(1).take(9)
        }
    } else emptyList()
    val choices = versions.takeIf { it.map { s -> s.celex }.distinct().size > 1 }.orEmpty()
    fun matches(note: ProvisionNote) = note.article == article || code != null &&
        note.article.endsWith('Α') && article.replace('A', 'Α').replace('А', 'Α') == note.article
    val references = publications.flatMap { source ->
        source.provisions.filter(::matches).map { ArticleFocus.Found(source.id, it.article) }
    }
    val focus = when (references.size) {
        0 -> {
            // An unannotated provision may still exist in the full document.
            // Explain absence only for a documented insertion after the original.
            val insertion = if (code?.startsWith('3') == true) choices
                .filter { it.celex?.startsWith('0') == true }
                .flatMap { it.provisions }.filter(::matches)
                .mapNotNull { note -> note.introducedBy?.let { note.article to it } }.distinct().singleOrNull() else null
            ArticleFocus.NotCovered(insertion?.first ?: article, insertion?.second)
        }
        1 -> references.single()
        else -> ArticleFocus.Separate
    }
    return current.copy(focus = focus, editionIds = choices.map { it.id })
}

private val bareInstrument = Regex(
    """(?:(?:του\s+)?(?:ν|νόμος|νόμου|νομος|νομου|n|nomos|nomou|law|π\.?\s*δ|pd|decree|ligji[t]?|legea|legii|закон[а]?|kanun)\.?\s*)?\d{1,6}\s*/\s*\d{1,6}[.;?;!]?""",
    RegexOption.IGNORE_CASE
)
private val emptyCitation = CitationResult(emptyList(), emptyList())

internal fun String.displayEuNumber(greek: Boolean): String =
    if (endsWith('Α')) dropLast(1) + if (greek) "α" else "a" else this

internal fun ProvisionNote.displayNumber(source: SourceRecord, greek: Boolean): String =
    if (source.celex != null) article.displayEuNumber(greek) else article

internal fun SourceRecord.articleNote(number: String) = provisions.singleOrNull { it.article == number }
