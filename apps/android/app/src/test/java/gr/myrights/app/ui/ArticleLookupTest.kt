package gr.myrights.app.ui

import gr.myrights.app.data.CatalogVerifier
import gr.myrights.domain.CatalogPackage
import gr.myrights.domain.validProvisions
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class ArticleLookupTest {
    private val catalog = CatalogVerifier.json.decodeFromString<CatalogPackage>(
        File("src/main/assets/catalog.json").readText()
    )
    private val index = CitationIndex(catalog.sources)
    private fun find(question: String, previous: CitationResult? = null) =
        requireNotNull(index.forConversation(question, previous)) { question }

    @Test fun everyArticleHasOneUnambiguousDestinationInThePublishedEdition() {
        val notes = catalog.sources.filter { it.provisions.isNotEmpty() }
        assertTrue(notes.isNotEmpty())
        assertTrue(catalog.hasValidProvisions())
        assertFalse(catalog.copy(procedures = emptyList()).hasValidProvisions())
        for (source in notes) {
            assertTrue(source.validProvisions())
            val act = source.titleEl.substringBefore(" · ").substringBefore(" — ")
            for (note in source.provisions) {
                val query = "Τι λέει το άρθρο " + note.article + " " + act + ";"
                val expected = ArticleFocus.Found(source.id, note.article)
                assertEquals(query, expected, find(query).focus)
                val page = CatalogVerifier.provisionLink(source, note, catalog)
                assertEquals(source.url.substringBefore('#') + "#page=" + note.page, page.toString())
                val moved = note.copy(page = note.page + 1)
                assertNull(CatalogVerifier.provisionLink(source.copy(provisions = listOf(moved)), moved, catalog))
                assertNull(CatalogVerifier.provisionLink(source.copy(url = "https://example.org/"), note, catalog))
                assertNull(CatalogVerifier.provisionLink(source.copy(contentHash = "sha256:" + "0".repeat(64)), note, catalog))
                assertFalse(source.copy(provisions = listOf(note, note)).validProvisions())
                assertFalse(source.copy(provisions = listOf(note.copy(page = 0))).validProvisions())
            }
        }
    }

    @Test fun articleAndInstrumentMayAppearInEitherOrderAcrossLanguages() {
        val expected = ArticleFocus.Found("src_goods_remedy", "45")
        for (query in listOf(
            "Ν. 4967/2022, άρθρο 45", "Άρθρο 45 του νόμου 4967 / 2022",
            "Ti leei to arthro 45 tou nomou 4967/2022?", "What does Article 45 of Law 4967/2022 say?",
            "Neni 45 i ligjit 4967/2022", "Legea 4967/2022, articolul 45", "чл. 45 от Закон 4967/2022",
            "члан 45 Закона 4967/2022", "4967/2022 sayılı Kanun’un 45. maddesi", "Kanun 4967/2022 madde 45"
        )) assertEquals(query, expected, find(query).focus)
    }

    @Test fun correctionsAndClarificationsCanChangeTheArticleOrTheAct() {
        val incomplete = find("Τι λέει το άρθρο 45;")
        assertEquals(ArticleFocus.NeedDocument("45"), incomplete.focus)
        val first = find("Ν. 4967/2022", incomplete)
        assertEquals(ArticleFocus.Found("src_goods_remedy", "45"), first.focus)
        val next = find("Και το άρθρο 46;", first)
        assertEquals(ArticleFocus.Found("src_goods_remedy", "46"), next.focus)
        assertEquals(ArticleFocus.Found("src_sale_limit", "53"), find("Sorry, I meant article 53.", next).focus)
        assertEquals(ArticleFocus.NotCovered("451"), find("Article 451?", first).focus)
        assertEquals(ArticleFocus.Found("src_labour_dismissal", "351"),
            find("Όχι, εννοώ το άρθρο 351 του Π.Δ. 62/2025", first).focus)
        assertEquals(ArticleFocus.NeedDocument("45"), find("Article 45 of a different text", first).focus)
        assertNull(index.forConversation("I waited 45 days.", first))
        assertNull(index.forConversation("Στις 4/5/2026", first))
        assertNull(find("I read Law 4967/2022 and want to ask about my employer", incomplete).focus)
    }

    @Test fun aDecreeIsNotALawAnIssueOrARegulationWithTheSameNumber() {
        val expected = ArticleFocus.Found("src_labour_dismissal", "351")
        for (cue in listOf("Π.Δ.", "ΠΔ", "Προεδρικό Διάταγμα", "Presidential Decree", "PD")) {
            val result = find("$cue 62/2025, άρθρο 351")
            assertEquals(cue, expected, result.focus)
            assertTrue(result.laws.isEmpty())
        }
        for (cue in listOf("Ν.", "Οδηγία", "Κανονισμός", "ΦΕΚ Α΄", "Ν.Δ.", "ΚΥΑ", "Decree")) {
            val result = find("$cue 62/2025, άρθρο 351")
            assertTrue(cue, result.ids.isEmpty())
            assertFalse(result.focus is ArticleFocus.Found)
        }
    }

    @Test fun rangesUnknownActsAndAmbiguousQuestionsNeverGuessOnePassage() {
        val before = find("Law 4967/2022")
        for (query in listOf("άρθρα 45 και 46", "Article 45–47", "Article 45, 46", "Article 45 and Article 46",
            "Άρθρο 45 του ν. 4967/2022 και του ν. 5317/2026", "ν. 4967/2022 και ν. 9999/2026 άρθρο 45")) {
            assertEquals(query, ArticleFocus.Separate, find(query, before).focus)
        }
        for (query in listOf("Άρθρο 45Α", "Άρθρο 45ΑΒ", "Article 45b", "Article 4")) {
            assertTrue(query, find(query, before).focus is ArticleFocus.NotCovered)
        }
        val missing = find("Άρθρο 45 του ν. 9999/2026", before)
        assertTrue(missing.ids.isEmpty())
        assertEquals(listOf("9999/2026"), missing.missing)
        assertEquals(ArticleFocus.NeedDocument("46"), find("Και το άρθρο 46;", missing).focus)
    }
}
