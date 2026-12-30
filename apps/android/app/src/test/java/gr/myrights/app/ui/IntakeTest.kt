package gr.myrights.app.ui

import gr.myrights.app.data.CatalogVerifier
import gr.myrights.domain.*
import gr.myrights.retrieval.LocalBm25Retriever
import gr.myrights.retrieval.EmergencyDetector
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import gr.myrights.rules.RightsGraphEngine
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import kotlinx.serialization.json.*

class IntakeTest {
    private val catalog = CatalogVerifier.json.decodeFromString<CatalogPackage>(File("src/main/assets/catalog.json").readText())
    private val engine = RightsGraphEngine(catalog)

    @Test fun noInferredFactsOrCrossCategoryAnswers() {
        val state = Intake()
        state.choose(sectors.first { it.key == "consumer" })
        assertEquals(mapOf("sector" to "consumer"), state.facts())
        assertTrue(engine.route(state.facts()).abstained)
        state.answer("counterparty_type", "private_business")
        assertTrue(engine.route(state.facts()).abstained)
        state.answer("personal_purchase", "true")
        state.answer("prior_company_contact", "false")
        assertFalse(engine.route(state.facts()).abstained)
        state.answer("counterparty_type", null)
        assertTrue(engine.route(state.facts()).abstained)
        state.answer("pending_in_court", "false")
        state.choose(sectors.first { it.key == "labour" })
        assertEquals(mapOf("sector" to "labour"), state.facts())
    }

    @Test fun changedSellerScopeCannotReuseHiddenAnswers() {
        val state = Intake()
        state.choose(sectors.first { it.key == "consumer" })
        fun routeIds() = engine.route(state.facts()).eligible.map { it.procedure.id }
        state.answer("counterparty_type", "private_business")
        state.answer("personal_purchase", "true")
        state.answer("prior_company_contact", "true")
        state.answer("unresolved", "true")
        state.answer("seller_location", "norway")
        state.answer("resident_gr", "true")
        state.answer("purchase_proof", "true")
        state.answer("pending_in_court", "false")
        assertEquals(listOf("proc_ecc_greece_cross_border"), routeIds())
        state.answer("seller_location", "gr")
        assertFalse("resident_gr" in state.facts())
        assertFalse("pending_in_court" in state.facts())
        assertTrue(routeIds().isEmpty())
        state.answer("lawful_receipt", "true")
        state.answer("court_filed", "false")
        assertTrue(routeIds().isEmpty())
        assertTrue("consumer_year_passed" in engine.route(state.facts()).missingCriticalFacts)
        state.answer("consumer_year_passed", "false")
        assertEquals(listOf("proc_synigoros_katanaloti_adr"), routeIds())
        state.answer("counterparty_type", "public_authority")
        assertEquals(setOf("sector", "counterparty_type"), state.facts().keys)
        assertTrue(routeIds().isEmpty())
    }

    @Test fun pastBankProceedingsInvalidateEligibilityAnswers() {
        val state = Intake()
        state.choose(sectors.first { it.key == "banking" })
        state.answer("bank_request", "complaint")
        state.answer("prior_company_contact", "true")
        state.answer("finance_unresolved", "true")
        state.answer("financial_proceedings", "false")
        state.answer("bank_applicant", "true")
        state.answer("bank_in_time", "true")
        state.answer("participating_provider", "true")
        state.answer("bank_dispute", "other")
        assertEquals("proc_hobis_mediation", engine.route(state.facts()).eligible.single().procedure.id)
        state.answer("financial_proceedings", "true")
        assertTrue(engine.route(state.facts()).abstained)
        assertFalse("participating_provider" in state.facts())
        state.answer("financial_proceedings", "false")
        assertTrue(engine.route(state.facts()).abstained)
    }

