package gr.myrights.inference

import gr.myrights.domain.CatalogPackage
import gr.myrights.domain.DraftField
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

/** Checks the catalog relationships of a proposed citation, not the truth of a claim. */
object CitationValidator {
    fun validate(
        catalog: CatalogPackage,
        sourceIds: List<String>,
        procedureIds: List<String>,
        urls: List<String>
    ): CitationCheckResult {
        val procedures = procedureIds.associateWith { id -> catalog.procedures.singleOrNull { it.id == id } }
        val allowedSources = procedures.values.filterNotNull().flatMapTo(hashSetOf()) { it.sourceIds }
        val sources = sourceIds.associateWith { id -> catalog.sources.singleOrNull { it.id == id } }
        val badSources = sourceIds.filter { sources[it] == null || it !in allowedSources }
        val badProcs = procedureIds.filter { id ->
            val p = procedures[id]
            p == null || p.sourceIds.none { sources[it] != null }
        }
        val validUrls = buildSet {
            sources.values.filterNotNull().forEach { add(it.url) }
            procedures.values.filterNotNull().forEach { p ->
                add(p.channel.officialUrl)
                catalog.authorityById(p.authorityId)?.let { add(it.officialUrl) }
            }
        }
        val badUrls = urls.filter { it !in validUrls || !it.startsWith("https://") }
        return CitationCheckResult(
            valid = sourceIds.isNotEmpty() && procedureIds.isNotEmpty() &&
                badSources.isEmpty() && badProcs.isEmpty() && badUrls.isEmpty(),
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

/** Offline substitution of template fields without running a language model. */
class DeterministicFallbackEngine : LocalInferenceEngine {
    override val engineId: String = "deterministic_fallback"
    override val origin: OutputOrigin = OutputOrigin.DETERMINISTIC_TEMPLATE
    override val isAvailableOffline: Boolean = true

    override fun draftFromTemplate(
        templateBody: String,
        values: Map<String, String>
    ): String {
        // Interpret placeholders only in the template. User text is literal.
        return DraftField.placeholder.replace(templateBody) { token ->
            val key = token.groupValues[1]
            values[key]?.ifBlank { "[$key]" } ?: token.value
        }
    }
}
