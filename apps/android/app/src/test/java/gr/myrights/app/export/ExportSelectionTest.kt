package gr.myrights.app.export

import gr.myrights.app.security.VaultStore
import gr.myrights.domain.AuthorityRecord
import gr.myrights.domain.CaseRecord
import gr.myrights.domain.ChannelCapability
import gr.myrights.domain.EvidenceItem
import gr.myrights.domain.ProcedureRecord
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException

class ExportSelectionTest {
    private val source = EvidenceItem("source", "test", "image/png", "a", "test", addedAtIso = "")
    private val first = source.copy(id = "first", isRedactedCopy = true, originalEvidenceId = "source")
    private val second = first.copy(id = "second", originalEvidenceId = "first")
    private val record = CaseRecord("test", "", "", "", "", "1", evidence = listOf(source, first, second),
        createdAtIso = "", updatedAtIso = "")

    @Test fun noFilesImplicitlyIncludedAndEarlierVersionsStayPrivate() {
        assertTrue(PdfExporter.selectedCopies(record, emptySet()).isEmpty())
        assertEquals(listOf(second), PdfExporter.selectedCopies(record, setOf("second")))
        assertEquals(listOf(first, second), PdfExporter.selectedCopies(record, setOf("second", "first")))
    }

    @Test fun originalsUnknownAndDetachedCopiesAreRejected() {
        for (id in listOf("source", "unknown")) {
            assertThrows(IllegalArgumentException::class.java) { PdfExporter.selectedCopies(record, setOf(id)) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            PdfExporter.selectedCopies(record.copy(evidence = listOf(first)), setOf("first"))
        }
    }

    @Test fun missingOrChangedSecondCopyLeavesDestinationEmpty() {
        val authority = AuthorityRecord("a", "", "", "", "", "example.invalid", "https://example.invalid/", verifiedAt = "")
        val procedure = ProcedureRecord("p", "a", "", "", "", "", "", "", "",
            channel = ChannelCapability("manual_fallback", authority.officialUrl, verifiedAt = ""),
            version = "1", status = "fixture", reviewStatus = "fixture")
        val bytes = byteArrayOf(1, 2, 3)
        val items = listOf(source, first, second).map { it.copy(sha256 = VaultStore.sha256Hex(bytes)) }
        val selected = record.copy(procedureId = procedure.id, authorityId = authority.id, evidence = items)
        for (replacement in listOf(null, byteArrayOf(3, 2, 1))) {
            val destination = ByteArrayOutputStream()
            val reads = mutableListOf<String>()
            assertThrows(IllegalArgumentException::class.java) {
                PdfExporter.writePacket(destination, selected, procedure, authority, "fixture", false,
                    setOf(second.id, first.id)) { item ->
                    reads.add(item.id)
                    if (item.id == first.id) bytes else requireNotNull(replacement)
                }
            }
            assertEquals(listOf(first.id, second.id), reads)
            assertEquals(0, destination.size())
        }
    }

    @Test fun verificationRequiresExactReadbackAfterClose() {
        val bytes = ByteArray(72_001) { it.toByte() }
        var closed = false
        val destination = object : ByteArrayOutputStream() {
            override fun close() { closed = true }
        }
        val result = writeAndCheckExport(
            open = { destination },
            reopen = { assertTrue(closed); destination.toByteArray().inputStream() },
            removeNewDocument = { error("Unexpected cleanup") }
        ) { out ->
            out.write(bytes.first().toInt())
            out.write(bytes, 1, bytes.size - 1)
        }
        assertEquals(ExportOutcome.VERIFIED, result)
        assertArrayEquals(bytes, destination.toByteArray())
    }

    @Test fun failedPreflightNeverOpensTheOutputStream() {
        var opened = false
        val result = writeAndCheckExport(
            open = { opened = true; ByteArrayOutputStream() },
            reopen = { error("No output expected") },
            removeNewDocument = { false }
        ) { throw IOException() }
        assertFalse(opened)
        assertEquals(ExportOutcome.FAILED, result)
    }

    @Test fun providerTruncationTrailingDataOrSubstitutionRequestsCleanup() {
        val bytes = byteArrayOf(1, 2)
        for (stored in listOf(byteArrayOf(1), byteArrayOf(1, 2, 3), byteArrayOf(1, 3))) {
            var removed = false
            val result = writeAndCheckExport(
                open = { ByteArrayOutputStream() },
                reopen = { stored.inputStream() },
                removeNewDocument = { removed = true; true }
            ) { it.write(bytes) }
            assertTrue(removed)
            assertEquals(ExportOutcome.FAILED_REMOVED, result)
        }
    }

    @Test fun writeOrCloseFailureRemainsVisibleEvenIfCleanupFails() {
        val closeFailure = object : ByteArrayOutputStream() {
            override fun close() { throw IOException() }
        }
        for (destination in listOf(ByteArrayOutputStream(), closeFailure)) {
            var attempted = false
            val result = writeAndCheckExport(
                open = { destination },
                reopen = { error("Should not reopen a failed write") },
                removeNewDocument = { attempted = true; throw IOException() }
            ) {
                it.write(1)
                if (destination !== closeFailure) throw IOException()
            }
            assertTrue(attempted)
            assertEquals(ExportOutcome.FAILED, result)
        }
    }

    @Test fun writeOnlyProviderIsUnverifiedAndPreservesPotentiallyCompleteFile() {
        var attempted = false
        val result = writeAndCheckExport(
            open = { ByteArrayOutputStream() },
            reopen = { throw IOException() },
            removeNewDocument = { attempted = true; true }
        ) { it.write(1) }
        assertFalse(attempted)
        assertEquals(ExportOutcome.UNVERIFIED, result)
    }
}
