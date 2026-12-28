package gr.myrights.app

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import gr.myrights.app.export.PdfExporter
import gr.myrights.app.security.VaultChanged
import gr.myrights.app.security.VaultStore
import gr.myrights.domain.CaseRecord
import gr.myrights.domain.EvidenceItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class VaultDeviceTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun staleEditsCannotOverwriteLabelsRemindersOrResurrectDeletedCases() {
        assumeTrue(context.packageName.endsWith(".debug") &&
            InstrumentationRegistry.getArguments().getString("disposableVault") == "true")
        val store = VaultStore(context)
        assumeTrue(store.loadCases().isEmpty())
        val other = VaultStore(context)
        val base = CaseRecord("sample", "", "", "p", "a", "1", createdAtIso = "", updatedAtIso = "")
        try {
            store.addCase(emptyList(), base)
            val older = other.loadCases().single()
            // Deliberately keep the timestamp identical. Comparing timestamps is insufficient.
            val labelled = base.copy(privateLabel = "Fixture")
            store.replaceCase(base, labelled)
            val changed = assertThrows(VaultChanged::class.java) {
                other.replaceCase(older, older.copy(reminderEnabled = true, reminderWorkId = "old"))
            }
            assertEquals(listOf(labelled), changed.latest)
            val scheduled = labelled.copy(reminderEnabled = true, reminderWorkId = "new")
            other.replaceCase(changed.latest.single(), scheduled)
            assertThrows(VaultChanged::class.java) { store.replaceCase(labelled, labelled.copy(privateLabel = "Old")) }
            assertThrows(VaultChanged::class.java) { store.replaceCase(labelled, null) }
            assertThrows(VaultChanged::class.java) { store.deleteAllLocalData(listOf(labelled)) }
            var requests = 0
            assertThrows(VaultChanged::class.java) {
                store.requestAppReset(listOf(labelled)) { requests++; true }
            }
            assertEquals(0, requests)
            assertFalse(store.requestAppReset(listOf(scheduled)) { requests++; false })
            assertEquals(1, requests)
            assertEquals(scheduled, store.loadCases().single())
            store.replaceCase(scheduled, null)
            assertThrows(VaultChanged::class.java) { other.replaceCase(scheduled, scheduled.copy(savedDraft = "Stale")) }
            assertTrue(store.loadCases().isEmpty())
        } finally {
            store.deleteAllLocalData(store.loadCases())
        }
    }

    @Test fun attachmentConflictOnlyDiscardsTheRejectedStagingFile() {
        assumeTrue(context.packageName.endsWith(".debug") &&
            InstrumentationRegistry.getArguments().getString("disposableVault") == "true")
        val store = VaultStore(context)
        assumeTrue(store.loadCases().isEmpty())
        val other = VaultStore(context)
        val fixture = File.createTempFile("example", ".pdf", context.cacheDir)
        try {
            fixture.writeText("Synthetic input")
            fun prepare() = store.importEvidence(Uri.fromFile(fixture), "sample.pdf", "application/pdf")
            val base = CaseRecord("sample", "", "", "p", "a", "1", createdAtIso = "", updatedAtIso = "")
            store.addCase(emptyList(), base)
            val committed = prepare().getOrThrow()
            val next = prepare().getOrThrow()
            val newer = base.copy(evidence = listOf(committed))
            lateinit var rejected: EvidenceItem
            assertThrows(VaultChanged::class.java) {
                runBlocking {
                    store.attach(::prepare) { item ->
                        rejected = item
                        other.replaceCase(base, newer)
                        store.replaceCase(base, base.copy(evidence = listOf(item)))
                        true
                    }
                }
            }
            assertNull(store.readEvidenceBytes(rejected))
            assertThrows(VaultChanged::class.java) { store.replaceCase(base, base.copy(privateLabel = "Stale")) }
            assertEquals(newer, store.loadCases().single())
            assertArrayEquals(fixture.readBytes(), store.readEvidenceBytes(committed))
            assertArrayEquals(fixture.readBytes(), store.readEvidenceBytes(next))
            store.replaceCase(newer, newer.copy(evidence = newer.evidence + next))
            assertEquals(listOf(committed, next), other.loadCases().single().evidence)
        } finally {
            fixture.delete()
            store.deleteAllLocalData(store.loadCases())
        }
    }

    @Test fun failedAttachmentCommitDiscardsTheStagedFileAndAllowsRetry() {
        assumeTrue(context.packageName.endsWith(".debug") &&
            InstrumentationRegistry.getArguments().getString("disposableVault") == "true")
        val store = VaultStore(context)
        assumeTrue(store.loadCases().isEmpty())
        val fixture = File.createTempFile("example", ".pdf", context.cacheDir)
        try {
            fixture.writeText("Synthetic input")
            lateinit var rejected: EvidenceItem
            fun prepare() = store.importEvidence(Uri.fromFile(fixture), "sample.pdf", "application/pdf")
            assertFalse(runBlocking { store.attach(::prepare) { rejected = it; false } })
            assertNull(store.readEvidenceBytes(rejected))
            assertTrue(store.loadCases().isEmpty())
            assertTrue(runBlocking {
                store.attach(::prepare) { item ->
                    store.addCase(emptyList(), CaseRecord("sample", "", "", "p", "a", "1",
                        evidence = listOf(item), createdAtIso = "", updatedAtIso = ""))
                    true
                }
            })
            val record = store.loadCases().single()
            val saved = record.evidence.single()
            assertArrayEquals(fixture.readBytes(), store.readEvidenceBytes(saved))
            store.replaceCase(record, null)
            assertNull(store.readEvidenceBytes(saved))
            assertThrows(IllegalStateException::class.java) { store.addCase(emptyList(), record) }
            assertTrue(store.loadCases().isEmpty())
            assertTrue(store.importEvidence(Uri.fromFile(File(context.cacheDir, "absent-sample")),
                "missing", "application/pdf").isFailure)
        } finally {
            fixture.delete()
            store.deleteAllLocalData(store.loadCases())
        }
    }

    @Test fun encryptedEvidenceSurvivesFreshKeyRestore() {
        // Only run the destructive part on an explicitly selected disposable test installation.
        assumeTrue(context.packageName.endsWith(".debug") &&
            InstrumentationRegistry.getArguments().getString("disposableVault") == "true")
        val store = VaultStore(context)
        assumeTrue(store.loadCases().isEmpty())
        val image = createBitmap(100, 100).apply { eraseColor(Color.RED) }
        val file = File.createTempFile("fixture", ".png", context.cacheDir)
        try {
            file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val original = store.importEvidence(Uri.fromFile(file), "test.png", "image/png").getOrThrow()
            val copy = store.saveRedactedCopy(original, image, listOf(RectF(.009f, .009f, .501f, .501f))).getOrThrow()
            assertArrayEquals(file.readBytes(), store.readEvidenceBytes(original))
            val data = requireNotNull(store.readEvidenceBytes(copy))
            val masked = BitmapFactory.decodeByteArray(data, 0, data.size)
            assertEquals(Color.BLACK, masked[10, 10])
            assertEquals(Color.BLACK, masked[0, 0])
            assertEquals(Color.BLACK, masked[50, 50])
            assertEquals(Color.RED, masked[51, 51])
            assertEquals(Color.RED, masked[90, 90])
            val other = store.saveRedactedCopy(original, image, listOf(RectF(.5f, .5f, 1f, 1f))).getOrThrow()
            val record = CaseRecord("sample", "Synthetic", "fixture", "p", "a", "1",
                evidence = listOf(original, other, copy), createdAtIso = "", updatedAtIso = "",
                privateLabel = "only-in-vault", preparation = listOf(gr.myrights.domain.PreparationItem("Δοκιμή", "Sample", true)))
            val catalog = (context.applicationContext as MyRightsApplication).catalogRepository.loadActiveCatalog()
            val procedure = catalog.procedures.first { it.id == "proc_consumer_merchant_step1" }
            val authority = requireNotNull(catalog.authorityById(procedure.authorityId))
            val packet = ByteArrayOutputStream()
            PdfExporter.writePacket(packet, record.copy(procedureId = procedure.id, authorityId = authority.id,
                catalogVersion = catalog.catalogVersion), procedure, authority, "Synthetic", false, setOf(copy.id)) {
                assertEquals(copy, it)
                requireNotNull(store.readEvidenceBytes(it))
            }
            val entries = mutableMapOf<String, ByteArray>()
            java.util.zip.ZipInputStream(packet.toByteArray().inputStream()).use { stream ->
                while (true) {
                    val entry = stream.nextEntry ?: break
                    entries[entry.name] = stream.readBytes()
                }
            }
            assertEquals(setOf("case.pdf", "summary.json", "origin.json", "checklist.txt", "copies/copy-1.png"), entries.keys)
            assertArrayEquals(data, entries["copies/copy-1.png"])
            assertTrue(entries.getValue("origin.json").decodeToString().contains(procedure.sourceIds.first()))
            assertFalse(entries.getValue("summary.json").decodeToString().contains("test.png"))
            assertTrue(entries.values.none { "only-in-vault" in it.decodeToString() })
            store.addCase(emptyList(), record)
            assertEquals(record, VaultStore(context).loadCases().single())
            val archive = ByteArrayOutputStream()
            val password = "test only phrase".toCharArray()
            store.exportBackup(archive, password)
            val bytes = archive.toByteArray()
            assertThrows(Exception::class.java) { store.restoreBackup(bytes.inputStream(), password) }
            assertEquals(record, store.loadCases().single())
            store.deleteAllLocalData(listOf(record))
            assertNull(store.readEvidenceBytes(original))
            assertTrue(store.loadCases().isEmpty())
            assertThrows(Exception::class.java) { store.restoreBackup(bytes.inputStream(), "different test phrase".toCharArray()) }
            assertTrue(store.loadCases().isEmpty())
            val local = CaseRecord("local", "", "", "p", "a", "1", createdAtIso = "", updatedAtIso = "")
            val beforeRestore = store.addCase(emptyList(), local)
            val restored = store.restoreBackup(bytes.inputStream(), password).single { it.id == record.id }
            assertThrows(VaultChanged::class.java) { store.deleteAllLocalData(beforeRestore) }
            assertThrows(VaultChanged::class.java) { store.addCase(beforeRestore, local.copy(id = "another")) }
            assertThrows(VaultChanged::class.java) { store.replaceCase(record, record.copy(savedDraft = "Stale")) }
            val edited = local.copy(privateLabel = "Updated")
            assertEquals(listOf(restored, edited), store.replaceCase(local, edited))
            assertEquals(record.privateLabel, restored.privateLabel)
            assertEquals(record.preparation, restored.preparation)
            assertNotEquals(original.encryptedFileName, restored.evidence.first().encryptedFileName)
            assertArrayEquals(file.readBytes(), store.readEvidenceBytes(restored.evidence.first()))
            assertArrayEquals(data, store.readEvidenceBytes(restored.evidence.last()))
            store.replaceCase(restored, null)
            assertNull(store.readEvidenceBytes(restored.evidence.first()))
            assertEquals(listOf(edited), store.loadCases())
        } finally {
            file.delete()
            store.deleteAllLocalData(store.loadCases())
        }
    }

    @Test fun exportedPdfCanBeOpened() {
        val record = CaseRecord("sample", "Synthetic", "fixture", "p", "a", "1", createdAtIso = "", updatedAtIso = "")
        val file = File.createTempFile("synthetic", ".pdf", context.cacheDir)
        file.outputStream().use { PdfExporter.writePdf(it, record, null, null, "Δοκιμή\n".repeat(150), true) }
        try {
            PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { doc ->
                assertTrue(doc.pageCount >= 3)
                doc.openPage(0).use { assertTrue(it.height > it.width) }
            }
        } finally {
            file.delete()
        }
    }
    @Test fun simultaneousEditsCommitOneCompleteVersionAndReturnTheWinnerToTheOtherEditor() {
        assumeTrue(context.packageName.endsWith(".debug") &&
            InstrumentationRegistry.getArguments().getString("disposableVault") == "true")
        val store = VaultStore(context)
        assumeTrue(store.loadCases().isEmpty())
        val editors = listOf(store, VaultStore(context))
        val workers = Executors.newFixedThreadPool(2)
        try {
            val seed = CaseRecord("sample", "", "", "p", "a", "1", createdAtIso = "", updatedAtIso = "")
            store.addCase(emptyList(), seed)
            repeat(12) { iteration ->
                val before = store.loadCases().single()
                val barrier = CyclicBarrier(2)
                val attempts = editors.mapIndexed { index, editor ->
                    val label = "sample-$iteration-$index"
                    val next = before.copy(privateLabel = label, savedDraft = label)
                    workers.submit<Pair<Boolean, CaseRecord>> {
                        barrier.await(10, TimeUnit.SECONDS)
                        try {
                            true to editor.replaceCase(before, next).single()
                        } catch (conflict: VaultChanged) {
                            false to conflict.latest.single()
                        }
                    }
                }
                val results = attempts.map { it.get(15, TimeUnit.SECONDS) }
                assertEquals(1, results.count { it.first })
                val persisted = store.loadCases().single()
                assertEquals(persisted.privateLabel, persisted.savedDraft)
                assertTrue(persisted.privateLabel.startsWith("sample-$iteration-"))
                results.forEach { assertEquals(persisted, it.second) }
            }
        } finally {
            workers.shutdownNow()
            check(workers.awaitTermination(15, TimeUnit.SECONDS))
            store.loadCases().singleOrNull()?.takeIf { it.id == "sample" }?.let { store.replaceCase(it, null) }
        }
    }
}
