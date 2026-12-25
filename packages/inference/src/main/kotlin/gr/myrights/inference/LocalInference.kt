package gr.myrights.inference

import gr.myrights.domain.CatalogPackage
import gr.myrights.domain.OutputOrigin

enum class DeviceAiTier {
    RULES_ONLY_LOW_RAM,    // < 5 GB nominal RAM
    SMALL_1_2B_Q4,         // 6 GB nominal RAM
    MEDIUM_2_4B_Q4,        // 8 GB nominal RAM
    LARGE_4_7B_Q4          // 12+ GB nominal RAM
}

object DeviceCapabilityProfiler {
    fun classifyRamGb(nominalRamGb: Int, availableRamMb: Long): DeviceAiTier = when {
        nominalRamGb >= 12 && availableRamMb >= 5000 -> DeviceAiTier.LARGE_4_7B_Q4
        nominalRamGb >= 8 && availableRamMb >= 3000 -> DeviceAiTier.MEDIUM_2_4B_Q4
        nominalRamGb >= 6 && availableRamMb >= 2000 -> DeviceAiTier.SMALL_1_2B_Q4
        else -> DeviceAiTier.RULES_ONLY_LOW_RAM
    }
}

data class CitationCheckResult(
    val valid: Boolean,
    val invalidSourceIds: List<String>,
    val invalidProcedureIds: List<String>,
    val invalidUrls: List<String>
)

/**
 * Prevents hallucinated legal citations or invented URLs from ever reaching the user.
 * Any failure forces safe fallback to deterministic templates.
 */
object CitationValidator {
    fun validate(
        catalog: CatalogPackage,
        sourceIds: List<String>,
        procedureIds: List<String>,
        urls: List<String>
    ): CitationCheckResult {
        val validSources = catalog.sources.map { it.id }.toSet()
        val validProcs = catalog.procedures.map { it.id }.toSet()
        val validUrls = buildSet {
            catalog.sources.forEach { add(it.url.trimEnd('/')) }
            catalog.authorities.forEach { add(it.officialUrl.trimEnd('/')) }
            catalog.procedures.forEach { add(it.channel.officialUrl.trimEnd('/')) }
        }

        val badSources = sourceIds.filter { it !in validSources }
        val badProcs = procedureIds.filter { it !in validProcs }
        val badUrls = urls.filter { it.trimEnd('/') !in validUrls }

        return CitationCheckResult(
            valid = badSources.isEmpty() && badProcs.isEmpty() && badUrls.isEmpty(),
            invalidSourceIds = badSources,
            invalidProcedureIds = badProcs,
            invalidUrls = badUrls
        )
    }
}

interface LocalInferenceEngine {
    val engineId: String
    val origin: OutputOrigin
    val isAvailableOffline: Boolean
    fun draftFromTemplate(
        templateBody: String,
        values: Map<String, String>
    ): String
}

/**
 * Default zero-hallucination, zero-network, zero-cost production engine.
 */
class DeterministicFallbackEngine : LocalInferenceEngine {
    override val engineId: String = "deterministic_fallback"
    override val origin: OutputOrigin = OutputOrigin.DETERMINISTIC_TEMPLATE
    override val isAvailableOffline: Boolean = true

    override fun draftFromTemplate(
        templateBody: String,
        values: Map<String, String>
    ): String {
        var result = templateBody
        values.forEach { (k, v) ->
            result = result.replace("{{$k}}", v.ifBlank { "[$k]" })
        }
        return result
    }
}
