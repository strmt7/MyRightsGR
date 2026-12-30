package gr.myrights.app.data

import com.google.crypto.tink.subtle.Ed25519Sign
import gr.myrights.app.security.VaultStore
import gr.myrights.domain.CatalogManifest
import org.junit.Assert.*
import gr.myrights.app.ui.Request
import gr.myrights.app.ui.guideReply
import gr.myrights.domain.CatalogPackage
import gr.myrights.rules.ReviewPolicy
import org.junit.Test
import java.io.File
import java.time.Instant
import java.util.Base64

class CatalogVerifierTest {
    @Test fun numericRevisionOrdering() {
        assertTrue(CatalogVerifier.newer("2026.12.24.10", "2026.12.24.9"))
        assertFalse(CatalogVerifier.newer("2026.12.24.09", "2026.12.24.9"))
        assertFalse(CatalogVerifier.newer("2026.01.01.10", "2026.12.24.9"))
        assertThrows(IllegalArgumentException::class.java) { CatalogVerifier.newer("invalid", "2026.12.24.9") }
    }

    @Test fun verifiesSignedContentsAndManifestBeforeUse() {
        val assets = File("src/main/assets")
        val bytes = File(assets, "catalog.json").readBytes()
        val manifest = CatalogVerifier.json.decodeFromString<CatalogManifest>(File(assets, "catalog_manifest.json").readText())
        val keys = Ed25519Sign.KeyPair.newKeyPair()
        fun sign(m: CatalogManifest): CatalogManifest {
            val text = listOf(m.schemaVersion, m.catalogVersion, VaultStore.sha256Hex(bytes), bytes.size,
                m.minAppVersion, "fixture").joinToString("|")
            return m.copy(keyId = "fixture", signature = Base64.getEncoder().encodeToString(
                Ed25519Sign(keys.privateKey).sign(text.encodeToByteArray())))
        }
        val signed = sign(manifest)
        val pin = Base64.getEncoder().encodeToString(keys.publicKey) + "\n"
        assertArrayEquals(keys.publicKey, CatalogVerifier.importKey(pin, signed))
        assertNull(CatalogVerifier.importKey(pin, signed.copy(keyId = "unsigned-draft")))
        assertNull(CatalogVerifier.importKey("", signed))
        assertNull(CatalogVerifier.importKey(pin + "extra", signed))
        assertNull(CatalogVerifier.importKey(pin, signed.copy(sha256 = "0".repeat(64))))
        val unrelated = Base64.getEncoder().encodeToString(Ed25519Sign.KeyPair.newKeyPair().publicKey)
        assertNull(CatalogVerifier.importKey(unrelated, signed))
        fun check(m: CatalogManifest, data: ByteArray = bytes, floor: String = "2026.12.24.0",
                  appVersion: Int = gr.myrights.app.BuildConfig.VERSION_CODE) =
            CatalogVerifier.verify(data, m, keys.publicKey, floor, appVersion, Instant.parse(manifest.createdAt).plusSeconds(60))
        assertTrue(manifest.minAppVersion >= 5)
        assertThrows(IllegalArgumentException::class.java) { check(signed, appVersion = manifest.minAppVersion - 1) }
        assertEquals(manifest.catalogVersion, check(signed).catalogVersion)
        assertThrows(Exception::class.java) { check(signed, floor = signed.catalogVersion) }
        assertThrows(Exception::class.java) { check(signed.copy(minAppVersion = manifest.minAppVersion - 1)) }
        assertThrows(Exception::class.java) { check(signed.copy(signature = "AAAA")) }
        assertThrows(Exception::class.java) { check(signed, bytes.clone().also { it[1] = 0 }) }
        assertThrows(Exception::class.java) { check(sign(manifest.copy(catalogVersion = "2026.12.24.2"))) }
    }

    private val catalog by lazy {
        CatalogVerifier.json.decodeFromString<CatalogPackage>(File("src/main/assets/catalog.json").readText())
    }