    @Test fun aStatementRequestCannotInheritMediationAnswersOrRepeatRequestsByDefault() {
        val state = Intake()
        state.choose(sectors.first { it.key == "banking" })
        fun route() = engine.route(state.facts()).eligible.singleOrNull()?.procedure?.id
        state.answer("bank_request", "complaint")
        state.answer("prior_company_contact", "false")
        assertFalse(state.isRelevant("financial_proceedings"))
        assertEquals("proc_bank_complaint_step1", route())
        state.answer("bank_request", "statement")
        assertEquals(setOf("bank_request", "sector"), state.facts().keys)
        state.answer("borrower_role", "true")
        assertNull(route())
        state.answer("statement_provided", "true")
        assertEquals("proc_servicer_records", route())
        state.answer("statement_provided", "false")
        assertEquals("proc_servicer_breakdown", route())
        state.answer("borrower_role", "false")
        assertFalse("statement_provided" in state.answers)
        assertNull(route())
        state.answer("bank_request", "complaint")
        assertFalse("borrower_role" in state.answers)
        assertNull(route())
    }

    @Test fun insurerComplaintReviewAndMediationEachRequireTheirOwnAnswers() {
        val state = Intake()
        state.choose(sectors.first { it.key == "insurance" })
        fun route() = engine.route(state.facts()).eligible.singleOrNull()?.procedure?.id
        state.answer("insurance_role", "true")
        state.answer("prior_company_contact", "false")
        assertEquals("proc_insurer_first", route())
        state.answer("prior_company_contact", "true")
        state.answer("finance_unresolved", "true")
        assertNull(route())
        state.answer("insurance_goal", "mediation")
        val specific = listOf("insurance_private", "insurer_in_gr", "insurance_receipt", "insurance_in_time", "court_filed")
        for (k in specific) state.answer(k, (k != "court_filed").toString())
        assertEquals("proc_insurance_dispute", route())
        state.answer("insurance_goal", "review")
        assertTrue(specific.none { it in state.answers || state.isRelevant(it) })
        assertNull(route())
        state.answer("insurance_reply", "reasoned")
        assertNull(route())
        state.answer("insurance_reply", "unexplained")
        assertEquals("proc_insurer_supervision", route())
        state.answer("finance_unresolved", "false")
        assertTrue(listOf("insurance_goal", "insurance_reply").none { it in state.answers })
        assertNull(route())
        state.answer("insurance_role", "")
        assertEquals(setOf("sector"), state.facts().keys)
        assertNull(route())
    }

    @Test fun dateMustExistAndUseTheDisplayedFormat() {
        assertTrue(validDate("2024-02-29"))
        listOf("", "2026-02-29", "2026-01-00", "0000-01-01", "11/01/2026", "2026-12-01T10").forEach {
            assertFalse(validDate(it))
        }
    }

    @Test fun dayFirstAndIsoInputYieldTheSameConfirmedFact() {
        val state = Intake()
        state.choose(sectors.first { it.key == "tax" })
        for (input in listOf("7/3/2026", "07/03/2026", "2026-03-07")) {
            state.answer("event_date", input)
            assertEquals("2026-03-07", state.facts()["event_date"])
        }
        for (input in listOf("31/04/2026", "1/1/0000", "1/2/26", "02/29/2024", "29/2/2026")) {
            state.answer("event_date", input)
            assertFalse(input, "event_date" in state.facts())
        }
        assertEquals("2024-02-29", canonicalDate("29/2/2024"))
        for (greek in listOf(true, false)) {
            assertEquals("2026-03-07", canonicalDate(displayDate("2026-03-07", greek)))
        }
    }

    @Test fun languageChangesTranslateGeneratedLabelsOnly() {
        val entry = TimelineEntry("local", "2026-03-07", "Ανοίξατε τον φάκελο", "proc_sample", "case_created")
        assertEquals("Αποθηκεύσατε την υπόθεση" to "", entry.displayEntry(true))
        assertEquals("Case saved" to "", entry.displayEntry(false))
        val manual = entry.copy(title = "Αγαπημένο έγγραφο", note = "My text", provenance = "manual_event")
        for (greek in listOf(true, false)) assertEquals(manual.title to manual.note, manual.displayEntry(greek))
        val evidence = entry.copy(note = "scan.pdf", provenance = "evidence_added")
        assertEquals("Προσθέσατε αρχείο" to "scan.pdf", evidence.displayEntry(true))
        assertEquals("File added" to "scan.pdf", evidence.displayEntry(false))
    }

