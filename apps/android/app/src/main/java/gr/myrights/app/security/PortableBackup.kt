package gr.myrights.app.security

import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.subtle.AesGcmHkdfStreaming
import gr.myrights.domain.CaseRecord
import gr.myrights.domain.EvidenceItem
import kotlinx.serialization.json.Json
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Version 2 uses an independent key and authenticated stream. No device keys are exported. */
internal object PortableBackup {
    const val MAX_ITEM = 16 * 1024 * 1024
    private const val MAX_METADATA = 4 * 1024 * 1024
    private const val MAX_TOTAL = 512L * 1024 * 1024
    private val magic = "MyRightsGR/v2".encodeToByteArray()
    private val json = Json { encodeDefaults = true }

    private fun cipher(password: CharArray, salt: ByteArray): StreamingAead {
        require(password.size in 12..256 && password.any { !it.isWhitespace() })
        val spec = PBEKeySpec(password, salt, 600_000, 256)
        val key = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return try {
            AesGcmHkdfStreaming(key, "HmacSha256", 32, 64 * 1024, 0)
        } finally {
            key.fill(0)
        }
    }

    private fun validate(records: List<CaseRecord>) {
        require(records.isNotEmpty() && records.size == records.map { it.id }.distinct().size)
        val evidenceIds = mutableSetOf<String>()
        for (record in records) {
            require(record.id.matches(Regex("[a-zA-Z0-9_-]{1,80}")))
            for (item in record.evidence) {
                require(item.id.isNotBlank() && evidenceIds.add(item.id))
                require(item.sha256.matches(Regex("[0-9a-f]{64}")))
            }
        }
    }

    fun write(
        output: OutputStream, password: CharArray, records: List<CaseRecord>,
        read: (EvidenceItem) -> ByteArray
    ) {
        validate(records)
        val metadata = json.encodeToString(records).encodeToByteArray()
        require(metadata.size in 1..MAX_METADATA)
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val aead = cipher(password, salt)
        output.write(magic)
        output.write(salt)
        DataOutputStream(aead.newEncryptingStream(output, magic + salt)).use { stream ->
            stream.writeInt(metadata.size)
            stream.write(metadata)
            var total = 0L
            records.forEach { record ->
                for (item in record.evidence) {
                    val bytes = read(item)
                    total += bytes.size
                    require(bytes.size in 1..MAX_ITEM && total <= MAX_TOTAL)
                    require(VaultStore.sha256Hex(bytes) == item.sha256)
                    stream.writeInt(bytes.size)
                    stream.write(bytes)
                }
            }
        }
    }

    /** Stage only encrypted, disposable files until this method has authenticated EOF. */
    fun read(
        input: InputStream, password: CharArray,
        stage: (EvidenceItem, ByteArray) -> String
    ): List<CaseRecord> {
        val header = DataInputStream(input)
        require(ByteArray(magic.size).also(header::readFully).contentEquals(magic))
        val salt = ByteArray(16).also(header::readFully)
        val decrypted = cipher(password, salt).newDecryptingStream(input, magic + salt)
        return DataInputStream(decrypted).use { stream ->
            val length = stream.readInt()
            require(length in 1..MAX_METADATA)
            val text = ByteArray(length).also(stream::readFully).decodeToString(throwOnInvalidSequence = true)
            val records = json.decodeFromString<List<CaseRecord>>(text)
            validate(records)
            var total = 0L
            val restored = records.map { record ->
                val evidence = record.evidence.map { item ->
                    val size = stream.readInt()
                    total += size
                    require(size in 1..MAX_ITEM && total <= MAX_TOTAL)
                    val bytes = ByteArray(size).also(stream::readFully)
                    require(VaultStore.sha256Hex(bytes) == item.sha256)
                    item.copy(encryptedFileName = stage(item, bytes))
                }
                record.copy(evidence = evidence, reminderEnabled = false, reminderWorkId = null, deadlineVerified = false, deadlineIso = null)
            }
            require(stream.read() == -1)
            restored
        }
    }
}