    @Test fun guidePagesAreBoundToTheBundledEditionAndCannotReplaceWebForms() {
        val p = requireNotNull(catalog.procedureById("proc_ferry_cancel"))
        val walk = requireNotNull(p.walkthrough)
        val link = walk.items.single { it.linkArticle == "18" }
        val source = requireNotNull(catalog.sourceById(requireNotNull(link.linkId)))
        val note = source.provisions.single { it.article == link.linkArticle }
        fun withItem(other: gr.myrights.domain.GuideStep) =
            p.copy(walkthrough = walk.copy(items = walk.items.map { if (it == link) other else it }))
        assertTrue(catalog.hasValidWalkthrough(p))
        assertFalse(catalog.hasValidWalkthrough(withItem(link.copy(linkId = null))))
        assertFalse(catalog.hasValidWalkthrough(withItem(link.copy(linkArticle = "35"))))
        assertFalse(catalog.hasValidWalkthrough(withItem(link.copy(linkArticle = "8"))))
        val samePage = link.copy(textEl = "Άφιξη", textEn = "Arrival", linkArticle = "19")
        assertFalse(catalog.hasValidWalkthrough(p.copy(walkthrough = walk.copy(items = walk.items + samePage))))
        val changed = note.copy(page = note.page + 1)
        assertNull(CatalogVerifier.provisionLink(source.copy(provisions = listOf(changed)), changed, catalog))
        val action = p.copy(channel = p.channel.copy(channelType = "web_handoff", officialUrl = source.url,
            summaryLimit = 200))
        assertFalse(catalog.hasValidFormLimit(action))
    }

    @Test fun everyGuideHasFollowUpReadingAndConsistentEvidence() {
        val now = Instant.parse(catalog.createdAt).plusSeconds(120)
        catalog.procedures.forEach { p ->
            assertTrue(p.id, ReviewPolicy.currentGuidance(catalog, p, now))
            assertTrue(p.id, p.readingSourceId in p.sourceIds)
            assertNotNull(p.id, catalog.sourceById(requireNotNull(p.readingSourceId)))
            assertTrue(p.id, p.evidenceChecklistEn.isNotEmpty() && p.evidenceChecklistEl.isNotEmpty())
            assertTrue(p.id, p.sourceIds.any { id ->
                catalog.sourceById(id)?.reuseStatus == "public_domain_statute_reference"
            })
            assertTrue(p.id, !p.nextStepEl.isNullOrBlank() && p.nextStepEl != p.summaryEl)
            assertTrue(p.id, !p.nextStepEn.isNullOrBlank() && p.nextStepEn != p.summaryEn)
            p.walkthrough?.let { walk ->
                assertTrue(p.id, walk.isBoundTo(p.sourceIds, p.readingSourceId))
                assertTrue(p.id, catalog.hasValidWalkthrough(p))
                walk.items.filter { it.linkArticle != null }.forEach { step ->
                    val source = requireNotNull(catalog.sourceById(requireNotNull(step.linkId)))
                    val note = source.provisions.single { it.article == step.linkArticle }
                    val url = requireNotNull(CatalogVerifier.provisionLink(source, note, catalog))
                    assertEquals("page=" + note.page, url.fragment)
                    assertTrue(p.id, p.id in note.guideIds)
                }
                walk.items.mapNotNull { it.linkId }.forEach { id ->
                    val source = requireNotNull(catalog.sourceById(id))
                    assertNotNull(id, CatalogVerifier.readingLink(source, catalog))
                }
            }
            p.templateId?.let { assertTrue(p.id, p.sourceIds.containsAll(requireNotNull(catalog.templateById(it)).sourceIds)) }
            p.deadlineRule?.let { assertTrue(p.id, it.sourceIds.isNotEmpty() && p.sourceIds.containsAll(it.sourceIds)) }
            if (catalog.status.name == "draft") {
                assertNull(p.id, ReviewPolicy.deadline(catalog, p, now))
                assertFalse(p.id, ReviewPolicy.handoff(catalog, p, now))
            }
        }
    }

