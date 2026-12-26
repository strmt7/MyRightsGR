package gr.myrights.rules

import gr.myrights.domain.*
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException

data class RouteMatch(
    val procedure: ProcedureRecord,
    val authority: AuthorityRecord,
    val score: Double,
    val citedSourceIds: List<String>,
    val escalatesTo: List<String>,
    val alternatives: List<String>,
    val conflictsWith: List<String>,
    val warnings: List<String>
)

data class RoutingResult(
    val emergencyTriggered: Boolean,
    val eligible: List<RouteMatch>,
    val missingCriticalFacts: List<String>,
    val excludedProcedures: Map<String, String>,
    val abstained: Boolean,
    val catalogFresh: Boolean,
    val catalogVersion: String,
    val freshnessWarning: String? = null,
    val earlierContactIds: Set<String> = emptySet()
)

data class DeadlineCalculation(
    val dueDate: LocalDate?,
    val isVerified: Boolean,
    val suspendsOtherDeadlines: Boolean,
    val abstentionReason: String? = null
)

object CycleDetector {
    /**
     * Returns any procedure IDs participating in a cycle of mandatory REQUIRES edges.
     */
    fun findRequiresCycles(edges: List<GraphEdge>): List<String> {
        val adj = mutableMapOf<String, MutableList<String>>()
        val indeg = mutableMapOf<String, Int>()
        val nodes = mutableSetOf<String>()

        for (edge in edges) {
            if (edge.relation != EdgeRelation.requires) continue
            adj.getOrPut(edge.from) { mutableListOf() }.add(edge.to)
            indeg[edge.to] = (indeg[edge.to] ?: 0) + 1
            nodes.add(edge.from)
            nodes.add(edge.to)
        }

        val queue = ArrayDeque(nodes.filter { (indeg[it] ?: 0) == 0 })
        var visited = 0
        while (queue.isNotEmpty()) {
            val n = queue.removeFirst()
            visited++
            for (next in adj[n].orEmpty()) {
                val d = (indeg[next] ?: 0) - 1
                indeg[next] = d
                if (d == 0) queue.addLast(next)
            }
        }
        return if (visited != nodes.size) nodes.filter { (indeg[it] ?: 0) > 0 }.sorted() else emptyList()
    }
}

object ConflictChecker {
    fun hasConflict(procA: String, procB: String, edges: List<GraphEdge>): Boolean {
        return edges.any {
            it.relation == EdgeRelation.conflicts_with &&
                ((it.from == procA && it.to == procB) || (it.from == procB && it.to == procA))
        }
    }
}

object DeadlineCalculator {
    /**
     * Computes a concrete due date ONLY when triggerDate is known AND rule.isVerified is true
     * AND catalog is fresh. Otherwise safely returns dueDate = null.
     */
    fun calculate(
        rule: DeadlineRule?,
        triggerDate: LocalDate?,
        catalogFresh: Boolean
    ): DeadlineCalculation {
        if (rule == null) {
            return DeadlineCalculation(null, false, false, "No statutory deadline rule attached.")
        }
        if (!catalogFresh) {
            return DeadlineCalculation(null, false, rule.suspendsOtherDeadlines, "Catalog expired or suspended.")
        }
        val amount = rule.amount
        if (!rule.isVerified || amount == null) {
            return DeadlineCalculation(null, false, rule.suspendsOtherDeadlines, "Deadline rule is not verified as uniform.")
        }
        if (triggerDate == null) {
            return DeadlineCalculation(null, true, rule.suspendsOtherDeadlines, "Trigger date is unknown.")
        }

        // A weekend-only calendar cannot establish statutory working days.
        if (rule.unit != "calendar_days" || amount <= 0) {
            return DeadlineCalculation(null, false, false, "Unsupported interval.")
        }
        val due = runCatching { triggerDate.plusDays(amount.toLong()) }.getOrNull()
            ?: return DeadlineCalculation(null, false, false, "Date outside supported range.")
        return DeadlineCalculation(due, true, rule.suspendsOtherDeadlines)
    }
}

