package gr.myrights.rules

import gr.myrights.domain.CatalogPackage
import java.io.File
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RequiredFactValidationTest {
    private val engine = run {
        val catalog = listOf(
            File("../../apps/android/app/src/main/assets/catalog.json"),
            File("apps/android/app/src/main/assets/catalog.json")
        ).first { it.exists() }
        val json = Json { ignoreUnknownKeys = true }
        RightsGraphEngine(json.decodeFromString(CatalogPackage.serializer(), catalog.readText()))
    }

    @Test fun missingOrMalformedDatesStillRequireAnEventDate() {
        val facts = mapOf("sector" to "tax")
        val omitted = engine.route(facts)
        assertTrue(omitted.abstained)
        assertEquals(listOf("event_date"), omitted.missingCriticalFacts)
        for (invalid in listOf(
            "", "  ", "0000-01-01", "2026-02-29", "2026-04-31", "2026-13-01",
            "20260228", "2026-W01-1", "2026-1-01", "28/02/2026", "2026-02-28 ",
            "2026-02-28T12:00:00Z", "+10000-01-01"
        )) {
            val result = engine.route(facts + ("event_date" to invalid))
            assertTrue(invalid, result.abstained && result.eligible.isEmpty())
            assertEquals(invalid, omitted.missingCriticalFacts, result.missingCriticalFacts)
        }
        val leapDay = engine.route(facts + ("event_date" to "2024-02-29"))
        assertEquals("proc_aade_ded_appeal", leapDay.eligible.single().procedure.id)
    }

    @Test fun whitespaceOnlyRegionIsUnknownAndCanBeCorrected() {
        val facts = mapOf("sector" to "water")
        for (blank in listOf("", " ", "\t\n", "\u00A0\u2003")) {
            val result = engine.route(facts + ("region" to blank))
            assertTrue(result.abstained && result.eligible.isEmpty())
            assertEquals(listOf("region"), result.missingCriticalFacts)
        }
        val corrected = engine.route(facts + ("region" to "Αττική"))
        assertEquals("proc_water_utility_raaey", corrected.eligible.single().procedure.id)
    }
}
