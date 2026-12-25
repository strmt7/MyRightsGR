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
                "cross_border_eu" to "false",
                "pending_in_court" to "true"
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
}