    @Test fun anInstructionCannotBorrowAnotherStepsSourceOrSmuggleAnUnlistedLink() {
        val p = requireNotNull(catalog.procedureById("proc_ydom_municipality_env"))
        val walk = requireNotNull(p.walkthrough)
        assertTrue(walk.alternatives)
        val head = walk.items.first()
        for (changed in listOf(head.copy(sourceIds = emptyList()), head.copy(sourceIds = listOf("unlisted")),
            head.copy(linkId = "unlisted"), head.copy(textEl = " "), head.copy(textEn = "https://example.org"),
            head.copy(textEl = walk.items.last().textEl), head.copy(linkId = null))) {
            assertFalse(walk.copy(items = listOf(changed) + walk.items.drop(1)).isBoundTo(p.sourceIds, p.readingSourceId))
        }
        assertFalse(walk.copy(items = listOf(head)).isBoundTo(p.sourceIds, p.readingSourceId))
        assertTrue(walk.items.mapNotNull { it.linkId }.containsAll(listOf(
            "src_regional_environment", "src_police_quiet_hours", requireNotNull(p.readingSourceId))))
    }

    @Test fun appealInformationNeverUsesAGenericLetterOrASingleFixedInterval() {
        for (id in listOf("proc_aade_ded_appeal", "proc_efka_tde_objection")) {
            val p = requireNotNull(catalog.procedureById(id))
            assertNull(p.templateId)
            assertEquals("information_only", p.channel.channelType)
            assertNull(requireNotNull(p.deadlineRule).amount)
        }
    }

    @Test fun followUpDiffersFromSummaryAndStaleGuidanceDoesNotQuoteTimeLimits() {
        val now = Instant.now()
        val p = requireNotNull(catalog.procedureById("proc_aade_ded_appeal")).copy(nextReview = "2099-01-01")
        val fresh = catalog.copy(procedures = listOf(p), createdAt = now.minusSeconds(30).toString(),
            expiresAt = now.plusSeconds(600).toString(),
            sources = catalog.sources.map { it.copy(nextReview = "2099-01-01", effectiveFrom = null) })
        val walk = requireNotNull(p.walkthrough)
        val el = guideReply(p, fresh, true, Request.Next)
        val en = guideReply(p, fresh, false, Request.Next)
        walk.items.forEachIndexed { index, item ->
            assertTrue(el.contains("${index + 1}. ${item.textEl}"))
            assertTrue(en.contains("${index + 1}. ${item.textEn}"))
        }
        val legacy = p.copy(walkthrough = null)
        val older = fresh.copy(procedures = listOf(legacy))
        assertEquals(p.nextStepEl, guideReply(legacy, older, true, Request.Next))
        assertEquals(p.nextStepEn, guideReply(legacy, older, false, Request.Next))
        assertNotEquals(p.summaryEl, guideReply(p, fresh, true, Request.Next))
        assertTrue(guideReply(p, fresh, true, Request.Deadline).contains("31 Αυγούστου"))
        val expired = fresh.copy(expiresAt = now.minusSeconds(1).toString())
        assertFalse(guideReply(p, expired, true, Request.Deadline).contains("31 Αυγούστου"))
        val overdue = fresh.copy(sources = fresh.sources.map { it.copy(nextReview = "2001-01-01") })
        assertFalse(guideReply(p, overdue, false, Request.Deadline).contains("60 days"))
        for (blocked in listOf(expired, overdue)) {
            assertFalse(guideReply(p, blocked, true, Request.Next).contains(walk.items.first().textEl))
            assertFalse(guideReply(p, blocked, false, Request.Next).contains(walk.items.last().textEn))
        }
    }

    @Test fun onlyUnchangedPackagedReferencesOpen() {
        for (source in catalog.sources) {
            assertEquals(source.id, source.url, CatalogVerifier.readingLink(source, catalog)?.toASCIIString())
            assertNull(CatalogVerifier.readingLink(source.copy(url = source.url + "different"), catalog))
            assertNull(CatalogVerifier.readingLink(source.copy(id = "unknown"), catalog))
        }
    }
}
