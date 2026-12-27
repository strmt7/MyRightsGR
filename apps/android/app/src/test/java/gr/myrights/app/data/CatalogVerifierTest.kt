package gr.myrights.app.data

import com.google.crypto.tink.subtle.Ed25519Sign
import gr.myrights.app.security.VaultStore
import gr.myrights.domain.CatalogManifest
import org.junit.Assert.*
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
        fun check(m: CatalogManifest, data: ByteArray = bytes, floor: String = "2026.12.24.0") =
            CatalogVerifier.verify(data, m, keys.publicKey, floor, 2, Instant.parse(manifest.createdAt).plusSeconds(60))
        assertEquals(manifest.catalogVersion, check(signed).catalogVersion)
        assertThrows(Exception::class.java) { check(signed, floor = signed.catalogVersion) }
        assertThrows(Exception::class.java) { check(signed.copy(minAppVersion = 2)) }
        assertThrows(Exception::class.java) { check(signed.copy(signature = "AAAA")) }
        assertThrows(Exception::class.java) { check(signed, bytes.clone().also { it[1] = 0 }) }
        assertThrows(Exception::class.java) { check(sign(manifest.copy(catalogVersion = "2026.12.24.2"))) }
    }

    @Test fun onlyUnchangedPackagedReferencesOpen() {
        val catalog = CatalogVerifier.json.decodeFromString<gr.myrights.domain.CatalogPackage>(
            File("src/main/assets/catalog.json").readText())
        for (source in catalog.sources) {
            assertEquals(source.id, source.url, CatalogVerifier.readingLink(source, catalog)?.toASCIIString())
            assertNull(CatalogVerifier.readingLink(source.copy(url = source.url + "different"), catalog))
            assertNull(CatalogVerifier.readingLink(source.copy(id = "unknown"), catalog))
        }
    }
}