object CatalogFreshnessGuard {
    fun isFresh(catalog: CatalogPackage, now: Instant = Instant.now()): Boolean {
        if (catalog.status == CatalogStatus.suspended || catalog.status == CatalogStatus.retired) {
            return false
        }
        return try {
            val expires = Instant.parse(catalog.expiresAt)
            !now.isBefore(Instant.parse(catalog.createdAt)) && now.isBefore(expires)
        } catch (_: Exception) {
            false
        }
    }
}

class RightsGraphEngine(private val catalog: CatalogPackage) {

    fun evaluatePredicate(predicate: PredicateRule, confirmedFacts: Map<String, String>): TriState {
        val raw = confirmedFacts[predicate.factKey] ?: return TriState.UNKNOWN
        return when (predicate.op) {
            "equals" -> {
                val target = jsonScalarToString(predicate.value) ?: return TriState.UNKNOWN
                if (raw.equals(target, ignoreCase = true)) TriState.TRUE else TriState.FALSE
            }
            "in" -> {
                val arr = predicate.value as? JsonArray ?: return TriState.UNKNOWN
                val targets = arr.mapNotNull { jsonScalarToString(it)?.lowercase() }.toSet()
                if (raw.lowercase() in targets) TriState.TRUE else TriState.FALSE
            }
            "exists" -> {
                // Intake omits blank answers and malformed dates. Direct callers
                // must get the same request for the missing fact.
                if (raw.isBlank()) return TriState.UNKNOWN
                if (predicate.factKey == "event_date") {
                    if (raw.length != 10) return TriState.UNKNOWN
                    try {
                        if (LocalDate.parse(raw).year !in 1..9999) return TriState.UNKNOWN
                    } catch (_: DateTimeParseException) {
                        return TriState.UNKNOWN
                    }
                }
                TriState.TRUE
            }
            else -> TriState.UNKNOWN
        }
    }

