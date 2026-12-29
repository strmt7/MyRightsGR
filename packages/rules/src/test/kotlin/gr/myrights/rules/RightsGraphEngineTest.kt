package gr.myrights.rules

import gr.myrights.domain.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate

class RightsGraphEngineTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun loadRealCatalog(): CatalogPackage {
        val candidates = listOf(
            File("../../apps/android/app/src/main/assets/catalog.json"),
            File("apps/android/app/src/main/assets/catalog.json")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("catalog.json not found in ${candidates.map { it.absolutePath }}")
        return json.decodeFromString(CatalogPackage.serializer(), file.readText())
    }

    @Test
    fun realCatalogHasNoRequiresCycles() {
        val catalog = loadRealCatalog()
        assertTrue(CycleDetector.findRequiresCycles(catalog.edges).isEmpty())
    }

    @Test
    fun cycleDetectorCatchesRequiresCycle() {
        val cyclic = listOf(
            GraphEdge("a", "b", EdgeRelation.requires),
            GraphEdge("b", "c", EdgeRelation.requires),
            GraphEdge("c", "a", EdgeRelation.requires)
        )
        assertEquals(listOf("a", "b", "c"), CycleDetector.findRequiresCycles(cyclic))
    }

    @Test
    fun emergencyShortCircuitsTo112() {
        val engine = RightsGraphEngine(loadRealCatalog())
        val res = engine.route(
            confirmedFacts = mapOf("is_emergency" to "true", "sector" to "consumer"),
            now = Instant.parse("2026-12-24T12:00:00Z")
        )
        assertTrue(res.emergencyTriggered)
        assertEquals(listOf("proc_emergency_112"), res.eligible.map { it.procedure.id })
    }

    @Test
    fun consumerPendingInCourtExcludesOmbudsman() {
        val engine = RightsGraphEngine(loadRealCatalog())
        val res = engine.route(
            confirmedFacts = mapOf(
                "sector" to "consumer",
                "prior_company_contact" to "true",
                "counterparty_type" to "private_business",
                "personal_purchase" to "true",
                "unresolved" to "true",
                "seller_location" to "gr",
                "lawful_receipt" to "true",
                "court_filed" to "true"
            ),
            now = Instant.parse("2026-12-24T12:00:00Z")
        )
        assertTrue(res.eligible.none { it.procedure.id == "proc_synigoros_katanaloti_adr" })
    }

    @Test
    fun unknownWaterRegionAbstainsAndRequestsRegion() {
        val engine = RightsGraphEngine(loadRealCatalog())
        val res = engine.route(
            confirmedFacts = mapOf("sector" to "water"),
            now = Instant.parse("2026-12-24T12:00:00Z")
        )
        assertTrue(res.abstained)
        assertTrue("region" in res.missingCriticalFacts)
    }

    @Test
    fun deadlineCalculatorRefusesUnverifiedOrUnknownDate() {
        val unverified = DeadlineRule("notification_date", null, "calendar_days", false, false, "", "")
        val resUnverified = DeadlineCalculator.calculate(unverified, LocalDate.of(2026, 12, 1), true)
        assertNull(resUnverified.dueDate)
        assertFalse(resUnverified.isVerified)

        val verified = DeadlineRule("delivery_date", 14, "calendar_days", true, false, "", "")
        for (unit in listOf("calendar_months", "calendar_years")) {
            val unsupported = DeadlineCalculator.calculate(
                verified.copy(unit = unit, amount = 1), LocalDate.of(2028, 2, 29), true
            )
            assertNull(unsupported.dueDate)
            assertFalse(unsupported.isVerified)
        }
        val resNoDate = DeadlineCalculator.calculate(verified, null, true)
        assertNull(resNoDate.dueDate)

        val resOk = DeadlineCalculator.calculate(verified, LocalDate.of(2026, 12, 1), true)
        assertEquals(LocalDate.of(2026, 12, 15), resOk.dueDate)
        assertFalse(resOk.suspendsOtherDeadlines)

        val resExpired = DeadlineCalculator.calculate(verified, LocalDate.of(2026, 12, 1), false)
        assertNull(resExpired.dueDate)
    }

    @Test
    fun conflictCheckerDetectsHobisVsInsurance() {
        val catalog = loadRealCatalog()
        assertTrue(ConflictChecker.hasConflict("proc_hobis_mediation", "proc_insurance_dispute", catalog.edges))
        assertFalse(ConflictChecker.hasConflict("proc_hobis_mediation", "proc_synigoros_politi", catalog.edges))
    }

    @Test
    fun expiredCatalogFlagsWarning() {
        val engine = RightsGraphEngine(loadRealCatalog())
        val res = engine.route(
            confirmedFacts = mapOf("sector" to "privacy"),
            now = Instant.parse("2028-01-01T00:00:00Z"),
            isGreek = false
        )
        assertFalse(res.catalogFresh)
        assertNotNull(res.freshnessWarning)
    }

    @Test fun noDraftDeadlinesOrHandoffsAndNoRoutineFallbackForEmergency() {
        val catalog = loadRealCatalog()
        val at = Instant.parse(catalog.createdAt)
        assertFalse(CatalogFreshnessGuard.isFresh(catalog, at.minusSeconds(1)))
        assertTrue(CatalogFreshnessGuard.isFresh(catalog, at))
        assertFalse(CatalogFreshnessGuard.isFresh(catalog, Instant.parse(catalog.expiresAt)))
        for (p in catalog.procedures) {
            assertFalse(ReviewPolicy.handoff(catalog, p, at))
            assertNull(ReviewPolicy.deadline(catalog, p, at))
        }
        val broken = RightsGraphEngine(catalog.copy(sources = emptyList()))
        assertTrue(broken.route(mapOf("sector" to "energy")).abstained)
        val emergency = broken.route(mapOf("is_emergency" to "true", "sector" to "energy"))
        assertTrue(emergency.emergencyTriggered)
        assertTrue(emergency.eligible.isEmpty())
    }

