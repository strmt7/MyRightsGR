package gr.myrights.app.reminders

import androidx.work.WorkInfo
import gr.myrights.domain.*
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class DeadlineReminderTest {
    private val source = SourceRecord("test", "", "", "https://example.invalid/", "test", "2026-12-26", null,
        nextReview = "2027-01-15", reuseStatus = "fixture", reviewStatus = "reviewed", contentHash = "test")
    private val authority = AuthorityRecord("a", "", "", "test", "test", "example.invalid", source.url, verifiedAt = "2026-12-26")
    private val rule = DeadlineRule("delivery_date", 10, "calendar_days", true, false, "", "", listOf(source.id))
    private val proc = ProcedureRecord("p", "a", "test", "test", "test", "", "", "", "",
        channel = ChannelCapability("web_handoff", source.url, verifiedAt = "2026-12-26"),
        version = "1", status = "test", sourceIds = listOf(source.id), deadlineRule = rule,
        reviewStatus = "reviewed", nextReview = "2027-02-01")
    private val catalog = CatalogPackage("1", "fixture", "2026-12-26T00:00:00Z", "2027-03-26T00:00:00Z",
        CatalogStatus.reviewed, listOf(source), listOf(authority), listOf(proc), emptyList(), emptyList())
    private val trigger = UserFact(rule.triggerEvent, "2026-12-24")
    private val record = CaseRecord("sample", "", "", proc.id, authority.id, catalog.catalogVersion,
        facts = mapOf(trigger.key to trigger), createdAtIso = "", updatedAtIso = "",
        reminderEnabled = true, reminderWorkId = "new", deadlineVerified = true, deadlineIso = "2027-01-03")
    private val start = Instant.parse("2026-12-31T07:00:00Z")
    private val due = LocalDate.parse("2027-01-03")
    private val midnight = Instant.parse("2027-01-02T22:00:00Z")

    @Test fun staleReplacedCancelledLateOrUnconfirmedWorkCannotNotify() {
        fun allowed(r: CaseRecord = record, c: CatalogPackage = catalog, at: Instant = start) =
            DeadlineReminderWorker.shouldNotify(c, r, "new", at)
        assertTrue(allowed())
        assertFalse(allowed(record.copy(reminderWorkId = "old")))
        assertFalse(allowed(record.copy(state = CaseState.CLOSED)))
        assertFalse(allowed(record.copy(reminderEnabled = false)))
        assertFalse(allowed(record.copy(facts = emptyMap())))
        assertFalse(allowed(record.copy(deadlineIso = "2027-01-04")))
        assertFalse(allowed(c = catalog.copy(status = CatalogStatus.suspended)))
        assertFalse(allowed(at = start.minusSeconds(1)))
        assertFalse(allowed(at = midnight))
    }

    @Test fun failedEnqueueAndReopeningRequireTheCurrentUnfinishedWorkId() {
        val now = start.minusSeconds(60)
        fun pending(id: String?, r: CaseRecord = record) = DeadlineReminderWorker.pendingDueDate(catalog, r, id, now)
        assertNull(pending(null))
        assertNull(pending("old"))
        assertNull(pending("", record.copy(reminderWorkId = "")))
        assertEquals(due, pending("new"))
        val retried = record.copy(reminderWorkId = "replacement")
        assertNull(pending("new", retried))
        assertEquals(due, pending("replacement", retried))
    }

    @Test fun finishedOrReplacedWorkMustNotSuppressTheRetryControl() {
        fun current(state: WorkInfo.State, saved: String? = "new") =
            DeadlineReminderWorker.currentWork(saved, "new", state)
        assertTrue(current(WorkInfo.State.ENQUEUED))
        assertTrue(current(WorkInfo.State.RUNNING))
        assertFalse(current(WorkInfo.State.RUNNING, saved = "replacement"))
        assertFalse(current(WorkInfo.State.ENQUEUED, saved = null))
        assertFalse(current(WorkInfo.State.FAILED))
        assertFalse(current(WorkInfo.State.CANCELLED))
        assertFalse(current(WorkInfo.State.SUCCEEDED))
    }

    @Test fun pendingIncludesFutureWorkButNeverTheDueDayInAthens() {
        fun pending(at: Instant) = DeadlineReminderWorker.pendingDueDate(catalog, record, "new", at)
        assertEquals(due, pending(start.minusSeconds(1)))
        assertEquals(due, pending(start))
        assertEquals(due, pending(midnight.minusNanos(1)))
        assertTrue(DeadlineReminderWorker.shouldNotify(catalog, record, "new", midnight.minusNanos(1)))
        assertNull(pending(midnight))
        assertNull(pending(midnight.plusSeconds(60)))
    }

    @Test fun pendingAndDeliveryShareVerificationAndFreshnessChecks() {
        fun rejected(r: CaseRecord = record, c: CatalogPackage = catalog) {
            assertNull(DeadlineReminderWorker.pendingDueDate(c, r, "new", start))
            assertFalse(DeadlineReminderWorker.shouldNotify(c, r, "new", start))
        }
        rejected(record.copy(deadlineVerified = false))
        rejected(record.copy(deadlineIso = null))
        rejected(record.copy(catalogVersion = "another"))
        rejected(record.copy(authorityId = "another"))
        rejected(record.copy(facts = mapOf(trigger.key to trigger.copy(value = "2026-12-25"))))
        rejected(record.copy(facts = mapOf(trigger.key to trigger.copy(provenance = FactProvenance.AI_EXTRACTED_UNCONFIRMED))))
        rejected(c = catalog.copy(status = CatalogStatus.draft))
        rejected(c = catalog.copy(expiresAt = start.toString()))
        rejected(c = catalog.copy(sources = listOf(source.copy(nextReview = "2026-12-31"))))
        rejected(c = catalog.copy(procedures = listOf(proc.copy(deadlineRule = rule.copy(isVerified = false)))))
    }

    @Test fun retriesRequireFreshEvidenceAtTheScheduledTimeAndTheSameConfirmedDate() {
        val now = Instant.parse("2026-12-27T07:00:00Z")
        val staleAtTarget = catalog.copy(sources = listOf(source.copy(nextReview = "2026-12-31")))
        assertEquals(start, DeadlineReminderWorker.scheduleTime(catalog, record, due, now))
        assertNull(DeadlineReminderWorker.scheduleTime(catalog, record, due.plusDays(1), now))
        assertNull(DeadlineReminderWorker.scheduleTime(catalog, record, due, start))
        assertNull(DeadlineReminderWorker.scheduleTime(staleAtTarget, record, due, now))
        assertNull(DeadlineReminderWorker.pendingDueDate(staleAtTarget, record, "new", now))
    }
}
