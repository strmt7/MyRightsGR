package gr.myrights.app.data

import android.content.Context
import com.google.crypto.tink.subtle.Ed25519Verify
import gr.myrights.app.BuildConfig
import gr.myrights.app.security.VaultStore
import gr.myrights.domain.CatalogManifest
import gr.myrights.domain.SourceRecord
import gr.myrights.domain.ProvisionNote
import gr.myrights.domain.validProvisions
import gr.myrights.domain.validExplanations
import java.net.URI
import gr.myrights.domain.CatalogPackage
import gr.myrights.rules.CatalogFreshnessGuard
import kotlinx.serialization.json.Json
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.util.Base64

internal object CatalogVerifier {
    val json = Json { ignoreUnknownKeys = true }

    private fun version(value: String): List<Int> {
        val fields = value.split('.')
        require(fields.size == 4 && fields.all { it.matches(Regex("[0-9]{1,9}")) })
        return fields.map { it.toInt() }
    }

    // A reference can open only the exact, packaged reading link for this ID.
    // Imported replacements stay text-only until the destination ships with the app.
    fun readingLink(source: SourceRecord, bundled: CatalogPackage): URI? {
        if (bundled.sourceById(source.id)?.url != source.url) return null
        return runCatching { URI(source.url) }.getOrNull()?.takeIf {
            it.scheme == "https" && !it.host.isNullOrBlank() && it.userInfo == null && it.port == -1
        }
    }

    // A replacement may not redirect a page button, even within a document.
    fun provisionLink(source: SourceRecord, note: ProvisionNote, bundled: CatalogPackage): URI? {
        val installed = bundled.sourceById(source.id) ?: return null
        if (note !in source.provisions || note !in installed.provisions ||
            source.contentHash != installed.contentHash || !source.validProvisions()) return null
        val link = readingLink(source, bundled) ?: return null
        return URI(link.toASCIIString().substringBefore('#') + "#page=" + note.page)
    }

    fun newer(candidate: String, current: String): Boolean {
        val a = version(candidate)
        val b = version(current)
        return a.indices.firstOrNull { a[it] != b[it] }?.let { a[it] > b[it] } ?: false
    }

    private fun verifySignature(publicKey: ByteArray, manifest: CatalogManifest) {
        require(manifest.keyId.matches(Regex("[a-zA-Z0-9_.-]{1,80}")))
        val signed = listOf(manifest.schemaVersion, manifest.catalogVersion, manifest.sha256,
            manifest.size, manifest.minAppVersion, manifest.keyId).joinToString("|")
        Ed25519Verify(publicKey).verify(Base64.getDecoder().decode(manifest.signature), signed.encodeToByteArray())
    }

    // The pin comes only from the installed APK. An expired bundle must still
    // allow its owner to import a fresh, signed replacement.
    fun importKey(pin: String, manifest: CatalogManifest): ByteArray? = runCatching {
        val encoded = pin.removeSuffix("\n")
        val key = Base64.getDecoder().decode(encoded)
        require(key.size == 32 && Base64.getEncoder().encodeToString(key) == encoded)
        require(manifest.keyId != "unsigned-draft")
        verifySignature(key, manifest)
        key
    }.getOrNull()

    fun verify(
        bytes: ByteArray, manifest: CatalogManifest, publicKey: ByteArray,
        minimum: String, appVersion: Int, now: Instant = Instant.now()
    ): CatalogPackage {
        require(bytes.size in 1..MAX_CATALOG && bytes.size.toLong() == manifest.size)
        require(manifest.schemaVersion == "1.0.0" && manifest.minAppVersion in 1..appVersion)
        require(newer(manifest.catalogVersion, minimum))
        require(manifest.sha256 == VaultStore.sha256Hex(bytes))
        verifySignature(publicKey, manifest)
        val catalog = json.decodeFromString<CatalogPackage>(bytes.decodeToString(throwOnInvalidSequence = true))
        require(catalog.catalogVersion == manifest.catalogVersion && catalog.schemaVersion == manifest.schemaVersion)
        require(catalog.createdAt == manifest.createdAt && catalog.expiresAt == manifest.expiresAt)
        require(!Instant.parse(catalog.createdAt).isAfter(now) && CatalogFreshnessGuard.isFresh(catalog, now))
        require(catalog.hasValidProvisions())
        require(catalog.procedures.isNotEmpty() && catalog.procedures.map { it.id }.distinct().size == catalog.procedures.size)
        val routingKeys = catalog.procedures.flatMap { it.predicates }.mapTo(hashSetOf()) { it.factKey }
        require(catalog.procedures.all { p ->
            p.advice.none { it.factKey in routingKeys } &&
            catalog.authorityById(p.authorityId) != null && p.sourceIds.isNotEmpty() &&
                p.sourceIds.all { catalog.sourceById(it) != null } &&
                p.readingSourceId in p.sourceIds && catalog.hasValidFormLimit(p) && catalog.hasValidWebDestination(p) &&
                p.validExplanations() && p.walkthrough?.isBoundTo(p.sourceIds, p.readingSourceId) != false &&
                (p.nextStepEl.isNullOrBlank() == p.nextStepEn.isNullOrBlank()) &&
                (!p.nextStepEn.isNullOrBlank() || p.deadlineRule != null) &&
                (p.deadlineRule?.let { it.sourceIds.isNotEmpty() && p.sourceIds.containsAll(it.sourceIds) } ?: true) &&
                (p.templateId?.let { id ->
                    catalog.templates.singleOrNull { it.id == id }?.sourceIds?.let {
                        it.isNotEmpty() && p.sourceIds.containsAll(it)
                    } == true
                } ?: true)
        })
        return catalog
    }