    @Test fun onlyConfirmedExactTriggerAndCurrentEvidenceCanProduceDates() {
        val now = Instant.parse("2026-12-26T12:00:00Z")
        val source = SourceRecord("sample", "Δοκιμή", "Test", "https://example.invalid/", "test", "2026-12-26", null,
            nextReview = "2027-01-15", reuseStatus = "test", reviewStatus = "reviewed", contentHash = "test")
        val a = AuthorityRecord("a", "", "", "test", "test", "example.invalid", source.url, verifiedAt = "2026-12-26")
        val rule = DeadlineRule("delivery_date", 10, "calendar_days", true, false, "", "", listOf(source.id))
        val procedure = ProcedureRecord("p", a.id, "test", "test", "test", "", "", "", "",
            channel = ChannelCapability("web_handoff", source.url, verifiedAt = "2026-12-26"),
            version = "1", status = "test", sourceIds = listOf(source.id), deadlineRule = rule,
            reviewStatus = "reviewed", nextReview = "2027-02-01")
        val cat = CatalogPackage("1", "fixture", "2026-12-26T00:00:00Z", "2027-03-26T00:00:00Z",
            CatalogStatus.reviewed, listOf(source), listOf(a), listOf(procedure), emptyList(), emptyList())
        val trigger = UserFact(rule.triggerEvent, "2026-12-24")
        val record = CaseRecord("sample", "", "", procedure.id, a.id, cat.catalogVersion,
            facts = mapOf(trigger.key to trigger), createdAtIso = "", updatedAtIso = "")
        assertEquals(LocalDate.of(2027, 1, 3), ReviewPolicy.dueDate(cat, record, now))
        assertNull(ReviewPolicy.dueDate(cat, record.copy(state = CaseState.CLOSED), now))
        assertNull(ReviewPolicy.dueDate(cat, record.copy(catalogVersion = "earlier"), now))
        for (bad in listOf(trigger.copy(key = "event_date"), trigger.copy(value = "2027-01-01"),
            trigger.copy(value = "2026-02-29"), trigger.copy(provenance = FactProvenance.AI_EXTRACTED_UNCONFIRMED))) {
            assertNull(ReviewPolicy.dueDate(cat, record.copy(facts = mapOf(bad.key to bad)), now))
        }
        assertNull(ReviewPolicy.dueDate(cat, record, Instant.parse("2027-01-14T22:00:00Z")))
        assertNull(ReviewPolicy.dueDate(cat.copy(sources = listOf(source.copy(effectiveTo = "2026-12-26"))), record, now))
        val unverified = procedure.copy(deadlineRule = rule.copy(sourceIds = listOf("unknown")))
        assertNull(ReviewPolicy.deadline(cat.copy(procedures = listOf(unverified)), unverified, now))
        assertNull(DeadlineCalculator.calculate(rule.copy(unit = "working_days"), LocalDate.of(2026, 12, 24), true).dueDate)
        assertNull(DeadlineCalculator.calculate(rule.copy(amount = -1), LocalDate.of(2026, 12, 24), true).dueDate)
        assertNull(DeadlineCalculator.calculate(rule, LocalDate.MAX, true).dueDate)
        val pending = procedure.copy(templateId = "pending")
        val tpl = LetterTemplate("pending", "", "", bodyEl = "", bodyEn = "", sourceIds = listOf(source.id))
        assertFalse(ReviewPolicy.handoff(cat.copy(procedures = listOf(pending), templates = listOf(tpl)), pending, now))
        val local = pending.copy(channel = pending.channel.copy(channelType = "information_only"))
        val letter = tpl.copy(reviewStatus = "reviewed", bodyEl = "Δοκιμή", bodyEn = "Sample")
        val reviewed = cat.copy(procedures = listOf(local), templates = listOf(letter))
        assertEquals(letter, ReviewPolicy.draftTemplate(reviewed, local, now))
        assertFalse(ReviewPolicy.handoff(reviewed, local, now))
        assertNull(ReviewPolicy.draftTemplate(reviewed.copy(templates = listOf(tpl)), local, now))
        assertNull(ReviewPolicy.draftTemplate(reviewed.copy(templates = listOf(letter, letter)), local, now))
        assertNull(ReviewPolicy.draftTemplate(reviewed.copy(templates = listOf(letter.copy(bodyEl = ""))), local, now))
        for (invalid in listOf(
            letter.copy(bodyEn = "{{booking_ref}}", bodyEl = "{{flight_number}}"),
            letter.copy(requiredFacts = listOf("supply_number")),
            letter.copy(bodyEn = "{{future_ref}}", bodyEl = "{{future_ref}}"),
            letter.copy(bodyEl = "{booking_ref}")
        )) {
            assertNull(ReviewPolicy.draftTemplate(reviewed.copy(templates = listOf(invalid)), local, now))
        }
        assertNull(ReviewPolicy.draftTemplate(reviewed.copy(templates = listOf(
            letter.copy(sourceIds = listOf("other")))), local, now))
        assertNull(ReviewPolicy.draftTemplate(reviewed, local, Instant.parse("2027-01-16T00:00:00Z")))
        assertNull(ReviewPolicy.draftTemplate(reviewed, pending, now))
        assertTrue(ReviewPolicy.handoff(reviewed.copy(procedures = listOf(pending)), pending, now))
    }
}
