package gr.myrights.domain

import kotlinx.serialization.Serializable

/**
 * Kleene three-valued logic for legally safe rule evaluation.
 * UNKNOWN in a critical prerequisite triggers a clarifying question or abstention,
 * NEVER a positive recommendation.
 */
@Serializable
enum class TriState {
    TRUE,
    FALSE,
    UNKNOWN;

    infix fun and(other: TriState): TriState = when {
        this == FALSE || other == FALSE -> FALSE
        this == TRUE && other == TRUE -> TRUE
        else -> UNKNOWN
    }

    infix fun or(other: TriState): TriState = when {
        this == TRUE || other == TRUE -> TRUE
        this == FALSE && other == FALSE -> FALSE
        else -> UNKNOWN
    }

    fun not(): TriState = when (this) {
        TRUE -> FALSE
        FALSE -> TRUE
        UNKNOWN -> UNKNOWN
    }
}

@Serializable
enum class FactProvenance {
    USER_CONFIRMED,
    AI_EXTRACTED_UNCONFIRMED
}

@Serializable
enum class OutputOrigin {
    DETERMINISTIC_TEMPLATE,
    AI_ASSISTED_VERIFIED
}

@Serializable
enum class CaseState {
    DRAFT,
    NEEDS_INFO,
    READY,
    APPROVED,
    HANDOFF,
    CONFIRMED,
    UNKNOWN,
    FAILED,
    ACKNOWLEDGED,
    CLOSED;

    fun canTransitionTo(next: CaseState): Boolean = when (this) {
        DRAFT -> next in setOf(NEEDS_INFO, READY, CLOSED)
        NEEDS_INFO -> next in setOf(READY, DRAFT, CLOSED)
        READY -> next in setOf(NEEDS_INFO, APPROVED, DRAFT, CLOSED)
        APPROVED -> next in setOf(READY, HANDOFF, FAILED, CLOSED)
        HANDOFF -> next in setOf(CONFIRMED, UNKNOWN, FAILED)
        CONFIRMED -> next in setOf(ACKNOWLEDGED, CLOSED)
        // CRITICAL: UNKNOWN NEVER transitions directly to HANDOFF for automatic retry!
        // User must manually reconcile first -> CONFIRMED, FAILED, or READY (new explicit consent).
        UNKNOWN -> next in setOf(CONFIRMED, FAILED, ACKNOWLEDGED, CLOSED)
        FAILED -> next in setOf(READY, CLOSED)
        ACKNOWLEDGED -> next in setOf(CLOSED)
        CLOSED -> false
    }
}

@Serializable
enum class EdgeRelation {
    requires,
    alternative_to,
    escalates_to,
    supersedes,
    conflicts_with
}

@Serializable
enum class CatalogStatus {
    draft,
    reviewed,
    published,
    suspended,
    retired
}