    const val MAX_CATALOG = 8 * 1024 * 1024
    const val MAX_MANIFEST = 16 * 1024
}

class CatalogRepository(private val context: Context) {
    private val importKey by lazy {
        val pin = try {
            context.assets.open("catalog_public.b64").bufferedReader(Charsets.US_ASCII).use { it.readText() }
        } catch (_: java.io.IOException) {
            return@lazy null
        }
        CatalogVerifier.importKey(pin, bundled.second)
    }
    val canImport get() = importKey != null
    private val installed = File(context.filesDir, "signed-catalog.bin")
    private val bundled by lazy {
        val manifest = context.assets.open("catalog_manifest.json").bufferedReader().use {
            CatalogVerifier.json.decodeFromString<CatalogManifest>(it.readText())
        }
        val bytes = context.assets.open("catalog.json").use { it.readBytes() }
        require(manifest.size == bytes.size.toLong() && manifest.sha256 == VaultStore.sha256Hex(bytes))
        val catalog = CatalogVerifier.json.decodeFromString<CatalogPackage>(bytes.decodeToString())
        require(catalog.catalogVersion == manifest.catalogVersion)
        catalog to manifest
    }

    private fun verified(bytes: ByteArray, meta: ByteArray, minimum: String, appVersion: Int): Pair<CatalogPackage, CatalogManifest> {
        val key = requireNotNull(importKey)
        val manifest = CatalogVerifier.json.decodeFromString<CatalogManifest>(meta.decodeToString())
        return CatalogVerifier.verify(bytes, manifest, key, minimum, appVersion) to manifest
    }

    private fun current(): Pair<CatalogPackage, CatalogManifest> {
        if (!canImport || !installed.exists()) return bundled
        return runCatching {
            DataInputStream(installed.inputStream()).use { input ->
                val length = input.readInt()
                require(length in 1..CatalogVerifier.MAX_MANIFEST)
                val meta = ByteArray(length).also(input::readFully)
                val size = installed.length() - length - 4
                require(size in 1..CatalogVerifier.MAX_CATALOG.toLong())
                val bytes = ByteArray(size.toInt()).also(input::readFully)
                val active = verified(bytes, meta, bundled.first.catalogVersion, BuildConfig.VERSION_CODE)
                val latest = context.getSharedPreferences("catalog_versions", Context.MODE_PRIVATE).getString("latest", null)
                require(latest == null || !CatalogVerifier.newer(latest, active.first.catalogVersion))
                active
            }
        }.getOrElse { bundled }
    }

    internal fun provisionLink(source: SourceRecord, note: ProvisionNote) =
        CatalogVerifier.provisionLink(source, note, bundled.first)

    internal fun readingLink(source: SourceRecord) = CatalogVerifier.readingLink(source, bundled.first)

    fun loadActiveCatalog(): CatalogPackage = current().first
    fun loadActiveManifest(): CatalogManifest = current().second

    // The update must report a failed synchronous version write.
    @Suppress("UseKtx")
    @Synchronized
    fun importSignedCatalog(catalogBytes: ByteArray, manifestBytes: ByteArray, currentAppVersionCode: Int): Result<CatalogPackage> =
        runCatching {
            check(canImport)
            require(manifestBytes.size in 1..CatalogVerifier.MAX_MANIFEST)
            val minimum = current().first.catalogVersion
            val floor = context.getSharedPreferences("catalog_versions", Context.MODE_PRIVATE)
            floor.getString("latest", null)?.let { latest ->
                val manifest = CatalogVerifier.json.decodeFromString<CatalogManifest>(manifestBytes.decodeToString())
                require(CatalogVerifier.newer(manifest.catalogVersion, latest))
            }
            val (catalog, _) = verified(catalogBytes, manifestBytes, minimum, minOf(currentAppVersionCode, BuildConfig.VERSION_CODE))
            val temp = File.createTempFile("catalog", ".tmp", context.filesDir)
            try {
                temp.outputStream().use { file ->
                    val output = DataOutputStream(file)
                    output.writeInt(manifestBytes.size)
                    output.write(manifestBytes)
                    output.write(catalogBytes)
                    output.flush()
                    file.fd.sync()
                }
                Files.move(temp.toPath(), installed.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                check(floor.edit().putString("latest", catalog.catalogVersion).commit())
                catalog
            } finally {
                temp.delete()
            }
        }
}
