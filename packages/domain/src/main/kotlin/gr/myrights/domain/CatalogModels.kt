package gr.myrights.domain

import java.net.URI
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class SourceRecord(
    val id: String,
    @SerialName("title_el") val titleEl: String,
    @SerialName("title_en") val titleEn: String,
    val url: String,
    @SerialName("legal_reference") val legalReference: String,
    @SerialName("retrieved_at") val retrievedAt: String,
    @SerialName("effective_from") val effectiveFrom: String?,
    @SerialName("effective_to") val effectiveTo: String? = null,
    @SerialName("next_review") val nextReview: String? = null,
    @SerialName("reuse_status") val reuseStatus: String,
    @SerialName("review_status") val reviewStatus: String,
    @SerialName("content_hash") val contentHash: String,
    @SerialName("legal_reference_en") val legalReferenceEn: String? = null,
    val celex: String? = null,
    @SerialName("decision_date") val decisionDate: String? = null,
    @SerialName("media_type") val mediaType: String? = null,
    val provisions: List<ProvisionNote> = emptyList()
)

// Each note describes one article in this exact publication, not the
// consolidated law or an entitlement. The page is the one-based PDF page.
@Serializable
data class ProvisionNote(
    val article: String,
    val page: Int,
    @SerialName("text_el") val textEl: String,
    @SerialName("text_en") val textEn: String,
    @SerialName("read_with") val readWith: List<String> = emptyList(),
    @SerialName("guide_ids") val guideIds: List<String> = emptyList(),
    @SerialName("introduced_by") val introducedBy: String? = null
)

private val articleNumber = Regex("[1-9][0-9]{0,3}(?:[Α-ΡΣ-Ω]{1,3}|[A-Z]{1,3})?")
private val pdfPin = Regex("sha256:[0-9a-f]{64}")

fun SourceRecord.validProvisions(): Boolean = provisions.isEmpty() || (
    reuseStatus == "public_domain_statute_reference" && pdfPin.matches(contentHash) &&
        (mediaType == null || mediaType == "application/pdf") &&
        provisions.size <= 64 && provisions.distinctBy { it.article }.size == provisions.size &&
        provisions.all { note ->
            articleNumber.matches(note.article) && note.page in 1..99999 &&
                (note.introducedBy == null || note.introducedBy in note.readWith && note.guideIds.isNotEmpty()) &&
                note.guideIds.size <= 12 && note.guideIds.none(String::isBlank) &&
                note.guideIds.distinct().size == note.guideIds.size &&
                note.readWith.size <= 4 && note.readWith.distinct().size == note.readWith.size &&
                note.readWith.none { it.isBlank() || it == id } &&
                listOf(note.textEl, note.textEn).all { it.isNotBlank() && it.length <= 960 && it == it.trim() }
        }
    )

@Serializable
data class AuthorityRecord(
    val id: String,
    @SerialName("name_el") val nameEl: String,
    @SerialName("name_en") val nameEn: String,
    val jurisdiction: String,
    val sector: String,
    @SerialName("official_domain") val officialDomain: String,
    @SerialName("official_url") val officialUrl: String,
    @SerialName("official_email") val officialEmail: String? = null,
    val hotline: String? = null,
    @SerialName("requires_taxisnet") val requiresTaxisnet: Boolean = false,
    @SerialName("allows_anonymous") val allowsAnonymous: Boolean = false,
    @SerialName("verified_at") val verifiedAt: String,
    @SerialName("service_urls") val serviceUrls: List<String> = emptyList()
) {
    // An authority can also operate a service on a different domain. Permit
    // only the listed address, never its other paths, subdomains or email.
    fun acceptsWebUrl(url: String, primaryOnly: Boolean = false): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.rawUserInfo != null ||
            uri.port !in setOf(-1, 443)) return false
        val host = uri.host?.lowercase() ?: return false
        val primary = officialDomain.lowercase()
        if (primary.isBlank() || automatedAccess.any { url.contains(it, ignoreCase = true) }) return false
        return host == primary || host.endsWith(".$primary") || (!primaryOnly && url in serviceUrls)
    }

    companion object {
        private val automatedAccess = listOf("login.gsis.gr", "taxisnet", "oauth/authorize", "captcha")
    }
}

@Serializable
data class PredicateRule(
    @SerialName("fact_key") val factKey: String,
    val op: String,
    val value: JsonElement,
    val critical: Boolean = true
)

@Serializable
data class DeadlineRule(
    @SerialName("trigger_event") val triggerEvent: String,
    val amount: Int? = null,
    val unit: String = "calendar_days",
    @SerialName("is_verified") val isVerified: Boolean = false,
    @SerialName("suspends_other_deadlines") val suspendsOtherDeadlines: Boolean = false,
    @SerialName("note_el") val noteEl: String,
    @SerialName("note_en") val noteEn: String,
    @SerialName("source_ids") val sourceIds: List<String> = emptyList()
)

