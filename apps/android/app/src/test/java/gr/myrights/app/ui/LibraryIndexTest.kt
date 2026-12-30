package gr.myrights.app.ui

import gr.myrights.app.data.CatalogVerifier
import gr.myrights.domain.CatalogPackage
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class LibraryIndexTest {
    // The C prefix is part of the citation. Test the reference people actually see.
    private val fullReference = Regex("""(?:C[-/])?\d+/\d+""")
    private val catalog = CatalogVerifier.json.decodeFromString<CatalogPackage>(
        File("src/main/assets/catalog.json").readText()
    )
    private val library = LibraryIndex(catalog)
    private fun sources(text: String) = LibraryQuery(text).let { q ->
        library.sources.filterValues { it.matches(q) }.keys.map { it.id }.toSet()
    }

    @Test fun authorityContactRecordsRoundTripWithTheGeneratedSerializer() {
        val codec = gr.myrights.domain.AuthorityRecord.serializer()
        val json = CatalogVerifier.json
        catalog.authorities.forEach { authority ->
            assertEquals(authority, json.decodeFromString(codec, json.encodeToString(codec, authority)))
        }
    }

    @Test fun europeanIdentifiersMatchWholeOfficialActsOnly() {
        val chat = CitationIndex(catalog.sources)
        val acts = catalog.sources.filter { it.celex != null }
        assertTrue(acts.size >= 13)
        for (source in acts) {
            val code = requireNotNull(source.celex)
            val group = acts.filter { it.celex == code }.map { it.id }.toSet()
            for (request in listOf(code, "CELEX $code", "celex:" + code.lowercase())) {
                assertEquals(group, sources(request))
                assertEquals(group, chat.lookup(request)?.ids?.toSet())
            }
            assertTrue(source.contentHash.startsWith("sha256:"))
            assertTrue(source.url.startsWith("https://publications.europa.eu/resource/cellar/"))
        }
        val both = requireNotNull(chat.lookup("CELEX:32016R0679, 2016/679, CELEX 32001R9999"))
        assertEquals(listOf("src_gdpr_2016_679"), both.ids)
        assertEquals(listOf("32001R9999"), both.missing)
        assertTrue(both.laws.isEmpty())
        for (other in listOf("32016R0679R(01)", "02011L0083", "02011L0083-2026092", "02011L0083-202609279", "32016R06790", "x32016r0679", "32016R0679-2018"))
            assertNull(other, chat.lookup(other))
        assertTrue(sources("32016R067").isEmpty())
    }

    @Test fun aConsolidationNeedsItsOwnDateAndNeverReplacesTheOriginal() {
        val chat = CitationIndex(catalog.sources)
        val version = "02011L0083-20260927"
        val act = "32011L0083"
        val different = "02011L0083-20220528"
        assertEquals(setOf("src_eu_2011_83"), sources(version))
        assertEquals(setOf("src_rights_2011"), sources(act))
        assertTrue(sources(different).isEmpty())
        assertTrue(sources("02011L0083").isEmpty())
        assertTrue(sources("02011L0083-2026092").isEmpty())
        val result = checkNotNull(chat.lookup("CELEX: $version, $act, $different"))
        assertEquals(listOf("src_eu_2011_83", "src_rights_2011"), result.ids)
        assertEquals(listOf(different), result.missing)
        assertTrue(result.laws.isEmpty())
    }

    @Test fun chatReturnsExactPublicationsAndReportsMissingNumbersSeparately() {
        val index = CitationIndex(catalog.sources)
        for (prefix in listOf("Ν.", "νόμου ", "nomos ", "Law ", "Ligji ", "Legea ", "Закон ", "Kanun ")) {
            assertEquals(listOf("src_gr_postal"), index.lookup(prefix + "4053 / 2012")?.ids)
        }
        assertEquals(setOf("src_gr_telecom", "src_gr_emergency", "src_gr_digital_register"), index.lookup("4727/2020")?.ids?.toSet())
        val result = checkNotNull(index.lookup("2016/679, 2016/679 και Ν. 9899/2020"))
        assertEquals(listOf("src_gdpr_2016_679"), result.ids)
        assertEquals(listOf("9899/2020"), result.missing)
        for (text in listOf("12/10/2026", "2026 / 10 / 12", "05/2026", "τιμή 2/3", "άρθρο 14")) {
            assertNull(text, index.lookup(text))
        }
        for (source in catalog.sources) {
            for (match in fullReference.findAll(source.titleEl)) {
                assertTrue(source.id, source.id in checkNotNull(index.lookup(match.value)).ids)
            }
        }
    }

    @Test fun courtCaseAndNoticeNumbersKeepTheirPrefixes() {
        val chat = CitationIndex(catalog.sources)
        for ((request, id) in listOf(
            "C-452/13" to "src_air_arrival", "C‑452/13" to "src_air_arrival",
            "C–108 / 26" to "src_air_traffic", "C/2024/5687" to "src_air_guidance",
            "c-402/07" to "src_air_delay"
        )) {
            assertEquals(request, setOf(id), sources(request))
            val found = requireNotNull(chat.lookup("Βρες την υπόθεση $request"))
            assertEquals(request, listOf(id), found.ids)
            assertTrue(request, found.laws.isEmpty() && found.missing.isEmpty())
        }
        assertNull(chat.lookup("452/13"))
        assertTrue(sources("452/13").isEmpty())
        assertFalse("src_air_guidance" in sources("2024/5687"))
        val two = requireNotNull(chat.lookup("C-402/07 και C-9999/11"))
        assertEquals(listOf("src_air_delay"), two.ids)
        assertEquals(listOf("C-9999/11"), two.missing)
        for (invalid in listOf("C-452/130", "C-452/13/2", "C/2024/56871", "62013CJ04520", "52024XC056870")) {
            assertTrue(invalid, chat.lookup(invalid)?.ids.isNullOrEmpty())
        }
    }

    @Test fun numberedRulesAndLawsAreNotInterchangeable() {
        val index = CitationIndex(catalog.sources)
        for (query in listOf("Κανονισμός (ΕΕ) 4727/2020", "Π.Δ. 4053/2012", "ΦΕΚ Α΄ 5104/2024",
            "Law 2024/1689", "Ν. 1177/2010", "Π.Δ. 261/2004", "Οδηγία (ΕΕ) 2024/1689",
            "Regulation 2011/83/EU")) {
            assertTrue(query, index.lookup(query)?.ids.isNullOrEmpty())
        }
        assertTrue(index.lookup("Οδηγία 2011/83/ΕΕ")!!.ids.isNotEmpty())
        assertTrue(index.lookup("Κανονισμός (ΕΕ) 2024/1689")!!.ids.isNotEmpty())
        assertTrue(index.lookup("1177/2010")!!.laws.isEmpty())
        assertEquals(listOf("src_gr_postal"), index.lookup("Ν. 4053/2012 και ΠΔ 4053/2012")?.ids)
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

    @Test fun familiarNamesFindTheSamePublicationInTheLibraryAsInChat() {
        for (alias in listOf("ΓΚΠΔ", "GDPR", "GKPD", "RGPD", "ОРЗД")) {
            assertTrue(alias, "src_gdpr_2016_679" in sources("$alias άρθρο 15"))
        }
        assertTrue("src_gdpr_2016_679" !in sources("GDPR 2017/625"))
        assertTrue("src_eu_food_report" in sources("2017/625 Άρθρο 140"))
        assertTrue("src_eu_food" !in sources("2017/625 Άρθρο 140"))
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
                for (citation in fullReference.findAll(source.legalReference + " " + source.titleEl)) {
                    assertTrue(guide.id + " " + citation.value, entry.matches(LibraryQuery(citation.value)))
                }
            }
            guide.evidenceChecklistEl.forEach { line ->
                assertTrue(guide.id, entry.matches(LibraryQuery(line)))
            }
        }
    }
}
