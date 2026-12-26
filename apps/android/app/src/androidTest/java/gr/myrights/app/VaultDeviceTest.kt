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
                evidence = listOf(original, copy), createdAtIso = "", updatedAtIso = "")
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
        val file = PdfExporter.exportCasePdf(context, record, null, null, "Δοκιμή", true)
        try {
            PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { doc ->
                assertEquals(1, doc.pageCount)
                doc.openPage(0).use { assertTrue(it.height > it.width) }
            }
        } finally {
            file.delete()
        }
    }
}
