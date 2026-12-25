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
}
