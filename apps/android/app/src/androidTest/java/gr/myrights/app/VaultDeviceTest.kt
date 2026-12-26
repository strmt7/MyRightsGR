package gr.myrights.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import gr.myrights.app.export.PdfExporter
import gr.myrights.app.security.VaultStore
import gr.myrights.domain.CaseRecord
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
class VaultDeviceTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun encryptedEvidenceSurvivesFreshKeyRestore() {
        // Only run the destructive part on an explicitly selected disposable test installation.
        assumeTrue(context.packageName.endsWith(".debug") &&
            InstrumentationRegistry.getArguments().getString("disposableVault") == "true")
        val store = VaultStore(context)
        assumeTrue(store.loadCases().isEmpty())
        val image = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val file = File.createTempFile("fixture", ".png", context.cacheDir)
        try {
            file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val original = store.importEvidence(Uri.fromFile(file), "test.png", "image/png").getOrThrow()
            val copy = store.saveRedactedCopy(original, image, listOf(RectF(0f, 0f, .5f, .5f))).getOrThrow()
            assertArrayEquals(file.readBytes(), store.readEvidenceBytes(original))
            val data = requireNotNull(store.readEvidenceBytes(copy))
            val masked = BitmapFactory.decodeByteArray(data, 0, data.size)
            assertEquals(Color.BLACK, masked.getPixel(10, 10))
            assertEquals(Color.RED, masked.getPixel(90, 90))
            val record = CaseRecord("sample", "Synthetic", "fixture", "p", "a", "1",
                evidence = listOf(original, copy), createdAtIso = "", updatedAtIso = "",
                privateLabel = "only-in-vault", preparation = listOf(gr.myrights.domain.PreparationItem("Δοκιμή", "Sample", true)))
            val catalog = (context.applicationContext as MyRightsApplication).catalogRepository.loadActiveCatalog()
            val procedure = catalog.procedures.first { it.id == "proc_consumer_merchant_step1" }
            val authority = requireNotNull(catalog.authorityById(procedure.authorityId))
            val packet = ByteArrayOutputStream()
            PdfExporter.writePacket(packet, record.copy(procedureId = procedure.id, authorityId = authority.id,
                catalogVersion = catalog.catalogVersion), procedure, authority, "Synthetic", false) {
                assertTrue(it.isRedactedCopy)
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
            store.saveCases(listOf(record))
            assertEquals(record, VaultStore(context).loadCases().single())
            val archive = ByteArrayOutputStream()
            val password = "test only phrase".toCharArray()
            store.exportBackup(archive, password)
            val bytes = archive.toByteArray()
            assertThrows(Exception::class.java) { store.restoreBackup(bytes.inputStream(), password) }
            assertEquals(record, store.loadCases().single())
            store.deleteAllLocalData()
            assertNull(store.readEvidenceBytes(original))
            assertTrue(store.loadCases().isEmpty())
            assertThrows(Exception::class.java) { store.restoreBackup(bytes.inputStream(), "different test phrase".toCharArray()) }
            assertTrue(store.loadCases().isEmpty())
            val restored = store.restoreBackup(bytes.inputStream(), password).single()
            assertEquals(record.privateLabel, restored.privateLabel)
            assertEquals(record.preparation, restored.preparation)
            assertNotEquals(original.encryptedFileName, restored.evidence.first().encryptedFileName)
            assertArrayEquals(file.readBytes(), store.readEvidenceBytes(restored.evidence.first()))
            assertArrayEquals(data, store.readEvidenceBytes(restored.evidence.last()))
            store.saveCases(emptyList())
            assertNull(store.readEvidenceBytes(restored.evidence.first()))
        } finally {
            file.delete()
            store.deleteAllLocalData()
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
}
