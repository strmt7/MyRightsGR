package gr.myrights.app.ui

import gr.myrights.domain.CatalogPackage
import gr.myrights.domain.SourceRecord
import gr.myrights.retrieval.GreekTextNormalizer

// Search only what the library can show. A match is not a conclusion about eligibility.
private val citationPattern = Regex("""(?<!\d)(\d{1,6})\s*/\s*(\d{1,6})(?!\d)""")
internal val lawPrefix = Regex(
    """(?<![\p{L}\d])(?:ν|νόμος|νομος|νόμου|νομου|n|nomos|nomou|law|ligji[t]?|legea|legii|закон[а]?|kanun)\.?\s*(?:(?:nr|бр|no)\.?\s*|№\s*)?(?=\d)""", RegexOption.IGNORE_CASE
)

private fun citationKeys(text: String): Set<String> =
    citationPattern.findAll(text).map { it.groupValues[1] + "/" + it.groupValues[2] }.toSet()

// Do not treat a judgment or a Commission notice as an enactment with the same digits.
private val euReference = Regex(
    """(?<![\p{L}\d])C\s*(?:[-‐‑–]\s*([1-9]\d{0,3})\s*/\s*(\d{2})|/\s*(\d{4})\s*/\s*([1-9]\d{0,4}))(?![\p{L}\d/])""",
    RegexOption.IGNORE_CASE
)

private fun documentKeys(text: String): Set<String> = euReference.findAll(text).map { match ->
    val (case, year, noticeYear, notice) = match.destructured
    if (case.isNotEmpty()) "C-$case/$year" else "C/$noticeYear/$notice"
}.toSet()

// Exact codes only. The original, each consolidation, guidance and judgments
// are different documents even when they concern the same journey.
private const val euCode = """(?:3[0-9]{4}[RLH][0-9]{4}|0[0-9]{4}[RLH][0-9]{4}-[0-9]{8}|5[0-9]{4}XC[0-9]{5}|6[0-9]{4}CJ[0-9]{4})"""
private val euIdentifier = Regex(
    """(?<![\p{L}\d])(?:CELEX\s*:?\s*)?($euCode)(?![\p{L}\d(]|-\d)""",
    RegexOption.IGNORE_CASE
)

internal class LibraryQuery(raw: String) {
    private val stripped = lawPrefix.replace(euReference.replace(raw, " "), " ")
    val citations = citationKeys(stripped) + documentKeys(raw)
    val celex = euIdentifier.findAll(stripped).map { it.groupValues[1].uppercase() }.toSet()
    val terms = GreekTextNormalizer.normalize(citationPattern.replace(euIdentifier.replace(stripped, " "), " "))
        .split(' ').filter(String::isNotBlank)
}

internal class LibraryEntry(parts: List<String>, references: List<String>) {
    private val celex = references.filterTo(hashSetOf()) { euIdentifier.matches(it) }
    // Normalization would split the version suffix and allow an incomplete query.
    private val words = GreekTextNormalizer.normalize((parts + references.filterNot { it in celex }).joinToString(" "))
    private val citations = references.flatMapTo(hashSetOf()) {
        citationKeys(euReference.replace(it, " ")) + documentKeys(it)
    }
    private val numbers = Regex("""(?<!\d)\d+(?!\d)""").findAll(words).map { it.value }.toHashSet()

    fun matches(query: LibraryQuery): Boolean =
        citations.containsAll(query.citations) && celex.containsAll(query.celex) && query.terms.all { term ->
            if (term.all(Char::isDigit)) term in numbers
            else if (term.any(Char::isDigit)) term in words.split(' ')
            else GreekTextNormalizer.matchesDirectory(words, listOf(term))
        }
}

internal class LibraryIndex(catalog: CatalogPackage) {
    val related = catalog.procedures.flatMap { p -> p.sourceIds.map { it to p } }.groupBy({ it.first }, { it.second })

    private fun references(s: SourceRecord) = listOfNotNull(
        s.titleEl, s.titleEn, tr(s.titleEn), s.celex, s.legalReference, s.legalReferenceEn, s.legalReferenceEn?.let { tr(it) }
    ).distinct() + s.shortNamesForSearch()

