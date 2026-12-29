package gr.myrights.app.ui

import gr.myrights.app.data.CatalogVerifier
import gr.myrights.domain.CatalogPackage
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class DirectoryTest {
    private val catalog = CatalogVerifier.json.decodeFromString<CatalogPackage>(
        File("src/main/assets/catalog.json").readText()
    )
    private val groups = directoryGroups(catalog.authorities, "el", false)

    @Test fun everyOriginalLinkAndItsAttributesAppearOnceInEveryOrdering() {
        val records = catalog.authorities.sortedBy { it.id }
        for (locale in listOf("el", "en", "sq", "ro", "bg", "sr", "tr")) for (alpha in listOf(true, false)) {
            val rows = directoryGroups(catalog.authorities, locale, alpha)
            assertEquals(31, rows.size)
            assertEquals(8, rows.count { it.links.size > 1 })
            assertEquals(rows.size, rows.map { it.id }.distinct().size)
            assertEquals(records, rows.flatMap { it.links }.sortedBy { it.id })
        }
    }

    @Test fun searchReturnsTheWholeOrganisationAndKeepsUnrelatedGovernmentServicesApart() {
        fun find(text: String) = directoryMatches(groups, text).map { it.first }
        fun ids(text: String) = find(text).single().links.map { it.id }.toSet()
        assertEquals(setOf("aade", "aade_reports"), ids("ΑΑΔΕ"))
        assertEquals(ids("ΑΑΔΕ"), ids("ΔΕΔ"))
        assertEquals(setOf("efka", "efka_work"), ids("ανασφάλιστη"))
        assertEquals(setOf("solvit_greece", "coast"), ids("MyCoast"))
        assertEquals(setOf("cybercrime_police", "internal_affairs", "economic_crime"), ids("προστασίας του πολίτη"))
        assertEquals(setOf("guide_bank", "guide_insurance"), ids("ιδιωτικής ασφάλισης"))
        assertEquals(ids("ιδιωτικής ασφάλισης"), ids("εποπτεία τραπεζών"))
        assertEquals(4, ids("eccgreece.gr").size)
        assertEquals(3, ids("οργανωμένα ταξίδια").size)
        assertEquals(setOf("raaey", "energy_mediation"), ids("ΡΑΑΕΥ"))
        assertTrue(find("gov.gr").size > 1)
        assertTrue(find("κυβερνοεγκλήματος οικονομικά").isEmpty())
        assertEquals(setOf("emergency_112"), ids("112"))
    }

    @Test fun newRecordsDoNotMergeOnAnExistingGovernmentHost() {
        val unknown = catalog.authorities.first().copy(id = "new", officialDomain = "gov.gr")
        val rows = directoryGroups(catalog.authorities + unknown, "el", false)
        assertEquals(groups.size + 1, rows.size)
        assertEquals(listOf(unknown), rows.last().links)
    }
}