@Serializable
data class ChannelCapability(
    @SerialName("channel_type") val channelType: String,
    @SerialName("official_url") val officialUrl: String,
    @SerialName("official_email") val officialEmail: String? = null,
    val phone: String? = null,
    @SerialName("requires_taxisnet") val requiresTaxisnet: Boolean = false,
    @SerialName("allows_anonymous") val allowsAnonymous: Boolean = false,
    @SerialName("auto_submit_supported") val autoSubmitSupported: Boolean = false,
    @SerialName("verified_at") val verifiedAt: String,
    @SerialName("summary_limit") val summaryLimit: Int? = null
)

/** Instructions in reading order. Alternatives describe different situations, never a sequence. */
@Serializable
data class Walkthrough(
    val alternatives: Boolean,
    val items: List<GuideStep>
) {
    fun isBoundTo(citations: List<String>, readingSource: String?): Boolean {
        if (items.size !in 2..12 || readingSource == null) return false
        val links = items.mapNotNull { step -> step.linkId?.let { it to step.linkArticle } }
        return (readingSource to null) in links && links.distinct().size == links.size &&
            items.map { it.textEl }.distinct().size == items.size &&
            items.map { it.textEn }.distinct().size == items.size &&
            items.all { step ->
                step.sourceIds.isNotEmpty() && step.sourceIds.distinct().size == step.sourceIds.size &&
                    citations.containsAll(step.sourceIds) && (step.linkId == null || step.linkId in step.sourceIds) &&
                    (step.linkArticle == null || step.linkId != null && step.linkArticle.isNotBlank()) &&
                    listOf(step.textEl, step.textEn).all { line ->
                        line.isNotBlank() && line == line.trim() && line.length <= 640 &&
                            line.none { it.isISOControl() } && "://" !in line
                    }
            }
    }
}

@Serializable
data class GuideStep(
    @SerialName("text_el") val textEl: String,
    @SerialName("text_en") val textEn: String,
    @SerialName("source_ids") val sourceIds: List<String>,
    @SerialName("link_id") val linkId: String? = null,
    @SerialName("link_article") val linkArticle: String? = null
)

@Serializable
data class ProcedureRecord(
    val id: String,
    @SerialName("authority_id") val authorityId: String,
    val category: String,
    @SerialName("remedy_type") val remedyType: String,
    @SerialName("territorial_scope") val territorialScope: String,
    @SerialName("title_el") val titleEl: String,
    @SerialName("title_en") val titleEn: String,
    @SerialName("summary_el") val summaryEl: String,
    @SerialName("summary_en") val summaryEn: String,
    val keywords: List<String> = emptyList(),
    val predicates: List<PredicateRule> = emptyList(),
    @SerialName("exclusions_el") val exclusionsEl: List<String> = emptyList(),
    @SerialName("exclusions_en") val exclusionsEn: List<String> = emptyList(),
    @SerialName("warnings_el") val warningsEl: List<String> = emptyList(),
    @SerialName("warnings_en") val warningsEn: List<String> = emptyList(),
    @SerialName("evidence_checklist_el") val evidenceChecklistEl: List<String> = emptyList(),
    @SerialName("evidence_checklist_en") val evidenceChecklistEn: List<String> = emptyList(),
    @SerialName("deadline_rule") val deadlineRule: DeadlineRule? = null,
    val channel: ChannelCapability,
    @SerialName("lawyer_recommended") val lawyerRecommended: Boolean = false,
    @SerialName("template_id") val templateId: String? = null,
    @SerialName("source_ids") val sourceIds: List<String> = emptyList(),
    val version: String,
    val status: String,
    @SerialName("review_status") val reviewStatus: String,
    @SerialName("next_review") val nextReview: String? = null,
    @SerialName("reading_source_id") val readingSourceId: String? = null,
    @SerialName("next_step_el") val nextStepEl: String? = null,
    @SerialName("next_step_en") val nextStepEn: String? = null,
    val walkthrough: Walkthrough? = null,
    val explanations: List<RouteExplanation> = emptyList(),
    val advice: List<RouteExplanation> = emptyList()
)

@Serializable
data class GraphEdge(
    val from: String,
    val to: String,
    val relation: EdgeRelation,
    val note: String = "",
    @SerialName("initial_contact") val initialContact: Boolean = false
)

@Serializable
data class LetterTemplate(
    val id: String,
    @SerialName("title_el") val titleEl: String,
    @SerialName("title_en") val titleEn: String,
    @SerialName("required_facts") val requiredFacts: List<String> = emptyList(),
    @SerialName("body_el") val bodyEl: String,
    @SerialName("body_en") val bodyEn: String,
    @SerialName("review_status") val reviewStatus: String = "draft_needs_legal_review",
    @SerialName("source_ids") val sourceIds: List<String> = emptyList()
)

