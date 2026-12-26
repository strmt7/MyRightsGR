package gr.myrights.domain

import org.junit.Assert.*
import org.junit.Test

class DomainContractsTest {

    @Test
    fun kleeneThreeValuedLogicMatchesSpec() {
        assertEquals(TriState.TRUE, TriState.TRUE and TriState.TRUE)
        assertEquals(TriState.FALSE, TriState.TRUE and TriState.FALSE)
        assertEquals(TriState.UNKNOWN, TriState.TRUE and TriState.UNKNOWN)
        assertEquals(TriState.FALSE, TriState.FALSE and TriState.UNKNOWN)

        assertEquals(TriState.TRUE, TriState.TRUE or TriState.UNKNOWN)
        assertEquals(TriState.UNKNOWN, TriState.FALSE or TriState.UNKNOWN)
        assertEquals(TriState.UNKNOWN, TriState.UNKNOWN.not())
    }

    @Test
    fun unknownStateCannotAutoRetryHandoff() {
        assertFalse(CaseState.UNKNOWN.canTransitionTo(CaseState.HANDOFF))
        assertFalse(CaseState.UNKNOWN.canTransitionTo(CaseState.APPROVED))
        assertTrue(CaseState.UNKNOWN.canTransitionTo(CaseState.CONFIRMED))
        assertTrue(CaseState.UNKNOWN.canTransitionTo(CaseState.FAILED))
        assertTrue(CaseState.APPROVED.canTransitionTo(CaseState.HANDOFF))
        assertFalse(CaseState.DRAFT.canTransitionTo(CaseState.HANDOFF))
        assertFalse(CaseState.CLOSED.canTransitionTo(CaseState.READY))
    }

    @Test
    fun consentTokenInvalidatedOnAnyMutation() {
        val token = ConsentToken.issue(
            recipient = "apr@hcaa.gov.gr",
            body = "Claim text",
            attachmentHashes = listOf("abc", "def"),
            catalogVersion = "2026.12.24.1",
            consentedAtIso = "2026-12-24T10:00:00Z"
        )
        assertTrue(token.matches("apr@hcaa.gov.gr", "Claim text", listOf("def", "abc"), "2026.12.24.1"))
        assertFalse(token.matches("evil@phish.example.invalid", "Claim text", listOf("abc", "def"), "2026.12.24.1"))
        assertFalse(token.matches("apr@hcaa.gov.gr", "Tampered text", listOf("abc", "def"), "2026.12.24.1"))
        assertFalse(token.matches("apr@hcaa.gov.gr", "Claim text", listOf("abc", "xyz"), "2026.12.24.1"))
        assertFalse(token.matches("apr@hcaa.gov.gr", "Claim text", listOf("abc", "def"), "2027.01.01.1"))
    }

    @Test
    fun exactBodyRecipientAndAttachmentBoundariesMatter() {
        val token = ConsentToken.issue("recipient", "draft", listOf("a", "b"), "v", "now")
        assertFalse(token.matches("recipient", "draft ", listOf("a", "b"), "v"))
        assertFalse(token.matches("Recipient", "draft", listOf("a", "b"), "v"))
        assertFalse(token.matches("recipient", "draft", listOf("a,b"), "v"))
    }

    @Test
    fun uncertainHandoffRequiresExplicitReconciliation() {
        val attempt = SubmissionRecord("a", "web_handoff", "destination", "digest", "now", "1", CaseState.HANDOFF)
        val record = CaseRecord("id", "example", "body", "p", "a", "1", state = CaseState.HANDOFF,
            submissions = listOf(attempt), createdAtIso = "", updatedAtIso = "")
        val uncertain = record.reconcile(CaseState.UNKNOWN)
        assertTrue(uncertain.awaitingReconciliation)
        assertEquals(CaseState.UNKNOWN, uncertain.submissions.last().state)
        assertThrows(IllegalArgumentException::class.java) { uncertain.reconcile(CaseState.CONFIRMED) }
        val confirmed = uncertain.reconcile(CaseState.CONFIRMED, "test-receipt")
        assertEquals("test-receipt", confirmed.submissions.last().protocolNumber)
        assertFalse(confirmed.awaitingReconciliation)
        assertFalse(uncertain.reconcile(CaseState.FAILED).awaitingReconciliation)
    }
}
