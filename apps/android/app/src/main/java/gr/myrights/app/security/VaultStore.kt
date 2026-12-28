package gr.myrights.app.security

import android.content.Context
import androidx.core.content.edit
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import gr.myrights.domain.CaseRecord
import gr.myrights.domain.CaseState
import gr.myrights.domain.EvidenceItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID

internal class VaultChanged(val latest: List<CaseRecord>) : IllegalStateException("Vault changed")

/**
 * Tink AES-256-GCM for case records and evidence in the app vault.
 * The keyset uses an Android Keystore master key. Hardware support varies by device.
 * Files exported to a provider are outside the vault.
 */
class VaultStore(private val context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val vaultFile = File(context.filesDir, "cases_vault.enc")
    private val evidenceDir = File(context.filesDir, "evidence_vault").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("myrights_prefs", Context.MODE_PRIVATE)
    private val associatedData = "myrightsgr-vault-v1".toByteArray(Charsets.UTF_8)

    private var key = newKey()
    private val aead: Aead get() = key.value

    private fun newKey() = lazy {
        AeadConfig.register()
        val keysetHandle = AndroidKeysetManager.Builder()
            .withSharedPref(context, "myrights_keyset", "myrights_keyset_prefs")
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri("android-keystore://myrights_master_key")
            .build()
            .keysetHandle
        keysetHandle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }

    fun loadCases(): List<CaseRecord> = synchronized(vaultLock) {
        if (!vaultFile.exists()) return@synchronized emptyList()
        val plaintext = aead.decrypt(vaultFile.readBytes(), associatedData)
        json.decodeFromString<List<CaseRecord>>(plaintext.decodeToString())
    }

    // Creation uses the displayed active-case count. Erasure covers the whole vault.
    // Both must be confirmed against the complete snapshot used to make the decision.
    private fun requireCurrent(expected: List<CaseRecord>): List<CaseRecord> {
        val current = loadCases()
        if (current != expected) throw VaultChanged(current)
        return current
    }

    internal fun addCase(expected: List<CaseRecord>, added: CaseRecord): List<CaseRecord> = synchronized(vaultLock) {
        val previous = requireCurrent(expected)
        require(previous.none { it.id == added.id })
        writeCases(previous, listOf(added) + previous)
    }

    /** Compare the complete case the editor saw. A null replacement removes this case only. */
    internal fun replaceCase(expected: CaseRecord, replacement: CaseRecord?): List<CaseRecord> = synchronized(vaultLock) {
        require(replacement == null || replacement.id == expected.id)
        val previous = loadCases()
        if (previous.singleOrNull { it.id == expected.id } != expected) throw VaultChanged(previous)
        // Archiving is final. A user may still explicitly delete the archived copy.
        require(replacement == null || expected.state != CaseState.CLOSED)
        val updated = previous.mapNotNull { if (it.id == expected.id) replacement else it }
        writeCases(previous, updated)
    }

    private fun writeCases(previous: List<CaseRecord>, cases: List<CaseRecord>): List<CaseRecord> {
        val prior = previous.flatMap { it.evidence }.mapTo(mutableSetOf()) { it.encryptedFileName }
        val kept = cases.flatMap { it.evidence }.mapTo(mutableSetOf()) { it.encryptedFileName }
        // An intervening erase may have removed a pending attachment before its commit.
        for (name in kept - prior) check(isLocalName(name) && File(evidenceDir, name).isFile)
        val encrypted = aead.encrypt(json.encodeToString(cases).encodeToByteArray(), associatedData)
        val tmp = File.createTempFile("cases_", ".tmp", context.filesDir)
        try {
            tmp.outputStream().use { it.write(encrypted); it.fd.sync() }
            Files.move(tmp.toPath(), vaultFile.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            tmp.delete()
        }
        for (name in prior - kept) if (isLocalName(name)) File(evidenceDir, name).delete()
        return cases
    }

    private fun isLocalName(name: String) = name.matches(Regex("[a-f0-9-]{36}[.]enc"))

    private fun InputStream.readItem(): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            require(count > 0 && output.size() + count <= PortableBackup.MAX_ITEM)
            output.write(buffer, 0, count)
        }
        require(output.size() > 0)
        return output.toByteArray()
    }

    private fun writeEvidence(bytes: ByteArray, sha: String): String = synchronized(vaultLock) {
        val encrypted = aead.encrypt(bytes, sha.encodeToByteArray())
        val file = File(evidenceDir, "${UUID.randomUUID()}.enc")
        try {
            file.outputStream().use { out -> out.write(encrypted); out.fd.sync() }
            file.name
        } catch (failure: Exception) {
            file.delete()
            throw failure
        }
    }

    private fun discardUnreferenced(item: EvidenceItem) = synchronized(vaultLock) {
        if (!isLocalName(item.encryptedFileName)) return@synchronized
        if (loadCases().any { row -> row.evidence.any { it.encryptedFileName == item.encryptedFileName } }) return@synchronized
        val file = File(evidenceDir, item.encryptedFileName)
        check(!file.exists() || file.delete())
    }

    /** Stage on I/O, commit through the owning case, clean up after rejection or cancellation. */
    internal suspend fun attach(
        prepare: () -> Result<EvidenceItem>,
        commit: (EvidenceItem) -> Boolean
    ): Boolean {
        var staged: EvidenceItem? = null
        var accepted = false
        try {
            // Assign before returning to the UI dispatcher, even if it is cancelled meanwhile.
            withContext(Dispatchers.IO) { staged = prepare().getOrThrow() }
            accepted = commit(requireNotNull(staged))
            return accepted
        } finally {
            if (!accepted) staged?.let { item ->
                withContext(NonCancellable + Dispatchers.IO) { discardUnreferenced(item) }
            }
        }
    }

    fun importEvidence(uri: Uri, displayName: String, mimeType: String): Result<EvidenceItem> = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readItem() }
            ?: error("Could not read selected file.")
        val sha = sha256Hex(bytes)
        val fileName = writeEvidence(bytes, sha)
        EvidenceItem(
            id = UUID.randomUUID().toString(),
            displayName = displayName,
            mimeType = mimeType,
            encryptedFileName = fileName,
            sha256 = sha,
            isRedactedCopy = false,
            addedAtIso = Instant.now().toString()
        )
    }

    fun readEvidenceBytes(item: EvidenceItem): ByteArray? = runCatching {
        require(isLocalName(item.encryptedFileName))
        val file = File(evidenceDir, item.encryptedFileName)
        if (!file.exists()) return@runCatching null
        aead.decrypt(file.readBytes(), item.sha256.toByteArray(Charsets.UTF_8))
    }.getOrNull()

    /**
     * Copy-safe image redaction: leaves original encrypted evidence untouched and writes a
     * separate encrypted PNG copy with opaque black rectangles burned into the pixels.
     */
    fun saveRedactedCopy(
        originalItem: EvidenceItem,
        sourceBitmap: Bitmap,
        normalizedBoxes: List<RectF>
    ): Result<EvidenceItem> = runCatching {
        require(normalizedBoxes.isNotEmpty() && normalizedBoxes.all {
            it.left >= 0 && it.top >= 0 && it.right <= 1 && it.bottom <= 1 && it.width() > 0 && it.height() > 0
        })
        val copy = sourceBitmap.copy(Bitmap.Config.ARGB_8888, true)
        val bytes = try {
            val canvas = Canvas(copy)
            val paint = Paint().apply {
                color = Color.BLACK
                style = Paint.Style.FILL
                isAntiAlias = false
            }
            normalizedBoxes.forEach { norm ->
                // Cover every pixel touched by the selection, including subpixel edges.
                val rect = RectF(
                    kotlin.math.floor(norm.left * copy.width),
                    kotlin.math.floor(norm.top * copy.height),
                    kotlin.math.ceil(norm.right * copy.width),
                    kotlin.math.ceil(norm.bottom * copy.height)
                )
                canvas.drawRect(rect, paint)
            }
            val baos = ByteArrayOutputStream()
            check(copy.compress(Bitmap.CompressFormat.PNG, 100, baos))
            require(baos.size() <= PortableBackup.MAX_ITEM)
            baos.toByteArray()
        } finally {
            copy.recycle()
        }
        val sha = sha256Hex(bytes)
        val fileName = writeEvidence(bytes, sha)

        EvidenceItem(
            id = UUID.randomUUID().toString(),
            displayName = "REDACTED_${originalItem.displayName.substringBeforeLast('.')}.png",
            mimeType = "image/png",
            encryptedFileName = fileName,
            sha256 = sha,
            isRedactedCopy = true,
            originalEvidenceId = originalItem.id,
            addedAtIso = Instant.now().toString()
        )
    }

    fun exportBackup(output: OutputStream, password: CharArray) = synchronized(vaultLock) {
        PortableBackup.write(output, password, loadCases()) { requireNotNull(readEvidenceBytes(it)) }
    }

    fun restoreBackup(input: InputStream, password: CharArray): List<CaseRecord> = synchronized(vaultLock) {
        val current = loadCases()
        val staged = mutableListOf<File>()
        try {
            val restored = PortableBackup.read(input, password) { item, bytes ->
                val file = File(evidenceDir, "${UUID.randomUUID()}.enc")
                staged.add(file)
                val encrypted = aead.encrypt(bytes, item.sha256.encodeToByteArray())
                file.outputStream().use { it.write(encrypted); it.fd.sync() }
                file.name
            }
            val existing = current.mapTo(mutableSetOf()) { it.id }
            val existingEvidence = current.flatMap { it.evidence }.mapTo(mutableSetOf()) { it.id }
            require(restored.none { it.id in existing || it.evidence.any { e -> e.id in existingEvidence } })
            val merged = restored + current
            writeCases(current, merged)
            staged.clear()
            merged
        } finally {
            staged.forEach { it.delete() }
        }
    }

    // A data reset must cover every app-owned directory, the Keystore, grants,
    // notifications, jobs and runtime permissions. Let Android own that operation.
    // Keep the snapshot check and request under the same lock as case edits.
    internal fun requestAppReset(
        expected: List<CaseRecord>,
        request: () -> Boolean = {
            context.getSystemService(android.app.ActivityManager::class.java).clearApplicationUserData()
        }
    ) = synchronized(vaultLock) {
        requireCurrent(expected)
        request()
    }

    // Only the disposable vault fixtures use this narrower cleanup. They must
    // be able to keep running in-process and must never reset a real installation.
    @androidx.annotation.VisibleForTesting
    // The Boolean result of a synchronous preference commit matters during erasure.
    @Suppress("UseKtx")
    internal fun deleteAllLocalData(expected: List<CaseRecord>) = synchronized(vaultLock) {
        check(gr.myrights.app.BuildConfig.DEBUG && context.packageName.endsWith(".debug"))
        requireCurrent(expected)
        check(!vaultFile.exists() || vaultFile.delete())
        evidenceDir.listFiles()?.forEach { check(it.delete()) }
        context.filesDir.listFiles()?.filter { it.name.startsWith("cases_") && it.name.endsWith(".tmp") }
            ?.forEach { check(it.delete()) }
        File(context.cacheDir, "exports").listFiles()?.filter { it.isFile }?.forEach { check(it.delete()) }
        check(prefs.edit().clear().commit())
        check(context.getSharedPreferences("myrights_keyset_prefs", Context.MODE_PRIVATE).edit().clear().commit())
        key = newKey()
        KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry("myrights_master_key") }
        androidx.work.WorkManager.getInstance(context).cancelAllWork()
        context.getSystemService(android.app.NotificationManager::class.java).cancelAll()
    }

    internal fun crashChoice() = prefs.getString("crash_choice", null)
    @Suppress("UseKtx")
    internal fun saveCrashChoice(value: String?) = prefs.edit().putString("crash_choice", value).commit()

    fun isProCached(): Boolean = prefs.getBoolean("pro_unlocked_cache", false)
    fun setProCached(unlocked: Boolean) = prefs.edit { putBoolean("pro_unlocked_cache", unlocked) }

    companion object {
        // All stores in this app process point at the same files, including across activities.
        private val vaultLock = Any()

        fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
