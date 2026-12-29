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
    fun anAdditionalServiceIsBoundToOneCitedAddressAndDoesNotChangeEmail() {
        val catalog = loadRealCatalog()
        val authority = requireNotNull(catalog.authorityById("raaey"))
        val energy = requireNotNull(catalog.procedureById("proc_raaey_energy_complaint"))
        val service = energy.channel.officialUrl
        assertEquals("https://my.rae.gr/", service)
        assertTrue(DomainAllowlistValidator.isAllowedUrl(service, authority))
        assertFalse(DomainAllowlistValidator.isAllowedUrl(service + "extra", authority))
        val sample = authority.copy(serviceUrls = listOf("https://example.invalid/"))
        assertTrue(DomainAllowlistValidator.isAllowedUrl("https://example.invalid/", sample))
        assertFalse(DomainAllowlistValidator.isAllowedEmail("test@example.invalid", sample))
        assertTrue(catalog.hasValidWebDestination(energy))
        assertFalse(catalog.hasValidWebDestination(energy.copy(walkthrough = null)))
        assertFalse(catalog.copy(authorities = listOf(authority.copy(serviceUrls = emptyList())))
            .hasValidWebDestination(energy))
        assertFalse(catalog.copy(sources = catalog.sources.filterNot { it.url == service })
            .hasValidWebDestination(energy))
        for (procedure in catalog.procedures) {
            assertTrue(procedure.id, catalog.hasValidWebDestination(procedure))
        }
    }

    @Test
    fun savedDraftLabelsAreRecognisedAfterALanguageChange() {
        for (language in listOf("el", "en", "sq", "ro", "bg", "sr", "tr")) {
            for (field in DraftField.entries) {
                val marker = DraftFields.prompt(field, language)
                if (field == DraftField.TODAY || field == DraftField.SUMMARY) {
                    assertNull(marker)
                } else {
                    assertNotNull(marker)
                    assertFalse("$language / $field", DraftFields.readyForEmail("Sample $marker."))
                }
                assertFalse(DraftFields.readyForEmail("Sample {{${field.key}}}"))
                assertFalse(DraftFields.readyForEmail("Sample [${field.key}]"))
            }
        }
        assertFalse(DraftFields.readyForEmail("Sample [ΑΡΙΘΜΟΣ ΠΑΡΑΓΓΕΛΙΑΣ Ή ΑΝΑΦΟΡΑΣ]."))
        assertFalse(DraftFields.readyForEmail("Sample [SİPARİŞ VEYA BAŞVURU NUMARASI]."))
        assertFalse(DraftFields.readyForEmail("Sample [ booking  reference ]."))
        assertFalse(DraftFields.readyForEmail("Sample {{ booking_ref }}."))
        assertTrue(DraftFields.readyForEmail("Article [12] of the regulation [EU]."))
        assertTrue(DraftFields.readyForEmail("A note [see invoice] and {{literal}}."))
    }

    @Test
    fun safetyGateEnforcesConsentUnknownRetryAndFreshness() {
        val draft = loadRealCatalog()
        val p = draft.procedures.first { it.channel.channelType == "web_handoff" }
        val a = requireNotNull(draft.authorityById(p.authorityId))
        val draftTime = Instant.parse(draft.createdAt).plusSeconds(60)
        val token = ConsentToken.issue(a.officialUrl, "Example", emptyList(), draft.catalogVersion, draftTime.toString())
        val blocked = SubmissionSafetyGate.evaluate(
            HandoffRequest(p, a, a.officialUrl, "Sample", "Example", emptyList(), token, CaseState.APPROVED),
            draft, draftTime)
        assertEquals("REVIEW_REQUIRED", (blocked as HandoffDecision.Blocked).reasonCode)

        // Synthetic fixture only. No real procedure, address or source is approved.
        val now = Instant.parse("2026-12-26T12:00:00Z")
        val auth = AuthorityRecord("sample", "Δοκιμή", "Sample", "TEST", "test", "example.invalid",
            "https://example.invalid/", verifiedAt = "2026-12-26")
        val proc = ProcedureRecord("test", auth.id, "test", "test", "TEST", "Δοκιμή", "Test", "", "",
            channel = ChannelCapability("email_handoff", auth.officialUrl, "test@example.invalid", verifiedAt = "2026-12-26"),
            version = "1", status = "test", sourceIds = listOf("fixture"), reviewStatus = "reviewed", nextReview = "2027-01-15")
        val source = SourceRecord("fixture", "", "", auth.officialUrl, "Test", "2026-12-26", null,
            nextReview = "2027-01-15", reuseStatus = "fixture", reviewStatus = "reviewed", contentHash = "fixture")
        val catalog = CatalogPackage("1", "fixture", "2026-12-26T00:00:00Z", "2027-03-26T00:00:00Z",
            CatalogStatus.reviewed, listOf(source), listOf(auth), listOf(proc), emptyList(), emptyList())
        val consent = ConsentToken.issue("test@example.invalid", "Sample body", listOf("h1"), catalog.catalogVersion, now.toString())

        val ok = SubmissionSafetyGate.evaluate(
            HandoffRequest(proc, auth, "test@example.invalid", "Subject", "Sample body", listOf("h1"), consent, CaseState.APPROVED),
            catalog,
            now
        )
        assertTrue(ok is HandoffDecision.Approved)

        for (body in listOf(" ", "Request [FULL NAME]", "[ΟΝΟΜΑΤΕΠΩΝΥΜΟ]", "{{order_ref}}", "[summary]")) {
            val agreed = ConsentToken.issue("test@example.invalid", body, emptyList(), catalog.catalogVersion, now.toString())
            val result = SubmissionSafetyGate.evaluate(
                HandoffRequest(proc, auth, "test@example.invalid", "Subject", body, emptyList(), agreed, CaseState.APPROVED),
                catalog, now
            )
            assertEquals("DRAFT_INCOMPLETE", (result as HandoffDecision.Blocked).reasonCode)
        }

        val unknownRetry = SubmissionSafetyGate.evaluate(
            HandoffRequest(proc, auth, "test@example.invalid", "Subject", "Sample body", listOf("h1"), consent, CaseState.APPROVED, CaseState.UNKNOWN),
            catalog,
            now
        )
        assertEquals("PREVIOUS_STATE_UNKNOWN", (unknownRetry as HandoffDecision.Blocked).reasonCode)

        val tampered = SubmissionSafetyGate.evaluate(
            HandoffRequest(proc, auth, "test@example.invalid", "Subject", "TAMPERED", listOf("h1"), consent, CaseState.APPROVED),
            catalog,
            now
        )
        assertEquals("CONSENT_HASH_MISMATCH", (tampered as HandoffDecision.Blocked).reasonCode)

        val expired = SubmissionSafetyGate.evaluate(
            HandoffRequest(proc, auth, "test@example.invalid", "Subject", "Sample body", listOf("h1"), consent, CaseState.APPROVED),
            catalog,
            Instant.parse("2028-01-01T00:00:00Z")
        )
        assertEquals("CATALOG_EXPIRED", (expired as HandoffDecision.Blocked).reasonCode)
    }
}