    /**
     * 7-step deterministic routing algorithm (PDF B/25):
     * 1. Emergency check
     * 2. Confirmed facts only (AI_EXTRACTED_UNCONFIRMED never drives decisions)
     * 3. Remedy/sector filtering
     * 4. Three-valued predicate evaluation
     * 5. Exclusion tracking
     * 6. Critical missing facts collection
     * 7. Ranked eligible matches with citations & graph edges
     */
    fun route(
        confirmedFacts: Map<String, String>,
        retrievalScores: Map<String, Double> = emptyMap(),
        now: Instant = Instant.now(),
        isGreek: Boolean = true
    ): RoutingResult {
        val fresh = CatalogFreshnessGuard.isFresh(catalog, now)
        val freshnessWarning = if (!fresh) {
            if (isGreek) "Ο κατάλογος έχει λήξει ή ανασταλεί. Η άμεση υποβολή και οι μη επαληθευμένες προθεσμίες είναι απενεργοποιημένες."
            else "Catalog is expired or suspended. Direct submission handoff and unverified deadlines are disabled."
        } else null

        // Step 1: Emergency short-circuit
        if (confirmedFacts["is_emergency"]?.equals("true", ignoreCase = true) == true) {
            val emerProc = catalog.procedureById("proc_emergency_112")
            val emerAuth = emerProc?.let { catalog.authorityById(it.authorityId) }
            if (emerProc != null && emerAuth != null && emerProc.sourceIds.isNotEmpty() &&
                emerProc.sourceIds.all { catalog.sourceById(it) != null }) {
                return RoutingResult(
                    emergencyTriggered = true,
                    eligible = listOf(
                        RouteMatch(
                            procedure = emerProc,
                            authority = emerAuth,
                            score = 100.0,
                            citedSourceIds = emerProc.sourceIds,
                            escalatesTo = emptyList(),
                            alternatives = emptyList(),
                            conflictsWith = emptyList(),
                            warnings = emerProc.warningsEl.takeIf { isGreek } ?: emerProc.warningsEn
                        )
                    ),
                    missingCriticalFacts = emptyList(),
                    excludedProcedures = emptyMap(),
                    abstained = false,
                    catalogFresh = fresh,
                    catalogVersion = catalog.catalogVersion,
                    freshnessWarning = freshnessWarning
                )
            }
            // Never fall through to routine options in a confirmed emergency.
            return RoutingResult(true, emptyList(), emptyList(), emptyMap(), true, fresh,
                catalog.catalogVersion, freshnessWarning)
        }

        val eligible = mutableListOf<RouteMatch>()
        val excluded = mutableMapOf<String, String>()
        val missingCritical = linkedSetOf<String>()

        for (proc in catalog.procedures) {
            if (proc.id == "proc_emergency_112") continue
            if (proc.sourceIds.isEmpty() || proc.sourceIds.any { catalog.sourceById(it) == null }) {
                excluded[proc.id] = "missing_source"
                continue
            }
            val auth = catalog.authorityById(proc.authorityId) ?: continue

            var anyFalse = false
            val procUnknownCritical = mutableListOf<String>()

            for (pred in proc.predicates) {
                when (evaluatePredicate(pred, confirmedFacts)) {
                    TriState.FALSE -> {
                        anyFalse = true
                        excluded[proc.id] = "predicate_false:${pred.factKey}"
                        break
                    }
                    TriState.UNKNOWN -> {
                        if (pred.critical) procUnknownCritical.add(pred.factKey)
                    }
                    TriState.TRUE -> Unit
                }
            }
            if (anyFalse) continue

            if (procUnknownCritical.isNotEmpty()) {
                val sectorPred = proc.predicates.firstOrNull { it.factKey == "sector" }
                if (sectorPred != null && evaluatePredicate(sectorPred, confirmedFacts) == TriState.TRUE) {
                    missingCritical.addAll(procUnknownCritical)
                }
                continue
            }

            val escalates = catalog.edges.filter { it.from == proc.id && it.relation == EdgeRelation.escalates_to }.map { it.to }
            val alts = catalog.edges.filter {
                it.relation == EdgeRelation.alternative_to && (it.from == proc.id || it.to == proc.id)
            }.map { if (it.from == proc.id) it.to else it.from }
            val conflicts = catalog.edges.filter {
                it.relation == EdgeRelation.conflicts_with && (it.from == proc.id || it.to == proc.id)
            }.map { if (it.from == proc.id) it.to else it.from }

            val baseScore = retrievalScores[proc.id] ?: 0.0
            val remedyBonus = when (proc.remedyType) {
                "formal_appeal" -> 0.5
                "individual_redress" -> 0.4
                "mediation_adr" -> 0.3
                else -> 0.1
            }

            val warnings = (if (isGreek) proc.warningsEl else proc.warningsEn).toMutableList()
            if (freshnessWarning != null) warnings.add(0, freshnessWarning)

            eligible.add(
                RouteMatch(
                    procedure = proc,
                    authority = auth,
                    score = baseScore + remedyBonus,
                    citedSourceIds = proc.sourceIds,
                    escalatesTo = escalates,
                    alternatives = alts,
                    conflictsWith = conflicts,
                    warnings = warnings
                )
            )
        }

        if (!confirmedFacts.containsKey("sector")) {
            missingCritical.add("sector")
        }

        // Preserve the full result set. A prior contact answer changes presentation
        // only when the corresponding follow-up also matched on confirmed facts.
        val ids = eligible.mapTo(hashSetOf()) { it.procedure.id }
        val earlier = if (confirmedFacts["prior_company_contact"] == "true") {
            catalog.edges.filter { it.initialContact && it.relation == EdgeRelation.escalates_to &&
                it.from in ids && it.to in ids }.mapTo(linkedSetOf()) { it.from }
        } else emptySet()
        val sorted = eligible.sortedWith(compareBy<RouteMatch> { it.procedure.id in earlier }.thenByDescending { it.score })
        return RoutingResult(
            emergencyTriggered = false,
            eligible = sorted,
            missingCriticalFacts = missingCritical.toList(),
            excludedProcedures = excluded,
            abstained = sorted.isEmpty(),
            catalogFresh = fresh,
            catalogVersion = catalog.catalogVersion,
            freshnessWarning = freshnessWarning,
            earlierContactIds = earlier
        )
    }

    private fun jsonScalarToString(el: JsonElement): String? = when (el) {
        is JsonPrimitive -> el.booleanOrNull?.toString() ?: el.content
        else -> null
    }
}
