package gr.myrights.app.ui

import gr.myrights.app.data.CatalogVerifier
import gr.myrights.domain.CatalogPackage
import gr.myrights.domain.ProcedureRecord
import gr.myrights.domain.TriState
import gr.myrights.rules.RightsGraphEngine
import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Exercise real question order, visibility, normalization and the handover from chat to a guide. */
class GuideCoverageTest {
    private val catalog = CatalogVerifier.json.decodeFromString<CatalogPackage>(
        File("src/main/assets/catalog.json").readText()
    )
    private val engine = RightsGraphEngine(catalog)

    private fun answerVisibleQuestions(p: ProcedureRecord, sector: Sector): Intake {
        val state = Intake()
        val fields = relevantQuestions(sector.key, catalog, engine)
        state.choose(sector, fields.isEmpty())
        for (field in fields) {
            if (!state.isRelevant(field.key)) continue
            val predicates = p.predicates.filter { it.factKey == field.key }
            if (predicates.isEmpty()) {
                // In chat the "not sure" choice moves on without claiming the answer.
                if (field.key !in setOf("region", "event_date")) state.answer(field.key, "")
                continue
            }
            val candidates = when (field.key) {
                "event_date" -> listOf("14/3/2026")
                "region" -> listOf("Δοκιμή")
                else -> field.options.map { it.id }.ifEmpty { listOf("true", "false") }
            }
            val choice = candidates.firstOrNull { candidate ->
                state.answer(field.key, candidate)
                val facts = state.facts()
                predicates.all { engine.evaluatePredicate(it, facts) == TriState.TRUE }
            }
            assertNotNull(p.id + " has no visible answer for " + field.key, choice)
            assertEquals(choice, state.answers[field.key])
        }
        assertTrue(p.id, fields.none {
            state.isRelevant(it.key) && it.key !in state.answers && it.key !in setOf("region", "event_date")
        })
        return state
    }

    @Test fun everyProcedureIsReachableAndNoUnknownCriticalAnswerCanQualify() {
        val ids = mutableSetOf<String>()
        for (p in catalog.procedures) {
            if (p.channel.channelType == "phone_emergency") {
                val urgent = engine.route(mapOf("is_emergency" to "true"))
                assertTrue(urgent.emergencyTriggered)
                assertEquals(p.id, urgent.eligible.single().procedure.id)
                assertFalse(Intake().prefer(p.id, urgent))
                ids.add(p.id)
                continue
            }
            val topics = sectors.filter { p in topicGuides(it.key, catalog, engine) }
            assertTrue(p.id, topics.isNotEmpty())
            for (topic in topics) {
                val state = answerVisibleQuestions(p, topic)
                val facts = state.facts()
                val result = engine.route(facts)
                assertFalse(p.id, result.emergencyTriggered)
                assertTrue(p.id + " missing " + result.missingCriticalFacts, state.prefer(p.id, result))
                assertEquals(p.id, state.ordered(result).first().procedure.id)
                val home = Intake()
                home.openChatGuide(state)
                val guide = requireNotNull(home.chatGuide)
                assertEquals(p.id, facts, guide.facts())
                assertEquals(p.id, guide.ordered(engine.route(guide.facts())).first().procedure.id)
                assertTrue(p.id, guide.query.isEmpty())
                for (field in p.predicates.filter { it.critical }.map { it.factKey }.distinct()) {
                    val incomplete = engine.route(facts - field)
                    assertFalse(p.id + " without " + field, guide.prefer(p.id, incomplete))
                    assertTrue(p.id, guide.ordered(incomplete).none { it.procedure.id == p.id })
                }
                ids.add(p.id)
            }
        }
        assertEquals(catalog.procedures.map { it.id }.toSet(), ids)
    }

    @Test fun changingASelectionPreservesFactsAndDropsStalePreferences() {
        val state = Intake()
        state.choose(sectors.first { it.key == "consumer" })
        state.answer("counterparty_type", "private_business")
        state.answer("personal_purchase", "true")
        state.answer("contract_channel", "online")
        state.answer("issue_type", "defect")
        state.answer("prior_company_contact", "false")
        val partial = engine.route(state.facts())
        assertTrue("event_date" in partial.missingCriticalFacts)
        assertTrue(partial.eligible.isNotEmpty())
        state.answer("event_date", "14/3/2026")
        val facts = state.facts()
        val result = engine.route(facts)
        val pick = result.eligible.last().procedure.id
        assertTrue(result.eligible.size >= 3)
        assertFalse(state.prefer("proc_aade_ded_appeal", result))
        assertTrue(state.prefer(pick, result))
        assertEquals(pick, state.ordered(result).first().procedure.id)
        assertEquals(facts, state.facts())
        assertEquals(result.eligible.toSet(), state.ordered(result).toSet())
        assertEquals(result.eligible, state.ordered(result.copy(catalogVersion = "later")))
        state.answer("contract_channel", "store")
        state.answer("contract_channel", "online")
        assertEquals(facts, state.facts())
        assertEquals(result.eligible, state.ordered(result))

        val escalated = engine.route(mapOf("sector" to "telecom", "prior_company_contact" to "true"))
        assertTrue(escalated.earlierContactIds.isNotEmpty())
        assertFalse(state.prefer(escalated.earlierContactIds.first(), escalated))
    }
}
