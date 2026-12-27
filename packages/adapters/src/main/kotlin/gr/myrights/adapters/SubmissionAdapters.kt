package gr.myrights.adapters

import gr.myrights.domain.*
import gr.myrights.rules.CatalogFreshnessGuard
import gr.myrights.rules.ReviewPolicy
import java.net.URI
import java.time.Instant

data class HandoffRequest(
    val procedure: ProcedureRecord,
    val authority: AuthorityRecord,
    val recipient: String,
    val subject: String,
    val body: String,
    val attachmentHashes: List<String>,
    val consent: ConsentToken?,
    val currentCaseState: CaseState,
    val previousSubmissionState: CaseState? = null
)

sealed interface HandoffDecision {
    data class Approved(val payloadHash: String, val targetUri: String, val channelType: String) : HandoffDecision
    data class Blocked(val reasonCode: String, val message: String) : HandoffDecision
}

/**
 * Anti-phishing URL & email domain validator.
 * Blocks HTTP, lookalike domains, user-info tricks, and automated Taxisnet logins.
 */
object DomainAllowlistValidator {
    private val blockedAutomationFragments = listOf("login.gsis.gr", "taxisnet", "oauth/authorize", "captcha")

    fun isAllowedUrl(url: String, authority: AuthorityRecord): Boolean {
        val uri = try {
            URI(url)
        } catch (_: Exception) {
            return false
        }
        if (uri.scheme?.lowercase() != "https") return false
        if (uri.userInfo != null) return false
        val host = uri.host?.lowercase() ?: return false
        val official = authority.officialDomain.lowercase()
        val domainMatches = host == official || host.endsWith(".$official")
        if (!domainMatches) return false
        val lower = url.lowercase()
        if (blockedAutomationFragments.any { lower.contains(it) }) return false
        return true
    }

    fun isAllowedEmail(email: String, authority: AuthorityRecord): Boolean {
        val trimmed = email.trim().lowercase()
        if (!trimmed.contains("@") || trimmed.contains(" ")) return false
        if (authority.officialEmail != null && trimmed == authority.officialEmail!!.lowercase()) {
            return true
        }
        val domain = trimmed.substringAfter("@")
        val official = authority.officialDomain.lowercase()
        return domain == official || domain.endsWith(".$official")
    }
}

/**
 * Deterministic safety gate before ANY handoff (browser / mail client).
 * Mirrors PDF A5 / B26:
 * - Never auto-submits
 * - Requires fresh catalog
 * - Requires APPROVED state
 * - Blocks automatic retry after UNKNOWN delivery state
 * - Verifies cryptographic SHA-256 consent hash binding
 * - Verifies official domain allowlist
 */
object SubmissionSafetyGate {
    fun evaluate(
        request: HandoffRequest,
        catalog: CatalogPackage,
        now: Instant = Instant.now(),
        allowUserSuppliedMerchantEmail: Boolean = false
    ): HandoffDecision {
        if (!CatalogFreshnessGuard.isFresh(catalog, now)) {
            return HandoffDecision.Blocked("CATALOG_EXPIRED", "Catalog is expired or suspended; handoff blocked.")
        }
        if (request.previousSubmissionState in setOf(CaseState.UNKNOWN, CaseState.HANDOFF)) {
            return HandoffDecision.Blocked(
                "PREVIOUS_STATE_UNKNOWN",
                "Previous submission status is UNKNOWN. Reconcile manually to prevent duplicate filing."
            )
        }
        if (request.currentCaseState != CaseState.APPROVED) {
            return HandoffDecision.Blocked(
                "CASE_NOT_APPROVED",
                "Case must be explicitly APPROVED before handoff (current=${request.currentCaseState})."
            )
        }
        val consent = request.consent
            ?: return HandoffDecision.Blocked("MISSING_CONSENT", "Explicit user consent token is required.")

        if (!consent.matches(request.recipient, request.body, request.attachmentHashes, catalog.catalogVersion)) {
            return HandoffDecision.Blocked(
                "CONSENT_HASH_MISMATCH",
                "Content, recipient, attachments, or catalog version changed after consent. Re-confirm required."
            )
        }

        if (catalog.procedureById(request.procedure.id) != request.procedure ||
            catalog.authorityById(request.authority.id) != request.authority ||
            request.authority.id != request.procedure.authorityId) {
            return HandoffDecision.Blocked("CATALOG_MISMATCH", "Check the selected procedure and authority.")
        }
        val ch = request.procedure.channel
        if (ch.autoSubmitSupported) {
            return HandoffDecision.Blocked("AUTO_SUBMIT_FORBIDDEN", "Autonomous submission is not permitted.")
        }

        if (!ReviewPolicy.handoff(catalog, request.procedure, now)) {
            return HandoffDecision.Blocked("REVIEW_REQUIRED", "This route is unavailable pending review.")
        }
        return when (ch.channelType) {
            "web_handoff", "manual_fallback" -> {
                if (!DomainAllowlistValidator.isAllowedUrl(request.recipient, request.authority)) {
                    HandoffDecision.Blocked(
                        "DOMAIN_NOT_ALLOWLISTED",
                        "Target URL does not match official domain ${request.authority.officialDomain}."
                    )
                } else {
                    HandoffDecision.Approved(consent.payloadHash, request.recipient, ch.channelType)
                }
            }
            "email_handoff" -> {
                if (!DraftFields.readyForEmail(request.body) || DraftFields.unfinished(request.subject)) {
                    return HandoffDecision.Blocked("DRAFT_INCOMPLETE", "Complete the draft before opening email.")
                }
                val singleAddress = request.recipient.matches(Regex("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+[.][a-zA-Z]{2,}"))
                val allowed = singleAddress && (if (ch.officialEmail != null) {
                    request.recipient.equals(ch.officialEmail, ignoreCase = true) &&
                        DomainAllowlistValidator.isAllowedEmail(request.recipient, request.authority)
                } else {
                    allowUserSuppliedMerchantEmail || DomainAllowlistValidator.isAllowedEmail(request.recipient, request.authority)
                })
                if (!allowed) {
                    HandoffDecision.Blocked(
                        "EMAIL_NOT_ALLOWLISTED",
                        "Recipient email is not verified for ${request.authority.officialDomain}."
                    )
                } else {
                    HandoffDecision.Approved(consent.payloadHash, "mailto:${request.recipient}", "email_handoff")
                }
            }
            else -> HandoffDecision.Blocked("UNSUPPORTED_CHANNEL", "Unsupported channel: ${ch.channelType}")
        }
    }
}