@Serializable
data class CatalogPackage(
    @SerialName("schema_version") val schemaVersion: String,
    @SerialName("catalog_version") val catalogVersion: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("expires_at") val expiresAt: String,
    val status: CatalogStatus,
    val sources: List<SourceRecord>,
    val authorities: List<AuthorityRecord>,
    val procedures: List<ProcedureRecord>,
    val edges: List<GraphEdge>,
    val templates: List<LetterTemplate>
) {
    fun hasValidProvisions(): Boolean {
        val records = sources.associateBy { it.id }
        if (records.size != sources.size) return false
        val cited = procedures.associate { it.id to it.sourceIds.toSet() }
        if (cited.size != procedures.size) return false
        fun validInsertion(source: SourceRecord, note: ProvisionNote): Boolean {
            val id = note.introducedBy ?: return true
            val change = records[id]?.celex ?: return false
            val version = source.celex ?: return false
            if (!version.matches(Regex("0[0-9]{4}[RLH][0-9]{4}-[0-9]{8}")) ||
                !change.matches(Regex("3[0-9]{4}[RLH][0-9]{4}")) ||
                change.substring(1, 5) !in version.substring(1, 5)..version.substring(11, 15)) return false
            val original = "3" + version.substring(1, 10)
            return change != original && sources.none {
                it.celex == original && it.provisions.any { prior -> prior.article == note.article }
            }
        }
        val editions = mutableSetOf<Pair<String, String>>()
        return sources.all { source ->
            source.validProvisions() && source.provisions.all { note ->
                validInsertion(source, note) && editions.add(source.contentHash to note.article) &&
                    // Older signed catalogues have no assignment. Check the citation
                    // but do not infer article recommendations from the whole law.
                    (if (note.guideIds.isEmpty()) cited.values.any { source.id in it && it.containsAll(note.readWith) }
                     else note.guideIds.all { key ->
                         val refs = cited[key]
                         refs != null && source.id in refs && refs.containsAll(note.readWith)
                     }) &&
                    note.readWith.all { id ->
                        val related = records[id]
                        related?.reuseStatus == "public_domain_statute_reference" && pdfPin.matches(related.contentHash)
                    }
            }
        }
    }

    fun authorityById(id: String): AuthorityRecord? = authorities.firstOrNull { it.id == id }
    fun sourceById(id: String): SourceRecord? = sources.firstOrNull { it.id == id }
    fun procedureById(id: String): ProcedureRecord? = procedures.firstOrNull { it.id == id }
    /** Resolve an article against the same edition and the exact guide it was assigned to.
     * The step cannot specify a URL, a PDF page, or a destination for submission. */
    fun hasValidWalkthrough(p: ProcedureRecord): Boolean {
        val walk = p.walkthrough ?: return true
        if (!walk.isBoundTo(p.sourceIds, p.readingSourceId)) return false
        val destinations = mutableSetOf<Pair<String, Int>>()
        for (step in walk.items) {
            val article = step.linkArticle ?: continue
            val source = sourceById(step.linkId ?: return false) ?: return false
            val note = source.provisions.singleOrNull { it.article == article } ?: return false
            if (p.id !in note.guideIds || !p.sourceIds.containsAll(note.readWith) ||
                !destinations.add(source.contentHash to note.page)) return false
        }
        return true
    }

    /** Additional service endpoints must also appear as a cited action in this procedure. */
    fun hasValidWebDestination(p: ProcedureRecord): Boolean {
        if (p.channel.channelType !in setOf("web_handoff", "manual_fallback")) return true
        val authority = authorities.singleOrNull { it.id == p.authorityId } ?: return false
        val target = p.channel.officialUrl
        if (authority.acceptsWebUrl(target, primaryOnly = true)) return true
        return authority.acceptsWebUrl(target) && linksToChannel(p)
    }

    /** Only the cited form itself can supply a limit on its summary field. */
    fun hasValidFormLimit(p: ProcedureRecord): Boolean {
        val limit = p.channel.summaryLimit ?: return true
        if (p.channel.channelType != "web_handoff" || limit !in 1..100_000) return false
        return linksToChannel(p)
    }

    private fun linksToChannel(p: ProcedureRecord): Boolean {
        val walk = p.walkthrough ?: return false
        if (!hasValidWalkthrough(p)) return false
        return walk.items.filter { it.linkArticle == null }.mapNotNull { it.linkId }.any { id ->
            sources.singleOrNull { it.id == id }?.url == p.channel.officialUrl
        }
    }

    fun templateById(id: String): LetterTemplate? = templates.firstOrNull { it.id == id }
}

@Serializable
data class CatalogManifest(
    @SerialName("schema_version") val schemaVersion: String,
    @SerialName("catalog_version") val catalogVersion: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("expires_at") val expiresAt: String,
    @SerialName("min_app_version") val minAppVersion: Int,
    val sha256: String,
    val size: Long,
    val signature: String,
    @SerialName("key_id") val keyId: String
)
