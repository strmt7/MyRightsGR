package gr.myrights.app

import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import android.graphics.Color
import android.graphics.RectF
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import gr.myrights.app.ui.CaseJournal
import gr.myrights.app.ui.CasePreparation
import gr.myrights.app.ui.Session
import gr.myrights.app.ui.RedactionDialog
import gr.myrights.app.ui.ReviewExport
import gr.myrights.app.ui.AnswerChoices
import gr.myrights.app.ui.questions
import gr.myrights.app.ui.sectors
import gr.myrights.app.ui.Intake
import gr.myrights.app.ui.Dictation
import gr.myrights.app.ui.DictationEngine
import gr.myrights.app.ui.VoiceDialog
import gr.myrights.domain.EvidenceItem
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

    private fun tapText(text: String) {
        requireNotNull(device.wait(Until.findObject(By.text(text)), 8_000)) { "Missing $text" }.click()
    }

    @Test fun screenshotChoiceChangesActualCaptureInBothDirections() {
        fixtureOnly()
        val before = app.committed()
        try {
            app.setFixture { it.copy(onboarding = true, protectScreen = true) }
            greekScenario { scenario ->
                // Two synthetic colour bars. No bitmap is saved, printed or transferred.
                scenario.onActivity { activity ->
                    activity.setContent {
                        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                            drawRect(androidx.compose.ui.graphics.Color.Blue)
                            drawRect(androidx.compose.ui.graphics.Color.Red, size = size.copy(width = size.width / 2))
                        }
                    }
                }
                fun captureShowsBars(): Boolean {
                    val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return false
                    return try {
                        val left = bitmap[bitmap.width / 4, bitmap.height / 2]
                        val right = bitmap[3 * bitmap.width / 4, bitmap.height / 2]
                        Color.red(left) > 200 && Color.blue(left) < 60 &&
                            Color.red(right) < 60 && Color.blue(right) > 200
                    } finally {
                        bitmap.recycle()
                    }
                }
                fun verify(protect: Boolean) {
                    scenario.onActivity { app.settings.protect(protect) }
                    assertEquals(protect, app.committed().protectScreen)
                    val frames = CountDownLatch(1)
                    scenario.onActivity {
                        val view = it.window.decorView
                        view.postOnAnimation { view.postOnAnimation { view.postOnAnimation { frames.countDown() } } }
                    }
                    assertTrue(frames.await(5, TimeUnit.SECONDS))
                    scenario.onActivity {
                        val secure = it.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE
                        assertEquals(protect, secure != 0)
                    }
                    repeat(2) { assertEquals(!protect, captureShowsBars()) }
                }
                verify(true)
                verify(false)
                verify(true)
                verify(false)
                verify(true)
            }
        } finally {
            app.setFixture { before }
        }
    }

    @Test fun syntheticDictationRequiresReviewAndCanBeCancelledInTheBackground() {
        fixtureOnly()
        var releases = 0
        val result = AtomicReference<String?>(null)
        val engine = object : DictationEngine {
            override fun start(tag: String, listener: android.speech.RecognitionListener) {
                listener.onReadyForSpeech(null)
            }
            override fun finish() = Unit
            override fun release() { releases++ }
        }
        greekScenario { scenario ->
            fun show(): Dictation {
                val voice = Dictation(engine, "el-GR", true, 1000)
                scenario.onActivity { activity ->
                    activity.setContent {
                        MyRightsTheme { VoiceDialog(voice, "Η πτήση", voice::start, result::set) {} }
                    }
                }
                tapText("Έναρξη")
                assertTrue(device.wait(Until.hasObject(By.text("Τέλος")), 8000))
                return voice
            }
            val first = show()
            scenario.onActivity { first.result("ακυρώθηκε") }
            assertTrue(device.wait(Until.hasObject(By.text("ακυρώθηκε")), 8000))
            assertNull(result.get())
            tapText("Προσθήκη")
            device.waitForIdle(1000)
            assertEquals("Η πτήση ακυρώθηκε", result.get())
            val second = show()
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED)
            instrumentation.runOnMainSync { second.result("late") }
            assertEquals(2, releases)
            assertEquals("Η πτήση ακυρώθηκε", result.get())
            assertEquals("", second.transcript)
        }
    }

    @Test fun sellerPickerCanDismissChangeAndReturnToUnknown() {
        fixtureOnly()
        val field = questions.single { it.key == "seller_location" }
        val state = Intake().apply {
            choose(sectors.single { it.key == "consumer" })
            answer("counterparty_type", "private_business")
            answer("personal_purchase", "true")
            answer("prior_company_contact", "true")
            answer("unresolved", "true")
        }
        greekScenario { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    MyRightsTheme {
                        Column(Modifier.safeDrawingPadding()) {
                            AnswerChoices(field, state.answers[field.key], true) { state.answer(field.key, it) }
                        }
                    }
                }
            }
            tapText("Επιλέξτε απάντηση")
            assertTrue(device.wait(Until.hasObject(By.text(field.el)), 8_000))
            device.pressBack()
            assertTrue(device.wait(Until.gone(By.text(field.el)), 8_000))
            assertNull(state.facts()[field.key])
            tapText("Επιλέξτε απάντηση")
            tapText("Νορβηγία")
            assertTrue(device.wait(Until.gone(By.text(field.el)), 8_000))
            assertEquals("norway", state.facts()[field.key])
            tapText("Νορβηγία")
            tapText("Δεν γνωρίζω")
            assertTrue(device.wait(Until.gone(By.text(field.el)), 8_000))
            assertNull(state.facts()[field.key])
        }
    }

    @Test fun nonDragMaskControlsAllowReviewAndUndo() {
        fixtureOnly()
        val source = createBitmap(480, 240)
        val saved = AtomicReference<List<RectF>>()
        val finished = CountDownLatch(1)
        greekScenario { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    MyRightsTheme {
                        RedactionDialog(source, false, {}) { rects -> saved.set(rects); finished.countDown() }
                    }
                }
            }
            tapText("Add area")
            assertTrue(device.wait(Until.hasObject(By.text("Areas · 1")), 8_000))
            tapText("Cover all")
            assertTrue(device.wait(Until.hasObject(By.text("Entire image covered")), 8_000))
            tapText("Undo")
            assertTrue(device.wait(Until.hasObject(By.text("Areas · 1")), 8_000))
            tapText("Clear")
            tapText("Cancel")
            tapText("Save edited copy")
            assertTrue(finished.await(8, TimeUnit.SECONDS))
            assertEquals(RectF(.25f, .25f, .75f, .75f), saved.get().single())
        }
        source.recycle()
    }

    @Test fun recreationPreservesOnlyTheCurrentImagesCompletedMasks() {
        fixtureOnly()
        val image = EvidenceItem("image", "sample.png", "image/png", "sample", "hash", addedAtIso = "")
        val record = CaseRecord("sample", "Sample", "", "procedure", "authority", "test",
            evidence = listOf(image), createdAtIso = "", updatedAtIso = "")
        val saved = AtomicReference<List<RectF>>()
        val finished = CountDownLatch(1)
        greekScenario { scenario ->
            fun show(first: Boolean) {
                scenario.onActivity { activity ->
                    val session = ViewModelProvider(activity)[Session::class.java]
                    if (first) {
                        session.caseId = record.id
                        session.redaction.open(record.id, image)
                    }
                    val edit = requireNotNull(session.redaction.active)
                    assertEquals(image, edit.source(record, true))
                    // A recreated screen decodes a fresh bitmap for the same source.
                    val bitmap = createBitmap(480, 240)
                    activity.setContent {
                        MyRightsTheme {
                            RedactionDialog(bitmap, false, edit, { session.redaction.clear(edit) }) {
                                saved.set(it)
                                finished.countDown()
                            }
                        }
                    }
                }
            }
            show(first = true)
            tapText("Add area")
            tapText("Cover all")
            assertTrue(device.wait(Until.hasObject(By.text("Entire image covered")), 8_000))
            scenario.recreate()
            show(first = false)
            assertTrue(device.wait(Until.hasObject(By.text("Entire image covered")), 8_000))
            tapText("Undo")
            assertTrue(device.wait(Until.hasObject(By.text("Areas · 1")), 8_000))
            tapText("Save edited copy")
            assertTrue(finished.await(8, TimeUnit.SECONDS))
            assertEquals(RectF(.25f, .25f, .75f, .75f), saved.get().single())
            scenario.onActivity { activity ->
                val session = ViewModelProvider(activity)[Session::class.java]
                val old = requireNotNull(session.redaction.active)
                assertNull(old.source(record, false))
                assertNull(old.source(record.copy(id = "other"), true))
                assertNull(old.source(record.copy(evidence = listOf(image.copy(sha256 = "changed"))), true))
                session.redaction.open(record.id, image)
                session.redaction.clear(old)
                assertTrue(requireNotNull(session.redaction.active).areas.isEmpty())
                session.caseId = null
                assertNull(session.redaction.active)
            }
        }
    }

    @Test fun reviewStartsEmptyAndSendsOnlySelectedCopyToPicker() {
        fixtureOnly()
        val catalog = app.catalogRepository.loadActiveCatalog()
        val p = catalog.procedures.first { it.id == "proc_ferry_cancel" }
        val image = EvidenceItem("original", "original.png", "image/png", "sample", "hash", addedAtIso = "")
        val masked = image.copy(id = "masked", isRedactedCopy = true, originalEvidenceId = image.id)
        val record = CaseRecord("sample", "Sample", "", p.id, p.authorityId,
            catalog.catalogVersion, evidence = listOf(image, masked), createdAtIso = "", updatedAtIso = "")
        val selection = AtomicReference<Set<String>>()
        val finished = CountDownLatch(1)
        greekScenario { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    MyRightsTheme {
                        ReviewExport(app.vaultStore, record, p, "Example", false, true, {}) {
                            selection.set(it)
                            finished.countDown()
                        }
                    }
                }
            }
            assertTrue(device.wait(Until.hasObject(By.text("Review ZIP contents")), 8_000))
            if (!device.hasObject(By.text("Choose where to save"))) {
                device.swipe(device.displayWidth / 2, device.displayHeight * 4 / 5,
                    device.displayWidth / 2, device.displayHeight / 3, 30)
            }
            assertTrue(device.wait(Until.hasObject(By.text("Selected copies · 0")), 8_000))
            tapText("Copy 1")
            assertTrue(device.wait(Until.hasObject(By.text("Selected copies · 1")), 8_000))
            tapText("Choose where to save")
            assertTrue(finished.await(8, TimeUnit.SECONDS))
            assertEquals(setOf(masked.id), selection.get())
        }
    }

    @Test fun nonSquareImageMapsDragToCopyCoordinates() {
        fixtureOnly()
        val source = createBitmap(480, 240).apply { eraseColor(Color.RED) }
        val saved = AtomicReference<List<RectF>>()
        greekScenario { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    MyRightsTheme { RedactionDialog(source, false, {}, saved::set) }
                }
            }
            val image = device.wait(Until.findObject(By.desc("Image to edit")), 12_000)!!.visibleBounds
            assertEquals(2f, image.width().toFloat() / image.height(), 0.04f)
            device.drag(image.left + image.width() / 4, image.top + image.height() / 4,
                image.left + image.width() * 3 / 4, image.top + image.height() * 3 / 4, 35)
            device.wait(Until.findObject(By.text("Save edited copy")), 8_000)!!.click()
            device.waitForIdle()
            val box = requireNotNull(saved.get()).single()
            assertTrue(box.contains(.5f, .5f) && !box.contains(.1f, .1f))
            assertEquals(Color.RED, source[240, 120])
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
        greekScenario { scenario ->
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
        greekScenario { scenario ->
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
            assertTrue("The checklist item was not checked", device.wait(Until.hasObject(By.checked(true)), 8_000))
            // System Back may dismiss the name keyboard first. The toolbar always requests exit.
            requireNotNull(device.wait(Until.findObject(By.desc("Back")), 8_000)).click()
            tap("Keep editing")
            assertTrue("The checked item was lost", device.wait(Until.hasObject(By.checked(true)), 8_000))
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
    @Test fun localizedCopyLoadsOnAndroidAndSubstitutesOnlyTheRequestedSlot() {
        fixtureOnly()
        val words = gr.myrights.app.ui.Translations
        val language = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales().get(0)?.language ?: "el"
        try {
            for (lang in words.languages) {
                words.load(app, lang)
                val label = gr.myrights.app.ui.tr("Emergency services")
                assertTrue(lang, label.isNotBlank() && label != "Emergency services")
                val answer = gr.myrights.app.ui.tr("Have you written to {0} about the problem?", "A{1}B")
                assertTrue(lang, "A{1}B" in answer && "{0}" !in answer && "Have you" !in answer)
                assertEquals(lang, "{{summary}}", gr.myrights.app.ui.tr("{{summary}}"))
            }
            words.load(app, "en")
            assertEquals("Emergency services", gr.myrights.app.ui.tr("Emergency services"))
        } finally {
            words.load(app, language)
        }
    }
}
