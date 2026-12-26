package gr.myrights.app.security

import gr.myrights.domain.CaseRecord
import gr.myrights.domain.CaseState
import gr.myrights.domain.EvidenceItem
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class PortableBackupTest {
    private val secret = "δοκιμή backup phrase".toCharArray()
    private val bytes = ByteArray(170_000) { (it % 239).toByte() }
    private val item = EvidenceItem("test", "example", "image/png", "old.enc", VaultStore.sha256Hex(bytes), addedAtIso = "")
    private val record = CaseRecord(
        "case", "synthetic", "private fixture", "p", "a", "1", state = CaseState.UNKNOWN,
        evidence = listOf(item), reminderEnabled = true, reminderWorkId = "old", deadlineVerified = true,
        createdAtIso = "", updatedAtIso = ""
    )

    private fun export(): ByteArray {
        val out = ByteArrayOutputStream()
        PortableBackup.write(out, secret, listOf(record)) { bytes }
        return out.toByteArray()
    }

    @Test fun roundTripRekeysEvidenceAndKeepsUnknownDelivery() {
        val first = export()
        assertFalse(first.contentEquals(export()))
        assertFalse(first.decodeToString().contains(record.description))
        val restored = PortableBackup.read(first.inputStream(), secret) { meta, data ->
            assertEquals(item, meta)
            assertArrayEquals(bytes, data)
            "new.enc"
        }
        assertEquals(record.copy(evidence = listOf(item.copy(encryptedFileName = "new.enc")),
            reminderEnabled = false, reminderWorkId = null, deadlineVerified = false), restored.single())
    }

    @Test fun rejectsWrongSecretTruncationCorruptionAndExtraBytes() {
        val original = export()
        fun fails(input: ByteArray, pass: CharArray = secret) {
            assertThrows(Exception::class.java) {
                PortableBackup.read(input.inputStream(), pass) { _, _ -> "new.enc" }
            }
        }
        fails(original, "incorrect secret".toCharArray())
        fails(original.copyOf(original.size - 1))
        fails(original.clone().also { it[90] = (it[90].toInt() xor 1).toByte() })
        fails(original + 0.toByte())
        fails(ByteArray(60))
    }

    @Test fun duplicateCasesAndShortPasswordsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            PortableBackup.write(ByteArrayOutputStream(), secret, listOf(record, record)) { bytes }
        }
        assertThrows(IllegalArgumentException::class.java) {
            PortableBackup.write(ByteArrayOutputStream(), CharArray(4), listOf(record)) { bytes }
        }
    }
}
