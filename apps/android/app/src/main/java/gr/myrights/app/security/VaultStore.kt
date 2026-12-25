package gr.myrights.app.security

import android.content.Context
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

    private val aead: Aead by lazy {
        AeadConfig.register()
        val keysetHandle = AndroidKeysetManager.Builder()
            .withSharedPref(context, "myrights_keyset", "myrights_keyset_prefs")
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri("android-keystore://myrights_master_key")
            .build()
            .keysetHandle
        keysetHandle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }

    fun loadCases(): List<CaseRecord> {
        if (!vaultFile.exists()) return emptyList()
        return runCatching {
            val plaintext = aead.decrypt(vaultFile.readBytes(), associatedData)
            json.decodeFromString<List<CaseRecord>>(plaintext.toString(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    fun saveCases(cases: List<CaseRecord>) {
        val raw = json.encodeToString(cases).toByteArray(Charsets.UTF_8)
        val encrypted = aead.encrypt(raw, associatedData)
        val tmp = File(context.filesDir, "cases_vault.enc.tmp")
        tmp.writeBytes(encrypted)
        if (!tmp.renameTo(vaultFile)) {
            tmp.copyTo(vaultFile, overwrite = true)
            tmp.delete()
        }
    }

    fun importEvidence(uri: Uri, displayName: String, mimeType: String): Result<EvidenceItem> = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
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
        val copy = sourceBitmap.copy(Bitmap.Config.ARGB_8888, true)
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
        copy.compress(Bitmap.CompressFormat.PNG, 100, baos)
        val bytes = baos.toByteArray()
        val sha = sha256Hex(bytes)
        val fileName = "${UUID.randomUUID()}.enc"
        File(evidenceDir, fileName).writeBytes(aead.encrypt(bytes, sha.toByteArray(Charsets.UTF_8)))
        copy.recycle()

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

    /**
     * Exports all cases as an encrypted binary envelope (user-selected SAF target).
     */
    fun exportEncryptedBackup(): ByteArray {
        val raw = json.encodeToString(loadCases()).toByteArray(Charsets.UTF_8)
        return aead.encrypt(raw, "myrightsgr-backup-v1".toByteArray(Charsets.UTF_8))
    }

    fun deleteAllLocalData() {
        vaultFile.delete()
        evidenceDir.listFiles()?.forEach { it.delete() }
        prefs.edit().remove("onboarding_accepted").apply()
    }

    fun isOnboardingAccepted(): Boolean = prefs.getBoolean("onboarding_accepted", false)
    fun setOnboardingAccepted(accepted: Boolean) = prefs.edit().putBoolean("onboarding_accepted", accepted).apply()

    fun isFlagSecureEnabled(): Boolean = prefs.getBoolean("flag_secure_enabled", true)
    fun setFlagSecureEnabled(enabled: Boolean) = prefs.edit().putBoolean("flag_secure_enabled", enabled).apply()

    fun isProCached(): Boolean = prefs.getBoolean("pro_unlocked_cache", false)
    fun setProCached(unlocked: Boolean) = prefs.edit().putBoolean("pro_unlocked_cache", unlocked).apply()

    companion object {
        fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