    @Test fun everyDateQuestionNamesTheEventInBothEntryPaths() {
        val generic = questions.single { it.key == "event_date" }
        val topics = sectors.mapNotNull { sector ->
            val field = relevantQuestions(sector.key, catalog, engine).singleOrNull { it.key == generic.key }
                ?: return@mapNotNull null
            assertEquals(field, generic.forTopic(sector.key))
            assertNotEquals(sector.key, generic.el, field.el)
            assertNotEquals(sector.key, generic.en, field.en)
            sector.key to field
        }.toMap()
        assertTrue(topics.getValue("courier").el.contains("για αποστολή"))
        assertTrue(topics.getValue("flight").en.contains("scheduled"))
        assertTrue(topics.getValue("consumer").el.contains("σύμβαση"))
        assertTrue(topics.getValue("tax").el.contains("παράλειψη"))
        assertTrue(topics.getValue("social_security").el.contains("κοινοποιήθηκε"))
    }

    @Test fun guidanceFromAnAuthorityDoesNotMakeItTheRecipient() {
        val first = requireNotNull(catalog.procedureById("proc_courier_company_step1"))
        val later = requireNotNull(catalog.procedureById("proc_eett_courier_escalation"))
        assertEquals(first.authorityId, later.authorityId)
        assertFalse(first.hasAuthorityDestination)
        assertTrue(later.hasAuthorityDestination)
        assertTrue(requireNotNull(catalog.procedureById("proc_hcaa_eu261_escalation")).hasAuthorityDestination)
        catalog.procedures.forEach { p ->
            if (p.channel.channelType == "information_only" ||
                (p.channel.channelType == "email_handoff" && p.channel.officialEmail.isNullOrBlank())) {
                assertFalse(p.id, p.hasAuthorityDestination)
            }
        }
        assertFalse(later.copy(channel = later.channel.copy(officialUrl = "")).hasAuthorityDestination)
    }

