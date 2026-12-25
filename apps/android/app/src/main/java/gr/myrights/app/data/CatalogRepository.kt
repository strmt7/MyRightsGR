package gr.myrights.app.data

import android.content.Context
import android.util.Base64
import com.google.crypto.tink.subtle.Ed25519Verify
import gr.myrights.domain.CatalogManifest
import gr.myrights.domain.CatalogPackage
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

class CatalogRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val importedCatalogFile = File(context.filesDir, "catalog_imported.json")
    private val importedManifestFile = File(context.filesDir, "catalog_imported_manifest.json")

    /**
     * Placeholder for the offline Ed25519 catalog-signing public key (32 raw bytes, base64).
     * Private key stays STRICTLY offline and is NEVER committed to Git or bundled in the APK.
     * Until the owner provisions a live keypair, manual signed imports fail closed!
     */
    private val pinnedPublicKeyBase64: String? = null

    fun loadActiveCatalog(): CatalogPackage {
        if (importedCatalogFile.exists() && importedManifestFile.exists()) {
            runCatching {
                return json.decodeFromString(CatalogPackage.serializer(), importedCatalogFile.readText(Charsets.UTF_8))
            }
        }
        val assetText = context.assets.open("catalog.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        return json.decodeFromString(CatalogPackage.serializer(), assetText)
    }

    fun loadActiveManifest(): CatalogManifest? {
        if (importedManifestFile.exists()) {
            runCatching {
                return json.decodeFromString(CatalogManifest.serializer(), importedManifestFile.readText(Charsets.UTF_8))
            }
        }
        return runCatching {
            val text = context.assets.open("catalog_manifest.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            json.decodeFromString(CatalogManifest.serializer(), text)
        }.getOrNull()
    }

    /**
     * Verifies SHA-256 hash, size, anti-rollback version, and Ed25519 signature before atomic install.
     * Fails closed when no pinned public key is configured (no unverified catalog swaps!).
     */
    fun importSignedCatalog(catalogBytes: ByteArray, manifestBytes: ByteArray, currentAppVersionCode: Int): Result<CatalogPackage> {
        val pubB64 = pinnedPublicKeyBase64
            ?: return Result.failure(IllegalStateException("No pinned Ed25519 public key configured for catalog imports yet."))

        return runCatching {
            val manifest = json.decodeFromString(CatalogManifest.serializer(), manifestBytes.toString(Charsets.UTF_8))
            if (currentAppVersionCode < manifest.minAppVersion) {
                error("App update required (minAppVersion=${manifest.minAppVersion}).")
            }
            val sha = sha256Hex(catalogBytes)
            if (!sha.equals(manifest.sha256, ignoreCase = true)) {
                error("SHA-256 mismatch.")
            }
            if (catalogBytes.size.toLong() != manifest.size) {
                error("Catalog byte size mismatch.")
            }

            // Anti-rollback protection against downgrades
            val current = loadActiveCatalog()
            if (manifest.catalogVersion < current.catalogVersion) {
                error("Rollback blocked: ${manifest.catalogVersion} < ${current.catalogVersion}.")
            }

            // Verify Ed25519 signature via Google Tink (Apache-2.0)
            val pubBytes = Base64.decode(pubB64, Base64.DEFAULT)
            val verifier = Ed25519Verify(pubBytes)
            val signingInput = "${manifest.schemaVersion}|${manifest.catalogVersion}|$sha|${catalogBytes.size}".toByteArray(Charsets.UTF_8)
            val sigBytes = Base64.decode(manifest.signature, Base64.DEFAULT)
            verifier.verify(sigBytes, signingInput)

            // Parse & validate before atomic move
            val parsed = json.decodeFromString(CatalogPackage.serializer(), catalogBytes.toString(Charsets.UTF_8))
            val tmpCatalog = File(context.filesDir, "catalog_imported.json.tmp")
            val tmpManifest = File(context.filesDir, "catalog_imported_manifest.json.tmp")
            tmpCatalog.writeBytes(catalogBytes)
            tmpManifest.writeBytes(manifestBytes)
            if (!tmpCatalog.renameTo(importedCatalogFile)) {
                tmpCatalog.copyTo(importedCatalogFile, overwrite = true)
                tmpCatalog.delete()
            }
            if (!tmpManifest.renameTo(importedManifestFile)) {
                tmpManifest.copyTo(importedManifestFile, overwrite = true)
                tmpManifest.delete()
            }
            parsed
        }
    }

    fun resetToBundledCatalog() {
        importedCatalogFile.delete()
        importedManifestFile.delete()
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
