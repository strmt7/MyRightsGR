package gr.myrights.app.ui

import gr.myrights.domain.CatalogPackage
import gr.myrights.domain.SourceRecord
import gr.myrights.retrieval.GreekTextNormalizer

// Search only what the library can show. A match is not a conclusion about eligibility.
private val citationPattern = Regex("""(?<!\d)(\d{1,6})\s*/\s*(\d{1,6})(?!\d)""")
private val lawPrefix = Regex(
    """(?<!\p{L})(?:ν|νόμος|νομος|νόμου|νομου|n|nomos|law|ligji|legea|закон|kanun)\.?\s*(?=\d)""", RegexOption.IGNORE_CASE
)

private fun citationKeys(text: String): Set<String> =
    citationPattern.findAll(text).map { it.groupValues[1] + "/" + it.groupValues[2] }.toSet()

internal class LibraryQuery(raw: String) {
    private val stripped = lawPrefix.replace(raw, " ")
    val citations = citationKeys(stripped)
    val terms = GreekTextNormalizer.normalize(citationPattern.replace(stripped, " "))
        .split(' ').filter(String::isNotBlank)
}

internal class LibraryEntry(parts: List<String>, references: List<String>) {
    private val words = GreekTextNormalizer.normalize((parts + references).joinToString(" "))
    private val citations = references.flatMapTo(hashSetOf(), ::citationKeys)
    private val numbers = Regex("""(?<!\d)\d+(?!\d)""").findAll(words).map { it.value }.toHashSet()

    fun matches(query: LibraryQuery): Boolean =
        citations.containsAll(query.citations) && query.terms.all { term ->
            if (term.all(Char::isDigit)) term in numbers
            else GreekTextNormalizer.matchesDirectory(words, listOf(term))
        }
}

internal class LibraryIndex(catalog: CatalogPackage) {
    val related = catalog.procedures.flatMap { p -> p.sourceIds.map { it to p } }.groupBy({ it.first }, { it.second })

    private fun references(s: SourceRecord) = listOfNotNull(
        s.titleEl, s.titleEn, tr(s.titleEn), s.legalReference, s.legalReferenceEn, s.legalReferenceEn?.let { tr(it) }
    ).distinct()

    private val references = catalog.sources.associate { it.id to references(it) }
    val sources = catalog.sources.associateWith { s ->
        val titles = related[s.id].orEmpty().flatMap { p -> listOf(p.titleEl, p.titleEn, tr(p.titleEn)) }
        LibraryEntry(titles + s.id, references.getValue(s.id))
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
        val el = p.evidenceChecklistEl + p.warningsEl + p.exclusionsEl
        val en = p.evidenceChecklistEn + p.warningsEn + p.exclusionsEn
        val refs = p.sourceIds.flatMap { references[it].orEmpty() }
        LibraryEntry(p.keywords + titles + el + en + en.map { tr(it) }, refs)
    }
}
