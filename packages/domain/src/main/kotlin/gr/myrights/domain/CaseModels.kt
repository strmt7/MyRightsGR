package gr.myrights.domain

import kotlinx.serialization.Serializable
import java.security.MessageDigest

@Serializable
data class UserFact(
    val key: String,
    val value: String,
    val provenance: FactProvenance = FactProvenance.USER_CONFIRMED,
    val sourceExcerpt: String? = null
)

@Serializable
data class EvidenceItem(
    val id: String,
    val displayName: String,
    val mimeType: String,
    val encryptedFileName: String,
    val sha256: String,
    val isRedactedCopy: Boolean = false,
    val originalEvidenceId: String? = null,
    val addedAtIso: String
)

@Serializable
data class TimelineEntry(
    val id: String,
    val timestampIso: String,
    val title: String,
    val note: String,
    val provenance: String = "user_entry",
    val receiptEvidenceId: String? = null
)

@Serializable
data class SubmissionRecord(
    val attemptId: String,
    val channelType: String,
    val recipient: String,
    val payloadHash: String,
    val consentAtIso: String,
    val catalogVersion: String,
    val state: CaseState,
    val protocolNumber: String? = null,
    val protocolSource: String? = null,
    val receiptNote: String? = null
)

/**
 * Cryptographic consent token bound strictly to recipient + body + attachments + catalogVersion.
 * Any edit invalidates consent and requires fresh explicit user confirmation.
 */
@Serializable
data class ConsentToken(
    val payloadHash: String,
    val recipient: String,
    val catalogVersion: String,
    val consentedAtIso: String
) {
    companion object {
        fun computePayloadHash(
            recipient: String,
            body: String,
            attachmentHashes: List<String>,
            catalogVersion: String
        ): String {
            val digest = MessageDigest.getInstance("SHA-256")
            fun bind(value: String) {
                val bytes = value.encodeToByteArray()
                digest.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.size).array())
                digest.update(bytes)
            }
            bind("MyRightsGR consent v2")
            bind(recipient)
            bind(catalogVersion)
            bind(body)
            attachmentHashes.sorted().forEach(::bind)
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun issue(
            recipient: String,
            body: String,
            attachmentHashes: List<String>,
            catalogVersion: String,
            consentedAtIso: String
        ): ConsentToken = ConsentToken(
            payloadHash = computePayloadHash(recipient, body, attachmentHashes, catalogVersion),
            recipient = recipient,
            catalogVersion = catalogVersion,
            consentedAtIso = consentedAtIso
        )
    }

    fun matches(
        recipient: String,
        body: String,
        attachmentHashes: List<String>,
        catalogVersion: String
    ): Boolean {
        val current = computePayloadHash(recipient, body, attachmentHashes, catalogVersion)
        return this.payloadHash == current &&
            this.recipient == recipient &&
            this.catalogVersion == catalogVersion
    }
}

/** A local checklist item. A tick does not assert that a file was attached or verified. */
@Serializable
data class PreparationItem(val el: String, val en: String, val collected: Boolean = false)

fun ProcedureRecord.preparationItems(): List<PreparationItem> {
    if (evidenceChecklistEl.size != evidenceChecklistEn.size) return emptyList()
    return evidenceChecklistEl.zip(evidenceChecklistEn) { el, en -> PreparationItem(el, en) }
}

@Serializable
data class CaseRecord(
    val id: String,
    val title: String,
    val description: String,
    val procedureId: String,
    val authorityId: String,
    val catalogVersion: String,
    val state: CaseState = CaseState.DRAFT,
    val facts: Map<String, UserFact> = emptyMap(),
    val evidence: List<EvidenceItem> = emptyList(),
    val timeline: List<TimelineEntry> = emptyList(),
    val submissions: List<SubmissionRecord> = emptyList(),
    val deadlineIso: String? = null,
    val deadlineVerified: Boolean = false,
    val reminderEnabled: Boolean = false,
    val origin: OutputOrigin = OutputOrigin.DETERMINISTIC_TEMPLATE,
    val createdAtIso: String,
    val updatedAtIso: String,
    val savedDraft: String? = null,
    val preparation: List<PreparationItem> = emptyList(),
    val privateLabel: String = "",
    val reminderWorkId: String? = null
) {
    // Older cases have no snapshot. Never join their progress to new catalog rows by index.
    fun checklist(catalog: CatalogPackage): List<PreparationItem> {
        if (preparation.isNotEmpty()) return preparation
        if (catalog.catalogVersion != catalogVersion) return emptyList()
        return catalog.procedureById(procedureId)?.takeIf { it.authorityId == authorityId }
            ?.preparationItems().orEmpty()
    }

    val awaitingReconciliation: Boolean
        get() = state in setOf(CaseState.HANDOFF, CaseState.UNKNOWN) ||
            submissions.lastOrNull()?.state in setOf(CaseState.HANDOFF, CaseState.UNKNOWN)

    fun reconcile(next: CaseState, protocol: String? = null): CaseRecord {
        require(awaitingReconciliation && next in setOf(CaseState.CONFIRMED, CaseState.UNKNOWN, CaseState.FAILED))
        if (next == CaseState.CONFIRMED) require(!protocol.isNullOrBlank())
        val history = submissions.toMutableList()
        if (history.isNotEmpty()) {
            history[history.lastIndex] = history.last().copy(
                state = next, protocolNumber = protocol?.trim(), protocolSource = if (protocol == null) null else "user_entered"
            )
        }
        return copy(state = next, submissions = history)
    }
}

/**
 * EU AI Act Regulation (EU) 2024/1689 Article 50(2) machine-readable origin tag.
 */
@Serializable
data class OriginMetadata(
    val generator: String = "MyRightsGR",
    val origin: OutputOrigin = OutputOrigin.DETERMINISTIC_TEMPLATE,
    val catalogVersion: String,
    val sourceIds: List<String>,
    val modelId: String? = null,
    val generatedAtIso: String,
    val aiActArticle50Notice: String = "Output origin tagged per Regulation (EU) 2024/1689 Art. 50."
)
