package gr.myrights.app.ui

import gr.myrights.domain.AuthorityRecord
import gr.myrights.retrieval.GreekTextNormalizer
import java.text.Collator
import java.util.Locale

// Navigation only. A shared card never changes a recipient, official URL or sign-in requirement.
// See docs/DIRECTORY.md for sources. Unknown IDs retain their own card until reviewed.
private enum class Parent(vararg val members: String) {
    CentralBank("guide_bank", "guide_insurance"),
    Consumer("synigoros_katanaloti", "aaeapk_mykataggelies", "ecc_greece", "guide_debt"),
    Energy("raaey", "energy_mediation"),
    Revenue("aade", "aade_reports"),
    Insurance("efka", "efka_work"),
    CitizenProtection("cybercrime_police", "internal_affairs", "economic_crime"),
    Finance("solvit_greece", "coast"),
    Europe("guide_bus", "guide_tour", "guide_terms");

    fun title(el: Boolean): String = when (this) {
        CentralBank -> if (el) "Τράπεζα της Ελλάδος" else tr("Bank of Greece")
        Consumer -> if (el) "Ανεξάρτητη Αρχή Ελέγχου της Αγοράς και Προστασίας του Καταναλωτή"
            else tr("Independent Authority for Market Control and Consumer Protection")
        Energy -> if (el) "Ρυθμιστική Αρχή Αποβλήτων, Ενέργειας και Υδάτων (ΡΑΑΕΥ)"
            else tr("Regulatory Authority for Waste, Energy and Water (RAAEY)")
        Revenue -> if (el) "Ανεξάρτητη Αρχή Δημοσίων Εσόδων (ΑΑΔΕ)" else tr("Independent Authority for Public Revenue (AADE)")
        Insurance -> if (el) "Ηλεκτρονικός Εθνικός Φορέας Κοινωνικής Ασφάλισης (e-ΕΦΚΑ)"
            else tr("National Social Security Fund (e-EFKA)")
        CitizenProtection -> if (el) "Υπουργείο Προστασίας του Πολίτη" else tr("Ministry of Citizen Protection")
        Finance -> if (el) "Υπουργείο Εθνικής Οικονομίας και Οικονομικών" else tr("Ministry of National Economy and Finance")
        Europe -> if (el) "Η Ευρώπη σου" else tr("Your Europe")
    }
}

private val membership = buildMap {
    for (parent in Parent.entries) for (member in parent.members) check(put(member, parent) == null)
}

internal data class DirectoryGroup(
    val id: String,
    val title: String,
    val links: List<AuthorityRecord>,
    private val searchable: Map<String, String>
) {
    // All terms must describe the parent and one route. Avoid false hits across sibling links.
    fun matching(words: List<String>, exact: Boolean = false): AuthorityRecord? = links.firstOrNull {
        val text = searchable.getValue(it.id)
        if (exact) words.all { word -> word in text.split(' ') }
        else GreekTextNormalizer.matchesDirectory(text, words)
    }
}

internal fun directoryGroups(
    authorities: List<AuthorityRecord>, language: String, alphabetical: Boolean
): List<DirectoryGroup> {
    val greek = language == "el"
    val groups = authorities.groupBy { authority ->
        membership[authority.id]?.let { "group-" + it.name } ?: "entry-" + authority.id
    }.map { (id, links) ->
        val first = links.first()
        val parent = membership[first.id]
        val title = parent?.title(greek) ?: if (greek) first.nameEl else tr(first.nameEn)
        val header = listOfNotNull(title, parent?.title(true), parent?.title(false)).joinToString(" ")
        val index = links.associate { link ->
            val names = listOf(header, link.nameEl, link.nameEn, tr(link.nameEn), link.officialDomain)
            link.id to GreekTextNormalizer.normalize(names.joinToString(" "))
        }
        DirectoryGroup(id, title, links, index)
    }
    if (!alphabetical) return groups
    val order = Collator.getInstance(Locale.forLanguageTag(language))
    return groups.sortedWith(compareBy(order) { it.title })
}

// A short, complete abbreviation such as ΔΕΔ should take priority over a prefix of Δεδομένα.
internal fun directoryMatches(groups: List<DirectoryGroup>, query: String): List<Pair<DirectoryGroup, AuthorityRecord>> {
    val words = GreekTextNormalizer.normalize(query).split(' ').filter(String::isNotEmpty)
    fun find(exact: Boolean) = groups.mapNotNull { group -> group.matching(words, exact)?.let { group to it } }
    val acronym = words.singleOrNull()
    if (acronym != null && acronym.length in 2..6 && acronym.all(Char::isLetter)) {
        val exact = find(true)
        if (exact.isNotEmpty()) return exact
    }
    return find(false)
}