    private val references = catalog.sources.associate { it.id to references(it) }
    private val articleTerms = catalog.sources.associate { source ->
        source.id to source.provisions.map { note -> note.guideIds to listOf(
            "Άρθρο " + note.article, "Article " + note.article, tr("Article") + " " + note.article,
            note.textEl, note.textEn, tr(note.textEn)
        ) }
    }
    val sources = catalog.sources.associateWith { s ->
        val titles = related[s.id].orEmpty().flatMap { p -> listOf(p.titleEl, p.titleEn, tr(p.titleEn)) }
        LibraryEntry(titles + s.id + articleTerms.getValue(s.id).flatMap { it.second }, references.getValue(s.id))
    }
    val guides = catalog.procedures.associateWith { p ->
        val authority = catalog.authorityById(p.authorityId)
        val rule = p.deadlineRule
        val titles = listOfNotNull(
            p.titleEl, p.titleEn, tr(p.titleEn), p.summaryEl, p.summaryEn, tr(p.summaryEn),
            p.nextStepEl, p.nextStepEn, p.nextStepEn?.let { tr(it) },
            rule?.noteEl, rule?.noteEn, rule?.noteEn?.let { tr(it) },
            authority?.nameEl, authority?.nameEn, authority?.nameEn?.let { tr(it) }, p.id
        )
        val steps = p.walkthrough?.items.orEmpty()
        val notes = p.explanations + p.advice
        val el = p.evidenceChecklistEl + p.warningsEl + p.exclusionsEl + steps.map { it.textEl } +
            notes.flatMap { listOf(it.headlineEl, it.reasonEl, it.nextEl) }
        val en = p.evidenceChecklistEn + p.warningsEn + p.exclusionsEn + steps.map { it.textEn } +
            notes.flatMap { listOf(it.headlineEn, it.reasonEn, it.nextEn) }
        val refs = p.sourceIds.flatMap { references[it].orEmpty() }
        val passages = p.sourceIds.flatMap { key ->
            articleTerms[key].orEmpty().filter { p.id in it.first }.flatMap { it.second }
        }
        LibraryEntry(p.keywords + titles + el + en + en.map { tr(it) } + passages, refs)
    }
}

// A chat lookup identifies publications, not entitlements. Only index titles here.
// A reference mentioned in a summary may be a different law entirely.
private const val euDirective = """οδηγ[ίι]α[ςσ]?|directive|odigia[s]?|direktiv[ëae]s?|directiv[ăa]|директив[аеи](?:та)?|yönerge"""
private const val euRegulation = """κανονισμ(?:[οό][ςσ]|[οό][υύ])|kanonism(?:os|ou)|regulation|rregullor(?:ja|es|ës)|regulament(?:ul|ului)?|регламент(?:а|ът)?|уредб[ае]|tüzük"""
private const val euRegion = """(?:[(]?(?:εε|eu|εκ|ec|ue|ес|еу|ab)[)]?|[(]be[)])"""
private const val euNumber = """(?:(?:no|nr|αρ|αριθ|бр)\.?\s*|№\s*)?"""
private val euReply = Regex(
    """(?:(?:$euRegulation|$euDirective)\s+(?:$euRegion\s*)?|$euRegion\s*)?$euNumber""" +
        """\d{1,6}\s*/\s*\d{1,6}(?:\s*/\s*$euRegion|\s+sayılı\s+(?:tüzük|yönerge))?""",
    RegexOption.IGNORE_CASE
)

// Gazette issues are numbered separately in each series and year.
// Do not interpret B 343/2023 as Law 343/2023 or an issue of series A.
private const val gazette = """(?:φεκ|fek|(?:government\s+)?gazette)(?:\s*(?:τεύχος\s+)?[\p{L}]{1,6}[΄'’ʹ′]?)?"""
private val gazetteCue = Regex("""(?<!\p{L})($gazette)\s*$euNumber$""", RegexOption.IGNORE_CASE)
private val gazetteNumber = Regex("""$gazette\s*$euNumber\d{1,6}\s*/\s*\d{4}""", RegexOption.IGNORE_CASE)

private fun series(cue: String): String? {
    val code = cue.lowercase().substringAfterLast("τεύχος").trimEnd('΄', '\'', '’', 'ʹ', '′')
        .substringAfterLast("gazette").substringAfterLast("φεκ").substringAfterLast("fek").trim()
    return when (code) {
        "α", "a" -> "Α"
        "β", "b", "v" -> "Β"
        else -> null
    }
}

internal fun isGazetteCitation(text: String) = gazetteNumber.matches(text)

internal fun isEuCitation(text: String) = euIdentifier.matches(text) || euReply.matches(text)

internal data class CitationResult(
    val ids: List<String>, val missing: List<String>, val laws: List<String> = emptyList(),
    val publications: Int = 0, val focus: ArticleFocus? = null,
    val editionIds: List<String> = emptyList()
)

internal class CitationIndex(sources: List<SourceRecord>) {
    internal val byId = sources.associateBy { it.id }
    private val byNumber = sources.flatMap { source ->
        citationKeys(euReference.replace(source.titleEl, " ")).map { it to source }
    }.groupBy({ it.first }, { it.second })

    private val byReference = sources.flatMap { source ->
        documentKeys(source.titleEl).map { it to source }
    }.groupBy({ it.first }, { it.second })

    private val byCelex = sources.filter { it.celex != null }.groupBy { it.celex }

