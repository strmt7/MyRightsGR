package gr.myrights.adapters

import gr.myrights.domain.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.Instant

class SubmissionAdaptersTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun loadRealCatalog(): CatalogPackage {
        val file = listOf(
            File("../../apps/android/app/src/main/assets/catalog.json"),
            File("apps/android/app/src/main/assets/catalog.json")
        ).first { it.exists() }
        return json.decodeFromString(CatalogPackage.serializer(), file.readText())
    }

    @Test
    fun domainValidatorBlocksPhishingAndTaxisnetAutomation() {
        val catalog = loadRealCatalog()
        val auth = catalog.authorityById("synigoros_katanaloti")!!
        assertTrue(DomainAllowlistValidator.isAllowedUrl("https://www.synigoroskatanaloti.gr/", auth))
        assertFalse(DomainAllowlistValidator.isAllowedUrl("http://www.synigoroskatanaloti.gr/", auth))
        assertFalse(DomainAllowlistValidator.isAllowedUrl("https://synigoroskatanaloti.gr.evil.com/", auth))
        assertFalse(DomainAllowlistValidator.isAllowedUrl("https://user@www.synigoroskatanaloti.gr/", auth))
        assertFalse(DomainAllowlistValidator.isAllowedUrl("https://www.synigoroskatanaloti.gr/taxisnet/login", auth))
    }

    @Test
    fun safetyGateEnforcesConsentUnknownRetryAndFreshness() {
        val catalog = loadRealCatalog()
        val proc = catalog.procedureById("proc_hcaa_eu261_escalation")!!
        val auth = catalog.authorityById("hcaa")!!
        val consent = ConsentToken.issue("apr@hcaa.gov.gr", "EU261 body", listOf("h1"), catalog.catalogVersion, "2026-12-24T12:00:00Z")
        val now = Instant.parse("2026-12-24T12:05:00Z")

        val ok = SubmissionSafetyGate.evaluate(
            HandoffRequest(proc, auth, "apr@hcaa.gov.gr", "Subject", "EU261 body", listOf("h1"), consent, CaseState.APPROVED),
            catalog,
            now
        )
        assertTrue(ok is HandoffDecision.Approved)

        val unknownRetry = SubmissionSafetyGate.evaluate(
            HandoffRequest(proc, auth, "apr@hcaa.gov.gr", "Subject", "EU261 body", listOf("h1"), consent, CaseState.APPROVED, CaseState.UNKNOWN),
            catalog,
            now
        )
        assertEquals("PREVIOUS_STATE_UNKNOWN", (unknownRetry as HandoffDecision.Blocked).reasonCode)

        val tampered = SubmissionSafetyGate.evaluate(
            HandoffRequest(proc, auth, "apr@hcaa.gov.gr", "Subject", "TAMPERED", listOf("h1"), consent, CaseState.APPROVED),
            catalog,
            now
        )
        assertEquals("CONSENT_HASH_MISMATCH", (tampered as HandoffDecision.Blocked).reasonCode)

        val expired = SubmissionSafetyGate.evaluate(
            HandoffRequest(proc, auth, "apr@hcaa.gov.gr", "Subject", "EU261 body", listOf("h1"), consent, CaseState.APPROVED),
            catalog,
            Instant.parse("2028-01-01T00:00:00Z")
        )
        assertEquals("CATALOG_EXPIRED", (expired as HandoffDecision.Blocked).reasonCode)
    }
}
