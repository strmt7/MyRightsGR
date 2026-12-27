package gr.myrights.app.ui

import gr.myrights.app.data.CatalogVerifier
import gr.myrights.domain.CatalogPackage
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class LibraryIndexTest {
    private val catalog = CatalogVerifier.json.decodeFromString<CatalogPackage>(
        File("src/main/assets/catalog.json").readText()
    )
    private val library = LibraryIndex(catalog)
    private fun sources(text: String) = LibraryQuery(text).let { q ->
        library.sources.filterValues { it.matches(q) }.keys.map { it.id }.toSet()
    }

    @Test fun citationsDoNotJoinAnUnrelatedNumberAndYear() {
        val record = LibraryEntry(listOf("Αίτηση προσφυγής", "5104", "1994"),
            listOf("Ν. 5104/2024", "Ν. 2251/1994", "Άρθρο 72 παρ. 1"))
        listOf("5104/1994", "104", "5104/24", "2251/2024", "άρθρο 7", "2024/5104").forEach {
            assertFalse(it, record.matches(LibraryQuery(it)))
        }
        listOf("ν.5104/2024", "ΝΟΜΟΣ 5104 / 2024", "5104 προσφυγ", "άρθρο 72", "law 2251/1994").forEach {
            assertTrue(it, record.matches(LibraryQuery(it)))
        }
    }

    @Test fun allGuideSourcesCanBeFoundByTheirActualReferences() {
        assertEquals(catalog.sources.size, sources("").size)
        assertEquals(setOf("src_gdpr_2016_679"), sources("2016/679"))
        assertTrue(sources("679/2016").isEmpty())
        assertEquals(sources("4967/2022"), sources("ν. 4967 / 2022"))
        assertTrue("src_law_4967_2022" in sources("2019/770"))
        assertTrue("src_law_4967_2022" in sources("2019/771"))
        for ((guide, entry) in library.guides) {
            for (id in guide.sourceIds) {
                val source = checkNotNull(catalog.sourceById(id))
                for (citation in Regex("""\d+/\d+""").findAll(source.legalReference + " " + source.titleEl)) {
                    assertTrue(guide.id + " " + citation.value, entry.matches(LibraryQuery(citation.value)))
                }
            }
            guide.evidenceChecklistEl.forEach { line ->
                assertTrue(guide.id, entry.matches(LibraryQuery(line)))
            }
        }
    }
}
