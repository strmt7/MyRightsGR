package gr.myrights.app.ui

import gr.myrights.app.data.CatalogVerifier
import gr.myrights.domain.CatalogPackage
import gr.myrights.retrieval.LocalBm25Retriever
import gr.myrights.rules.RightsGraphEngine
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class IntakeTest {
    private val catalog = CatalogVerifier.json.decodeFromString<CatalogPackage>(File("src/main/assets/catalog.json").readText())
    private val engine = RightsGraphEngine(catalog)

    @Test fun noInferredFactsOrCrossCategoryAnswers() {
        val state = Intake()
        state.choose(sectors.first { it.key == "consumer" })
        assertEquals(mapOf("sector" to "consumer"), state.facts())
        assertTrue(engine.route(state.facts()).abstained)
        state.answer("counterparty_type", "private_business")
        assertFalse(engine.route(state.facts()).abstained)
        state.answer("counterparty_type", null)
        assertTrue(engine.route(state.facts()).abstained)
        state.answer("pending_in_court", "false")
        state.choose(sectors.first { it.key == "labour" })
        assertEquals(mapOf("sector" to "labour"), state.facts())
    }

    @Test fun dateMustExistAndUseTheDisplayedFormat() {
        assertTrue(validDate("2024-02-29"))
        listOf("", "2026-02-29", "2026-01-00", "0000-01-01", "11/01/2026", "2026-12-01T10").forEach {
            assertFalse(validDate(it))
        }
    }

    @Test fun everyPredicateHasAVisibleQuestion() {
        val keys = sectors.map { it.key }
        assertEquals(keys.distinct(), keys)
        for (procedure in catalog.procedures.filterNot { it.id == "proc_emergency_112" }) {
            val sector = procedure.predicates.first { it.factKey == "sector" }
            val key = keys.first { engine.evaluatePredicate(sector, mapOf("sector" to it)) == gr.myrights.domain.TriState.TRUE }
            val fields = relevantQuestions(key, catalog, engine).map { it.key } + "sector"
            assertTrue(procedure.id, procedure.predicates.all { it.factKey in fields })
        }
    }

    @Test fun parcelTextOnlySuggestsACategory() {
        val retriever = LocalBm25Retriever(catalog)
        for (query in listOf("damaged parcel", "δέμα courier")) {
            val scores = retriever.search(query)
            assertEquals("courier", suggestions(scores, catalog, engine).first().key)
            assertTrue(engine.route(emptyMap(), scores).abstained)
        }
    }
}
