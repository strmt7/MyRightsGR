package gr.myrights.inference

import gr.myrights.domain.CatalogPackage
import gr.myrights.domain.OutputOrigin
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class LocalInferenceTest {
    @Test fun userValuesAreLiteralIncludingPlaceholderText() {
        val result = DeterministicFallbackEngine().draftFromTemplate("{{summary}} · {{today}}",
            mapOf("summary" to "Example {{today}}", "today" to "2026-12-26"))
        assertEquals("Example {{today}} · 2026-12-26", result)
    }

    private val json = Json { ignoreUnknownKeys = true }

    private fun loadRealCatalog(): CatalogPackage {
        val file = listOf(
            File("../../apps/android/app/src/main/assets/catalog.json"),
            File("apps/android/app/src/main/assets/catalog.json")
        ).first { it.exists() }
        return json.decodeFromString(CatalogPackage.serializer(), file.readText())
    }

    @Test
    fun citationValidatorRejectsHallucinations() {
        val catalog = loadRealCatalog()
        val ok = CitationValidator.validate(
            catalog,
            sourceIds = listOf("src_law_2251_1994"),
            procedureIds = listOf("proc_consumer_withdrawal_14d"),
            urls = listOf(requireNotNull(catalog.sourceById("src_law_2251_1994")).url)
        )
        assertTrue(ok.valid)

        val bad = CitationValidator.validate(
            catalog,
            sourceIds = listOf("src_fake_law_9999"),
            procedureIds = listOf("proc_nonexistent"),
            urls = listOf("https://fake-gov.example.com/")
        )
        assertFalse(bad.valid)
        assertEquals(listOf("src_fake_law_9999"), bad.invalidSourceIds)
        assertEquals(listOf("proc_nonexistent"), bad.invalidProcedureIds)
        assertEquals(listOf("https://fake-gov.example.com/"), bad.invalidUrls)
    }

    @Test
    fun deviceProfilerClassifiesRamTiers() {
        assertEquals(DeviceAiTier.RULES_ONLY_LOW_RAM, DeviceCapabilityProfiler.classifyRamGb(4, 1500))
        assertEquals(DeviceAiTier.SMALL_1_2B_Q4, DeviceCapabilityProfiler.classifyRamGb(6, 2500))
        assertEquals(DeviceAiTier.MEDIUM_2_4B_Q4, DeviceCapabilityProfiler.classifyRamGb(8, 3500))
        assertEquals(DeviceAiTier.LARGE_4_7B_Q4, DeviceCapabilityProfiler.classifyRamGb(12, 6000))
    }

    @Test
    fun fallbackEngineDraftsDeterministically() {
        val engine = DeterministicFallbackEngine()
        assertEquals(OutputOrigin.DETERMINISTIC_TEMPLATE, engine.origin)
        val out = engine.draftFromTemplate("Hello {{name}}, ref {{ref}}", mapOf("name" to "Citizen", "ref" to "123"))
        assertEquals("Hello Citizen, ref 123", out)
    }

    @Test fun requiresARelatedReferenceForEveryNamedProcedure() {
        val catalog = loadRealCatalog()
        val ferry = requireNotNull(catalog.procedureById("proc_ferry_cancel"))
        val rail = requireNotNull(catalog.procedureById("proc_rail_cancel"))
        val source = requireNotNull(catalog.sourceById(ferry.sourceIds.first()))
        assertFalse(CitationValidator.validate(catalog, emptyList(), emptyList(), emptyList()).valid)
        assertFalse(CitationValidator.validate(catalog, listOf(source.id), listOf(rail.id), listOf(source.url)).valid)
        assertFalse(CitationValidator.validate(catalog, listOf(source.id), listOf(ferry.id, rail.id), emptyList()).valid)
        assertFalse(CitationValidator.validate(catalog, listOf(source.id), listOf(ferry.id),
            listOf(requireNotNull(catalog.sourceById(rail.sourceIds.first())).url)).valid)
        assertTrue(CitationValidator.validate(catalog, listOf(source.id), listOf(ferry.id), listOf(source.url)).valid)
    }
}
