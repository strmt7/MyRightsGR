package gr.myrights.app.ui

import gr.myrights.app.data.CatalogVerifier
import gr.myrights.domain.CatalogPackage
import gr.myrights.domain.ProcedureRecord
import gr.myrights.domain.TriState
import gr.myrights.rules.RightsGraphEngine
import gr.myrights.rules.ReviewPolicy
import java.time.Instant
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

    @Test fun geoBlockingGuidesSeparateAnEnquiryBeforePurchaseFromAnExistingContract() {
        val sources = catalog.sources.associateBy { it.id }
        for (issue in listOf("redirect", "payment", "pickup")) {
            val p = catalog.procedures.single { it.id == "proc_geo_$issue" }
            val links = requireNotNull(p.walkthrough).items.mapNotNull { it.linkId }
            val contact = links.indexOf("src_ecc_question")
            assertTrue(issue, contact >= 0)
            assertTrue(issue, links.indexOf("src_ecc_authorisation") > contact)
            assertTrue(issue, links.indexOf("src_ecc_filing") > links.indexOf("src_ecc_authorisation"))
            assertTrue(issue, "src_market_report_options" in links)
            assertEquals(issue, issue == "payment", "src_geo_payments" in links)
            assertEquals("https://webforms.eccnet.eu/el/greece/contact", sources.getValue(links[contact]).url)
            assertEquals("https://webforms.eccnet.eu/el/greece/complaint", sources.getValue("src_ecc_filing").url)
        }
    }

    @Test fun changingThePrivacyIssueDropsOnlyAnswersThatNoLongerApply() {
        val form = Intake()
        form.choose(sectors.single { it.key == "privacy" })
        fun routes() = engine.route(form.facts()).eligible.map { it.procedure.id }.toSet()
        assertTrue(routes().isEmpty())
        form.answer("privacy_issue", "rights")
        form.answer("prior_company_contact", "true")
        assertTrue(form.isRelevant("privacy_unresolved"))
        assertEquals(setOf("proc_gdpr_dsr_controller"), routes())
        for (answer in listOf("false", "", "true")) {
            form.answer("privacy_unresolved", answer)
            assertEquals(answer == "true", "proc_dpa_complaint" in routes())
        }
        form.answer("prior_company_contact", "false")
        assertFalse("privacy_unresolved" in form.answers)
        form.answer("privacy_issue", "systems")
        assertFalse("prior_company_contact" in form.answers)
        assertTrue(form.isRelevant("privacy_system"))
        assertTrue(routes().isEmpty())
        for (system in listOf("vis", "sis", "ekana", "eurodac")) {
            form.answer("privacy_system", system)
            assertEquals(setOf("proc_dpa_$system"), routes())
        }
        for (channel in listOf("calls", "messages", "processing")) {
            form.answer("privacy_issue", channel)
            assertFalse("privacy_system" in form.answers)
            assertEquals(setOf("proc_dpa_$channel"), routes())
        }
        form.answer("privacy_issue", "rights")
        assertFalse(form.isRelevant("privacy_unresolved"))
        assertEquals(setOf("proc_gdpr_dsr_controller"), routes())
        form.answer("privacy_issue", null)
        assertTrue(routes().isEmpty())
    }

    @Test fun reportingContentOrAppealingNeverSelectsTheRegulatorForm() {
        val form = Intake()
        form.choose(sectors.single { it.key == "digital_services" })
        fun routes() = engine.route(form.facts()).eligible.map { it.procedure }
        fun filing() = routes().single().id
        for (action in listOf("report", "appeal")) {
            form.answer("digital_issue", "complaint")
            assertTrue(form.isRelevant("digital_in_greece"))
            assertTrue(routes().isEmpty())
            form.answer("digital_in_greece", "")
            assertTrue(routes().isEmpty())
            form.answer("digital_in_greece", "false")
            assertEquals("proc_dsa_coordinator", filing())
            assertFalse(routes().single().hasAuthorityDestination)
            form.answer("digital_in_greece", "true")
            assertEquals("proc_dsa_platform", filing())
            assertTrue(routes().single().hasAuthorityDestination)
            assertEquals(5000, ReviewPolicy.formSummaryLimit(catalog, routes().single(), Instant.parse(catalog.createdAt)))
            form.answer("digital_issue", action)
            assertFalse("digital_in_greece" in form.answers)
            assertFalse(routes().single().hasAuthorityDestination)
            assertEquals(if (action == "report") "proc_dsa_notice" else "proc_dsa_platform_review", filing())
        }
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

    @Test fun summaryLimitsFollowOnlyCurrentGuidanceAndTheExactForm() {
        val now = Instant.parse(catalog.createdAt).plusSeconds(120)
        for ((topic, limit) in mapOf("telecom" to 1500, "courier" to 1000)) {
            val p = catalog.procedures.single { it.id == "proc_eett_${topic}_escalation" }
            assertEquals(limit, ReviewPolicy.formSummaryLimit(catalog, p, now))
            assertNull(ReviewPolicy.formSummaryLimit(catalog, p, Instant.parse(catalog.expiresAt)))
            for (changed in listOf(
                p.copy(channel = p.channel.copy(officialUrl = p.channel.officialUrl + "other")),
                p.copy(channel = p.channel.copy(channelType = "email_handoff")),
                p.copy(channel = p.channel.copy(summaryLimit = 0)),
                p.copy(channel = p.channel.copy(summaryLimit = 100_001)),
                p.copy(walkthrough = null)
            )) {
                val different = catalog.copy(procedures = listOf(changed))
                assertFalse(different.hasValidFormLimit(changed))
                assertNull(ReviewPolicy.formSummaryLimit(different, changed, now))
            }
        }
        assertNull(ReviewPolicy.formSummaryLimit(catalog, catalog.procedures.first { it.channel.channelType == "email_handoff" }, now))
    }

    @Test fun crossBorderMediationRequiresTheRightEvidenceAndAnExactForm() {
        val route = catalog.procedures.single { it.id == "proc_ecc_greece_cross_border" }
        val state = answerVisibleQuestions(route, sectors.single { it.key == "consumer" })
        val facts = state.facts()
        assertTrue(engine.route(facts).eligible.any { it.procedure == route })
        for (field in route.predicates.filter { it.critical }.map { it.factKey }) {
            assertFalse(field, engine.route(facts - field).eligible.any { it.procedure == route })
        }
        val authority = catalog.authorities.single { it.id == route.authorityId }
        val form = requireNotNull(route.channel.officialUrl)
        assertTrue(catalog.hasValidWebDestination(route))
        assertTrue(authority.acceptsWebUrl(form))
        assertFalse(authority.acceptsWebUrl("$form/other"))
        assertFalse(catalog.hasValidWebDestination(route.copy(walkthrough = null)))
        val walk = requireNotNull(route.walkthrough)
        assertFalse(catalog.hasValidWebDestination(route.copy(
            walkthrough = walk.copy(items = walk.items.dropLast(1))
        )))
        assertTrue(route.evidenceChecklistEn.any { "authorisation" in it })
    }

    @Test fun followUpNeedsAllRelevantAnswersAndForgetsThoseHiddenByACorrection() {
        for ((topic, fields) in mapOf(
            "energy" to listOf("prior_company_contact", "energy_on_portal"),
            "telecom" to listOf("prior_company_contact", "eett_unresolved", "telecom_reference"),
            "courier" to listOf("prior_company_contact", "eett_unresolved", "postal_in_time", "postal_committee")
        )) {
            val target = if (topic == "energy") "proc_raaey_energy_complaint" else "proc_eett_${topic}_escalation"
            val baseline = mapOf("sector" to topic, "event_date" to "2026-03-01")
            fun suggests(facts: Map<String, String>) = engine.route(facts)
                .eligible.any { it.procedure.id == target }

            // Even restored case data with an inconsistent combination of facts must be safe.
            fun visit(i: Int, facts: Map<String, String>) {
                if (i == fields.size) {
                    assertEquals(facts.toString(), fields.all { facts[it] == "true" }, suggests(facts))
                    return
                }
                visit(i + 1, facts)
                for (value in listOf("false", "true")) visit(i + 1, facts + (fields[i] to value))
            }
            visit(0, baseline)

            for ((i, field) in fields.withIndex()) {
                for (answer in listOf(null, "", "false")) {
                    val state = Intake()
                    state.choose(sectors.single { it.key == topic })
                    assertTrue(fields.drop(1).none(state::isRelevant))
                    fields.forEach { key ->
                        assertTrue(key, state.isRelevant(key))
                        state.answer(key, "true")
                    }
                    assertTrue(topic, suggests(state.facts()))
                    state.answer(field, answer)
                    assertFalse(topic, suggests(state.facts()))
                    for (hidden in fields.drop(i + 1)) {
                        assertFalse(hidden, state.isRelevant(hidden))
                        assertFalse(hidden, hidden in state.answers)
                    }
                    state.answer(field, "true")
                    assertEquals(topic, i == fields.lastIndex, suggests(state.facts()))
                }
            }
        }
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

        val escalated = engine.route(mapOf(
            "sector" to "telecom", "prior_company_contact" to "true",
            "eett_unresolved" to "true", "telecom_reference" to "true"
        ))
        assertTrue(escalated.earlierContactIds.isNotEmpty())
        assertFalse(state.prefer(escalated.earlierContactIds.first(), escalated))
    }
}