    @Test fun workplaceChecksAndDisputesRequireDifferentAnswersAndDestinations() {
        val state = Intake().apply { choose(sectors.first { it.key == "labour" }) }
        fun route() = engine.route(state.facts())
        fun only() = route().eligible.single().procedure
        assertTrue(route().abstained)
        assertEquals(listOf("wants_anonymous"), route().openQuestions(state).map { it.key })
        state.answer("wants_anonymous", "false")
        assertTrue(route().abstained)
        assertEquals(listOf("labour_goal"), route().openQuestions(state).map { it.key })
        for ((goal, id, source) in listOf(
            Triple("dispute", "proc_hli_named_dispute", "src_hli_dispute_form"),
            Triple("inspection", "proc_hli_named_report", "src_hli_portal")
        )) {
            state.answer("labour_goal", goal)
            assertEquals(id, only().id)
            assertEquals(catalog.sourceById(source)!!.url, only().channel.officialUrl)
            assertNull(only().channel.officialEmail)
            assertFalse(only().channel.requiresTaxisnet)
            assertFalse(only().channel.allowsAnonymous)
            assertEquals(goal == "dispute", only().templateId != null)
            assertTrue(route().notes.isEmpty())
            assertEquals(listOf("labour_dismissal"), route().openQuestions(state).map { it.key })
            state.answer("labour_dismissal", "true")
            assertEquals(id, route().advice.single().procedure.id)
            assertEquals(listOf("src_labour_dismissal"), route().advice.single().note.sourceIds)
            assertNull(only().deadlineRule)
            state.answer("labour_dismissal", null)
        }
        state.answer("wants_anonymous", "true")
        assertNull(state.facts()["labour_goal"])
        assertEquals("proc_hli_anonymous_report", only().id)
        assertTrue(only().channel.allowsAnonymous)
        assertEquals("https://e-services.hli.gov.gr/portal/anonymous", only().channel.officialUrl)
        assertNull(only().templateId)
        assertNull(catalog.authorityById("hli")!!.officialEmail)
        assertEquals("proc_hli_named_dispute", route().explanations.single().procedure.id)
        state.answer("labour_dismissal", "true")
        assertEquals(only().id, route().advice.single().procedure.id)
        state.answer("wants_anonymous", "false")
        assertTrue(route().abstained)
        assertNull(state.facts()["labour_dismissal"])
        assertTrue(route().notes.isEmpty())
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
            assertEquals("courier", suggestions(query, retriever, catalog, engine).first().key)
            assertTrue(engine.route(emptyMap(), scores).abstained)
        }
    }

    @Test fun replayGoldenCasesAgainstTheShippedEngine() {
        val path = File("../../../tests/golden/golden_cases.json")
        val cases = Json.parseToJsonElement(path.readText()).jsonArray
        val retriever = LocalBm25Retriever(catalog)
        for (case in cases) {
            val row = case.jsonObject
            val id = row.getValue("id").jsonPrimitive.content
            val facts = row.getValue("confirmed_facts").jsonObject.mapValues { it.value.jsonPrimitive.content }
            val text = row.getValue("input_text").jsonPrimitive.content
            val scores = retriever.search(text)
            if (row.getValue("expected_emergency").jsonPrimitive.boolean) {
                assertTrue(id, EmergencyDetector.isEmergency(text))
            }
            val actual = engine.route(facts, scores)
            val expected = row.getValue("expected_procedure_ids").jsonArray.map { it.jsonPrimitive.content }.toSet()
            val ids = actual.eligible.map { it.procedure.id }.toSet()
            assertEquals(id, row.getValue("expected_emergency").jsonPrimitive.boolean, actual.emergencyTriggered)
            assertEquals(id, row.getValue("expected_abstain").jsonPrimitive.boolean, actual.abstained)
            assertTrue(id, ids.containsAll(expected))
            // The only additional matches in this seed are earlier contact steps.
            assertEquals(id, expected, ids - actual.earlierContactIds)
            if (actual.earlierContactIds.isNotEmpty()) {
                assertEquals(id, "true", facts["prior_company_contact"])
                if (expected.isNotEmpty()) assertTrue(id, actual.eligible.first().procedure.id in expected)
            }
            row["expected_advice"]?.let { notes ->
                assertEquals(id, notes.jsonArray.map { it.jsonPrimitive.content }.sorted(), actual.advice.map {
                    it.procedure.id + "/" + it.note.factKey + "/" + it.note.answer
                }.sorted())
            }
            row["expected_explanations"]?.let { reasons ->
                val expectedReasons = reasons.jsonArray.map { it.jsonPrimitive.content }.sorted()
                assertEquals(id, expectedReasons, actual.explanations.map {
                    it.procedure.id + "/" + it.note.factKey + "/" + it.note.answer
                }.sorted())
            }
            if (row.getValue("tags").jsonArray.contains(JsonPrimitive("exact"))) {
                assertEquals(id, expected, ids)
                val missing = row.getValue("expected_missing_facts").jsonArray.map { it.jsonPrimitive.content }.toSet()
                assertEquals(id, missing, actual.missingCriticalFacts.toSet())
                val sector = facts.getValue("sector")
                val fields = relevantQuestions(sector, catalog, engine)
                for ((key, value) in facts - "sector") {
                    val field = fields.first { it.key == key }
                    when (field.key) {
                        "event_date" -> assertEquals(id, value, canonicalDate(value))
                        "region" -> assertTrue(id, value.isNotBlank())
                        else -> assertTrue("$id: $key=$value", value in
                            field.options.map { it.id }.ifEmpty { listOf("true", "false") })
                    }
                }
            }
            for (route in actual.eligible) {
                assertTrue(id, route.citedSourceIds.isNotEmpty())
                assertTrue(id, route.citedSourceIds.all { catalog.sourceById(it) != null })
            }
        }
    }

    @Test fun changingDescriptionStartsFreshEvenForSameCategory() {
        val state = Intake()
        val sector = sectors.first { it.key == "energy" }
        state.choose(sector)
        state.answer("prior_company_contact", "true")
        state.back()
        state.choose(sector)
        assertEquals("true", state.facts()["prior_company_contact"])
        state.back()
        state.description.setTextAndPlaceCursorAtEnd("κίνδυνος")
        state.choose(sector)
        assertEquals(mapOf("sector" to "energy"), state.facts())
    }

    @Test fun greeklishSearchIncludesNewTopics() {
        val retriever = LocalBm25Retriever(catalog)
        for ((query, key) in mapOf("ploio" to "ferry", "treno" to "rail", "leoforeio" to "bus",
            "enoikio" to "lease", "nosokomeio" to "health", "eispraktiki" to "debt")) {
            assertEquals(query, key, suggestions(query, retriever, catalog, engine).firstOrNull()?.key)
        }
    }

    @Test fun aGreekAuthorityMayAlsoBePartOfACrossBorderDispute() {
        val state = Intake()
        state.choose(sectors.first { it.key == "public_admin" })
        fun routes() = engine.route(state.facts()).eligible.map { it.procedure.id }.toSet()
        state.answer("counterparty_type", "public_authority")
        state.answer("public_scope", "gr_eu")
        assertTrue(state.isRelevant("court_filed"))
        assertTrue(state.isRelevant("desired_outcome"))
        state.answer("desired_outcome", "individual_redress")
        assertFalse("proc_solvit_eu_public" in routes())
        state.answer("court_filed", "false")
        assertEquals(setOf("proc_solvit_eu_public", "proc_synigoros_politi"), routes())
        state.answer("court_filed", "true")
        assertFalse("proc_solvit_eu_public" in routes())
        state.answer("public_scope", "eu_right")
        assertFalse("desired_outcome" in state.facts())
        assertTrue(routes().isEmpty())
        state.answer("public_scope", "gr")
        assertFalse("court_filed" in state.facts())
        assertFalse("proc_solvit_eu_public" in routes())
    }

    @Test fun changingJurisdictionRemovesInapplicableAnswers() {
        val state = Intake()
        state.choose(sectors.first { it.key == "public_admin" })
        assertFalse(state.isRelevant("public_scope"))
        state.answer("counterparty_type", "public_authority")
        state.answer("public_scope", "eu_right")
        state.answer("court_filed", "false")
        assertEquals("proc_solvit_eu_public", engine.route(state.facts()).eligible.single().procedure.id)
        state.answer("public_scope", "gr")
        assertFalse("court_filed" in state.facts())
        assertEquals("proc_synigoros_politi", engine.route(state.facts()).eligible.single().procedure.id)
        state.answer("public_scope", "eu_right")
        assertTrue(engine.route(state.facts()).abstained)
        state.answer("counterparty_type", "private_business")
        assertFalse("public_scope" in state.facts())
        assertTrue(engine.route(state.facts()).abstained)
    }

    @Test fun caseLibraryUsesLabelsAndStatusWithoutSearchingPrivateNotes() {
        val p = catalog.procedures.first { it.id == "proc_ferry_cancel" }
        val record = CaseRecord("sample", p.titleEl, "temporary", p.id, p.authorityId,
            catalog.catalogVersion, createdAtIso = "", updatedAtIso = "2026-01-01",
            privateLabel = "Καλοκαίρι", savedDraft = "invisible")
        val archived = record.copy(id = "archive", state = CaseState.CLOSED, updatedAtIso = "2026-03-01")
        val cases = listOf(record, archived)
        assertEquals(archived, visibleCases(cases, catalog, CaseFilter.All, "").first())
        assertEquals(record, visibleCases(cases, catalog, CaseFilter.Active, "ΚΑΛΟΚΑΙΡΙ").single())
        assertEquals(archived, visibleCases(cases, catalog, CaseFilter.Closed, p.titleEn).single())
        assertTrue(visibleCases(cases, catalog, CaseFilter.All, "invisible").isEmpty())
    }

    @Test fun oldCasesCannotAcquireAChangedChecklist() {
        val p = catalog.procedures.first { it.id == "proc_ferry_cancel" }
        val oldJson = """{"id":"sample","title":"Ferry","description":"","procedureId":"${p.id}",
            "authorityId":"${p.authorityId}","catalogVersion":"${catalog.catalogVersion}","createdAtIso":"","updatedAtIso":""}"""
        val old = Json.decodeFromString<CaseRecord>(oldJson)
        assertEquals("", old.privateLabel)
        val items = old.checklist(catalog)
        assertTrue(items.isNotEmpty())
        assertEquals(p.evidenceChecklistEn, items.map { it.en })
        assertEquals(p.evidenceChecklistEl, items.map { it.el })
        val next = catalog.copy(catalogVersion = "later")
        assertTrue(old.checklist(next).isEmpty())
        val saved = old.copy(preparation = items.map { it.copy(collected = true) })
        assertEquals(saved.preparation, saved.checklist(next))
        assertTrue(saved.evidence.isEmpty())
    }
}
