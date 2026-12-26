package gr.myrights.app

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import gr.myrights.app.ui.CaseJournal
import gr.myrights.app.ui.CasePreparation
import gr.myrights.app.ui.Session
import gr.myrights.app.ui.RedactionDialog
import gr.myrights.app.ui.theme.MyRightsTheme
import gr.myrights.domain.CaseRecord
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class VisualControlsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val app = instrumentation.targetContext.applicationContext as MyRightsApplication

    private fun fixtureOnly() {
        assumeTrue(app.packageName.endsWith(".debug") &&
            InstrumentationRegistry.getArguments().getString("disposableVault") == "true" &&
            app.vaultStore.loadCases().isEmpty())
    }

    @Test fun nonSquareImageMapsDragToCopyCoordinates() {
        fixtureOnly()
        val source = Bitmap.createBitmap(480, 240, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val saved = AtomicReference<List<RectF>>()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    MyRightsTheme { RedactionDialog(source, false, {}, saved::set) }
                }
            }
            val image = device.wait(Until.findObject(By.desc("Image to redact")), 12_000)!!.visibleBounds
            assertEquals(2f, image.width().toFloat() / image.height(), 0.04f)
            device.drag(image.left + image.width() / 4, image.top + image.height() / 4,
                image.left + image.width() * 3 / 4, image.top + image.height() * 3 / 4, 35)
            device.wait(Until.findObject(By.text("Save redacted copy")), 8_000)!!.click()
            device.waitForIdle()
            val box = requireNotNull(saved.get()).single()
            assertTrue(box.contains(.5f, .5f) && !box.contains(.1f, .1f))
            assertEquals(Color.RED, source.getPixel(240, 120))
        }
        source.recycle()
    }

    @Test fun userCanRecordASeparateTimelineEntry() {
        fixtureOnly()
        val catalog = app.catalogRepository.loadActiveCatalog()
        val sample = catalog.procedures.first { it.id == "proc_ferry_cancel" }
        val record = CaseRecord("sample", "Sample", "", sample.id, sample.authorityId,
            catalog.catalogVersion, createdAtIso = "", updatedAtIso = "")
        val saved = AtomicReference<CaseRecord>()
        val written = CountDownLatch(1)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    MyRightsTheme {
                        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())) {
                            CaseJournal(record, catalog, false, true, { saved.set(it); written.countDown(); true }, {})
                        }
                    }
                }
            }
            device.wait(Until.findObject(By.textContains("Timeline and next steps")), 12_000)!!.click()
            device.wait(Until.findObject(By.text("Add event")), 8_000)!!.click()
            val fields = device.wait(Until.findObjects(By.clazz("android.widget.EditText")), 8_000)
            val title = requireNotNull(fields?.minByOrNull { it.visibleBounds.top })
            title.text = "Sample"
            assertTrue("The journal did not display the test title", device.wait(Until.hasObject(By.textContains("Sample")), 8_000))
            val save = device.wait(Until.findObject(By.clickable(true).enabled(true).hasDescendant(By.text("Save"))), 8_000)
            requireNotNull(save) { "Save did not become available" }.click()
            assertTrue("The save callback did not run", written.await(8, TimeUnit.SECONDS))
            assertEquals("Sample", requireNotNull(saved.get()).timeline.single().title)
            assertTrue(app.vaultStore.loadCases().isEmpty())
        }
    }

    @Test fun checklistCancelAndRetryPreserveProgressWithoutAttachingEvidence() {
        fixtureOnly()
        val catalog = app.catalogRepository.loadActiveCatalog()
        val sample = catalog.procedures.first { it.id == "proc_ferry_cancel" }
        val record = CaseRecord("sample", "Sample", "", sample.id, sample.authorityId,
            catalog.catalogVersion, createdAtIso = "", updatedAtIso = "")
        val session = Session()
        val saved = AtomicReference<CaseRecord>()
        val written = CountDownLatch(1)
        val rejected = CountDownLatch(1)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    MyRightsTheme {
                        Column(Modifier.safeDrawingPadding()) {
                            CasePreparation(record, catalog, session, false) {
                                if (rejected.count > 0) {
                                    rejected.countDown()
                                    false
                                } else {
                                    saved.set(it)
                                    written.countDown()
                                    true
                                }
                            }
                        }
                    }
                }
            }
            fun tap(text: String) {
                val control = device.wait(Until.findObject(By.text(text)), 10_000)
                requireNotNull(control) { "Missing $text" }.click()
            }
            tap("Preparation")
            tap(sample.evidenceChecklistEn.first())
            device.pressBack()
            tap("Keep editing")
            tap("Save checklist")
            assertTrue(rejected.await(8, TimeUnit.SECONDS))
            assertNull(saved.get())
            tap("Save checklist")
            assertTrue(written.await(8, TimeUnit.SECONDS))
            val result = requireNotNull(saved.get())
            assertTrue(result.preparation.first().collected)
            assertTrue(result.evidence.isEmpty())
            assertTrue(app.vaultStore.loadCases().isEmpty())
        }
    }
}
