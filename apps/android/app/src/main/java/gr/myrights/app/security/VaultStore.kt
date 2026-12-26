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
import gr.myrights.domain.EvidenceItem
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

/**
 * Hardware-backed Android Keystore AES-256-GCM vault (Google Tink, Apache-2.0).
 * Zero plaintext case data or evidence attachments are ever written to disk.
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

    @Synchronized
    fun loadCases(): List<CaseRecord> {
        if (!vaultFile.exists()) return emptyList()
        val plaintext = aead.decrypt(vaultFile.readBytes(), associatedData)
        return json.decodeFromString<List<CaseRecord>>(plaintext.decodeToString())
    }

    @Synchronized
    fun saveCases(cases: List<CaseRecord>) {
        val previous = loadCases()
        val encrypted = aead.encrypt(json.encodeToString(cases).encodeToByteArray(), associatedData)
        val tmp = File.createTempFile("cases_", ".tmp", context.filesDir)
        try {
            tmp.outputStream().use { it.write(encrypted); it.fd.sync() }
            Files.move(tmp.toPath(), vaultFile.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            tmp.delete()
        }
        val kept = cases.flatMap { it.evidence }.mapTo(mutableSetOf()) { it.encryptedFileName }
        previous.flatMap { it.evidence }.filter { it.encryptedFileName !in kept }.forEach {
            if (isLocalName(it.encryptedFileName)) File(evidenceDir, it.encryptedFileName).delete()
        }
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

    @Synchronized
    fun importEvidence(uri: Uri, displayName: String, mimeType: String): Result<EvidenceItem> = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readItem() }
            ?: error("Could not read selected file.")
        val sha = sha256Hex(bytes)
        val fileName = "${UUID.randomUUID()}.enc"
        val out = File(evidenceDir, fileName)
        out.writeBytes(aead.encrypt(bytes, sha.toByteArray(Charsets.UTF_8)))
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
                val rect = RectF(
                    norm.left * copy.width,
                    norm.top * copy.height,
                    norm.right * copy.width,
                    norm.bottom * copy.height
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
        val fileName = "${UUID.randomUUID()}.enc"
        File(evidenceDir, fileName).writeBytes(aead.encrypt(bytes, sha.toByteArray(Charsets.UTF_8)))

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

    @Synchronized
    fun exportBackup(output: OutputStream, password: CharArray) {
        PortableBackup.write(output, password, loadCases()) { requireNotNull(readEvidenceBytes(it)) }
    }

    @Synchronized
    fun restoreBackup(input: InputStream, password: CharArray): List<CaseRecord> {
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
            saveCases(merged)
            staged.clear()
            return merged
        } finally {
            staged.forEach { it.delete() }
        }
    }

    // The Boolean result of a synchronous preference commit matters during erasure.
    @Suppress("UseKtx")
    @Synchronized
    fun deleteAllLocalData() {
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

    fun isOnboardingAccepted(): Boolean = prefs.getBoolean("onboarding_accepted", false)
    fun setOnboardingAccepted(accepted: Boolean) = prefs.edit { putBoolean("onboarding_accepted", accepted) }

    fun isFlagSecureEnabled(): Boolean = prefs.getBoolean("flag_secure_enabled", true)
    fun setFlagSecureEnabled(enabled: Boolean) = prefs.edit { putBoolean("flag_secure_enabled", enabled) }

    fun isProCached(): Boolean = prefs.getBoolean("pro_unlocked_cache", false)
    fun setProCached(unlocked: Boolean) = prefs.edit { putBoolean("pro_unlocked_cache", unlocked) }

    companion object {
        fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