    fun lookup(message: String): CitationResult? {
        val text = calendarDate.replace(euReference.replace(message, " "), " ")
        val explicit = legalCue.containsMatchIn(text)
        // Do not treat an EU regulation, decree, date or another document with
        // the same number as a Greek statute. Require the law cue immediately
        // before each citation, or accept a single bare reference.
        val starts = lawPrefix.findAll(text).associate { it.range.last + 1 to it.range.first }
        val laws = linkedSetOf<String>()
        val matched = linkedMapOf<String, MutableSet<String>>()
        for (key in documentKeys(message)) {
            val ids = matched.getOrPut(key) { linkedSetOf() }
            byReference[key].orEmpty().mapTo(ids) { it.id }
        }
        for (match in euIdentifier.findAll(text)) {
            val code = match.groupValues[1].uppercase()
            val ids = matched.getOrPut(code) { linkedSetOf() }
            byCelex[code].orEmpty().mapTo(ids) { it.id }
        }
        for (match in citationPattern.findAll(text)) {
            val (a, b) = match.destructured
            val key = "$a/$b"
            val bare = text.trim() == match.value
            val known = byNumber[key].orEmpty()
            // Month/year, year/month and ratios alone are not legal questions.
            val publication = known.isNotEmpty() && (explicit || minOf(a.toInt(), b.toInt()) > 12 || bare)
            val lawNumber = a.length in 3..5 && b.length == 4 && b.toInt() in 1800..2099
            val explicitNumber = explicit && (a.length == 4 || b.length == 4)
            if (!publication && !lawNumber && !explicitNumber) continue
            val start = starts[match.range.first]
            val before = text.substring(0, start ?: match.range.first).trimEnd()
            val after = text.substring(match.range.last + 1).trimStart()
            if (after.firstOrNull() == '/' && after.drop(1).trimStart().firstOrNull()?.isDigit() == true) continue
            if (text.getOrNull(match.range.last + 1)?.isLetter() == true) continue
            val cue = instrument.find(before)
            val issue = gazetteCue.find(before)
            val requestedSeries = issue?.groupValues?.get(1)?.let(::series)
            val turkish = turkishEu.find(after)
            val different = issue != null || cue != null || turkish != null || euSuffix.containsMatchIn(after)
            val statute = !different && (start != null || turkishLaw.containsMatchIn(after))
            val query = if (issue != null) "ΦΕΚ " + (requestedSeries ?: "?") + " " + key else key
            val ids = matched.getOrPut(query) { linkedSetOf() }
            for (source in known) {
                if (issue != null) {
                    if (requestedSeries != null && source.titleEl.startsWith("ΦΕΚ $requestedSeries΄ ")) {
                        ids.add(source.id)
                    }
                    continue
                }
                val domestic = lawPrefix.containsMatchIn(source.titleEl)
                if (statute && !domestic || different && domestic) continue
                val decree = presidential.containsMatchIn(source.titleEl)
                if (cue?.groups?.get(1) != null && (!decree || !presidential.matches(cue.value))) continue
                if (decree && different && cue?.groups?.get(1) == null) continue
                if ((cue?.groups?.get(2) != null || turkish?.groups?.get(1) != null) &&
                    source.celex?.getOrNull(5) != 'L') continue
                if ((cue?.groups?.get(3) != null || turkish?.groups?.get(2) != null) &&
                    source.celex?.getOrNull(5) != 'R') continue
                ids.add(source.id)
            }
            if (lawNumber && (statute || (bare && (known.isEmpty() || known.any { lawPrefix.containsMatchIn(it.titleEl) })))) {
                laws.add(key)
            }
        }
        if (matched.isEmpty()) return null
        return CitationResult(matched.values.flatten().distinct(), matched.filterValues { it.isEmpty() }.keys.toList(), laws.toList(), matched.size)
    }

    private companion object {
        val turkishLaw = Regex("""^sayılı\s+kanun\b""", RegexOption.IGNORE_CASE)
        val euSuffix = Regex("""^/\s*$euRegion(?!\p{L})""", RegexOption.IGNORE_CASE)
        val turkishEu = Regex("""^sayılı\s+(?:(yönerge)|(tüzük))\b""", RegexOption.IGNORE_CASE)
        // A numbered instrument may also have an EU marker before its number.
        val presidential = Regex(
            """^(?:π\.?\s*δ\.?|p\.?\s*d\.?|προεδρικ[όο] (?:δι[άα]ταγμα)|προεδρικ[οό]υ διατ[αά]γματος|presidential decree)""",
            RegexOption.IGNORE_CASE
        )
        val instrument = Regex(
            """(?<!\p{L})(?:(?:(π\.?\s*δ\.?|p\.?\s*d\.?|προεδρικ[όο] δι[άα]ταγμα|προεδρικ[οό]υ διατ[αά]γματος|presidential decree|ν\.?\s*δ\.?|κ\.?υ\.?α\.?|decree)|""" +
                """($euDirective)|($euRegulation))(?:\s+$euRegion)?|$euRegion)\s*$euNumber$""",
            RegexOption.IGNORE_CASE
        )
        val calendarDate = Regex("""(?<!\d)\d{1,4}\s*/\s*\d{1,2}\s*/\s*\d{1,4}(?!\d)""")
        val legalCue = Regex(
            """(?<!\p{L})(?:[νn]\.|νόμ|νομ|nom|law|άρθρ|αρθρ|article|οδηγ|κανονισ|directive|regulation|ligj|lege|закон|kanun|gdpr|γκπδ|εε\b|eu\b)""",
            RegexOption.IGNORE_CASE
        )
    }
}
