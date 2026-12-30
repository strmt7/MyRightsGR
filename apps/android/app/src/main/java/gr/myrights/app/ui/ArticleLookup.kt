package gr.myrights.app.ui

import gr.myrights.domain.SourceRecord
import gr.myrights.retrieval.GreekTextNormalizer

// This identifies a passage to read. A citation never answers an intake
// question, selects a recipient, or determines which legal rule applies.
internal sealed interface ArticleFocus {
    data class Found(val sourceId: String, val article: String) : ArticleFocus
    data class NotCovered(val article: String) : ArticleFocus
    data class NeedDocument(val article: String) : ArticleFocus
    data object Separate : ArticleFocus
}

private const val numberPart = """([1-9][0-9]{0,3}(?:[Α-Ωα-ω]{1,3}|[A-Za-z]{1,3})?)"""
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

internal fun CitationIndex.forConversation(message: String, previous: CitationResult? = null): CitationResult? {
    val result = lookup(message)
    val request = requestingArticle(message)
    if (request?.number == "") {
        return (result ?: emptyCitation).copy(focus = ArticleFocus.Separate)
    }
    val pending = previous?.focus as? ArticleFocus.NeedDocument
    // An answer to "Which document?" must name one, not introduce an
    // unrelated case mentioning legislation. Never inherit across a new case.
    val article = request?.number ?: pending?.article?.takeIf {
        result != null && bareInstrument.matches(message.trim())
    } ?: return result
    val current = result ?: previous?.takeIf {
        request?.followUp == true && it.ids.isNotEmpty() && it.missing.isEmpty() &&
            it.focus != ArticleFocus.Separate
    } ?: return emptyCitation.copy(focus = ArticleFocus.NeedDocument(article))
    if (current.ids.isEmpty()) return current
    val documents = current.ids.mapNotNull { byId[it] }
    val edition = documents.map { it.url.substringBefore('#') to it.contentHash }.distinct()
    if (current.missing.isNotEmpty() || edition.size != 1 || current.publications != 1) {
        return current.copy(focus = ArticleFocus.Separate)
    }
    val references = documents.filter { source -> source.provisions.any { it.article == article } }
    val focus = when (references.size) {
        0 -> ArticleFocus.NotCovered(article)
        1 -> ArticleFocus.Found(references.single().id, article)
        else -> ArticleFocus.Separate
    }
    return current.copy(focus = focus)
}

private val bareInstrument = Regex(
    """(?:(?:του\s+)?(?:ν|νόμος|νόμου|νομος|νομου|n|nomos|nomou|law|π\.?\s*δ|pd|decree|ligji[t]?|legea|legii|закон[а]?|kanun)\.?\s*)?\d{1,6}\s*/\s*\d{1,6}[.;?;!]?""",
    RegexOption.IGNORE_CASE
)
private val emptyCitation = CitationResult(emptyList(), emptyList())

internal fun SourceRecord.articleNote(number: String) = provisions.singleOrNull { it.article == number }
