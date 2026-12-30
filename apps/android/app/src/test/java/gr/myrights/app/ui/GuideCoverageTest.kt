package gr.myrights.app.ui

import gr.myrights.app.data.CatalogVerifier
import gr.myrights.domain.CatalogPackage
import gr.myrights.domain.ProcedureRecord
import gr.myrights.domain.TriState
import gr.myrights.domain.validExplanations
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
        assertTrue(form.isRelevant("privacy_reply"))
        assertEquals(setOf("proc_gdpr_dsr_controller"), routes())
        for (answer in listOf("waiting", "satisfied", "", "late", "incomplete")) {
            form.answer("privacy_reply", answer)
            assertEquals(answer in setOf("late", "incomplete"), "proc_dpa_complaint" in routes())
        }
        form.answer("prior_company_contact", "false")
        assertFalse("privacy_reply" in form.answers)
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
        assertFalse(form.isRelevant("privacy_reply"))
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

    @Test fun everyVisiblePathGivesAnActionAReasonOrAQuestionYouCanAnswer() {
        val fixedNow = Instant.parse(catalog.createdAt).plusSeconds(120)
        val seen = linkedSetOf<String>()
        val reached = mutableSetOf<String>()
        var leaves = 0
        for (topic in sectors) {
            val state = Intake()
            val fields = relevantQuestions(topic.key, catalog, engine)
            state.choose(topic, fields.isEmpty())
            fun visit(i: Int) {
                if (i < fields.size) {
                    val field = fields[i]
                    if (!state.isRelevant(field.key)) {
                        visit(i + 1)
                        return
                    }
                    val answers = when (field.key) {
                        "event_date" -> listOf("21/03/2026")
                        "region" -> listOf("Δοκιμή")
                        else -> field.options.map { it.id }.ifEmpty { listOf("true", "false") }
                    }
                    // Blank is the visible "not sure" answer, also equivalent to skipping.
                    for (answer in answers + "") {
                        state.answer(field.key, answer)
                        visit(i + 1)
                    }
                    state.answer(field.key, null)
                    return
                }
                leaves++
                val facts = state.facts()
                val result = engine.route(facts)
                val suggested = result.eligible.map { it.procedure.id } - result.earlierContactIds
                reached += suggested
                val reasons = result.notes
                val missing = result.openQuestions(state)
                if (suggested.isEmpty() && result.explanations.isEmpty() &&
                    missing.none { it.key in result.missingCriticalFacts }) fail("Dead end: $facts")
                if (result.abstained != suggested.isEmpty()) fail("Earlier step repeated: $facts")
                if (missing.any { q -> q.key in facts || fields.none { it.key == q.key } }) {
                    fail("Question cannot be answered: $facts")
                }
                for (condition in reasons) {
                    val p = condition.procedure
                    val note = condition.note
                    val id = "${p.id}/${note.factKey}/${note.answer}"
                    if ((condition in result.explanations && p.id in suggested) ||
                        note.given.any { facts[it.key] != it.value } || facts[note.factKey] != note.answer ||
                        note.requires.any { key -> key !in facts } || !state.isRelevant(note.factKey)) {
                        fail("Wrong explanation $id for $facts")
                    }
                    if (seen.add(id)) {
                        assertTrue(id, condition.currentIn(catalog, fixedNow))
                        assertFalse(id, condition.currentIn(catalog, Instant.parse(catalog.expiresAt)))
                        val without = engine.route(facts - note.factKey)
                        assertTrue(id, condition !in without.notes)
                        if (condition in result.advice) {
                            assertTrue(id, note.factKey in without.optionalQuestions)
                            assertEquals(id, result.eligible, without.eligible)
                            assertEquals(id, result.earlierContactIds, without.earlierContactIds)
                            assertEquals(id, result.missingCriticalFacts, without.missingCriticalFacts)
                        }
                        for (key in note.requires + note.given.keys + "sector") {
                            assertTrue(id, condition !in engine.route(facts - key).notes)
                        }
                    }
                }
            }
            visit(0)
        }
        val expected = catalog.procedures.flatMap { p ->
            (p.explanations + p.advice).map { "${p.id}/${it.factKey}/${it.answer}" }
        }
        assertTrue(expected.isNotEmpty())
        assertEquals(expected.sorted(), seen.sorted())
        assertEquals(catalog.procedures.map { it.id }.toSet() - "proc_emergency_112", reached)
        println("Checked $leaves terminal answer combinations and ${seen.size} distinct explanations")
    }

    @Test fun packageChangeUsesTheNoticeDateBeforeCheckingThePrice() {
        val form = Intake().apply {
            choose(sectors.single { it.key == "tour" })
            answer("tour_issue", "change")
            answer("tour_kind", "price")
            answer("tour_notice", "ahead")
            answer("tour_clause", "yes")
            answer("tour_percent", "low")
        }
        fun result() = engine.route(form.facts())
        fun advice() = result().advice.associate { it.note.factKey to it.note.answer }
        val original = form.facts()
        assertEquals("low", advice()["tour_percent"])
        for (replacement in listOf(
            "tour_issue" to "organiser", "tour_kind" to "minor", "tour_notice" to "late",
            "tour_notice" to "unrecognised", "tour_clause" to "no", "tour_clause" to "unsure"
        )) {
            val forged = engine.route(original + replacement)
            assertFalse(forged.advice.any { it.note.factKey == "tour_percent" })
        }
        form.answer("tour_percent", "high")
        assertEquals("high", advice()["tour_percent"])
        form.answer("tour_notice", "late")
        assertTrue(listOf("tour_clause", "tour_percent").none { it in form.answers || it in advice() })
        assertEquals(mapOf("tour_kind" to "price", "tour_notice" to "late"), advice())
        assertTrue(result().optionalQuestions.isEmpty())
        form.answer("tour_notice", "ahead")
        assertEquals(listOf("tour_clause"), result().optionalQuestions)
        form.answer("tour_clause", "yes")
        assertEquals(listOf("tour_percent"), result().optionalQuestions)
        form.answer("tour_kind", "drop")
        assertEquals(mapOf("tour_kind" to "drop"), advice())
        assertFalse("tour_notice" in form.answers || "tour_clause" in form.answers)
    }

    @Test fun packageCancellationTracksTripLengthAndKeepsTheVoucherAnswer() {
        val form = Intake().apply {
            choose(sectors.single { it.key == "tour" })
            answer("tour_issue", "organiser")
            answer("tour_reason", "few")
            answer("tour_span", "long")
            answer("tour_long_notice", "late")
            answer("tour_voucher", "voucher")
        }
        fun result() = engine.route(form.facts())
        fun advice() = result().advice.associate { it.note.factKey to it.note.answer }
        assertEquals("late", advice()["tour_long_notice"])
        for (span in listOf("week", "short", "long")) {
            form.answer("tour_span", span)
            val notice = "tour_" + span + "_notice"
            assertEquals(listOf(notice), result().optionalQuestions)
            assertTrue(form.answers.keys.none { it.endsWith("_notice") })
            assertEquals("voucher", advice()["tour_voucher"])
            form.answer(notice, "timely")
            assertEquals("timely", advice()[notice])
            assertTrue(result().optionalQuestions.isEmpty())
        }
        form.answer("tour_reason", "risk")
        assertEquals(mapOf("tour_reason" to "risk", "tour_voucher" to "voucher"), advice())
        assertFalse("tour_span" in form.answers || "tour_long_notice" in form.answers)
    }

    @Test fun changingTheBoardingPointKeepsOnlyTheApplicableCoachRights() {
        val form = Intake().apply {
            choose(sectors.single { it.key == "bus" })
            answer("bus_issue", "delay")
            answer("bus_line", "long")
            answer("bus_ticket", "fixed")
            answer("bus_point", "terminal")
            answer("bus_wait", "over")
            answer("bus_length", "over")
            answer("bus_offer", "none")
        }
        fun result() = engine.route(form.facts())
        fun advice() = result().advice.associate { it.note.factKey to it.note.answer }
        val original = form.facts()
        assertEquals("none", advice()["bus_offer"])
        for (replacement in listOf(
            "bus_issue" to "bags", "bus_line" to "short", "bus_ticket" to "open",
            "bus_point" to "stop", "bus_wait" to "mid", "bus_wait" to "unrecognised"
        )) {
            val forged = engine.route(original + replacement)
            assertFalse(forged.advice.any { it.note.factKey == "bus_offer" })
        }
        form.answer("bus_wait", "mid")
        assertFalse("bus_offer" in form.answers)
        assertEquals("over", advice()["bus_length"])
        form.answer("bus_wait", "over")
        assertEquals(listOf("bus_offer"), result().optionalQuestions)
        form.answer("bus_offer", "none")
        form.answer("bus_point", "stop")
        assertEquals("stop", advice()["bus_point"])
        assertEquals("over", advice()["bus_wait"])
        assertTrue(listOf("bus_length", "bus_offer").none { it in form.answers || it in advice() })
        assertTrue(result().optionalQuestions.isEmpty())
        form.answer("bus_ticket", "open")
        assertEquals(mapOf("bus_line" to "long", "bus_ticket" to "open"), advice())
        assertFalse("bus_point" in form.answers || "bus_wait" in form.answers)
        form.answer("bus_line", "short")
        assertFalse("bus_ticket" in form.answers)
        assertEquals(mapOf("bus_line" to "short"), advice())
        form.answer("bus_issue", "change")
        form.answer("bus_reserved", "seat")
        form.answer("bus_change", "early")
        assertEquals("early", advice()["bus_change"])
        form.answer("bus_reserved", "other")
        assertFalse("bus_change" in form.answers)
        assertEquals(mapOf("bus_reserved" to "other"), advice())
        form.answer("bus_issue", "full")
        form.answer("bus_line", "long")
        form.answer("bus_ticket", "fixed")
        assertEquals(listOf("bus_offer"), result().optionalQuestions)
        form.answer("bus_offer", "none")
        assertEquals("none", advice()["bus_offer"])
        form.answer("bus_issue", "delay")
        assertFalse("bus_offer" in form.answers)
    }

    @Test fun railCorrectionsRemoveEveryDescendantOfAnObsoleteAnswer() {
        val form = Intake().apply {
            choose(sectors.single { it.key == "rail" })
            answer("rail_issue", "delay")
            answer("rail_progress", "travel")
            answer("rail_late", "two")
            answer("rail_cause", "technical")
            answer("rail_still", "over")
        }
        fun result() = engine.route(form.facts())
        fun advice() = result().advice.associate { it.note.factKey to it.note.answer }
        val original = form.facts()
        assertEquals("over", advice()["rail_still"])
        for (replacement in listOf(
            "rail_late" to "one", "rail_cause" to "strike", "rail_progress" to "waiting", "rail_issue" to "pass"
        )) {
            val forged = original + replacement
            assertFalse(engine.route(forged).advice.any { it.note.factKey == "rail_still" })
        }
        form.answer("rail_late", "one")
        assertFalse("rail_still" in form.answers)
        assertEquals("technical", advice()["rail_cause"])
        form.answer("rail_late", "two")
        assertEquals(listOf("rail_still"), result().optionalQuestions)
        form.answer("rail_still", "more")
        form.answer("rail_progress", "waiting")
        assertEquals(mapOf("rail_progress" to "waiting"), advice())
        assertEquals(listOf("rail_wait"), result().optionalQuestions)
        assertTrue(listOf("rail_late", "rail_cause", "rail_still").none { it in form.answers })
        form.answer("rail_wait", "after")
        form.answer("rail_progress", "refund")
        assertEquals(mapOf("rail_progress" to "refund"), advice())
        assertFalse("rail_wait" in form.answers)
        form.answer("rail_issue", "change")
        form.answer("rail_change", "ordinary")
        form.answer("rail_return", "exact")
        assertEquals("exact", advice()["rail_return"])
        form.answer("rail_change", "discount")
        assertEquals(mapOf("rail_change" to "discount"), advice())
        assertFalse("rail_return" in form.answers)
        form.answer("rail_issue", "pass")
        form.answer("rail_pass", "regular")
        form.answer("rail_list", "included")
        form.answer("rail_pass", "short")
        assertEquals(mapOf("rail_pass" to "short"), advice())
        assertFalse("rail_list" in form.answers)
        form.answer("rail_issue", "complaint")
        assertEquals(listOf("rail_reply"), result().optionalQuestions)
        assertTrue(advice().isEmpty())
    }

    @Test fun railwayOutcomesDistinguishPaymentAccessAndEscalation() {
        val links = mapOf(
            "delay" to "src_rail_payment", "connection" to "src_rail_payment",
            "change" to "src_rail_changes", "pass" to "src_rail_pass",
            "access" to "src_rail_assistance", "station" to "src_rail_station",
            "urban" to "src_rail_stasy", "complaint" to "src_railgr"
        )
        for ((key, expected) in links) {
            val p = requireNotNull(catalog.procedureById("proc_rail_$key"))
            assertEquals(key, expected, p.readingSourceId)
            val steps = requireNotNull(p.walkthrough).items
            assertTrue(key, steps.any { it.linkId == expected })
            assertTrue(key, p.deadlineRule?.isVerified != true)
            if (key == "change") continue
            assertTrue(key, steps.any { it.linkId == "src_railgr" })
        }
        val complaint = requireNotNull(catalog.procedureById("proc_rail_complaint"))
        val reasons = complaint.advice.associate { it.answer to it.reasonEl }
        assertTrue(reasons.getValue("expired").contains("περιστατικό"))
        assertTrue(reasons.getValue("silent").contains("υποβολή"))
        assertTrue(reasons.getValue("late").contains("απόρριψη"))
        val delay = requireNotNull(catalog.procedureById("proc_rail_delay"))
        val articlePages = requireNotNull(delay.walkthrough).items.mapNotNull { it.linkArticle }
        assertEquals(listOf("18", "20", "19"), articlePages)
    }

    @Test fun changingTheCrossingDropsAmountsThatNoLongerApply() {
        val form = Intake().apply {
            choose(sectors.single { it.key == "ferry" })
            answer("ferry_service", "line")
            answer("ferry_route", "gr")
            answer("ferry_issue", "arrival")
            answer("sailing_length", "short")
            answer("ferry_late_short", "double")
            answer("ferry_late_reason", "weather")
        }
        fun route() = engine.route(form.facts())
        fun answers() = route().advice.associate { it.note.factKey to it.note.answer }
        assertEquals("double", answers()["ferry_late_short"])
        form.answer("sailing_length", "long")
        assertFalse("ferry_late_short" in form.answers)
        assertEquals("weather", answers()["ferry_late_reason"])
        assertEquals(listOf("ferry_late_long"), route().optionalQuestions)
        form.answer("ferry_late_long", "under")
        assertEquals("under", answers()["ferry_late_long"])
        form.answer("ferry_issue", "change")
        assertTrue(form.answers.keys.none { it.startsWith("ferry_late_") || it == "sailing_length" })
        form.answer("ferry_change", "return")
        form.answer("ferry_return", "full")
        assertEquals("full", answers()["ferry_return"])
        form.answer("ferry_change", "changed")
        assertEquals(mapOf("ferry_change" to "changed"), answers())
        assertFalse("ferry_return" in form.facts())
        form.answer("ferry_route", "cross")
        assertTrue(route().abstained)
        assertEquals("cross", route().explanations.single().note.answer)
        assertTrue(answers().isEmpty())
        form.answer("ferry_route", "gr")
        assertEquals(listOf("ferry_change"), route().optionalQuestions)
        form.answer("ferry_service", "cruise")
        assertEquals(setOf("sector", "ferry_service"), form.facts().keys)
        assertEquals("cruise", route().explanations.single().note.answer)
        form.answer("ferry_service", "")
        assertTrue(route().notes.isEmpty())
        assertTrue("ferry_service" in route().missingCriticalFacts)
    }

    @Test fun flightQuestionsDiscardOldAnswersAndNeverTreatSilenceAsRefusal() {
        val state = Intake().apply {
            choose(sectors.single { it.key == "flight" })
            answer("flight_route", "gr")
            answer("flight_issue", "cancel")
            answer("cancel_notice", "week")
            answer("replacement_week", "true")
            answer("prior_company_contact", "true")
            answer("flight_reply", "waiting")
        }
        fun route() = engine.route(state.facts())
        assertEquals(listOf("cancel_notice", "replacement_week"), route().advice.map { it.note.factKey })
        assertEquals("waiting", route().explanations.single().note.answer)
        assertTrue(route().abstained)
        state.answer("cancel_notice", "late")
        assertFalse("replacement_week" in state.facts())
        assertEquals(listOf("replacement_late"), route().optionalQuestions)
        state.answer("replacement_late", "false")
        val facts = state.facts()
        val p = route().advice.first().procedure
        val child = p.advice.single { it.factKey == "replacement_late" && it.answer == "false" }
        for (invalid in listOf(
            child.copy(given = emptyMap()),
            child.copy(given = mapOf("cancel_notice" to "late")),
            child.copy(given = mapOf("flight_issue" to "other")),
            child.copy(factKey = "event_date"), child.copy(factKey = "prior_company_contact", requires = listOf("sector")),
            child.copy(sourceIds = listOf("not_in_guide"))
        )) assertFalse(p.copy(advice = p.advice - child + invalid).validExplanations())
        assertFalse(p.copy(advice = p.advice.reversed()).validExplanations())
        assertTrue(engine.route(facts + ("is_emergency" to "true")).notes.isEmpty())
        assertTrue(engine.route(facts + ("flight_issue" to "delay")).advice.isEmpty())
        state.answer("flight_issue", "delay")
        assertFalse("cancel_notice" in state.answers || "replacement_late" in state.answers)
        assertEquals(listOf("arrival_delay"), route().optionalQuestions)
        state.answer("flight_reply", "dispute")
        assertEquals("proc_hcaa_eu261_escalation", route().eligible.single().procedure.id)
        state.answer("flight_route", "eu")
        assertFalse("flight_reply" in state.facts())
        assertEquals("eu", route().explanations.single().note.answer)
        state.answer("flight_route", "outside")
        assertEquals(setOf("sector", "flight_route"), state.facts().keys)
        assertTrue(route().advice.isEmpty())
        assertEquals("outside", route().explanations.single().note.answer)
    }

    @Test fun aReasonNeedsTheStatedAnswerAndExactlyTheSameCurrentEvidence() {
        val p = catalog.procedures.single { it.id == "proc_eett_courier_escalation" }
        val state = answerVisibleQuestions(p, sectors.single { it.key == "courier" })
        state.answer("postal_in_time", "false")
        val facts = state.facts()
        val outcome = engine.route(facts)
        val reason = outcome.explanations.single()
        assertTrue(outcome.abstained)
        assertTrue(outcome.openQuestions(state).isEmpty())
        assertEquals("postal_in_time", reason.note.factKey)
        val now = Instant.parse(catalog.createdAt).plusSeconds(100)
        val note = reason.note
        val source = catalog.sources.single { it.id == note.sourceIds.first() }
        val stale = catalog.copy(sources = catalog.sources - source + source.copy(nextReview = "2021-01-01"))
        assertFalse(reason.currentIn(stale, now))
        assertFalse(reason.currentIn(catalog.copy(sources = catalog.sources - source), now))
        assertFalse(reason.currentIn(catalog.copy(sources = catalog.sources + source), now))
        assertFalse(reason.copy(note = note.copy(answer = "true")).currentIn(catalog, now))
        for (invalid in listOf(
            note.copy(answer = "true"), note.copy(answer = ""), note.copy(factKey = "sector"),
            note.copy(requires = listOf("other")), note.copy(requires = listOf(note.factKey)),
            note.copy(sourceIds = emptyList()), note.copy(sourceIds = listOf("src_dpa_gr")),
            note.copy(reasonEl = note.nextEl), note.copy(nextEn = "https://example.invalid/"),
            note.copy(reasonEn = "No\nreason")
        )) {
            assertFalse(p.copy(explanations = listOf(invalid)).validExplanations())
        }
        assertFalse(p.copy(explanations = listOf(note, note)).validExplanations())
        val blank = engine.route(facts + ("postal_in_time" to "  "))
        assertTrue(blank.explanations.isEmpty())
        assertEquals(listOf("postal_in_time"), blank.openQuestions(state).map { it.key })
        assertTrue(engine.route(facts + ("is_emergency" to "true")).explanations.isEmpty())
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
