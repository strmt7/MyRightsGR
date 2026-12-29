package gr.myrights.rules

import gr.myrights.domain.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Use the same evidence checks at display, handoff and delayed execution. */
object ReviewPolicy {
    val zone: ZoneId = ZoneId.of("Europe/Athens")

    private fun current(next: String?, today: LocalDate): Boolean =
        next != null && runCatching { today.isBefore(LocalDate.parse(next)) }.getOrDefault(false)

    private fun sources(catalog: CatalogPackage, ids: List<String>, today: LocalDate): Boolean =
        ids.isNotEmpty() && ids.all { id ->
            val source = catalog.sources.singleOrNull { it.id == id } ?: return@all false
            source.reviewStatus == "reviewed" && current(source.nextReview, today) && effective(source, today)
        }

    /** Reading a draft is distinct from relying on it to calculate a date or file a case. */
    fun currentGuidance(catalog: CatalogPackage, p: ProcedureRecord, now: Instant = Instant.now()): Boolean {
        val today = now.atZone(zone).toLocalDate()
        if (!CatalogFreshnessGuard.isFresh(catalog, now) || !current(p.nextReview, today) ||
            catalog.procedures.singleOrNull { it.id == p.id } != p || p.sourceIds.isEmpty()) return false
        return p.sourceIds.all { id ->
            val source = catalog.sources.singleOrNull { it.id == id } ?: return@all false
            current(source.nextReview, today) && effective(source, today)
        }
    }

    fun formSummaryLimit(catalog: CatalogPackage, p: ProcedureRecord, now: Instant = Instant.now()): Int? =
        p.channel.summaryLimit?.takeIf { catalog.hasValidFormLimit(p) && currentGuidance(catalog, p, now) }

    private fun effective(source: SourceRecord, today: LocalDate): Boolean = runCatching {
        val begins = source.effectiveFrom?.let(LocalDate::parse)
        val ends = source.effectiveTo?.let(LocalDate::parse)
        (begins == null || !begins.isAfter(today)) && (ends == null || today.isBefore(ends))
    }.getOrDefault(false)

    fun procedure(catalog: CatalogPackage, p: ProcedureRecord, now: Instant = Instant.now()): Boolean {
        val today = now.atZone(zone).toLocalDate()
        return catalog.status in setOf(CatalogStatus.reviewed, CatalogStatus.published) &&
            CatalogFreshnessGuard.isFresh(catalog, now) &&
            catalog.procedures.singleOrNull { it.id == p.id } == p &&
            catalog.authorities.singleOrNull { it.id == p.authorityId } != null &&
            p.reviewStatus == "reviewed" && current(p.nextReview, today) &&
            sources(catalog, p.sourceIds, today)
    }

    /** A reviewed letter can be prepared privately even if there is no electronic filing route. */
    fun draftTemplate(catalog: CatalogPackage, p: ProcedureRecord, now: Instant = Instant.now()): LetterTemplate? {
        val id = p.templateId ?: return null
        if (!procedure(catalog, p, now)) return null
        val template = catalog.templates.singleOrNull { it.id == id } ?: return null
        return template.takeIf {
            it.reviewStatus == "reviewed" && it.bodyEl.isNotBlank() && it.bodyEn.isNotBlank() &&
                p.sourceIds.containsAll(it.sourceIds) && sources(catalog, it.sourceIds, now.atZone(zone).toLocalDate())
        }
    }

    fun handoff(catalog: CatalogPackage, p: ProcedureRecord, now: Instant = Instant.now()): Boolean {
        if (p.channel.autoSubmitSupported || !catalog.hasValidWebDestination(p) ||
            p.channel.channelType !in setOf("web_handoff", "email_handoff", "manual_fallback")) return false
        if (p.templateId == null) return p.remedyType != "formal_appeal" && procedure(catalog, p, now)
        return draftTemplate(catalog, p, now) != null
    }

    fun deadline(catalog: CatalogPackage, p: ProcedureRecord, now: Instant = Instant.now()): DeadlineRule? =
        p.deadlineRule?.takeIf {
            it.isVerified && it.unit == "calendar_days" && (it.amount ?: 0) > 0 &&
                it.triggerEvent.isNotBlank() && p.sourceIds.containsAll(it.sourceIds) && procedure(catalog, p, now) &&
                sources(catalog, it.sourceIds, now.atZone(zone).toLocalDate())
        }

    fun dueDate(catalog: CatalogPackage, record: CaseRecord, now: Instant = Instant.now()): LocalDate? {
        if (record.catalogVersion != catalog.catalogVersion || record.state == CaseState.CLOSED) return null
        val p = catalog.procedureById(record.procedureId) ?: return null
        if (p.authorityId != record.authorityId) return null
        val rule = deadline(catalog, p, now) ?: return null
        val facts = record.facts.filter { (key, fact) ->
            fact.key == key && fact.provenance == FactProvenance.USER_CONFIRMED
        }.mapValues { it.value.value }
        val date = facts[rule.triggerEvent] ?: return null
        val trigger = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
        if (trigger.year !in 1..9999 || trigger.isAfter(now.atZone(zone).toLocalDate())) return null
        if (RightsGraphEngine(catalog).route(facts, now = now).eligible.none { it.procedure.id == p.id }) return null
        return DeadlineCalculator.calculate(rule, trigger, true).dueDate?.takeIf { it.year in 1..9999 }
    }
}
