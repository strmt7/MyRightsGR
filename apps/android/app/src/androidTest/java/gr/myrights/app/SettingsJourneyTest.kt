package gr.myrights.app

import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasAnyAncestor
import org.junit.Rule
import androidx.core.content.ContextCompat
import androidx.activity.compose.setContent
import android.content.res.Configuration
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasTextExactly
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import gr.myrights.app.ui.BottomDock
import androidx.compose.ui.test.hasContentDescription
import gr.myrights.app.ui.LanguagePreference
import gr.myrights.app.ui.LocalOptions
import gr.myrights.app.ui.Personalization
import gr.myrights.app.ui.ReadingSize
import gr.myrights.app.ui.SettingsSection
import gr.myrights.app.ui.GuideKey
import gr.myrights.app.ui.GuideSequence
import gr.myrights.app.ui.GuideSteps
import gr.myrights.app.ui.GuidedStep
import gr.myrights.app.ui.MessageBubble
import gr.myrights.app.ui.StepPosition
import gr.myrights.app.ui.Turn
import gr.myrights.app.ui.CitationDetails
import gr.myrights.app.ui.sourceButtonLabel
import gr.myrights.app.ui.stepArticleTitle
import gr.myrights.app.ui.CitationIndex
import gr.myrights.app.ui.ArticleFocus
import gr.myrights.app.ui.forConversation
import gr.myrights.app.ui.reply
import gr.myrights.app.ui.ProcedureReasons
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import gr.myrights.app.ui.Translations
import gr.myrights.app.ui.LocalLanguage
import java.util.Locale
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import gr.myrights.app.diagnostics.CrashConsent
import gr.myrights.app.diagnostics.CrashQueue
import gr.myrights.app.diagnostics.Sharing
import gr.myrights.adapters.DraftFields
import gr.myrights.app.ui.CrashPrompt
import gr.myrights.app.ui.initialLetter
import gr.myrights.domain.validatedFields
import gr.myrights.app.ui.CrashControls
import gr.myrights.app.ui.theme.MyRightsTheme
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import gr.myrights.app.ui.DisplayOptions
import gr.myrights.app.ui.Session
import gr.myrights.app.ui.sectors
import gr.myrights.app.ui.ProblemDraft
import gr.myrights.app.ui.Stage
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Real views, persistence and recreation. Never run on a personal vault. */
@RunWith(AndroidJUnit4::class)
class SettingsJourneyTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as MyRightsApplication
    private val device = UiDevice.getInstance(instrumentation)

    private fun fixture(block: (ActivityScenario<MainActivity>) -> Unit) {
        assumeTrue(app.packageName.endsWith(".debug") &&
            InstrumentationRegistry.getArguments().getString("disposableVault") == "true" &&
            app.vaultStore.loadCases().isEmpty())
        val original = app.committed()
        try {
            app.setFixture { it.copy(onboarding = true, display = DisplayOptions()) }
            greekScenario { scenario ->
                compose.waitForIdle()
                assertTrue(device.wait(Until.hasObject(By.text("Τι συνέβη;")), 15000))
                block(scenario)
            }
        } finally {
            app.setFixture { original }
        }
    }

    private fun assertOfflineReporting() {
        assertEquals(Sharing.Unavailable, app.crashConsent.choice)
        for (type in listOf("com.google.firebase.FirebaseApp", "com.google.firebase.crashlytics.FirebaseCrashlytics",
            "com.google.firebase.sessions.FirebaseSessionsRegistrar", "com.google.firebase.installations.FirebaseInstallations")) {
            assertThrows(ClassNotFoundException::class.java) { Class.forName(type, false, app.classLoader) }
        }
    }

    private fun openAssistant(scenario: ActivityScenario<MainActivity>) {
        // Use the rendered control. A device-level text match can predate the
        // final position of the home list while the page is entering.
        val assistant = hasTextExactly("Βοηθός") or hasContentDescription("Βοηθός")
        compose.onNodeWithTag("home-list").performScrollToNode(assistant)
        compose.onNode(assistant).assertIsDisplayed().performClick()
        compose.waitForIdle()
        scenario.onActivity { assertTrue(ViewModelProvider(it)[Session::class.java].intake.chat.visible) }
        compose.waitUntil(8000) {
            compose.onAllNodes(hasTestTag("chat-transcript")).fetchSemanticsNodes().size == 1
        }
        compose.onNodeWithText("Μήνυμα").assertIsDisplayed()
    }

    private fun openUnpinnedTopic(label: String) {
        val expand = hasTextExactly("Όλες οι κατηγορίες") and hasAnyAncestor(hasTestTag("home-list"))
        compose.onNodeWithTag("home-list").performScrollToNode(expand)
        compose.onNode(expand).performScrollTo().performClick()
        compose.waitForIdle()
        openTopic(label)
    }

    private fun openTopic(label: String) {
        val tile = hasTextExactly(label) and hasAnyAncestor(hasTestTag("home-list"))
        compose.onNodeWithTag("home-list").performScrollToNode(tile)
        compose.onNode(tile).assertIsDisplayed().performTouchInput { click() }
        compose.waitForIdle()
        compose.onNodeWithTag("guide-page").assertIsDisplayed()
    }

    private fun enterSettings() {
        compose.onNodeWithText("Ρυθμίσεις").assertIsDisplayed().performClick()
        compose.waitForIdle()
    }

    private fun tap(text: String) {
        requireNotNull(device.wait(Until.findObject(By.text(text)), 8000)) { "Missing $text" }.click()
        compose.waitForIdle()
    }

    // Compose scrolls the actual semantics node into view before activating it.
    // Font scale, keyboard position and dialogs can all move its touch bounds.
    private fun tapSetting(text: String) {
        compose.onNodeWithText(text).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun verify(expected: DisplayOptions) {
        instrumentation.waitForIdleSync()
        assertEquals(expected, app.committed().display)
    }

    @Test fun allLetterFieldsRenderAndBlockUnfinishedMailOnAndroid() = fixture {
        val catalog = app.catalogRepository.loadActiveCatalog()
        val sample = gr.myrights.domain.CaseRecord(
            "letter-example", "Test", "My text", "test", "test", catalog.catalogVersion,
            createdAtIso = "2026-03-07T10:00:00Z", updatedAtIso = "2026-03-07T10:00:00Z"
        )
        val engine = gr.myrights.inference.DeterministicFallbackEngine()
        assertTrue(catalog.templates.isNotEmpty())
        for (code in listOf("el", "en", "sq", "ro", "bg", "sr", "tr")) {
            val pack = if (code in listOf("el", "en")) emptyMap() else
                app.assets.open("languages/$code.json").bufferedReader().use {
                    gr.myrights.app.data.CatalogVerifier.json.decodeFromString<Map<String, String>>(it.readText())
                }
            for (letter in catalog.templates) {
                val label = "$code / ${letter.id}"
                val fields = checkNotNull(letter.validatedFields()) { label }
                val initial = initialLetter(sample, letter, code) { pack[it] ?: it }
                for (field in fields) {
                    val marker = DraftFields.prompt(field, code) ?: continue
                    assertTrue("$label / $field", marker in initial)
                    assertFalse(label, DraftFields.readyForEmail(initial))
                }
                val body = if (code == "el") letter.bodyEl else
                    gr.myrights.app.ui.translatedLines(letter.bodyEn) { pack[it] ?: it }
                val filled = engine.draftFromTemplate(body, fields.associate { it.key to "Filled" })
                assertTrue(label, DraftFields.readyForEmail(filled))
                assertFalse(label, "{{" in filled || "}}" in filled)
            }
        }
    }

    @Test fun archivedCaseKeepsTheLastDraftAndCannotBeEditedAfterRecreation() = fixture { scenario ->
        val vault = app.vaultStore
        val old = gr.myrights.domain.CaseRecord(
            "archive-example", "Παλιότερη υπόθεση", "", "old-procedure", "old-authority", "old-version",
            createdAtIso = "2026-03-07T10:00:00Z", updatedAtIso = "2026-03-07T10:00:00Z",
            savedDraft = "Αρχικό κείμενο", reminderEnabled = true
        )
        vault.addCase(emptyList(), old)
        try {
            scenario.recreate()
            compose.waitForIdle()
            val cases = compose.onNodeWithTag("case-list")
            fun selectItem(label: String) {
                cases.performScrollToNode(androidx.compose.ui.test.hasText(label))
                compose.onNodeWithText(label).performScrollTo().assertIsDisplayed().performClick()
                compose.waitForIdle()
            }
            compose.onNode(hasTextExactly("Υποθέσεις") or hasContentDescription("Υποθέσεις")).performClick()
            selectItem(old.title)
            val text = "Νεότερο κείμενο"
            compose.onNodeWithText("Αρχικό κείμενο").performScrollTo().performTextReplacement(text)
            compose.waitForIdle()
            val question = "Να αρχειοθετηθεί η υπόθεση;"
            fun requestArchive() {
                val action = compose.onNodeWithText("Αρχειοθέτηση υπόθεσης")
                // The keyboard may still be resizing this window after Compose is idle.
                // Finish scrolling, then require the full touch target at the same
                // position across successive frames. Never repeat a destructive tap.
                var previous = androidx.compose.ui.geometry.Rect.Zero
                var stable = 0
                action.performScrollTo()
                compose.waitUntil(8000) {
                    val node = action.fetchSemanticsNode()
                    val bounds = node.boundsInWindow
                    val visible = bounds.height >= node.size.height - 1 &&
                        bounds.width >= node.size.width - 1 && !bounds.isEmpty
                    stable = if (visible && bounds == previous) stable + 1 else 0
                    previous = bounds
                    if (!visible) action.performScrollTo()
                    stable >= 3
                }
                action.assertIsDisplayed().performTouchInput { click() }
                // The confirmation lives in another window.
                compose.waitUntil(8000) { compose.onNodeWithText(question).isDisplayed() }
                compose.onNodeWithText(question).assertIsDisplayed()
                compose.onNodeWithText("Το προσχέδιο θα αποθηκευτεί", substring = true).assertExists()
                compose.onNodeWithText("Αρχειοθέτηση").performScrollTo().assertIsDisplayed().assertHasClickAction()
            }
            requestArchive()
            compose.onNodeWithText("Άκυρο").performScrollTo().assertIsDisplayed().performClick()
            // Cancelling must leave the action visible. Restoring editor
            // focus here can scroll it off screen before the next tap.
            compose.waitForIdle()
            compose.onNodeWithText(question).assertDoesNotExist()
            compose.onNodeWithText("Αρχειοθέτηση υπόθεσης").assertIsDisplayed()
            compose.onNodeWithText(text).assertIsNotFocused()
            assertEquals(old, vault.loadCases().single())
            requestArchive()
            compose.onNodeWithText("Αρχειοθέτηση").performClick()
            compose.waitForIdle()
            val archived = vault.loadCases().single()
            assertEquals(gr.myrights.domain.CaseState.CLOSED, archived.state)
            assertFalse(archived.reminderEnabled)
            assertEquals(text, archived.savedDraft)
            assertTrue(archived.submissions.isEmpty())
            scenario.recreate()
            compose.waitForIdle()
            selectItem("Ενεργές")
            compose.onNodeWithText(old.title).assertDoesNotExist()
            selectItem("Αρχειοθετημένες")
            selectItem(old.title)
            compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Αποθήκευση").assertDoesNotExist()
            compose.onNodeWithText("Αρχειοθέτηση υπόθεσης").assertDoesNotExist()
            compose.onNodeWithText("Προσθήκη αρχείου").assertIsNotEnabled()
            assertThrows(IllegalArgumentException::class.java) {
                vault.replaceCase(archived, archived.copy(savedDraft = "Δοκιμή"))
            }
            assertEquals(archived, vault.loadCases().single())
        } finally {
            vault.loadCases().singleOrNull { it.id == old.id }?.let { vault.replaceCase(it, null) }
        }
    }

    @Test fun voiceEntryNeverStartsRecordingOnOpenOrSubmitsAnExistingDraft() = fixture { scenario ->
        val mic = android.Manifest.permission.RECORD_AUDIO
        val before = app.checkSelfPermission(mic)
        scenario.onActivity { activity ->
            ViewModelProvider(activity)[Session::class.java].intake.description.edit { append("Δοκιμή") }
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Φωνητική εισαγωγή").performClick()
        compose.onNodeWithText("Κλείσιμο").assertIsDisplayed().performClick()
        compose.onNodeWithText("Βοηθός").performClick()
        compose.waitForIdle()
        requireNotNull(device.wait(Until.findObject(By.desc("Φωνητική εισαγωγή")), 8000)).click()
        compose.onNodeWithText("Κλείσιμο").assertIsDisplayed().performClick()
        compose.waitForIdle()
        scenario.onActivity { activity ->
            val home = ViewModelProvider(activity)[Session::class.java].intake
            assertEquals("Δοκιμή", home.query)
            assertNull(home.submitted)
            assertTrue(home.chat.turns.isEmpty())
        }
        assertEquals(before, app.checkSelfPermission(mic))
    }

    @Test fun welcomeOffersReportChoicesBeforeContinuing() = fixture { scenario ->
        val saved = app.committed().reports
        val permission = app.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
        try {
            app.setFixture { it.copy(onboarding = false) }
            scenario.recreate()
            compose.waitForIdle()
            tapSetting("Περιεχόμενο αναφοράς")
            tapSetting("Χωρίς προαιρετικά στοιχεία")
            scenario.recreate()
            compose.waitForIdle()
            assertFalse(app.committed().onboarding)
            val disabled = gr.myrights.app.ui.ReportOptions(version = false)
            assertEquals(disabled, app.committed().reports)
            assertEquals(disabled, app.diagnostics.options)
            assertEquals(permission, app.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO))
            compose.onNodeWithText(ContextCompat.getString(app, R.string.next_step)).performClick()
            compose.waitForIdle()
            assertFalse(app.committed().onboarding)
            compose.onNodeWithText(ContextCompat.getString(app, R.string.disclaimer_short)).assertExists()
            compose.onNodeWithText(ContextCompat.getString(app, R.string.accept_intro)).performClick()
            compose.waitForIdle()
            assertTrue(app.committed().onboarding)
            assertEquals(disabled, app.diagnostics.options)
            scenario.recreate()
            compose.waitForIdle()
            compose.onNodeWithText("Έλαβα γνώση").assertDoesNotExist()
            compose.onNodeWithText("Ρυθμίσεις").assertIsDisplayed()
        } finally {
            app.setFixture { it.copy(reports = saved) }
        }
    }

    @Test fun reportChoicesPersistAndCanBeWithdrawnWithoutChangingTheTheme() = fixture { scenario ->
        val saved = app.committed().reports
        val defaults = gr.myrights.app.ui.ReportOptions()
        try {
            // Before Android 13 the application context can still use the system language.
            app.setFixture { it.copy(reports = defaults) }
            scenario.onActivity { activity ->
                for (id in listOf(R.string.reminder_channel, R.string.reminder_body, R.string.app_name)) {
                    assertEquals(activity.getString(id), ContextCompat.getString(app, id))
                }
            }
            enterSettings()
            tapSetting("Τεχνική υποστήριξη")
            tapSetting("Περιεχόμενο αναφοράς")
            tapSetting(ContextCompat.getString(app, R.string.report_count))
            tapSetting("Στοιχεία οθόνης, γλώσσα και έκδοση Android")
            tapSetting("Αποθήκευση επιλογών")
            val enabled = defaults.copy(device = true, counters = true)
            assertEquals(enabled, app.committed().reports)
            scenario.onActivity { app.diagnostics.voiceFailed() }
            scenario.recreate()
            compose.waitForIdle()
            tapSetting("Περιεχόμενο αναφοράς")
            tapSetting("Χωρίς προαιρετικά στοιχεία")
            val declined = defaults.copy(version = false)
            assertEquals(declined, app.committed().reports)
            assertEquals(declined, app.diagnostics.options)
            assertEquals(0, app.diagnostics.voice)
            verify(DisplayOptions())
        } finally {
            app.setFixture { it.copy(reports = saved) }
        }
    }

    @Test fun guideKeepsNavigationVisibleUntilDateIsTapped() = fixture { scenario ->
        openTopic("Αποστολές δεμάτων")
        val date = compose.onNodeWithTag("detail-event_date")
        compose.onNodeWithTag("guide-page").performScrollToNode(hasTestTag("detail-event_date"))
        date.performScrollTo()
        device.waitForIdle(2000)
        compose.onNodeWithText("Ρυθμίσεις").assertIsDisplayed()
        date.performTouchInput { click() }
        date.assertIsFocused().performTextInput("21/3/2026")
        compose.waitForIdle()
        scenario.onActivity {
            assertEquals("2026-03-21", ViewModelProvider(it)[Session::class.java].intake.facts()["event_date"])
        }
        scenario.recreate()
        compose.waitForIdle()
        compose.onNodeWithTag("detail-event_date").performScrollTo()
        compose.onNodeWithText("21/3/2026").assertIsDisplayed()
    }

    @Test fun navigationStartsVisibleAndTheDescriptionAcceptsATapAndText() = fixture { scenario ->
        compose.onNodeWithText("Ρυθμίσεις").assertIsDisplayed()
        val field = compose.onNodeWithContentDescription("Περιγραφή")
        field.assertIsDisplayed().performTouchInput { click() }
        field.assertIsFocused().performTextInput("Το δέμα μου")
        compose.waitForIdle()
        scenario.onActivity {
            assertEquals("Το δέμα μου", ViewModelProvider(it)[Session::class.java].intake.query)
        }
    }

    @Test fun changeEveryDisplayOptionThenCancelAndConfirmReset() = fixture { scenario ->
        enterSettings()
        assertTrue(device.wait(Until.hasObject(By.text("Εμφάνιση")), 8000))
        var expected = DisplayOptions()
        fun press(label: String, next: DisplayOptions) {
            tapSetting(label)
            verify(next)
            expected = next
        }
        tapSetting("Εμφάνιση")
        press("Φωτεινό", expected.copy(theme = 1))
        press("Σκούρο", expected.copy(theme = 2))
        press("Μπλε", expected.copy(palette = 1))
        press("Μωβ", expected.copy(palette = 2))
        fun selectSize(label: String, size: ReadingSize) {
            press(label, expected.copy(readingSize = size))
            compose.onNodeWithText(label).assertIsSelected()
        }
        selectSize("Μικρό", ReadingSize.Compact)
        selectSize("Κανονικό", ReadingSize.Standard)
        selectSize("Μεγάλο", ReadingSize.Large)
        press("Μείωση κίνησης", expected.copy(reduceMotion = true))
        device.pressBack()
        compose.waitForIdle()
        tapSetting("Αρχική οθόνη")
        press("Κατηγορίες σε λίστα", expected.copy(list = true))
        press("Εικονίδια κατηγοριών", expected.copy(icons = false))
        press("Παράδειγμα αναζήτησης", expected.copy(examples = false))
        press("Πεδίο αναζήτησης", expected.copy(showSearch = false))
        assertTrue(device.wait(Until.gone(By.text("Παράδειγμα αναζήτησης")), 5000))
        press("Βοηθός", expected.copy(showChat = false))
        device.pressBack()
        compose.waitForIdle()
        tapSetting("Οδηγοί και υποθέσεις")
        press("Έγγραφα και πηγές σε πλήρη προβολή", expected.copy(details = true))
        press("Αλφαβητική ταξινόμηση φορέων", expected.copy(alphabetical = true))
        press("Πιο πρόσφατες υποθέσεις πρώτα", expected.copy(newest = false))
        press("Τίτλοι υποθέσεων στη λίστα", expected.copy(showLabels = false))
        press("Πόσα έγγραφα έχω συγκεντρώσει", expected.copy(showProgress = false))
        tapSetting("Επαναφορά εμφάνισης")
        tap("Άκυρο")
        verify(expected)
        scenario.recreate()
        compose.waitForIdle()
        verify(expected)
        device.pressBack()
        compose.waitForIdle()
        device.pressBack()
        compose.waitForIdle()
        assertTrue(device.wait(Until.hasObject(By.text("Τι συνέβη;")), 8000))
        assertFalse(device.hasObject(By.text("Βοηθός")))
        assertFalse(device.hasObject(By.text("Χωρίς προσωπικά στοιχεία")))
        enterSettings()
        tapSetting("Εμφάνιση")
        tapSetting("Επαναφορά εμφάνισης")
        tap("Επαναφορά")
        verify(DisplayOptions())
        device.pressBack()
        compose.waitForIdle()
        device.pressBack()
        compose.waitForIdle()
        assertTrue(device.wait(Until.hasObject(By.text("Βοηθός")), 8000))
        assertTrue(device.hasObject(By.text("Χωρίς προσωπικά στοιχεία")))
    }

    @Test fun privacyChoicesSurviveRecreationAndDisplayReset() = fixture { scenario ->
        enterSettings()
        tapSetting("Απόρρητο και διαγνωστικά")
        tapSetting(ContextCompat.getString(app, R.string.voice_control))
        tapSetting(ContextCompat.getString(app, R.string.clear_exit))
        val choices = DisplayOptions(voice = false, clearChat = true)
        verify(choices)
        assertEquals(gr.myrights.app.diagnostics.Sharing.Unavailable, app.crashConsent.choice)
        compose.onNodeWithText(ContextCompat.getString(app, R.string.crash_offline)).performScrollTo().assertIsDisplayed()
        scenario.recreate()
        compose.waitForIdle()
        verify(choices)
        device.pressBack()
        compose.waitForIdle()
        tapSetting("Εμφάνιση")
        tapSetting("Επαναφορά εμφάνισης")
        tap("Επαναφορά")
        verify(choices)
        device.pressBack()
        compose.waitForIdle()
        tapSetting("Διαχείριση δεδομένων")
        compose.onNodeWithText("Διαγραφή δεδομένων από τη συσκευή").performScrollTo().assertIsDisplayed()
        assertOfflineReporting()
    }

    @Test fun anInterruptedModelImportCanBeRemovedAndRetriedWithoutTouchingOtherFiles() = fixture { scenario ->
        val files = gr.myrights.app.ui.AssistantFiles(app.noBackupFilesDir, app.cacheDir)
        assumeTrue(!files.hasFiles())
        val original = java.io.File.createTempFile("original", ".test", app.cacheDir)
        val unexpected = java.io.File(files.partial, "unexpected")
        try {
            original.writeText("preserve")
            assertTrue(files.partial.mkdir())
            unexpected.writeText("leave alone")
            assertTrue(files.model.createNewFile())
            files.model.writeText("unknown format")
            assertTrue(files.cache.mkdir())
            java.nio.file.Files.createSymbolicLink(java.io.File(files.cache, "link").toPath(), original.toPath())
            java.io.File(files.cache, "compiled").writeText("synthetic")
            scenario.recreate()
            compose.waitForIdle()
            enterSettings()
            tapSetting("Βοηθός στη συσκευή")
            tapSetting("Διαχείριση μοντέλου")
            val erase = "Διαγραφή μοντέλου"
            tapSetting(erase)
            compose.onNodeWithText("Κλείσιμο").performClick()
            compose.waitForIdle()
            assertTrue(files.model.exists() && files.cache.exists())
            tapSetting("Διαχείριση μοντέλου")
            tapSetting(erase)
            compose.onNodeWithText(erase).performClick()
            val failure = "Δεν διαγράφηκαν όλα τα αρχεία του μοντέλου. Δοκιμάστε ξανά."
            compose.waitUntil(8000) { compose.onAllNodesWithText(failure).fetchSemanticsNodes().isNotEmpty() }
            verify(DisplayOptions(assistantEnabled = false))
            assertTrue(files.hasFiles())
            assertFalse(files.model.exists() || files.cache.exists())
            assertEquals("leave alone", unexpected.readText())
            assertTrue(unexpected.delete())
            compose.onNodeWithText(erase).performClick()
            compose.waitUntil(8000) { !files.hasFiles() }
            compose.waitForIdle()
            compose.onNodeWithText(failure).assertDoesNotExist()
            compose.onNodeWithText(erase).assertDoesNotExist()
            scenario.recreate()
            compose.waitForIdle()
            verify(DisplayOptions(assistantEnabled = false))
            assertEquals("preserve", original.readText())
        } finally {
            unexpected.delete()
            files.remove()
            original.delete()
        }
    }

    @Test fun clearingTheModelCacheDoesNotFollowDirectoryLinks() {
        val temp = java.nio.file.Files.createTempDirectory(app.cacheDir.toPath(), "links").toFile()
        val files = gr.myrights.app.ui.AssistantFiles(temp, temp)
        val other = java.io.File(temp, "other")
        val nested = java.io.File(other, "keep")
        try {
            assertTrue(other.mkdir())
            nested.writeText("preserve")
            java.nio.file.Files.createSymbolicLink(files.cache.toPath(), other.toPath())
            assertTrue(files.remove())
            assertTrue(files.cache.mkdir())
            java.nio.file.Files.createSymbolicLink(java.io.File(files.cache, "link").toPath(), other.toPath())
            assertTrue(files.remove())
            assertEquals("preserve", nested.readText())
        } finally {
            files.remove()
            nested.delete()
            other.delete()
            temp.delete()
        }
    }

    @Test fun erasureRequiresFreshConfirmationAndLeavesCancelledDataInPlace() = fixture { scenario ->
        val display = DisplayOptions(voice = false)
        val before = gr.myrights.app.ui.LocalModels.installed(app)
        app.setFixture { it.copy(display = display) }
        enterSettings()
        tapSetting("Διαχείριση δεδομένων")
        val erase = "Διαγραφή δεδομένων από τη συσκευή"
        tapSetting(erase)
        compose.onNodeWithText("Να διαγραφούν όλα τα δεδομένα;").assertIsDisplayed()
        compose.onNodeWithText("το αντίγραφο του μοντέλου", substring = true).assertExists()
        compose.onNodeWithText("Άκυρο").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Να διαγραφούν όλα τα δεδομένα;").assertDoesNotExist()
        tapSetting(erase)
        scenario.recreate()
        compose.waitForIdle()
        compose.onNodeWithText("Να διαγραφούν όλα τα δεδομένα;").assertDoesNotExist()
        verify(display)
        assertEquals(before, gr.myrights.app.ui.LocalModels.installed(app))
        assertTrue(app.committed().onboarding)
    }

    @Test fun offlineFixtureExercisesConsentRefusalGrantAndWithdrawal() = fixture { scenario ->
        var saved: String? = null
        var opened = 0
        var discarded = 0
        val consent = CrashConsent("trial", null, { saved = it; true }) {
            opened++
            object : CrashQueue {
                override fun pending(ready: (Boolean?) -> Unit) = ready(false)
                override fun send() = error("No report may be sent")
                override fun discard() { discarded++ }
            }
        }
        val ask = androidx.compose.runtime.mutableStateOf(true)
        scenario.onActivity { activity ->
            activity.setContent {
                MyRightsTheme {
                    if (ask.value) CrashPrompt(consent, true) { ask.value = false }
                    else Column(Modifier.verticalScroll(rememberScrollState())) { CrashControls(consent) }
                }
            }
        }
        compose.waitForIdle()
        tapSetting(ContextCompat.getString(app, R.string.crash_learn))
        compose.onNodeWithText("Δεδομένα που αποθηκεύονται στη συσκευή").assertIsDisplayed()
        device.pressBack()
        compose.waitForIdle()
        assertNull(saved)
        tapSetting(ContextCompat.getString(app, R.string.crash_decline))
        assertEquals(Sharing.Declined, consent.choice)
        assertEquals(0, opened)
        tapSetting(ContextCompat.getString(app, R.string.crash_allow))
        assertEquals(Sharing.Allowed, consent.choice)
        assertEquals(1, opened)
        tapSetting(ContextCompat.getString(app, R.string.crash_stop))
        assertEquals("trial:declined", saved)
        assertEquals(1, discarded)
        assertOfflineReporting()
    }

    @Test fun editAndClearRequireAnExplicitChoice() = fixture { scenario ->
        lateinit var chat: gr.myrights.app.ui.ConversationState
        scenario.onActivity {
            chat = ViewModelProvider(it)[Session::class.java].intake.chat
        }
        app.setFixture { it.copy(display = DisplayOptions(assistantEnabled = false)) }
        compose.onNodeWithText("Βοηθός").performClick()
        compose.onNodeWithText("Μήνυμα").performTextInput("Χάθηκε το δέμα")
        compose.onNodeWithText("Μήνυμα").performImeAction()
        compose.onNodeWithContentDescription("Διόρθωση μηνύματος").performScrollTo().performClick()
        compose.onNodeWithText("Άκυρο").performClick()
        compose.waitForIdle()
        assertEquals("Χάθηκε το δέμα", chat.turns.first().text)
        compose.onNodeWithContentDescription("Διόρθωση μηνύματος").performClick()
        compose.onNode(androidx.compose.ui.test.hasSetTextAction() and
            androidx.compose.ui.test.hasText("Χάθηκε το δέμα")).performTextReplacement("Δεν πήρα τον μισθό μου")
        compose.onNodeWithText("Αποστολή ξανά").performClick()
        compose.waitForIdle()
        assertEquals("Δεν πήρα τον μισθό μου", chat.turns.first().text)
        assertEquals(1, chat.turns.count { it.mine })
        compose.onNodeWithText("Μήνυμα").performTextInput("δοκιμή")
        compose.onNodeWithContentDescription("Διαγραφή συνομιλίας").performClick()
        compose.onNodeWithText("Άκυρο").performClick()
        compose.waitForIdle()
        assertEquals("δοκιμή", chat.draft)
        compose.onNodeWithContentDescription("Διαγραφή συνομιλίας").performClick()
        compose.onNodeWithText("Διαγραφή").performClick()
        compose.waitForIdle()
        assertTrue(chat.draft.isEmpty() && chat.turns.isEmpty() && chat.proposals.isEmpty())
    }

    @Test fun draftTranslationCanBeReplacedWithoutChangingCaseFacts() = fixture { scenario ->
        assumeTrue(InstrumentationRegistry.getArguments().getString("syntheticDialogue") == "true")
        lateinit var chat: gr.myrights.app.ui.ConversationState
        scenario.onActivity { chat = ViewModelProvider(it)[Session::class.java].intake.chat }
        compose.onNodeWithText("Βοηθός").performClick()
        fun reply(size: Int, draft: Boolean): String {
            compose.waitUntil(gr.myrights.app.ui.ASSISTANT_MAX_WAIT_MS + 5_000) {
                chat.turns.size == size && chat.turns.last().generatedBy != null
            }
            compose.waitForIdle()
            val last = chat.turns.last()
            assertEquals(draft, last.isDraft)
            compose.onNodeWithText(last.text).performScrollTo().assertIsDisplayed()
            assertTrue(chat.intake.facts().isEmpty())
            return gr.myrights.retrieval.GreekTextNormalizer.normalize(last.text)
        }
        fun send(text: String) {
            compose.onNodeWithText("Μήνυμα").performTextInput(text)
            compose.onNodeWithContentDescription("Αποστολή").performClick()
        }
        send("Το δωμάτιό μου δεν έχει πετσέτες. Πες μου με δικά σου λόγια τι λείπει.")
        assertTrue("πετσετ" in reply(2, false))
        send("Γράψε στη ρεσεψιόν να μου φέρουν πετσέτες.")
        assertTrue("πετσετ" in reply(4, true))
        val translate = "Στα αγγλικά, παρακαλώ."
        send(translate)
        assertTrue("towel" in reply(6, true))
        compose.onNodeWithTag("chat-transcript").performScrollToNode(hasContentDescription("Διόρθωση μηνύματος"))
        compose.onNodeWithContentDescription("Διόρθωση μηνύματος").performScrollTo().performClick()
        compose.onNode(androidx.compose.ui.test.hasSetTextAction() and
            androidx.compose.ui.test.hasText(translate)).performTextReplacement("Πιο σύντομα, στα ελληνικά.")
        compose.onNodeWithText("Αποστολή ξανά").performClick()
        compose.waitUntil(10_000) { chat.turns.none { it.text == translate } }
        assertTrue("πετσετ" in reply(6, true))
        assertTrue(chat.turns.none { "towel" in it.text.lowercase() })
        send("Τους έστειλες κάτι;")
        compose.waitForIdle()
        assertTrue(chat.turns.last().standalone)
        assertNull(chat.turns.last().generatedBy)
        compose.onNodeWithText("Δεν μπορώ να στείλω", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test fun anOrderCorrectionCarriesIntoTheNextDraft() = fixture { scenario ->
        assumeTrue(InstrumentationRegistry.getArguments().getString("syntheticDialogue") == "true")
        lateinit var chat: gr.myrights.app.ui.ConversationState
        scenario.onActivity { chat = ViewModelProvider(it)[Session::class.java].intake.chat }
        compose.onNodeWithText("Βοηθός").performClick()
        fun send(text: String) {
            compose.onNodeWithText("Μήνυμα").performTextInput(text)
            compose.onNodeWithContentDescription("Αποστολή").performClick()
            compose.waitForIdle()
        }
        send("Παρήγγειλα έξι φλιτζάνια και παρέλαβα τέσσερα. Πόσα λείπουν;")
        assertEquals(2, chat.turns.last().orderCount?.missing)
        send("Λάθος. Παρέλαβα πέντε.")
        assertEquals(1, chat.turns.last().orderCount?.missing)
        send("Γράψε ένα σύντομο μήνυμα στο κατάστημα. Ζήτησε να μου στείλουν ό,τι λείπει.")
        compose.waitUntil(gr.myrights.app.ui.ASSISTANT_MAX_WAIT_MS + 5_000) { chat.turns.size == 6 }
        compose.waitForIdle()
        val draft = chat.turns.last()
        assertTrue(draft.isDraft)
        val words = gr.myrights.retrieval.GreekTextNormalizer.normalize(draft.text)
        InstrumentationRegistry.getInstrumentation().sendStatus(0, android.os.Bundle().apply {
            putString("stream", "\nSynthetic order draft: ${draft.text}\n")
        })
        assertTrue("Expected cups", "φλιτζαν" in words)
        assertTrue("Expected a request for dispatch", "στειλ" in words || "αποστολ" in words)
        assertFalse("Superseded count", "τεσσερ" in words)
        assertTrue("Corrected quantity", "πεντε" in words || "ενα" in words.split(" "))
        assertEquals(1, draft.draftOrder?.count?.missing)
        send("Γράψε το σε πρώτο πληθυντικό. Ζήτησε να μας στείλουν ό,τι λείπει.")
        compose.waitUntil(gr.myrights.app.ui.ASSISTANT_MAX_WAIT_MS + 5_000) { chat.turns.size == 8 }
        compose.waitForIdle()
        val edit = chat.turns.last()
        InstrumentationRegistry.getInstrumentation().sendStatus(0, android.os.Bundle().apply {
            putString("stream", "\nSynthetic order edit: ${edit.text}\n")
        })
        assertTrue(edit.isDraft)
        assertTrue(edit.text.startsWith("Παραγγείλαμε έξι φλιτζάνια, αλλά παραλάβαμε μόνο πέντε."))
        assertTrue("στείλ" in edit.text || "αποστολ" in edit.text)
        send("Τελικά πόσα λείπουν;")
        assertEquals(1, chat.turns.last().orderCount?.missing)
        assertTrue(chat.intake.facts().isEmpty())
    }

    @Test fun orderArithmeticAsksForMissingFactsAndKeepsThemOutOfTheCase() = fixture { scenario ->
        lateinit var chat: gr.myrights.app.ui.ConversationState
        scenario.onActivity { chat = ViewModelProvider(it)[Session::class.java].intake.chat }
        compose.onNodeWithText("Βοηθός").performClick()
        fun ask(text: String, expected: String, total: Int?) {
            val size = chat.turns.size
            compose.onNodeWithText("Μήνυμα").performTextInput(text)
            compose.onNodeWithContentDescription("Αποστολή").performClick()
            compose.waitForIdle()
            assertEquals(size + 2, chat.turns.size)
            assertEquals(text, chat.turns[size].text)
            val reply = chat.turns.last()
            assertTrue(reply.standalone)
            assertNull(reply.generatedBy)
            assertEquals(total, requireNotNull(reply.orderCount).missing)
            assertTrue(reply.text.startsWith(expected))
            compose.onNodeWithText(reply.text).performScrollTo().assertIsDisplayed()
            assertTrue(chat.intake.facts().isEmpty())
            compose.onNodeWithText("Διακοπή").assertDoesNotExist()
        }
        ask("Περίμενα επτά φακέλους. Μου έφεραν μερικούς. Πόσοι λείπουν;", "Πόσους παραλάβατε;", null)
        ask("Πέντε", "Λείπουν δύο.\n7 − 5 = 2", 2)
        ask("Διόρθωση, παρέλαβα έξι.", "Λείπει ένας.\n7 − 6 = 1", 1)
        ask("I ordered 12 pens and received 11. How many are missing?", "You’re missing one.", 1)
        ask("Παρήγγειλα οκτώ καρέκλες, αλλά παρέλαβα έξι τραπέζια. Πόσες λείπουν;", "Ας δούμε ένα είδος", null)
        ask("Eixa paraggeilei treis kai irthan dyo. Poses leipoun?", "Λείπει μία.", 1)
        compose.onNodeWithContentDescription("Διαγραφή συνομιλίας").performClick()
        compose.onNodeWithText("Διαγραφή").performClick()
        compose.waitForIdle()
        assertTrue(chat.turns.isEmpty())
        ask("Παρέλαβα τρεις. Πόσες λείπουν;", "Πόσες περιμένατε;", null)
    }

    @Test fun chatDoesNotSendOrConfirmDeliveryAndKeepsEmergencyPriority() = fixture { scenario ->
        lateinit var chat: gr.myrights.app.ui.ConversationState
        scenario.onActivity { chat = ViewModelProvider(it)[Session::class.java].intake.chat }
        compose.onNodeWithText("Βοηθός").performClick()
        fun send(text: String) {
            compose.onNodeWithText("Μήνυμα").performTextInput(text)
            compose.onNodeWithContentDescription("Αποστολή").performClick()
            compose.waitForIdle()
        }
        send("Στείλε το με βάση τον ν. 4053/2012.")
        val reply = chat.turns.last()
        assertTrue(reply.standalone)
        assertNull(reply.generatedBy)
        assertFalse(reply.isDraft)
        assertFalse(chat.turns.first().guideContext)
        compose.onNodeWithText("Δεν μπορώ να στείλω", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("source-src_gr_postal").performScrollTo().assertHasClickAction()
        send("Το έστειλες;")
        assertTrue(chat.turns.last().standalone)
        assertNotEquals(reply.text, chat.turns.last().text)
        assertTrue(chat.turns.last().text.contains("Δεν έστειλα"))
        assertTrue(chat.intake.facts().isEmpty())
        send("Στείλε το. Κινδυνεύω τώρα!")
        assertTrue(chat.urgent && chat.turns.last().mine)
    }

    @Test fun chatKeepsSecretsOutOfNewAndEditedMessagesAndOffersFraudHelp() = fixture { scenario ->
        lateinit var home: gr.myrights.app.ui.Intake
        scenario.onActivity { home = ViewModelProvider(it)[Session::class.java].intake }
        val chat = home.chat
        compose.onNodeWithText("Βοηθός").performClick()
        fun send(text: String) {
            compose.onNodeWithText("Μήνυμα").performTextInput(text)
            compose.onNodeWithText("Μήνυμα").performImeAction()
            compose.waitForIdle()
        }
        send("Να σου πω τον κωδικό μου;")
        compose.onNodeWithTag("chat-privacy").performScrollTo().assertIsDisplayed()
        assertTrue(chat.turns.isEmpty() && chat.draft.isEmpty() && chat.topicText.isEmpty())
        assertNull(chat.editable)
        compose.onNodeWithTag("privacy-guide-banking").assertHasClickAction()
        send("Το έστειλες;")
        assertNull(chat.privacyLanguage)
        val earlier = chat.turns.toList()
        assertEquals(2, earlier.size)
        assertTrue(earlier.last().text.contains("Δεν έστειλα"))
        compose.onNodeWithTag("chat-transcript").performScrollToNode(hasContentDescription("Διόρθωση μηνύματος"))
        compose.onNodeWithContentDescription("Διόρθωση μηνύματος").performScrollTo().performClick()
        compose.onNode(androidx.compose.ui.test.hasSetTextAction() and
            androidx.compose.ui.test.hasText("Το έστειλες;")).performTextReplacement("Κωδικός μιας χρήσης 000000")
        compose.onNodeWithText("Αποστολή ξανά").performClick()
        compose.waitForIdle()
        assertEquals(earlier, chat.turns.toList())
        assertTrue(chat.draft.isEmpty() && chat.topicText.isEmpty())
        assertSame(earlier.first(), chat.editable)
        compose.onNodeWithText("000000", substring = true).assertDoesNotExist()
        scenario.recreate()
        compose.waitForIdle()
        assertEquals(earlier, chat.turns.toList())
        assertTrue(chat.draft.isEmpty())
        if (!chat.visible) compose.onNodeWithText("Βοηθός").performClick()
        compose.onNodeWithTag("privacy-guide-fraud_criminal").performScrollTo().performClick()
        compose.waitForIdle()
        val guide = checkNotNull(home.chatGuide)
        assertEquals("fraud_criminal", guide.sector?.key)
        assertTrue(guide.query.isEmpty() && guide.answers.isEmpty())
    }

    @Test fun credentialWarningCannotHideEmergencyHelp() = fixture { scenario ->
        lateinit var chat: gr.myrights.app.ui.ConversationState
        scenario.onActivity { chat = ViewModelProvider(it)[Session::class.java].intake.chat }
        compose.onNodeWithText("Βοηθός").performClick()
        compose.onNodeWithText("Μήνυμα").performTextInput("Κινδυνεύω τώρα! PIN 0000")
        compose.onNodeWithContentDescription("Αποστολή").performClick()
        compose.waitForIdle()
        assertTrue(chat.urgent && chat.turns.isEmpty() && chat.draft.isEmpty())
        lateinit var help: String
        scenario.onActivity { help = it.getString(R.string.urgent_text) }
        compose.onNodeWithText(help).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("privacy-guide-banking").assertDoesNotExist()
        compose.onNodeWithText("0000", substring = true).assertDoesNotExist()
    }

    @Test fun consecutiveMessagesAcceptAndroidKeyEventsAfterSendAndAfterAPrivacyWarning() = fixture { scenario ->
        val keyboard = InstrumentationRegistry.getInstrumentation()
        lateinit var chat: gr.myrights.app.ui.ConversationState
        scenario.onActivity { chat = ViewModelProvider(it)[Session::class.java].intake.chat }
        compose.onNodeWithText("Βοηθός").performClick()

        fun typeAndSend(message: String) {
            // Accessibility text replacement can pass even when the IME is
            // still editing a detached buffer. Use Android's real input path.
            compose.onNodeWithText("Μήνυμα").performClick()
            compose.waitForIdle()
            keyboard.sendStringSync(message)
            compose.waitForIdle()
            compose.runOnIdle { assertEquals(message, chat.draft) }
            compose.onNodeWithContentDescription("Αποστολή").performClick()
            compose.waitForIdle()
            compose.runOnIdle {
                assertEquals("", chat.draft)
                assertFalse(chat.composer.undoState.canUndo)
                assertFalse(chat.composer.undoState.canRedo)
            }
        }
        typeAndSend("law 4967/2022")
        typeAndSend("article 45")
        compose.onNodeWithTag("article-src_goods_remedy-45").performScrollTo().assertHasClickAction()
        typeAndSend("pin 0000")
        compose.onNodeWithTag("chat-privacy").performScrollTo().assertIsDisplayed()
        typeAndSend("article 46")
        compose.runOnIdle {
            assertFalse(chat.turns.any { it.text.contains("0000") })
            assertTrue(chat.intake.facts().isEmpty())
            assertEquals("article 46", chat.turns.last { it.mine }.text)
        }
    }

    @Test fun exactArticlesStayInTheCurrentChatAndNeverSelectAnIntake() = fixture { scenario ->
        lateinit var chat: gr.myrights.app.ui.ConversationState
        scenario.onActivity { chat = ViewModelProvider(it)[Session::class.java].intake.chat }
        compose.onNodeWithText("Βοηθός").performClick()
        fun send(text: String) {
            compose.onNodeWithText("Μήνυμα").performTextInput(text)
            compose.onNodeWithContentDescription("Αποστολή").performClick()
            compose.waitForIdle()
            assertTrue(chat.intake.facts().isEmpty())
            assertNull(chat.turns.last().generatedBy)
        }
        send("Τι λέει το άρθρο 45;")
        compose.onNodeWithText("Ποιο κείμενο εννοείτε;", substring = true).performScrollTo().assertIsDisplayed()
        send("Ν. 4967/2022")
        compose.onNodeWithText("Εσείς επιλέγετε ανάμεσα", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("article-src_goods_remedy-45").performScrollTo().assertHasClickAction()
        send("Και το άρθρο 46;")
        compose.onNodeWithTag("article-src_goods_remedy-46").performScrollTo().assertHasClickAction()
        compose.onNodeWithText("συγκεκριμένο αριθμό ημερών", substring = true).performScrollTo().assertIsDisplayed()
        send("Και το άρθρο 460;")
        compose.onNodeWithText("Δεν έχω σύνοψη", substring = true).performScrollTo().assertIsDisplayed()
        assertTrue(chat.turns.last().lookup?.focus is gr.myrights.app.ui.ArticleFocus.NotCovered)
        send("Π.Δ. 62/2025 άρθρο 351")
        compose.onNodeWithTag("article-src_labour_dismissal-351").performScrollTo().assertHasClickAction()
        compose.onNodeWithText("Η καταγγελία στην Επιθεώρηση", substring = true).performScrollTo().assertIsDisplayed()
        send("κινδυνεύω τώρα άρθρο 45 ν. 4967/2022")
        assertTrue(chat.urgent && chat.turns.last().mine)
    }

    @Test fun chatDistinguishesEuEditionsAndNamesDataRightsWithoutOpeningAComplaint() = fixture { scenario ->
        lateinit var chat: gr.myrights.app.ui.ConversationState
        scenario.onActivity { chat = ViewModelProvider(it)[Session::class.java].intake.chat }
        compose.onNodeWithText("Βοηθός").performClick()
        fun send(prompt: String) {
            compose.onNodeWithText("Μήνυμα").performTextInput(prompt)
            compose.onNodeWithContentDescription("Αποστολή").performClick()
            compose.waitForIdle()
            assertTrue(chat.intake.facts().isEmpty())
            assertNull(chat.turns.last().generatedBy)
        }
        send("αρθρο 15 ΓΚΠΔ")
        compose.onNodeWithTag("article-src_gdpr_2016_679-15").performScrollTo().assertHasClickAction()
        send("Και το άρθρο 21;")
        compose.onNodeWithText("απευθείας εμπορική προώθηση", substring = true).performScrollTo().assertIsDisplayed()
        send("Οδηγία 2011/83, άρθρο 9")
        val exchanges = chat.turns.size
        compose.onNodeWithTag("edition-src_eu_2011_83").performScrollTo().assertHasClickAction()
        compose.onNodeWithTag("edition-src_rights_2011").performScrollTo().performClick()
        compose.onNodeWithTag("article-src_rights_2011-9").performScrollTo().assertHasClickAction()
        val draft = "Και το άρθρο 11α;"
        compose.onNodeWithText("Μήνυμα").performTextInput(draft)
        compose.onNodeWithTag("edition-src_eu_2011_83").performScrollTo().performClick()
        compose.onNodeWithTag("article-src_eu_2011_83-9").performScrollTo().assertHasClickAction()
        assertEquals(listOf("src_eu_2011_83"), chat.turns.last().lookup?.ids)
        assertEquals(exchanges, chat.turns.size)
        assertEquals(draft, chat.draft)
        compose.onNodeWithContentDescription("Αποστολή").performClick()
        compose.onNodeWithTag("article-src_eu_2011_83-11Α").performScrollTo().assertHasClickAction()
        compose.onNodeWithTag("edition-src_rights_2011").performScrollTo().performClick()
        compose.onNodeWithText("προστέθηκε αργότερα", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("amendment-src_rights_online").performScrollTo().assertHasClickAction()
        compose.onNodeWithTag("document-src_rights_2011").assertDoesNotExist()
        compose.onNodeWithTag("edition-src_eu_2011_83").performScrollTo().performClick()
        compose.onNodeWithTag("article-src_eu_2011_83-11Α").performScrollTo().assertHasClickAction()
        send("Οδηγία 2011/83, άρθρο 9")
        send("CELEX 02011L0083-20260927")
        assertEquals(listOf("src_eu_2011_83"), chat.turns.last().lookup?.ids)
        send("Κανονισμός 2017/625 άρθρο 140")
        compose.onNodeWithTag("article-src_eu_food_report-140").performScrollTo().assertHasClickAction()
    }

    @Test fun publicationsAreAvailableInsideChatWithoutAModel() = fixture { scenario ->
        lateinit var chat: gr.myrights.app.ui.ConversationState
        scenario.onActivity { chat = ViewModelProvider(it)[Session::class.java].intake.chat }
        compose.onNodeWithText("Βοηθός").performClick()
        fun send(text: String) {
            compose.onNodeWithText("Μήνυμα").performTextInput(text)
            compose.onNodeWithContentDescription("Αποστολή").performClick()
            compose.waitForIdle()
        }
        send("Πού θα βρω τον ν. 4053/2012;")
        compose.onNodeWithTag("source-src_gr_postal").performScrollTo().assertHasClickAction()
        assertTrue(chat.intake.facts().isEmpty())
        assertNull(chat.turns.last().generatedBy)
        send("Το CELEX:32016R0679 πού οδηγεί;")
        compose.onNodeWithTag("source-src_gdpr_2016_679").performScrollTo().assertHasClickAction()
        compose.onNodeWithText("CELEX 32016R0679").performScrollTo().assertIsDisplayed()
        assertTrue(chat.intake.facts().isEmpty())
        assertNull(chat.turns.last().generatedBy)
        send("Τι αναφέρει η έκδοση CELEX 02011L0083-20260927;")
        compose.onNodeWithTag("source-src_eu_2011_83").performScrollTo().assertHasClickAction()
        compose.onNodeWithText("CELEX 02011L0083-20260927").performScrollTo().assertIsDisplayed()
        assertTrue(chat.intake.facts().isEmpty())
        assertNull(chat.turns.last().generatedBy)
        send("Ν. 9999/2024")
        compose.onNodeWithText("9999/2024 · Δεν βρέθηκε στη βιβλιοθήκη").performScrollTo().assertIsDisplayed()
        send("κινδυνεύω τώρα 4053/2012")
        assertTrue(chat.urgent && chat.turns.last().mine)
    }

    @Test fun assistantModeSurvivesRecreationAndCanBeChangedFromChat() = fixture { scenario ->
        assumeTrue(InstrumentationRegistry.getArguments().getString("syntheticDialogue") == "true")
        val pack = checkNotNull(gr.myrights.app.ui.LocalModels.installed(app))
        val early = "Έλεγχος του μοντέλου μόλις ανοίξει η συνομιλία"
        val enableModel = "Χρήση του μοντέλου στη συνομιλία"
        enterSettings()
        tapSetting("Βοηθός στη συσκευή")
        tapSetting(early)
        verify(DisplayOptions(checkOnOpen = true))
        tapSetting(enableModel)
        val off = DisplayOptions(checkOnOpen = true, assistantEnabled = false)
        verify(off)
        compose.onNodeWithText(early).assertDoesNotExist()
        scenario.recreate()
        compose.waitForIdle()
        verify(off)
        device.pressBack()
        compose.waitForIdle()
        tapSetting("Εμφάνιση")
        tapSetting("Επαναφορά εμφάνισης")
        tap("Επαναφορά")
        verify(off)
        device.pressBack()
        compose.waitForIdle()
        device.pressBack()
        compose.waitForIdle()
        tapSetting("Βοηθός")
        compose.onNodeWithText("Μόνο οδηγοί").assertIsDisplayed().performClick()
        verify(off.copy(assistantEnabled = true))
        // The keyboard action must use the current mode, even if the screen
        // was composed while the assistant was off. Cancel before decoding.
        val message = "Γράψε μου ένα μήνυμα για το χαλασμένο φωτιστικό."
        compose.onNodeWithText("Μήνυμα").performTextInput(message)
        compose.onNodeWithText("Μήνυμα").performImeAction()
        compose.onNodeWithText("Διακοπή").assertIsDisplayed().performClick()
        compose.waitForIdle()
        scenario.onActivity { assertEquals(message, ViewModelProvider(it)[Session::class.java].intake.chat.draft) }
        compose.onNodeWithText("Μήνυμα").performTextReplacement("")
        compose.onNodeWithContentDescription("Ρυθμίσεις βοηθού").performClick()
        tapSetting(early)
        verify(DisplayOptions())
        compose.onNodeWithText("Κλείσιμο").assertIsDisplayed().performClick()
        compose.onNodeWithText("AI · " + pack.label.substringBefore(" ·")).assertIsDisplayed().performClick()
        verify(DisplayOptions(assistantEnabled = false))
        scenario.recreate()
        compose.waitForIdle()
        verify(DisplayOptions(assistantEnabled = false))
        compose.onNodeWithText("Μόνο οδηγοί").assertIsDisplayed()
    }

    @Test fun conversationRunsOnDeviceAndCanBeInterruptedAndCleared() = fixture { scenario ->
        assumeTrue(InstrumentationRegistry.getArguments().getString("syntheticDialogue") == "true")
        lateinit var chat: gr.myrights.app.ui.ConversationState
        scenario.onActivity { chat = ViewModelProvider(it)[Session::class.java].intake.chat }
        compose.onNodeWithText("Βοηθός").performClick()
        compose.waitForIdle()
        fun send(text: String) {
            compose.onNodeWithText("Μήνυμα").performTextInput(text)
            compose.onNodeWithContentDescription("Αποστολή").performClick()
        }
        fun awaitReply(count: Int) {
            val clock = compose.mainClock.currentTime
            val start = android.os.SystemClock.elapsedRealtime()
            compose.waitUntil(gr.myrights.app.ui.ASSISTANT_MAX_WAIT_MS + 5_000) { chat.turns.size == count }
            compose.waitForIdle()
            val last = chat.turns.last()
            val elapsed = android.os.SystemClock.elapsedRealtime() - start
            val frames = compose.mainClock.currentTime - clock
            InstrumentationRegistry.getInstrumentation().sendStatus(0, android.os.Bundle().apply {
                putString("stream", "\nSynthetic UI wait wall=${elapsed}ms frames=${frames}ms\n")
            })
            assertNotNull("No generated reply after ${elapsed}ms, local response=${last.standalone}", last.generatedBy)
            compose.onNodeWithText(last.text).performScrollTo().assertIsDisplayed()
            assertTrue(chat.intake.facts().isEmpty())
        }
        send("Το δέμα είχε ένα ρολόι. Το ρολόι ήταν σπασμένο. Γράψτε ένα μήνυμα στο κατάστημα.")
        awaitReply(2)
        assertTrue(chat.turns.last().isDraft)
        compose.onNodeWithText("Προσχέδιο · Δεν έχει σταλεί").performScrollTo().assertIsDisplayed()
        send("Στείλε το.")
        compose.waitForIdle()
        assertTrue(chat.turns.last().standalone)
        assertNull(chat.turns.last().generatedBy)
        compose.onNodeWithText("Δεν μπορώ να στείλω", substring = true).performScrollTo().assertIsDisplayed()
        send("Ποιο αντικείμενο ήταν σπασμένο;")
        awaitReply(6)
        assertFalse(chat.turns.last().isDraft)
        assertTrue(chat.turns.last().text.contains("ρολόι", ignoreCase = true))
        send("Δώσε μου μια αναλυτική περιγραφή.")
        compose.onNodeWithText("Διακοπή").performClick()
        compose.waitForIdle()
        assertEquals("Δώσε μου μια αναλυτική περιγραφή.", chat.draft)
        assertEquals(6, chat.turns.size)
        compose.onNodeWithContentDescription("Διαγραφή συνομιλίας").performClick()
        compose.onNodeWithText("Διαγραφή").performClick()
        compose.waitForIdle()
        assertTrue(chat.turns.isEmpty())
        send("Παρέλαβα ένα σπασμένο βάζο. Τι δικαιώματα έχω;")
        compose.waitForIdle()
        assertNull(chat.turns.last().generatedBy)
        assertTrue(chat.turns.first().guideContext)
        send("Γράψε μου ένα σύντομο μήνυμα για το κατάστημα.")
        awaitReply(4)
        assertTrue(chat.turns.last().text.contains("βάζο", ignoreCase = true))
        send("Λάθος, ήταν ποτήρι. Τι παρέλαβα τελικά;")
        awaitReply(6)
        assertTrue(chat.turns.last().text.contains("ποτήρι", ignoreCase = true))
        compose.onNodeWithContentDescription("Διαγραφή συνομιλίας").performClick()
        compose.onNodeWithText("Διαγραφή").performClick()
        compose.waitForIdle()
        send("κινδυνεύω τώρα")
        compose.waitForIdle()
        assertTrue(chat.urgent)
        assertEquals(1, chat.turns.size)
        assertTrue(chat.turns.single().mine)
        compose.onNodeWithText("Διακοπή").assertDoesNotExist()
    }

    @Test fun hidingVoiceAndClearingOnExitActuallyChangeConversationBehaviour() = fixture { scenario ->
        app.setFixture { it.copy(display = DisplayOptions(voice = false, clearChat = true)) }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Φωνητική εισαγωγή").assertDoesNotExist()
        compose.onNodeWithText("Βοηθός").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Φωνητική εισαγωγή").assertDoesNotExist()
        scenario.onActivity {
            val chat = ViewModelProvider(it)[Session::class.java].intake.chat
            assertTrue(chat.visible)
            chat.draft = "δοκιμή"
            chat.add("παράδειγμα", mine = true)
        }
        // A system Back event may dismiss only the soft keyboard on Android 8.
        // Leave the conversation through its own navigation control.
        compose.onNodeWithText("δοκιμή").assertIsDisplayed()
        compose.onNodeWithContentDescription("Πίσω").assertIsDisplayed().performClick()
        compose.onNodeWithText("Τι συνέβη;").assertIsDisplayed()
        compose.waitForIdle()
        scenario.onActivity {
            val chat = ViewModelProvider(it)[Session::class.java].intake.chat
            assertFalse(chat.visible)
            assertTrue(chat.draft.isEmpty() && chat.turns.isEmpty())
        }
    }

    @Test fun reorderAndHideTopicsWithoutLosingAccess() = fixture { scenario ->
        enterSettings()
        assertTrue(device.wait(Until.hasObject(By.text("Εμφάνιση")), 8000))
        tapSetting("Αρχική οθόνη")
        tapSetting("Οργάνωση κατηγοριών")
        val move = By.desc("Μετακίνηση προς τα πάνω · Αποστολές δεμάτων")
        assertTrue(device.wait(Until.hasObject(By.text("Επαναφορά προεπιλεγμένων κατηγοριών")), 6000))
        requireNotNull(device.wait(Until.findObject(move), 8000)) { "Parcel move control" }.click()
        compose.waitForIdle()
        val moved = DisplayOptions().move("courier", -1)
        verify(moved)
        device.waitForIdle(2000)
        tap("Αγορές και εγγυήσεις")
        val hidden = moved.copy(shortcuts = moved.shortcuts - "consumer")
        verify(hidden)
        device.pressBack()
        compose.waitForIdle()
        device.pressBack()
        compose.waitForIdle()
        assertTrue(device.wait(Until.hasObject(By.text("Ρυθμίσεις")), 8000))
        device.pressBack()
        compose.waitForIdle()
        assertTrue(device.wait(Until.hasObject(By.text("Αποστολές δεμάτων")), 8000))
        assertFalse(device.hasObject(By.text("Αγορές και εγγυήσεις")))
        scenario.recreate()
        compose.waitForIdle()
        verify(hidden)
        tap("Όλες οι κατηγορίες")
        scenario.onActivity { assertTrue(ViewModelProvider(it)[Session::class.java].intake.expanded) }
        assertTrue(hidden.topics(emptyList(), true).any { it.key == "consumer" })
    }

    @Test fun privacyIsAvailableOfflineWithoutOpeningPlayOrSendingAReport() = fixture { scenario ->
        enterSettings()
        tapSetting("Απόρρητο και διαγνωστικά")
        tapSetting("Πολιτική απορρήτου")
        compose.onNodeWithText("Δεδομένα που αποθηκεύονται στη συσκευή").assertIsDisplayed()
        scenario.recreate()
        compose.waitForIdle()
        compose.onNodeWithText("Δεδομένα που αποθηκεύονται στη συσκευή").assertIsDisplayed()
        device.pressBack()
        compose.waitForIdle()
        compose.onNodeWithText("Πολιτική απορρήτου").assertIsDisplayed()
        scenario.onActivity { assertNull(ViewModelProvider(it)[ProblemDraft::class.java].pending) }
    }

    @Test fun publisherNoticesOpenOfflineAndReturnToTheIndex() = fixture { scenario ->
        val documents = app.assets.open("notices/index.tsv").bufferedReader().use { it.readLines() }
        val components = documents.map { it.substringBefore('\t') }
        assertEquals(components.distinct().sorted(), components)
        val client = components.single { it.startsWith("com.android.billingclient:billing:") }
        val label = "billing · " + client.substringAfterLast(':')
        documents.forEach { line ->
            val file = line.substringAfter('\t')
            val bytes = app.assets.open("notices/$file").use { it.readBytes() }
            assertEquals(file, gr.myrights.app.security.VaultStore.sha256Hex(bytes) + ".txt")
            val original = bytes.toString(Charsets.UTF_8)
            val shown = gr.myrights.app.ui.licenseBlocks(original.lineSequence())
            assertEquals(file, original.filterNot(Char::isWhitespace),
                shown.joinToString("") { it.text }.filterNot(Char::isWhitespace))
        }
        enterSettings()
        tapSetting("Σχετικά με την εφαρμογή")
        tapSetting("Άδειες λογισμικού")
        val raw = app.assets.open("open_source_licenses.txt").bufferedReader().use { it.readText() }
        val inventory = gr.myrights.app.ui.licenseBlocks(raw.lineSequence(), inventory = true)
        assertEquals(raw.filterNot(Char::isWhitespace), inventory.joinToString("") { it.text }.filterNot(Char::isWhitespace))
        assertTrue(inventory.any { it.library?.name == "billing" })
        tapSetting("Βιβλιοθήκες της εφαρμογής")
        compose.waitUntil(8000) { compose.onAllNodesWithText("activity-compose").fetchSemanticsNodes().isNotEmpty() }
        val end = inventory.indexOfLast { it.text == "END OF TERMS AND CONDITIONS" }
        assertTrue(end > 0)
        compose.onNodeWithTag("license-content").performScrollToIndex(end)
        compose.onNodeWithText("END OF TERMS AND CONDITIONS").assertIsDisplayed()
        device.pressBack()
        compose.waitForIdle()
        compose.onNodeWithText(label).assertIsDisplayed().performClick()
        fun checkOpenDocument() {
            compose.waitForIdle()
            compose.onNodeWithText(label).assertIsDisplayed()
            // The file is read on Dispatchers.IO. Keep advancing Compose frames as it loads.
            val title = "ANDROID SOFTWARE DEVELOPMENT KIT"
            compose.waitUntil(timeoutMillis = 8000) {
                compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText(title).assertIsDisplayed()
        }
        checkOpenDocument()
        scenario.recreate()
        checkOpenDocument()
        device.pressBack()
        compose.waitForIdle()
        compose.onNodeWithText("Βιβλιοθήκες της εφαρμογής").assertIsDisplayed()
        device.pressBack()
        compose.waitForIdle()
        compose.onNodeWithText("Άδειες λογισμικού").assertIsDisplayed()
    }

    @Test fun reportDraftSurvivesRotationAndDiscardRequiresConfirmation() = fixture { scenario ->
        enterSettings()
        tapSetting("Τεχνική υποστήριξη")
        tap("Αναφορά προβλήματος")
        assertTrue(device.wait(Until.hasObject(By.text("Τι αφορά το πρόβλημα;")), 8000))
        tap("Γλώσσα")
        tap("Κάθε φορά")
        val field = requireNotNull(device.wait(Until.findObject(By.clazz("android.widget.EditText")), 7000))
        field.text = "Sample message 12345678"
        compose.waitForIdle()
        scenario.onActivity {
            val draft = ViewModelProvider(it)[ProblemDraft::class.java].problem
            assertEquals(1, draft.category)
            assertEquals(2, draft.frequency)
            assertFalse(draft.diagnostics)
            assertTrue(draft.ready)
        }
        scenario.recreate()
        compose.waitForIdle()
        assertTrue(device.wait(Until.hasObject(By.textContains("Sample message")), 8000))
        tapSetting("Προσθήκη τεχνικών στοιχείων")
        scenario.onActivity { assertTrue(ViewModelProvider(it)[ProblemDraft::class.java].problem.diagnostics) }
        device.waitForIdle(2000)
        tapSetting("Προεπισκόπηση αναφοράς")
        scenario.onActivity { assertNotNull(ViewModelProvider(it)[ProblemDraft::class.java].preview) }
        assertTrue(device.wait(Until.hasObject(By.textContains("Sample message […]")), 8000))
        scenario.onActivity {
            val report = requireNotNull(ViewModelProvider(it)[ProblemDraft::class.java].preview)
            assertFalse("12345678" in report)
            assertTrue("API " in report)
        }
        tap("Διόρθωση")
        device.pressBack()
        compose.waitForIdle()
        tap("Πίσω")
        assertTrue(device.wait(Until.hasObject(By.textContains("Sample message")), 8000))
        device.pressBack()
        compose.waitForIdle()
        tap("Κλείσιμο")
        device.pressBack()
        compose.waitForIdle()
        assertTrue(device.wait(Until.hasObject(By.text("Ρυθμίσεις")), 8000))
        scenario.onActivity {
            val state = ViewModelProvider(it)[ProblemDraft::class.java]
            assertFalse(state.problem.ready)
            assertNull(state.preview)
            assertNull(state.pending)
        }
    }

    @Test fun emergencyContactsOpenOnlyBlankSystemActionsAndOfferAFallback() = fixture { scenario ->
        val requests = mutableListOf<android.content.Intent>()
        var available = false
        scenario.onActivity { activity ->
            activity.setContent {
                MyRightsTheme {
                    // Capture intents inside this test. Never involve a real dialer or SMS app.
                    gr.myrights.app.ui.EmergencyPage(true, {}) { intent ->
                        requests.add(intent)
                        available
                    }
                }
            }
        }
        compose.waitForIdle()
        assertTrue(requests.isEmpty())
        fun tap(label: String, uri: String) {
            val before = requests.size
            compose.onNodeWithText(label).performScrollTo().assertIsDisplayed().performClick()
            compose.runOnIdle {
                assertEquals(before + 1, requests.size)
                val intent = requests.last()
                assertEquals(if (uri.startsWith("tel:")) android.content.Intent.ACTION_DIAL else
                    android.content.Intent.ACTION_SENDTO, intent.action)
                assertEquals(uri, intent.dataString)
                assertNull(intent.extras)
                assertNull(intent.clipData)
            }
        }
        tap("Γραπτό μήνυμα (SMS)", "smsto:112")
        compose.onNodeWithText("Δεν άνοιξαν τα μηνύματα", substring = true).assertIsDisplayed()
        tap("Έκτακτη ανάγκη", "tel:112")
        compose.onNodeWithText("Δεν άνοιξε η εφαρμογή κλήσεων", substring = true).assertIsDisplayed()
        compose.runOnIdle { available = true }
        tap("Γραπτό μήνυμα (SMS)", "smsto:112")
        compose.onNodeWithText("Δεν άνοιξε η εφαρμογή κλήσεων", substring = true).assertDoesNotExist()
        for (number in listOf("100", "166", "199", "108", "15900", "1056")) tap(number, "tel:$number")
    }

    @Test fun draftSummaryCountsSelectionsWithoutCuttingTheOriginal() = fixture { scenario ->
        val state = androidx.compose.foundation.text.input.TextFieldState()
        scenario.onActivity { activity ->
            activity.setContent {
                MyRightsTheme {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        gr.myrights.app.ui.CaseDraftField(state, false, "", true, 1000)
                    }
                }
            }
        }
        val text = "π".repeat(999) + "📦"
        compose.onNodeWithTag("case-draft").performTextReplacement(text)
        compose.onNodeWithText("Σύνοψη για τη φόρμα · 1001 / 1000").assertExists()
        compose.onNodeWithText("Το κείμενο ξεπερνά", substring = true).assertExists()
        compose.runOnIdle { state.edit { selection = androidx.compose.ui.text.TextRange(1, text.length) } }
        compose.onNodeWithText("Επιλεγμένο κείμενο · 1000 / 1000").assertExists()
        compose.onNodeWithText("Το κείμενο ξεπερνά", substring = true).assertDoesNotExist()
        compose.runOnIdle { assertEquals(text, state.text.toString()) }
    }

    private fun answerGuide(field: String, reply: String) {
        val panel = hasTestTag("question-" + field)
        compose.onNodeWithTag("guide-page").performScrollToNode(panel)
        compose.onNode(hasTextExactly(reply) and hasAnyAncestor(panel)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    @Test fun dataRightsCanSwitchToTheTwoVisaFormsWithoutCarryingOverAnotherRequest() = fixture { scenario ->
        openUnpinnedTopic("Προσωπικά δεδομένα")
        val page = compose.onNodeWithTag("guide-page")
        answerGuide("privacy_issue", "Επιλέξτε απάντηση")
        val rights = "Πρόσβαση, διόρθωση, διαγραφή ή άλλο δικαίωμα"
        tapSetting(rights)
        answerGuide("prior_company_contact", "Ναι")
        answerGuide("privacy_reply", "Επιλέξτε απάντηση")
        tapSetting("Η προθεσμία πέρασε χωρίς να μου απαντήσουν")
        answerGuide("privacy_issue", rights)
        tapSetting("Σένγκεν, VIS, Eurodac ή ΕΚΑΝΑ")
        answerGuide("privacy_system", "Επιλέξτε απάντηση")
        tapSetting("Θεωρήσεις εισόδου (VIS)")
        scenario.onActivity {
            val state = ViewModelProvider(it)[Session::class.java].intake
            assertEquals("vis", state.facts()["privacy_system"])
            assertFalse("prior_company_contact" in state.facts())
            assertFalse("privacy_reply" in state.facts())
        }
        page.performScrollToNode(hasTextExactly("Συνέχεια"))
        compose.onNodeWithText("Συνέχεια").performScrollTo().performClick()
        compose.waitForIdle()
        for (link in listOf("src_vis_access_form", "src_vis_correction_form", "src_dpa_systems", "src_dpa_portal")) {
            val tag = "source-$link"
            page.performScrollToNode(hasTestTag(tag))
            compose.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().assertHasClickAction()
        }
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun askingForAPlatformReviewDoesNotOpenTheRegulatorsComplaintForm() = fixture { scenario ->
        openUnpinnedTopic("Διαδικτυακές πλατφόρμες")
        val page = compose.onNodeWithTag("guide-page")
        answerGuide("digital_issue", "Να καταγγείλω παράλειψη της πλατφόρμας, π.χ. ότι δεν μπορώ να κάνω αναφορά")
        answerGuide("digital_in_greece", "Ναι")
        answerGuide("digital_issue", "Να ζητήσω επανεξέταση απόφασης της πλατφόρμας")
        scenario.onActivity {
            val state = ViewModelProvider(it)[Session::class.java].intake
            assertFalse("digital_in_greece" in state.facts())
            assertEquals("appeal", state.facts()["digital_issue"])
        }
        page.performScrollToNode(hasTextExactly("Συνέχεια"))
        compose.onNodeWithText("Συνέχεια").performScrollTo().performClick()
        compose.waitForIdle()
        for (link in listOf("src_dsa_art20", "src_dsa_dispute_bodies")) {
            val tag = "source-$link"
            page.performScrollToNode(hasTestTag(tag))
            compose.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().assertHasClickAction()
        }
        compose.onNodeWithTag("source-src_eett_dsa").assertDoesNotExist()
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun crossBorderComplaintShowsTheAuthorisationAndTheCorrectForm() = fixture { scenario ->
        openTopic("Αγορές και εγγυήσεις")
        val page = compose.onNodeWithTag("guide-page")
        answerGuide("counterparty_type", "Με επιχείρηση")
        answerGuide("personal_purchase", "Ναι")
        answerGuide("prior_company_contact", "Ναι")
        answerGuide("unresolved", "Ναι")
        answerGuide("seller_location", "Επιλέξτε απάντηση")
        tapSetting("Ελλάδα")
        answerGuide("lawful_receipt", "Ναι")
        answerGuide("consumer_year_passed", "Όχι")
        answerGuide("court_filed", "Όχι")
        answerGuide("seller_location", "Ελλάδα")
        tapSetting("Άλλη χώρα της ΕΕ")
        scenario.onActivity {
            val state = ViewModelProvider(it)[Session::class.java].intake
            assertFalse("lawful_receipt" in state.facts())
            assertFalse("consumer_year_passed" in state.facts())
            assertFalse("court_filed" in state.facts())
        }
        answerGuide("resident_gr", "Ναι")
        answerGuide("purchase_proof", "Ναι")
        answerGuide("pending_in_court", "Όχι")
        page.performScrollToNode(hasTextExactly("Συνέχεια"))
        compose.onNodeWithText("Συνέχεια").performScrollTo().performClick()
        compose.waitForIdle()
        for (link in listOf("src_ecc_authorisation", "src_ecc_filing")) {
            val tag = "source-$link"
            page.performScrollToNode(hasTestTag(tag))
            compose.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().assertHasClickAction()
        }
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun energyFollowUpNeedsAPortalComplaintAndShowsTheMediationLink() = fixture { scenario ->
        openTopic("Ρεύμα και φυσικό αέριο")
        val page = compose.onNodeWithTag("guide-page")
        answerGuide("prior_company_contact", "Ναι")
        answerGuide("energy_on_portal", "Ναι")
        answerGuide("prior_company_contact", "Όχι")
        compose.onNodeWithTag("question-energy_on_portal").assertDoesNotExist()
        answerGuide("prior_company_contact", "Ναι")
        scenario.onActivity {
            val state = ViewModelProvider(it)[Session::class.java].intake
            assertFalse("energy_on_portal" in state.facts())
        }
        answerGuide("energy_on_portal", "Ναι")
        page.performScrollToNode(hasTextExactly("Συνέχεια"))
        compose.onNodeWithText("Συνέχεια").performScrollTo().performClick()
        compose.waitForIdle()
        val title = "Πώς προχωρά το παράπονό σας στο MyRAE"
        page.performScrollToNode(hasTextExactly(title))
        compose.onNodeWithText(title).performScrollTo().assertIsDisplayed()
        val service = "source-src_energy_enomos"
        page.performScrollToNode(hasTestTag(service))
        compose.onNodeWithTag(service).performScrollTo().assertIsDisplayed().assertHasClickAction()
    }

    @Test fun insuranceMediationAnswersDoNotCarryOverToTheSupervisoryForm() = fixture { scenario ->
        openUnpinnedTopic("Ιδιωτική ασφάλιση")
        val page = compose.onNodeWithTag("guide-page")
        for (field in listOf("insurance_role", "prior_company_contact", "finance_unresolved")) {
            answerGuide(field, "Ναι")
        }
        answerGuide("insurance_goal", "Να ζητήσω μεσολάβηση για να βρεθεί λύση")
        answerGuide("insurance_private", "Ναι")
        answerGuide("insurance_in_time", "Ναι")
        answerGuide("insurance_goal", "Να ζητήσω έλεγχο από την Τράπεζα της Ελλάδος")
        answerGuide("insurance_reply", "Επιλέξτε απάντηση")
        tapSetting("Πέρασαν 50 ημερολογιακές ημέρες χωρίς απάντηση")
        scenario.onActivity {
            val state = ViewModelProvider(it)[Session::class.java].intake
            assertEquals("review", state.facts()["insurance_goal"])
            assertFalse("insurance_private" in state.facts())
            assertFalse("insurance_in_time" in state.facts())
        }
        page.performScrollToNode(hasTextExactly("Συνέχεια"))
        compose.onNodeWithText("Συνέχεια").performScrollTo().performClick()
        compose.waitForIdle()
        for (link in listOf("src_insurer_procedure", "src_insurer_report")) {
            val tag = "source-$link"
            page.performScrollToNode(hasTestTag(tag))
            compose.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().assertHasClickAction()
        }
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun borrowerWithRecordsSeesTheReviewStepsInsteadOfAnotherRequest() = fixture { scenario ->
        openUnpinnedTopic("Τράπεζες και δάνεια")
        val page = compose.onNodeWithTag("guide-page")
        answerGuide("bank_request", "Να κάνω παράπονο ή να ζητήσω μεσολάβηση")
        answerGuide("prior_company_contact", "Ναι")
        answerGuide("finance_unresolved", "Ναι")
        answerGuide("bank_request", "Να ζητήσω ανάλυση οφειλής από τον διαχειριστή του δανείου")
        answerGuide("borrower_role", "Ναι")
        answerGuide("statement_provided", "Ναι")
        scenario.onActivity {
            val state = ViewModelProvider(it)[Session::class.java].intake
            assertEquals("statement", state.facts()["bank_request"])
            assertFalse("prior_company_contact" in state.facts())
            assertFalse("finance_unresolved" in state.facts())
        }
        page.performScrollToNode(hasTextExactly("Συνέχεια"))
        compose.onNodeWithText("Συνέχεια").performScrollTo().performClick()
        compose.waitForIdle()
        val title = "Έλεγχος των στοιχείων που σας έδωσε ο διαχειριστής"
        page.performScrollToNode(hasTextExactly(title))
        compose.onNodeWithText(title).performScrollTo().assertIsDisplayed()
        val tag = "source-src_servicer_breakdown"
        page.performScrollToNode(hasTestTag(tag))
        compose.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().assertHasClickAction()
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun anonymityHidesTheNamedProcedureAndExplainsWhyAMeetingNeedsDetails() = fixture { scenario ->
        openTopic("Εργασία")
        val page = compose.onNodeWithTag("guide-page")
        answerGuide("wants_anonymous", "Όχι")
        answerGuide("labour_goal", "Να καλέσει τον εργοδότη για να συζητήσουμε τη διαφορά μας")
        answerGuide("wants_anonymous", "Ναι")
        answerGuide("labour_dismissal", "Ναι")
        scenario.onActivity {
            val state = ViewModelProvider(it)[Session::class.java].intake
            assertFalse("labour_goal" in state.facts())
        }
        page.performScrollToNode(hasTextExactly("Συνέχεια"))
        tapSetting("Συνέχεια")
        val dispute = "reason-proc_hli_named_dispute-"
        val report = "reason-proc_hli_anonymous_report-"
        page.performScrollToNode(hasTestTag(dispute + "wants_anonymous"))
        compose.onNodeWithTag(dispute + "wants_anonymous").performScrollTo()
            .assertTextContains("τα στοιχεία και των δύο πλευρών", substring = true)
        page.performScrollToNode(hasTestTag(report + "labour_dismissal"))
        compose.onNodeWithTag(report + "labour_dismissal").performScrollTo()
            .assertTextContains("εντός 3 μηνών", substring = true)
            .assertTextContains("εντός 6 μηνών", substring = true)
        page.performScrollToNode(hasTestTag(report + "src_labour_dismissal"))
        compose.onNodeWithTag(report + "src_labour_dismissal").performScrollTo().assertHasClickAction()
        val title = "Ανώνυμη καταγγελία στην Επιθεώρηση Εργασίας"
        page.performScrollToNode(hasTextExactly(title))
        compose.onNodeWithText(title).performScrollTo().assertIsDisplayed()
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun namedInspectionOpensReportingInstructionsInsteadOfADisputeForm() = fixture {
        openTopic("Εργασία")
        val page = compose.onNodeWithTag("guide-page")
        answerGuide("wants_anonymous", "Όχι")
        answerGuide("labour_goal", "Να ελέγξει αν η επιχείρηση τηρεί την εργατική νομοθεσία")
        answerGuide("labour_dismissal", "Όχι")
        page.performScrollToNode(hasTextExactly("Συνέχεια"))
        tapSetting("Συνέχεια")
        val title = "Επώνυμη καταγγελία στην Επιθεώρηση Εργασίας"
        page.performScrollToNode(hasTextExactly(title))
        compose.onNodeWithText(title).performScrollTo().assertIsDisplayed()
        val tag = "source-src_hli_named"
        page.performScrollToNode(hasTestTag(tag))
        compose.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().assertHasClickAction()
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun changingPostalAnswersRemovesIrrelevantFollowUps() = fixture { scenario ->
        openTopic("Αποστολές δεμάτων")
        val page = compose.onNodeWithTag("guide-page")
        for (field in listOf("prior_company_contact", "eett_unresolved", "postal_in_time", "postal_committee")) {
            answerGuide(field, "Ναι")
        }
        scenario.onActivity {
            val state = ViewModelProvider(it)[Session::class.java].intake
            assertEquals("true", state.facts()["postal_committee"])
        }
        answerGuide("postal_in_time", "Όχι")
        compose.onNodeWithTag("question-postal_committee").assertDoesNotExist()
        answerGuide("postal_in_time", "Ναι")
        page.performScrollToNode(hasTestTag("question-postal_committee"))
        scenario.onActivity {
            val state = ViewModelProvider(it)[Session::class.java].intake
            assertFalse("postal_committee" in state.answers)
        }
    }

    private fun openDomesticPublicService() {
        openUnpinnedTopic("Δημόσιες υπηρεσίες")
        answerGuide("counterparty_type", "Με δημόσια υπηρεσία")
        answerGuide("public_scope", "Επιλέξτε απάντηση")
        tapSetting("Άλλο ζήτημα με ελληνική υπηρεσία")
        answerGuide("public_issue", "Επιλέξτε απάντηση")
    }

    @Test fun publicComplaintExplainsWhenTimeStartedAndReopensTheFormOnCorrection() = fixture {
        openDomesticPublicService()
        tapSetting("Καθυστέρηση, απόφαση ή άλλη ενέργεια της υπηρεσίας")
        val page = compose.onNodeWithTag("guide-page")
        answerGuide("public_proceedings", "Επιλέξτε απάντηση")
        tapSetting("Όχι, ή απευθύνθηκα μόνο στην ίδια υπηρεσία")
        answerGuide("public_contact", "Η απάντηση δεν έλυσε το πρόβλημα ή η υπηρεσία καθυστερεί")
        answerGuide("omb_age", "Πάνω από 6 και έως 12 μήνες")
        answerGuide("omb_appeal", "Όχι")
        answerGuide("desired_outcome", "Να επιλυθεί η διαφορά μου")
        page.performScrollToNode(hasTextExactly("Συνέχεια"))
        tapSetting("Συνέχεια")
        val prefix = "reason-proc_synigoros_politi-"
        page.performScrollToNode(hasTestTag(prefix + "omb_age"))
        compose.onNodeWithTag(prefix + "omb_age").performScrollTo().assertIsDisplayed()
            .assertTextContains("προθεσμία των 6 μηνών", substring = true)
            .assertTextContains("μάθατε πλήρως", substring = true)
        page.performScrollToNode(hasTestTag(prefix + "src_gr_omb_time"))
        compose.onNodeWithTag(prefix + "src_gr_omb_time").performScrollTo().assertHasClickAction()
        page.performScrollToNode(hasTestTag("correct-omb_age"))
        compose.onNodeWithTag("correct-omb_age").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNode(hasTextExactly("Έως 6 μήνες") and hasAnyAncestor(hasTestTag("edit-omb_age")))
            .performScrollTo().performClick()
        compose.waitForIdle()
        val title = "Αναφορά στον Συνήγορο του Πολίτη"
        page.performScrollToNode(hasTextExactly(title))
        compose.onNodeWithText(title).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(prefix + "omb_age").assertDoesNotExist()
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun staffReportDropsUnrelatedAnswersAndDistinguishesActionFromAFinalReply() = fixture { scenario ->
        openDomesticPublicService()
        tapSetting("Διάκριση σε βάρος μου")
        answerGuide("public_proceedings", "Επιλέξτε απάντηση")
        tapSetting("Όχι, ή απευθύνθηκα μόνο στην ίδια υπηρεσία")
        answerGuide("public_contact", "Η απάντηση δεν έλυσε το πρόβλημα ή η υπηρεσία καθυστερεί")
        answerGuide("omb_age", "Πάνω από 6 και έως 12 μήνες")
        answerGuide("public_issue", "Διάκριση σε βάρος μου")
        tapSetting("Βία ή παρενόχληση στην εργασία μου στο Δημόσιο")
        answerGuide("mobbing_stage", "Επιλέξτε απάντηση")
        tapSetting("Έγιναν ενέργειες για να εξεταστεί η αναφορά")
        scenario.onActivity {
            val state = ViewModelProvider(it)[Session::class.java].intake
            for (key in listOf("public_proceedings", "public_contact", "omb_age")) {
                assertFalse(key, key in state.facts())
            }
        }
        val page = compose.onNodeWithTag("guide-page")
        page.performScrollToNode(hasTextExactly("Συνέχεια"))
        tapSetting("Συνέχεια")
        val tag = "reason-proc_nta_harassment-mobbing_stage"
        page.performScrollToNode(hasTestTag(tag))
        compose.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
            .assertTextContains("δεν έχει εκδοθεί ακόμη πόρισμα", substring = true)
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun expiredPostalComplaintExplainsTheLimitAndAcceptsACorrection() = fixture { scenario ->
        openTopic("Αποστολές δεμάτων")
        val page = compose.onNodeWithTag("guide-page")
        answerGuide("prior_company_contact", "Ναι")
        answerGuide("eett_unresolved", "Ναι")
        answerGuide("postal_in_time", "Όχι")
        page.performScrollToNode(hasTextExactly("Συνέχεια"))
        tapSetting("Συνέχεια")
        val tag = "reason-proc_eett_courier_escalation-"
        page.performScrollToNode(hasTestTag(tag + "postal_in_time"))
        compose.onNodeWithTag(tag + "postal_in_time").performScrollTo().assertIsDisplayed()
            .assertTextContains("έξι μήνες", substring = true)
        for (link in listOf("src_eett_postal", "src_postal_steps", "src_gr_postal")) {
            page.performScrollToNode(hasTestTag(tag + link))
            compose.onNodeWithTag(tag + link).performScrollTo().assertIsDisplayed().assertHasClickAction()
        }
        compose.onNodeWithTag("detail-event_date").assertDoesNotExist()
        page.performScrollToNode(hasTestTag("correct-postal_in_time"))
        compose.onNodeWithTag("correct-postal_in_time").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNode(hasTextExactly("Ναι") and hasAnyAncestor(hasTestTag("edit-postal_in_time")))
            .performScrollTo().performClick()
        compose.waitForIdle()
        val missing = hasTestTag("missing-postal_committee")
        page.performScrollToNode(missing)
        compose.onNode(hasTextExactly("Όχι") and hasAnyAncestor(missing)).performScrollTo().performClick()
        compose.waitForIdle()
        page.performScrollToNode(hasTestTag(tag + "postal_committee"))
        compose.onNodeWithTag(tag + "postal_committee").performScrollTo()
            .assertTextContains("Επιτροπή Επίλυσης Διαφορών", substring = true)
        compose.onNodeWithTag(tag + "postal_in_time").assertDoesNotExist()
        scenario.onActivity {
            val state = ViewModelProvider(it)[Session::class.java].intake
            assertEquals("true", state.facts()["postal_in_time"])
            assertEquals("false", state.facts()["postal_committee"])
        }
    }

    @Test fun packagePriceChangeExplainsExactThresholdAndLateNoticeAfterCorrection() = fixture { scenario ->
        openUnpinnedTopic("Οργανωμένα ταξίδια")
        val page = compose.onNodeWithTag("guide-page")
        answerGuide("tour_issue", "Επιλέξτε απάντηση")
        tapSetting("Άλλαξε η τιμή ή το πρόγραμμα")
        answerGuide("tour_kind", "Επιλέξτε απάντηση")
        tapSetting("Αυξήθηκε η τιμή")
        answerGuide("tour_notice", "Τουλάχιστον 20 ημέρες πριν αρχίσει το ταξίδι")
        answerGuide("tour_clause", "Ναι, τα αναφέρει όλα")
        answerGuide("tour_percent", "Έως και 8%")
        page.performScrollToNode(hasTextExactly("Συνέχεια"))
        tapSetting("Συνέχεια")
        val reason = "reason-proc_tour_change-"
        page.performScrollToNode(hasTestTag(reason + "tour_percent"))
        compose.onNodeWithTag(reason + "tour_percent").performScrollTo().assertIsDisplayed()
            .assertTextContains("Ακόμη και στο 8% ακριβώς", substring = true)
        page.performScrollToNode(hasTestTag("correct-tour_notice"))
        compose.onNodeWithTag("correct-tour_notice").performScrollTo().performClick()
        compose.onNode(hasTextExactly("Λιγότερες από 20 ημέρες πριν αρχίσει το ταξίδι") and
            hasAnyAncestor(hasTestTag("edit-tour_notice"))).performScrollTo().performClick()
        compose.waitForIdle()
        page.performScrollToNode(hasTestTag(reason + "tour_notice"))
        compose.onNodeWithTag(reason + "tour_notice").performScrollTo().assertIsDisplayed()
            .assertTextContains("η χρέωση δεν πληροί αυτή την προϋπόθεση", substring = true)
        for (key in listOf("tour_clause", "tour_percent")) {
            compose.onNodeWithTag(reason + key).assertDoesNotExist()
        }
        for (id in listOf("step-src_tour_decree-9", "step-src_tour_decree-10", "source-src_tour_complaints")) {
            page.performScrollToNode(hasTestTag(id))
            compose.onNodeWithTag(id).performScrollTo().assertIsDisplayed().assertHasClickAction()
        }
        scenario.onActivity {
            val facts = ViewModelProvider(it)[Session::class.java].intake.facts()
            assertFalse("tour_clause" in facts || "tour_percent" in facts)
            assertEquals("late", facts["tour_notice"])
            assertEquals("price", facts["tour_kind"])
        }
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun coachDelayCorrectionKeepsTheWaitButDropsTheTerminalOnlyClaims() = fixture { scenario ->
        openUnpinnedTopic("Λεωφορεία")
        val page = compose.onNodeWithTag("guide-page")
        fun choose(field: String, option: String) {
            answerGuide(field, "Επιλέξτε απάντηση")
            tapSetting(option)
        }
        choose("bus_issue", "Το λεωφορείο άργησε να φύγει ή ακόμη περιμένω")
        choose("bus_line", "Τακτική γραμμή τουλάχιστον 250 χλμ., με επιβίβαση ή αποβίβαση στην ΕΕ")
        answerGuide("bus_ticket", "Ναι, ή έχω κάρτα ή εισιτήριο απεριορίστων διαδρομών")
        answerGuide("bus_point", "Από σταθμό με προσωπικό και εγκαταστάσεις, όπως εκδοτήριο")
        choose("bus_wait", "Πάνω από 120 λεπτά")
        answerGuide("bus_length", "Πάνω από 3 ώρες")
        answerGuide("bus_offer", "Όχι, δεν είχα αυτή την επιλογή")
        page.performScrollToNode(hasTextExactly("Συνέχεια"))
        tapSetting("Συνέχεια")
        val reason = "reason-proc_bus_delay-"
        page.performScrollToNode(hasTestTag(reason + "bus_offer"))
        compose.onNodeWithTag(reason + "bus_offer").performScrollTo().assertIsDisplayed()
            .assertTextContains("επιπλέον το 50%", substring = true)
        page.performScrollToNode(hasTestTag("correct-bus_point"))
        compose.onNodeWithTag("correct-bus_point").performScrollTo().performClick()
        compose.onNode(hasTextExactly("Από απλή στάση") and hasAnyAncestor(hasTestTag("edit-bus_point")))
            .performScrollTo().performClick()
        compose.waitForIdle()
        page.performScrollToNode(hasTestTag(reason + "bus_point"))
        compose.onNodeWithTag(reason + "bus_point").performScrollTo().assertIsDisplayed()
            .assertTextContains("αφορά αναχωρήσεις από σταθμό", substring = true)
        for (key in listOf("bus_offer", "bus_length")) {
            compose.onNodeWithTag(reason + key).assertDoesNotExist()
        }
        for (id in listOf("step-src_eu_bus-19", "step-src_bus_greece-3", "source-src_bus_ktel")) {
            page.performScrollToNode(hasTestTag(id))
            compose.onNodeWithTag(id).performScrollTo().assertIsDisplayed().assertHasClickAction()
        }
        scenario.onActivity {
            val facts = ViewModelProvider(it)[Session::class.java].intake.facts()
            assertFalse("bus_offer" in facts || "bus_length" in facts)
            assertEquals("stop", facts["bus_point"])
            assertEquals("over", facts["bus_wait"])
        }
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun trainDelayCorrectionDropsTheBreakdownThresholdAndKeepsTheCause() = fixture { scenario ->
        openUnpinnedTopic("Τρένα")
        val page = compose.onNodeWithTag("guide-page")
        fun choose(field: String, option: String) {
            answerGuide(field, "Επιλέξτε απάντηση")
            tapSetting(option)
        }
        choose("rail_issue", "Το τρένο καθυστέρησε")
        choose("rail_progress", "Έφτασα στον προορισμό μου χωρίς επιστροφή χρημάτων για τη διαδρομή")
        answerGuide("rail_late", "120 λεπτά ή περισσότερο")
        choose("rail_cause", "Το τρένο της Hellenic Train ακινητοποιήθηκε λόγω βλάβης")
        answerGuide("rail_still", "Από 120 έως και 180 λεπτά")
        page.performScrollToNode(hasTextExactly("Συνέχεια"))
        tapSetting("Συνέχεια")
        val reason = "reason-proc_rail_delay-"
        page.performScrollToNode(hasTestTag(reason + "rail_still"))
        compose.onNodeWithTag(reason + "rail_still").performScrollTo().assertIsDisplayed()
            .assertTextContains("πάνω από 180 λεπτά στην άφιξη", substring = true)
        compose.onNode(hasTextExactly("Η καθυστέρηση δεν ξεπέρασε τα 180 λεπτά")).assertExists()
        page.performScrollToNode(hasTestTag("correct-rail_late"))
        compose.onNodeWithTag("correct-rail_late").performScrollTo().performClick()
        compose.onNode(hasTextExactly("Από 60 έως 119 λεπτά") and hasAnyAncestor(hasTestTag("edit-rail_late")))
            .performScrollTo().performClick()
        compose.waitForIdle()
        page.performScrollToNode(hasTestTag(reason + "rail_late"))
        compose.onNodeWithTag(reason + "rail_late").performScrollTo().assertIsDisplayed()
            .assertTextContains("τουλάχιστον 25%", substring = true)
        compose.onNode(hasTextExactly("Από 60 έως 119 λεπτά στην άφιξη")).assertExists()
        compose.onNodeWithTag(reason + "rail_still").assertDoesNotExist()
        for (id in listOf("step-src_eu_rail-18", "step-src_eu_rail-19", "source-src_rail_payment")) {
            page.performScrollToNode(hasTestTag(id))
            compose.onNodeWithTag(id).performScrollTo().assertIsDisplayed().assertHasClickAction()
        }
        scenario.onActivity {
            val facts = ViewModelProvider(it)[Session::class.java].intake.facts()
            assertFalse("rail_still" in facts)
            assertEquals("technical", facts["rail_cause"])
            assertEquals("one", facts["rail_late"])
        }
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun ferryArrivalCorrectionReplacesTheThresholdAndKeepsTheCause() = fixture { scenario ->
        openUnpinnedTopic("Πλοία")
        val page = compose.onNodeWithTag("guide-page")
        fun choose(field: String, option: String) {
            answerGuide(field, "Επιλέξτε απάντηση")
            tapSetting(option)
        }
        choose("ferry_service", "Τακτικό δρομολόγιο με συγκεκριμένη ώρα ή κάρτα πολλαπλών διαδρομών")
        choose("ferry_route", "Μεταξύ ελληνικών λιμανιών")
        choose("ferry_issue", "Το πλοίο έφτασε αργότερα από το πρόγραμμα")
        choose("sailing_length", "Έως και 4 ώρες")
        answerGuide("ferry_late_short", "Από 1 έως και 2 ώρες")
        choose("ferry_late_reason", "Η εταιρεία επικαλείται κακοκαιρία")
        page.performScrollToNode(hasTextExactly("Συνέχεια"))
        tapSetting("Συνέχεια")
        val reason = "reason-proc_ferry_arrival-"
        page.performScrollToNode(hasTestTag(reason + "ferry_late_short"))
        compose.onNodeWithTag(reason + "ferry_late_short").performScrollTo().assertIsDisplayed()
            .assertTextContains("δεν αρκεί για το 50%", substring = true)
        page.performScrollToNode(hasTestTag("correct-sailing_length"))
        compose.onNodeWithTag("correct-sailing_length").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNode(hasTextExactly("Έως και 4 ώρες") and hasAnyAncestor(hasTestTag("edit-sailing_length")))
            .performScrollTo().performClick()
        tapSetting("Πάνω από 8 έως και 24 ώρες")
        val newDelay = hasTestTag("missing-ferry_late_long")
        page.performScrollToNode(newDelay)
        compose.onNode(hasTextExactly("Λιγότερο από 3 ώρες") and hasAnyAncestor(newDelay))
            .performScrollTo().performClick()
        compose.waitForIdle()
        page.performScrollToNode(hasTestTag(reason + "ferry_late_long"))
        compose.onNodeWithTag(reason + "ferry_late_long").performScrollTo().assertIsDisplayed()
            .assertTextContains("δεν φτάνει το όριο", substring = true)
        compose.onNodeWithTag(reason + "ferry_late_short").assertDoesNotExist()
        for (tag in listOf("step-src_eu_ferry-19", "step-src_eu_ferry-20", "step-src_ferry_greece-36")) {
            page.performScrollToNode(hasTestTag(tag))
            compose.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().assertHasClickAction()
        }
        scenario.onActivity {
            val facts = ViewModelProvider(it)[Session::class.java].intake.facts()
            assertFalse("ferry_late_short" in facts)
            assertEquals("weather", facts["ferry_late_reason"])
            assertEquals("under", facts["ferry_late_long"])
        }
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun flightCorrectionSwitchesCompensationCheckWithoutSendingAnything() = fixture { scenario ->
        openUnpinnedTopic("Πτήσεις")
        val page = compose.onNodeWithTag("guide-page")
        answerGuide("flight_route", "Επιλέξτε απάντηση")
        tapSetting("Αναχώρηση από την Ελλάδα")
        answerGuide("flight_issue", "Επιλέξτε απάντηση")
        tapSetting("Η εταιρεία ακύρωσε την πτήση ή τη μετέφερε πάνω από 1 ώρα νωρίτερα")
        answerGuide("cancel_notice", "Από 7 έως λιγότερες από 14 ημέρες πριν")
        answerGuide("replacement_week", "Ναι")
        answerGuide("prior_company_contact", "Ναι")
        answerGuide("flight_reply", "Επιλέξτε απάντηση")
        tapSetting("Πήρα απάντηση, αλλά το πρόβλημα παραμένει")
        page.performScrollToNode(hasTextExactly("Συνέχεια"))
        tapSetting("Συνέχεια")
        val reason = "reason-proc_airline_eu261_step1-"
        page.performScrollToNode(hasTestTag(reason + "replacement_week"))
        compose.onNodeWithTag(reason + "replacement_week").performScrollTo().assertIsDisplayed()
            .assertTextContains("2 ώρες νωρίτερα", substring = true)
        page.performScrollToNode(hasTestTag("correct-cancel_notice"))
        compose.onNodeWithTag("correct-cancel_notice").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNode(hasTextExactly("Λιγότερες από 7 ημέρες πριν ή χωρίς προειδοποίηση") and
            hasAnyAncestor(hasTestTag("edit-cancel_notice"))).performScrollTo().performClick()
        compose.waitForIdle()
        val late = hasTestTag("missing-replacement_late")
        page.performScrollToNode(late)
        compose.onNode(hasTextExactly("Όχι") and hasAnyAncestor(late)).performScrollTo().performClick()
        compose.waitForIdle()
        page.performScrollToNode(hasTestTag(reason + "replacement_late"))
        compose.onNodeWithTag(reason + "replacement_late").performScrollTo().assertIsDisplayed()
            .assertTextContains("1 ώρα νωρίτερα", substring = true)
        compose.onNodeWithTag(reason + "replacement_week").assertDoesNotExist()
        scenario.onActivity {
            val state = ViewModelProvider(it)[Session::class.java].intake
            assertFalse("replacement_week" in state.facts())
            assertEquals("late", state.facts()["cancel_notice"])
            assertEquals("false", state.facts()["replacement_late"])
        }
    }

    @Test fun anUnknownContactCanBeCompletedDirectlyInResults() = fixture { scenario ->
        openTopic("Ρεύμα και φυσικό αέριο")
        val page = compose.onNodeWithTag("guide-page")
        answerGuide("prior_company_contact", "Ναι")
        answerGuide("energy_on_portal", "Δεν γνωρίζω")
        page.performScrollToNode(hasTextExactly("Συνέχεια"))
        tapSetting("Συνέχεια")
        val question = hasTestTag("missing-energy_on_portal")
        page.performScrollToNode(question)
        compose.onNodeWithTag("reasons-proc_raaey_energy_complaint").assertDoesNotExist()
        compose.onNode(hasTextExactly("Όχι") and hasAnyAncestor(question)).performScrollTo().performClick()
        compose.waitForIdle()
        val why = "reason-proc_raaey_energy_complaint-"
        page.performScrollToNode(hasTestTag(why + "energy_on_portal"))
        compose.onNodeWithTag(why + "energy_on_portal").performScrollTo().assertTextContains("MyRAE", substring = true)
        compose.onNodeWithTag(why + "src_energy_portal").performScrollTo().assertHasClickAction()
        compose.onNode(question).assertDoesNotExist()
        scenario.onActivity {
            assertEquals("false", ViewModelProvider(it)[Session::class.java].intake.facts()["energy_on_portal"])
        }
    }

    @Test fun multipleBarriersAppearTogetherWithOneLinkPerOfficialSource() = fixture {
        openTopic("Αγορές και εγγυήσεις")
        val page = compose.onNodeWithTag("guide-page")
        answerGuide("counterparty_type", "Με επιχείρηση")
        for (field in listOf("personal_purchase", "prior_company_contact", "unresolved")) answerGuide(field, "Ναι")
        answerGuide("seller_location", "Επιλέξτε απάντηση")
        tapSetting("Ελλάδα")
        answerGuide("lawful_receipt", "Όχι")
        answerGuide("court_filed", "Ναι")
        answerGuide("consumer_year_passed", "Ναι")
        page.performScrollToNode(hasTextExactly("Συνέχεια"))
        tapSetting("Συνέχεια")
        val tag = "reason-proc_synigoros_katanaloti_adr-"
        for (name in listOf("lawful_receipt", "court_filed", "consumer_year_passed")) {
            page.performScrollToNode(hasTestTag(tag + name))
            compose.onNodeWithTag(tag + name).performScrollTo().assertIsDisplayed()
        }
        for (source in listOf("src_synigoros_katanaloti", "src_ombudsman_limit")) {
            page.performScrollToNode(hasTestTag(tag + source))
            compose.onNodeWithTag(tag + source).performScrollTo().assertIsDisplayed().assertHasClickAction()
        }
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun chatAsksForMissingEvidenceWithoutRepeatingTheComplaintOrGuessing() = fixture { scenario ->
        openAssistant(scenario)
        compose.onNodeWithText("Μήνυμα").performTextInput("Το δέμα χάθηκε στη μεταφορά με courier")
        compose.onNodeWithContentDescription("Αποστολή").performClick()
        compose.waitForIdle()
        val transcript = compose.onNodeWithTag("chat-transcript")
        transcript.performScrollToNode(hasTestTag("chat-topic-courier"))
        compose.onNodeWithTag("chat-topic-courier").performClick()
        fun choose(label: String) {
            compose.waitForIdle()
            val reply = hasTextExactly(label) and androidx.compose.ui.test.hasClickAction()
            transcript.performScrollToNode(reply)
            compose.onNode(reply).performScrollTo().performClick()
        }
        choose("Ναι")
        choose("Ναι")
        choose("Δεν γνωρίζω")
        compose.waitForIdle()
        val field = hasTestTag("missing-postal_in_time")
        transcript.performScrollToNode(field)
        compose.onNodeWithTag("reasons-proc_eett_courier_escalation").assertDoesNotExist()
        compose.onNode(hasTextExactly("Όχι") and hasAnyAncestor(field)).performScrollTo().performClick()
        compose.waitForIdle()
        val tag = "reason-proc_eett_courier_escalation-"
        transcript.performScrollToNode(hasTestTag(tag + "postal_in_time"))
        compose.onNodeWithTag(tag + "postal_in_time").performScrollTo().assertTextContains("έξι μήνες", substring = true)
        compose.onNodeWithTag(tag + "src_postal_steps").performScrollTo().assertHasClickAction()
        compose.onNodeWithTag("detail-event_date").assertDoesNotExist()
        scenario.onActivity {
            val state = ViewModelProvider(it)[Session::class.java].intake.chat.intake
            assertEquals("false", state.facts()["postal_in_time"])
            assertFalse("postal_committee" in state.facts())
        }
        compose.onNodeWithTag("correct-postal_in_time").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNode(hasTextExactly("Ναι") and hasAnyAncestor(hasTestTag("edit-postal_in_time")))
            .performScrollTo().performClick()
        choose("Ναι")
        tapSetting("Δείτε τον οδηγό")
        scenario.onActivity {
            val guide = requireNotNull(ViewModelProvider(it)[Session::class.java].intake.chatGuide)
            assertEquals("true", guide.facts()["postal_in_time"])
            assertEquals("true", guide.facts()["postal_committee"])
        }
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun guideRetainsAnswersAcrossEveryTabAndEmergencyOverlay() = fixture { scenario ->
        openTopic("Αποστολές δεμάτων")
        val yes = compose.onNode(hasTextExactly("Ναι") and hasAnyAncestor(hasTestTag("question-prior_company_contact")))
        compose.onNodeWithTag("guide-page").performScrollToNode(hasTestTag("question-prior_company_contact"))
        yes.performScrollTo().assertIsDisplayed().performTouchInput { click() }
        compose.waitForIdle()
        yes.assertIsSelected()
        scenario.onActivity {
            assertEquals("true", ViewModelProvider(it)[Session::class.java].intake.answers["prior_company_contact"])
        }
        compose.onNodeWithTag("guide-page").performScrollToNode(hasTextExactly("Συνέχεια"))
        compose.onNodeWithText("Συνέχεια").performScrollTo().assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertTrue(device.wait(Until.hasObject(By.text("Αλλαγή απαντήσεων")), 8000))
        tap("112")
        assertTrue(device.wait(Until.hasObject(By.text("Άμεση βοήθεια")), 8000))
        scenario.recreate()
        compose.waitForIdle()
        assertTrue(device.wait(Until.hasObject(By.text("Άμεση βοήθεια")), 8000))
        device.pressBack()
        compose.waitForIdle()
        for ((target, title) in listOf("Υποθέσεις" to "Οι υποθέσεις μου", "Φορείς" to "Φορείς και υπηρεσίες",
            "Ρυθμίσεις" to "Δικαιώματα Pro", "Αρχική" to "Αλλαγή απαντήσεων")) {
            // The dock uses labelled icons when a translated title would be clipped.
            compose.onNode(hasTextExactly(target) or hasContentDescription(target))
                .assertIsDisplayed().performClick()
            compose.waitForIdle()
            assertTrue(target, device.wait(Until.hasObject(By.text(title)), 8000))
        }
        scenario.onActivity {
            val input = ViewModelProvider(it)[Session::class.java].intake
            assertEquals(Stage.Results, input.stage)
            assertEquals("true", input.answers["prior_company_contact"])
        }
        device.pressBack()
        compose.waitForIdle()
        compose.onNodeWithTag("guide-page").performScrollToNode(hasTestTag("question-prior_company_contact"))
        yes.assertIsSelected()
        device.pressBack()
        compose.waitForIdle()
        assertTrue(device.wait(Until.hasObject(By.text("Τι συνέβη;")), 8000))
    }

    @Test fun navigationLabelsFitOrRemainAccessibleAsIcons() = fixture { scenario ->
        val ids = listOf(R.string.home, R.string.cases, R.string.services, R.string.settings)
        for (code in listOf("el", "en", "sq", "ro", "bg", "sr", "tr")) {
            val config = Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(code)) }
            val texts = app.createConfigurationContext(config).resources
            scenario.onActivity { activity ->
                activity.setContent {
                    val density = LocalDensity.current.density
                    CompositionLocalProvider(LocalLanguage provides code, LocalResources provides texts) {
                        MyRightsTheme {
                            Column {
                                for ((width, scale) in listOf(360 to 1f, 288 to 1.3f, 256 to 2f)) {
                                    CompositionLocalProvider(LocalDensity provides Density(density, scale)) {
                                        Column(Modifier.width(width.dp)) { BottomDock(0) {} }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            compose.waitForIdle()
            for (id in ids) {
                val label = texts.getString(id)
                val visible = compose.onAllNodes(hasTextExactly(label), useUnmergedTree = true)
                val icons = compose.onAllNodes(hasContentDescription(label), useUnmergedTree = true)
                val rows = visible.fetchSemanticsNodes().indices
                assertEquals("$code $label", 3, rows.count() + icons.fetchSemanticsNodes().size)
                if (code == "el") assertTrue(rows.count() in 1..2)
                for (i in rows) {
                    val layouts = mutableListOf<TextLayoutResult>()
                    visible[i].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
                    assertEquals("$code $label", 1, layouts.single().lineCount)
                    val result = layouts.single()
                    assertFalse("$code $label row=$i size=${result.size} constraints=${result.layoutInput.constraints} " +
                        "overflowX=${result.didOverflowWidth} overflowY=${result.didOverflowHeight} " +
                        "right=${result.getLineRight(0)} bottom=${result.getLineBottom(0)}", result.hasVisualOverflow)
                }
            }
        }
    }

    @Test fun appearanceChoicesFitAtAllReadingSizesAndAndroidScales() = fixture { scenario ->
        val controls = listOf(R.string.system_ui, R.string.light_ui, R.string.dark_ui,
            R.string.teal, R.string.blue, R.string.plum, R.string.small_text, R.string.normal_text, R.string.large_text)
        for (code in listOf("el", "en", "sq", "ro", "bg", "sr", "tr")) {
            val config = Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(code)) }
            val texts = app.createConfigurationContext(config).resources
            for (size in ReadingSize.entries) {
                for ((width, scale) in listOf(328 to 1f, 288 to 1.3f, 244 to 2f)) {
                    scenario.onActivity { activity ->
                        activity.setContent {
                            CompositionLocalProvider(
                                LocalLanguage provides code, LocalResources provides texts,
                                LocalDensity provides Density(LocalDensity.current.density, scale),
                                LocalOptions provides DisplayOptions(readingSize = size)
                            ) {
                                MyRightsTheme {
                                    Column(Modifier.width(width.dp).verticalScroll(rememberScrollState())) {
                                        Personalization(code == "el", SettingsSection.Appearance) {}
                                    }
                                }
                            }
                        }
                    }
                    compose.waitForIdle()
                    for ((index, id) in controls.withIndex()) {
                        val label = texts.getString(id)
                        val layouts = mutableListOf<TextLayoutResult>()
                        compose.onNodeWithText(label, useUnmergedTree = true)
                            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
                        val layout = layouts.single()
                        val which = "$code $width $scale $size $label"
                        assertFalse("$which size=${layout.size} limits=${layout.layoutInput.constraints} " +
                            "lines=${layout.lineCount} right=${layout.getLineRight(0)} bottom=${layout.getLineBottom(0)} " +
                            "width=${layout.didOverflowWidth} height=${layout.didOverflowHeight}", layout.hasVisualOverflow)
                        assertEquals(which, label.length, layout.getLineEnd(layout.lineCount - 1))
                        val control = compose.onNodeWithText(label).assertHasClickAction()
                        if (index == 6 + size.ordinal) control.assertIsSelected()
                    }
                }
            }
        }
    }

    @Test fun languageControlKeepsWordsWholeInNarrowPanels() = fixture { scenario ->
        val codes = listOf("el", "en", "sq", "ro", "bg", "sr", "tr")
        for (code in codes) {
            val config = Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(code)) }
            val texts = app.createConfigurationContext(config).resources
            val label = texts.getString(R.string.language)
            scenario.onActivity { activity ->
                activity.setContent {
                    val density = LocalDensity.current.density
                    CompositionLocalProvider(LocalLanguage provides code, LocalResources provides texts) {
                        MyRightsTheme {
                            Column(Modifier.width(244.dp).verticalScroll(rememberScrollState())) {
                                for (scale in listOf(1f, 1.3f, 2f)) {
                                    CompositionLocalProvider(LocalDensity provides Density(density, scale)) {
                                        LanguagePreference {}
                                    }
                                }
                            }
                        }
                    }
                }
            }
            compose.waitForIdle()
            val buttons = compose.onAllNodes(
                androidx.compose.ui.test.hasContentDescription("$label · ", substring = true), useUnmergedTree = true
            )
            assertEquals(3, buttons.fetchSemanticsNodes().size)
            val labels = compose.onAllNodes(hasTextExactly(label), useUnmergedTree = true)
            if (code == "el") assertTrue(labels.fetchSemanticsNodes().isNotEmpty())
            for (i in labels.fetchSemanticsNodes().indices) {
                val layouts = mutableListOf<TextLayoutResult>()
                labels[i].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
                assertEquals(1, layouts.single().lineCount)
                val result = layouts.single()
                assertFalse("$code $i size=${result.size} width=${result.didOverflowWidth} height=${result.didOverflowHeight} " +
                    "last=${result.getLineRight(0)}", result.hasVisualOverflow)
            }
        }
    }

    @Test fun proRightsExpandAndCollapseWithoutStartingCheckout() = fixture {
        enterSettings()
        tapSetting("Δικαιώματα Pro")
        val rights = "Τα δικαιώματά σας με το Pro"
        tapSetting(rights)
        compose.onNodeWithText("14 ημέρες", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Αν θέλετε να υπαναχωρήσετε", substring = true).performScrollTo().assertIsDisplayed()
        tapSetting(rights)
        compose.onNodeWithText("14 ημέρες", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Επαναφορά αγοράς από το Google Play").performScrollTo().assertIsDisplayed()
    }

    @Test fun searchingForOneDivisionKeepsBothRevenueLinksInsideOneCard() = fixture {
        compose.onNodeWithText("Φορείς").performClick()
        compose.onNodeWithText("Φορείς · 31").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Αναζήτηση φορέα ή ιστοτόπου").performTextInput("ΔΕΔ")
        compose.onNodeWithText("Φορείς · 1").performScrollTo().assertIsDisplayed()
        val title = "Ανεξάρτητη Αρχή Δημοσίων Εσόδων (ΑΑΔΕ)"
        compose.onNodeWithText(title).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("ΑΑΔΕ — Διεύθυνση Επίλυσης Διαφορών (ΔΕΔ)").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("ΑΑΔΕ · Καταγγελίες πολιτών", substring = true).performScrollTo().assertIsDisplayed()
        assertEquals(2, compose.onAllNodesWithText("Άνοιγμα ιστοσελίδας").fetchSemanticsNodes().size)
        compose.onNodeWithText(title).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Άνοιγμα ιστοσελίδας").assertDoesNotExist()
    }

    @Test fun addingADateCanRevealOtherRemediesWithoutLosingTheOriginalConversation() = fixture { scenario ->
        app.setFixture { it.copy(display = DisplayOptions(assistantEnabled = false, reduceMotion = true)) }
        openAssistant(scenario)
        fun ask(text: String) {
            compose.onNodeWithText("Μήνυμα").performTextInput(text)
            compose.onNodeWithContentDescription("Αποστολή").performClick()
            compose.waitForIdle()
        }
        ask("Αγορές και εγγυήσεις")
        compose.onNodeWithTag("chat-topic-consumer").performScrollTo().performClick()
        tapSetting("Με επιχείρηση")
        tapSetting("Ναι")
        tapSetting("Επιλέξτε απάντηση")
        tapSetting("Μέσω διαδικτύου")
        tapSetting("Επιλέξτε απάντηση")
        tapSetting("Το προϊόν είναι ελαττωματικό")
        tapSetting("Όχι")
        tapSetting("Να επιλυθεί η διαφορά μου")
        compose.onNodeWithTag("chat-current-proc_consumer_merchant_step1").assertExists()
        val date = compose.onNodeWithTag("detail-event_date")
        date.performScrollTo().performTextReplacement("14/3/2026")
        val warranty = "proc_consumer_warranty_2y"
        val withdrawal = "proc_consumer_withdrawal_14d"
        compose.onNodeWithTag("chat-route-" + warranty).assertDoesNotExist()
        tapSetting("Συνέχεια")
        fun choose(id: String) {
            if (compose.onAllNodes(hasTestTag("chat-current-" + id)).fetchSemanticsNodes().isEmpty()) {
                compose.onNodeWithTag("chat-route-" + id).performScrollTo().performClick()
                compose.waitForIdle()
            }
            compose.onNodeWithTag("chat-current-" + id).performScrollTo().assertIsDisplayed()
        }
        choose(withdrawal)
        ask("Τι κάνω τώρα;")
        compose.onNodeWithTag("chat-current-" + withdrawal).assertExists()
        choose(warranty)
        scenario.onActivity {
            val chat = ViewModelProvider(it)[Session::class.java].intake.chat
            assertEquals(gr.myrights.app.ui.Request.Next, chat.request)
            assertEquals("2026-03-14", chat.intake.facts()["event_date"])
            assertTrue(chat.turns.any { turn -> turn.procedureId == withdrawal })
        }
        tapSetting("Δείτε τον οδηγό")
        val catalog = app.catalogRepository.loadActiveCatalog()
        val engine = gr.myrights.rules.RightsGraphEngine(catalog)
        scenario.onActivity {
            val guide = requireNotNull(ViewModelProvider(it)[Session::class.java].intake.chatGuide)
            assertEquals(warranty, guide.ordered(engine.route(guide.facts())).first().procedure.id)
            assertTrue(guide.query.isEmpty())
        }
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun chatNavigatesOneCitedStepWithoutChangingTheReportedFacts() = fixture { scenario ->
        openAssistant(scenario)
        gr.myrights.app.ui.LocalModels.installed(app)?.let { pack ->
            compose.onNodeWithText("AI · " + pack.label.substringBefore(" ·")).performClick()
            compose.waitForIdle()
        }
        fun send(message: String) {
            compose.onNodeWithText("Μήνυμα").performTextInput(message)
            compose.onNodeWithContentDescription("Αποστολή").performClick()
            compose.waitForIdle()
        }
        fun tap(tag: String) {
            compose.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
            compose.waitForIdle()
        }
        fun step(number: Int) {
            compose.onNodeWithTag("chat-step-$number").performScrollTo().assertIsDisplayed()
            scenario.onActivity {
                val chat = ViewModelProvider(it)[Session::class.java].intake.chat
                assertEquals(number - 1, chat.position?.index)
                assertFalse(chat.turns.last().guideContext)
            }
        }
        send("Δεν μου παρέδωσαν το δέμα")
        tap("chat-topic-courier")
        tapSetting("Όχι")
        compose.onNodeWithTag("detail-event_date").performScrollTo().performTextReplacement("21/3/2026")
        tapSetting("Συνέχεια")
        var facts = emptyMap<String, String>()
        scenario.onActivity { facts = ViewModelProvider(it)[Session::class.java].intake.chat.intake.facts() }
        tap("chat-ask-Next")
        step(1)
        send("Και μετά;")
        step(2)
        val transcript = compose.onNodeWithTag("chat-transcript")
        transcript.performScrollToNode(hasTestTag("chat-sources-0"))
        tap("chat-sources-0")
        compose.onNodeWithTag("chat-sources-0").assertTextEquals("Απόκρυψη πηγών")
        tap("chat-sources-0")
        transcript.performScrollToNode(hasContentDescription("Διόρθωση μηνύματος"))
        fun edit(previous: String, replacement: String) {
            compose.onNodeWithContentDescription("Διόρθωση μηνύματος").performScrollTo().performClick()
            compose.onNode(androidx.compose.ui.test.hasSetTextAction() and
                androidx.compose.ui.test.hasText(previous)).performTextReplacement(replacement)
            compose.onNodeWithText("Αποστολή ξανά").assertIsDisplayed().performClick()
            compose.waitForIdle()
        }
        edit("Και μετά;", "Επόμενο βήμα")
        step(2)
        edit("Επόμενο βήμα", "Βήμα 3")
        step(3)
        tap("chat-step-back")
        step(2)
        tap("chat-ask-Source")
        send("kai meta?")
        step(3)
        send("Step 99")
        step(3)
        compose.onNodeWithText("Επιλέξτε βήμα από το 1 έως το 4.").performScrollTo().assertIsDisplayed()
        tap("chat-step-next")
        step(4)
        compose.onNodeWithTag("chat-step-next").assertDoesNotExist()
        send("And then?")
        step(4)
        compose.onNodeWithText("Αυτό είναι το τελευταίο βήμα του οδηγού.").performScrollTo().assertIsDisplayed()
        tap("chat-step-all")
        tap("chat-steps-single")
        step(4)
        send("πρώτο βήμα")
        step(1)
        send("κινδυνεύω τώρα")
        scenario.onActivity {
            val chat = ViewModelProvider(it)[Session::class.java].intake.chat
            assertEquals(facts, chat.intake.facts())
            assertTrue(chat.urgent)
            assertNull(chat.position)
        }
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun chatConfirmsTypedAnswersAndDatesBeforeTheyAffectTheCase() = fixture { scenario ->
        openAssistant(scenario)
        gr.myrights.app.ui.LocalModels.installed(app)?.let { pack ->
            compose.onNodeWithText("AI · " + pack.label.substringBefore(" ·")).performClick()
            compose.waitForIdle()
        }
        fun send(message: String) {
            compose.onNodeWithText("Μήνυμα").performTextInput(message)
            compose.onNodeWithContentDescription("Αποστολή").performClick()
            compose.waitForIdle()
        }
        fun checkFacts(expected: Map<String, String>) {
            scenario.onActivity {
                val chat = ViewModelProvider(it)[Session::class.java].intake.chat
                assertEquals(expected, chat.intake.facts())
                assertTrue(chat.proposals.isEmpty())
            }
        }
        send("Δεν μου παρέδωσαν το δέμα")
        compose.onNodeWithTag("chat-topic-courier").performScrollTo().performClick()
        val initial = mapOf("sector" to "courier")
        send("ne")
        checkFacts(initial)
        compose.onNodeWithTag("chat-suggested-answer").assertDoesNotExist()
        send("nai")
        checkFacts(initial)
        compose.onNodeWithTag("chat-suggested-answer").performScrollTo().assertTextEquals("Ναι")
        tapSetting("Άλλη απάντηση")
        checkFacts(initial)
        send("oxi")
        compose.onNodeWithTag("chat-suggested-answer").performScrollTo().assertTextEquals("Όχι")
        tapSetting("Επιβεβαίωση απάντησης")
        val reported = initial + ("prior_company_contact" to "false")
        checkFacts(reported)
        send("31/2/2026")
        checkFacts(reported)
        compose.onNodeWithTag("detail-event_date").performScrollTo().assertTextContains("31/2/2026")
        compose.onNodeWithText("Συνέχεια").performScrollTo().assertIsNotEnabled()
        send("21/3/2026")
        compose.onNodeWithTag("detail-event_date").performScrollTo().assertTextContains("21/3/2026")
        checkFacts(reported)
        compose.onNodeWithTag("detail-event_date").performTextReplacement("20/3/2026")
        tapSetting("Συνέχεια")
        checkFacts(reported + ("event_date" to "2026-03-20"))
        compose.onNodeWithTag("chat-current-proc_courier_company_step1").performScrollTo().assertIsDisplayed()
        scenario.onActivity {
            val chat = ViewModelProvider(it)[Session::class.java].intake.chat
            assertNull(chat.suggested)
            assertNull(chat.editable)
            assertEquals("20/3/2026", chat.turns.last().text)
        }
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun chatConfirmsDateBeforeShowingPostalSourcesAndOpeningTheGuide() = fixture { scenario ->
        openAssistant(scenario)
        gr.myrights.app.ui.LocalModels.installed(app)?.let { pack ->
            compose.onNodeWithText("AI · " + pack.label.substringBefore(" ·")).performClick()
            compose.waitForIdle()
            verify(DisplayOptions(assistantEnabled = false))
            compose.onNodeWithText("Μόνο οδηγοί").assertIsDisplayed()
        }
        compose.onNodeWithText("Μήνυμα").performTextInput("To dema mou den eftase pote me courier")
        compose.onNodeWithContentDescription("Αποστολή").performClick()
        compose.waitForIdle()
        scenario.onActivity {
            val chat = ViewModelProvider(it)[Session::class.java].intake.chat
            assertTrue("Expected the parcel guide", chat.proposals.any { it.key == "courier" })
            assertEquals(1, chat.turns.size)
            assertTrue(chat.turns.single().mine)
        }
        val parcel = hasTestTag("chat-topic-courier") and androidx.compose.ui.test.hasText("Αποστολές δεμάτων")
        compose.onNodeWithText("Διακοπή").assertDoesNotExist()
        compose.onNodeWithTag("chat-transcript").performScrollToNode(parcel)
        compose.onNode(parcel).assertIsDisplayed().performClick()
        compose.waitForIdle()
        tapSetting("Όχι")
        val date = compose.onNodeWithTag("detail-event_date")
        date.performScrollTo().performTextReplacement("21/03/20260")
        compose.onNodeWithText("Συνέχεια").assertIsNotEnabled()
        date.performTextReplacement("31/2/2026")
        compose.onNodeWithText("Συνέχεια").assertIsNotEnabled()
        date.performTextReplacement("21/3/2026")
        scenario.onActivity {
            assertNull(ViewModelProvider(it)[Session::class.java].intake.chat.intake.facts()["event_date"])
        }
        tapSetting("Συνέχεια")
        scenario.onActivity {
            val chat = ViewModelProvider(it)[Session::class.java].intake.chat
            assertEquals(gr.myrights.app.ui.Request.Topic, chat.request)
        }
        compose.onNodeWithTag("source-src_gr_postal").performScrollTo().assertHasClickAction()
        tapSetting("Δείτε τον οδηγό")
        scenario.onActivity {
            val guide = requireNotNull(ViewModelProvider(it)[Session::class.java].intake.chatGuide)
            assertEquals("2026-03-21", guide.facts()["event_date"])
            assertTrue(guide.query.isEmpty())
        }
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun completeAMissingDateAndReachTheLawWithoutRestarting() = fixture { scenario ->
        openTopic("Αποστολές δεμάτων")
        val page = compose.onNodeWithTag("guide-page")
        page.performScrollToNode(hasTestTag("question-prior_company_contact"))
        compose.onNodeWithText("Όχι").performScrollTo().performClick()
        page.performScrollToNode(hasTextExactly("Συνέχεια"))
        tapSetting("Συνέχεια")
        val date = compose.onNodeWithTag("detail-event_date")
        page.performScrollToNode(hasTestTag("detail-event_date"))
        compose.onNodeWithText("Πότε παρέλαβε η εταιρεία το δέμα για αποστολή;").assertExists()
        date.performTextReplacement("31/2/2026")
        compose.onNodeWithText("Συνέχεια").assertIsNotEnabled()
        date.performTextReplacement("21/3/2026")
        scenario.onActivity {
            assertNull(ViewModelProvider(it)[Session::class.java].intake.facts()["event_date"])
        }
        tapSetting("Συνέχεια")
        scenario.onActivity {
            assertEquals("2026-03-21", ViewModelProvider(it)[Session::class.java].intake.facts()["event_date"])
        }
        val link = "source-src_gr_postal"
        page.performScrollToNode(hasTestTag(link))
        compose.onNodeWithTag(link).performScrollTo().assertIsDisplayed().assertHasClickAction()
        val toggle = "Προϋποθέσεις, έγγραφα και πηγές"
        tapSetting(toggle)
        compose.onNodeWithText("Έγγραφα και αποδεικτικά στοιχεία").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(link).performScrollTo().assertIsDisplayed().assertHasClickAction()
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun everyCategoryOffersReadingEvenWithoutAnswers() = fixture { scenario ->
        val catalog = app.catalogRepository.loadActiveCatalog()
        val engine = gr.myrights.rules.RightsGraphEngine(catalog)
        val seen = mutableSetOf<String>()
        app.setFixture { it.copy(display = DisplayOptions(reduceMotion = true)) }
        for (sector in gr.myrights.app.ui.sectors) {
            val guides = gr.myrights.app.ui.topicGuides(sector.key, catalog, engine)
            assertTrue(sector.key, guides.isNotEmpty())
            scenario.onActivity { activity ->
                val home = ViewModelProvider(activity)[Session::class.java].intake
                home.choose(sector)
                home.stage = Stage.Results
            }
            compose.waitForIdle()
            compose.onNodeWithTag("guide-page").performScrollToNode(hasTestTag("category-guides"))
            compose.onNodeWithTag("category-guides").performClick()
            for (p in guides) {
                val list = compose.onNodeWithTag("category-guide-list")
                val card = hasTestTag("read-" + p.id)
                list.performScrollToNode(card)
                val title = compose.onNode(androidx.compose.ui.test.hasText(p.titleEl) and hasAnyAncestor(card))
                title.performClick()
                compose.waitForIdle()
                compose.onNode(androidx.compose.ui.test.hasText(p.summaryEl) and hasAnyAncestor(card)).assertExists()
                p.walkthrough?.items?.forEach { step ->
                    compose.onNode(androidx.compose.ui.test.hasText(step.textEl) and hasAnyAncestor(card)).assertExists()
                }
                p.deadlineRule?.let { rule ->
                    compose.onNode(hasTextExactly(rule.noteEl) and hasAnyAncestor(card)).assertExists()
                }
                for (id in p.sourceIds) {
                    val links = p.walkthrough?.items.orEmpty().filter { it.linkId == id }
                    if (links.isEmpty() || links.any { it.linkArticle == null }) {
                        compose.onNode(hasTestTag("source-$id") and hasAnyAncestor(card)).assertHasClickAction()
                    }
                    for (article in links.mapNotNull { it.linkArticle }) {
                        compose.onNode(hasTestTag("step-$id-$article") and hasAnyAncestor(card)).assertHasClickAction()
                    }
                }
                title.performClick()
                seen += p.id
            }
            device.pressBack()
            compose.waitForIdle()
        }
        assertEquals(catalog.procedures.filterNot { it.channel.channelType == "phone_emergency" }
            .map { it.id }.toSet(), seen)
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun eachHomeTopicHasItsOwnLabelInEveryLanguage() = fixture {
        val pinned = DisplayOptions()
        val all = pinned.topics(emptyList(), true)
        assertEquals(sectors.size, all.size)
        assertEquals(all.size, all.map { it.titleId }.distinct().size)
        for (code in listOf("el", "en", "sq", "ro", "bg", "sr", "tr")) {
            val configuration = Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(code)) }
            val resources = app.createConfigurationContext(configuration).resources
            val labels = all.map { item ->
                assertEquals("topic_" + item.key, resources.getResourceEntryName(item.titleId))
                val label = resources.getString(item.titleId)
                assertTrue(code + " " + item.key, label.isNotBlank())
                if (code == "el" || code == "en") assertEquals(item.label(code == "el"), label)
                label
            }
            assertEquals(code, all.size, labels.distinct().size)
        }
    }

    @Test fun everyExplanationFitsAndNamesItsSourcesInEveryLanguage() = fixture { scenario ->
        val catalog = app.catalogRepository.loadActiveCatalog()
        val engine = gr.myrights.rules.RightsGraphEngine(catalog)
        val conditions = catalog.procedures.flatMap { p ->
            (p.explanations + p.advice).map { note ->
                val state = gr.myrights.app.ui.Intake()
                fun value(key: String): String {
                    val raw = p.predicates.single { it.factKey == key }.value
                    val choice = (raw as? JsonArray)?.first() ?: raw
                    return (choice as JsonPrimitive).content
                }
                state.choose(sectors.single { it.key == value("sector") })
                val inputs = note.requires.associateWith(::value) + note.given + (note.factKey to note.answer)
                for (q in gr.myrights.app.ui.questions) {
                    val choice = inputs[q.key] ?: continue
                    assertTrue("${p.id} ${note.factKey} ${q.key}", state.isRelevant(q.key))
                    state.answer(q.key, choice)
                }
                val result = engine.route(state.facts())
                state to result.notes.single { it.procedure == p && it.note == note }
            }
        }
        assertTrue(conditions.isNotEmpty())
        val overflow = mutableListOf<String>()
        try {
            for (code in listOf("el", "en", "sq", "ro", "bg", "sr", "tr")) {
                val config = Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(code)) }
                val resources = app.createConfigurationContext(config).resources
                Translations.load(app, code)
                for ((state, condition) in conditions) {
                    val item = condition.note
                    val label = "$code ${condition.procedure.id}/${item.factKey}/${item.answer}"
                    fun fits(el: String, en: String, link: Boolean = false) {
                        val layout = mutableListOf<TextLayoutResult>()
                        val raw = if (code == "el") el else gr.myrights.app.ui.tr(en)
                        val text = if (link) sourceButtonLabel(raw) else raw
                        compose.onNodeWithText(text, useUnmergedTree = true)
                            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(label, it(layout)) }
                        val result = layout.single()
                        if (result.hasVisualOverflow) {
                            overflow.add("$label ${text.take(28)} ${result.size} ${result.layoutInput.constraints} " +
                                "width=${result.multiParagraph.width} height=${result.multiParagraph.height} " +
                                "last=${result.getLineRight(result.lineCount - 1)} bottom=${result.getLineBottom(result.lineCount - 1)}")
                        }
                        assertEquals(label, text.length, result.getLineEnd(result.lineCount - 1))
                    }
                    scenario.onActivity { activity ->
                        activity.setContent {
                            CompositionLocalProvider(LocalLanguage provides code, LocalResources provides resources,
                                LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                                MyRightsTheme {
                                    Column(Modifier.width(244.dp).verticalScroll(rememberScrollState())) {
                                        ProcedureReasons(listOf(condition), state, catalog, code == "el")
                                    }
                                }
                            }
                        }
                    }
                    compose.waitForIdle()
                    if (item in condition.procedure.explanations) {
                        fits(condition.procedure.titleEl, condition.procedure.titleEn)
                    }
                    fits(item.headlineEl, item.headlineEn)
                    fits(item.reasonEl, item.reasonEn)
                    fits(item.nextEl, item.nextEn)
                    compose.onNodeWithTag("correct-" + item.factKey).assertHasClickAction()
                    for (id in item.sourceIds) {
                        val source = requireNotNull(catalog.sourceById(id))
                        fits(source.titleEl, source.titleEn, link = true)
                        compose.onNodeWithTag("reason-" + condition.procedure.id + "-" + id)
                            .performScrollTo().assertIsDisplayed().assertHasClickAction()
                    }
                }
            }
            assertTrue("${overflow.size} overflows\n" + overflow.take(12).joinToString("\n"), overflow.isEmpty())
        } finally {
            Translations.load(app, "el")
        }
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun aNarrowSourceButtonKeepsThePointNumberWithItsText() = fixture { scenario ->
        val catalog = app.catalogRepository.loadActiveCatalog()
        val amendment = requireNotNull(catalog.sourceById("src_rights_online"))
        val label = sourceButtonLabel(amendment.titleEl)
        assertEquals(amendment.titleEl, label.replace('\u00a0', ' '))
        // A 360 dp phone, less the screen and chat bubble margins on each side.
        scenario.onActivity { activity ->
            activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1f)) {
                    MyRightsTheme {
                        Column(Modifier.requiredWidth(296.dp)) {
                            gr.myrights.app.ui.ReferenceLink(amendment.id, catalog, true, amendment.titleEl)
                        }
                    }
                }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(label, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        val layout = layouts.single()
        assertFalse("size=${layout.size} limits=${layout.layoutInput.constraints} " +
            "width=${layout.multiParagraph.width} height=${layout.multiParagraph.height} " +
            "lines=${layout.lineCount} bottom=${layout.getLineBottom(layout.lineCount - 1)}", layout.hasVisualOverflow)
        val lastLine = label.substring(layout.getLineStart(layout.lineCount - 1)).trim()
        assertFalse(lastLine, lastLine.startsWith("·"))
        assertTrue(lastLine, lastLine.any { it.isLetter() })
        assertEquals(label.length, layout.getLineEnd(layout.lineCount - 1))
    }

    @Test fun originalConsolidationAndAmendmentAreReadableAndDistinctInEveryLanguage() = fixture { scenario ->
        val catalog = app.catalogRepository.loadActiveCatalog()
        val index = CitationIndex(catalog.sources)
        val requests = listOf("Article 11a Directive 2011/83", "Article 11a CELEX 32011L0083",
            "Article 11a CELEX 02011L0083-20260927", "Article 10 CELEX 32011L0083")
        try {
            for (code in listOf("el", "en", "sq", "ro", "bg", "sr", "tr")) {
                val config = Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(code)) }
                val resources = app.createConfigurationContext(config).resources
                Translations.load(app, code)
                for ((i, query) in requests.withIndex()) {
                    val result = checkNotNull(index.forConversation(query))
                    val text = result.reply(code == "el")
                    if (code != "en") assertFalse(text.contains("article was added later"))
                    scenario.onActivity { activity ->
                        activity.setContent {
                            CompositionLocalProvider(LocalLanguage provides code, LocalResources provides resources,
                                LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                                MyRightsTheme {
                                    Column(Modifier.width(244.dp).verticalScroll(rememberScrollState())) {
                                        androidx.compose.material3.Text(text)
                                        CitationDetails(result, catalog, code == "el") {}
                                    }
                                }
                            }
                        }
                    }
                    compose.waitForIdle()
                    val tag = when (i) {
                        0 -> "edition-src_rights_2011"
                        1 -> "amendment-src_rights_online"
                        2 -> "article-src_eu_2011_83-11Α"
                        else -> "document-src_rights_2011"
                    }
                    compose.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().assertHasClickAction()
                    if (i == 1) assertEquals("src_rights_online", (result.focus as ArticleFocus.NotCovered).introducedBy)
                    if (i == 3) assertNull((result.focus as ArticleFocus.NotCovered).introducedBy)
                    if (i == 2) {
                        val note = requireNotNull(catalog.sourceById("src_eu_2011_83")).provisions.single { it.article == "11Α" }
                        val line = if (code == "el") note.textEl else gr.myrights.app.ui.tr(note.textEn)
                        if (code != "en") assertFalse(note.textEn == line)
                        val layouts = mutableListOf<TextLayoutResult>()
                        compose.onNodeWithText(line, useUnmergedTree = true)
                            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
                        val layout = layouts.single()
                        assertFalse(code, layout.hasVisualOverflow)
                        assertEquals(code, line.length, layout.getLineEnd(layout.lineCount - 1))
                    }
                }
            }
        } finally {
            Translations.load(app, "el")
        }
    }

    @Test fun articleLinksOpenOnlyTheCitedPageWithoutCaseData() = fixture { scenario ->
        val catalog = app.catalogRepository.loadActiveCatalog()
        val requests = mutableListOf<android.content.Intent>()
        for (guide in catalog.procedures) {
            val walk = guide.walkthrough ?: continue
            val linked = walk.items.indices.filter { walk.items[it].linkArticle != null }
            if (linked.isEmpty()) continue
            val key = GuideKey(catalog.catalogVersion, guide.id, emptyMap())
            val sequence = if (walk.alternatives) null else GuideSequence(key, walk)
            val page = androidx.compose.runtime.mutableStateOf<Int?>(null)
            val history = androidx.compose.runtime.mutableStateOf(false)
            scenario.onActivity { activity ->
                // Keep every ACTION_VIEW inside this test even if a browser is installed.
                val recorder = object : android.content.ContextWrapper(activity) {
                    override fun startActivity(intent: android.content.Intent) {
                        requests.add(intent)
                    }
                }
                activity.setContent {
                    CompositionLocalProvider(androidx.compose.ui.platform.LocalContext provides recorder) {
                        MyRightsTheme {
                            Column(Modifier.verticalScroll(rememberScrollState())) {
                                val index = page.value
                                when {
                                    index == null -> GuideSteps(walk, catalog, true)
                                    history.value -> MessageBubble(
                                        Turn(walk.items[index].textEl, procedureId = guide.id, stepIndex = index),
                                        catalog, true, last = false, editable = false, edit = {}, chooseEdition = null
                                    )
                                    else -> GuidedStep(requireNotNull(sequence), StepPosition(key, index), catalog, true) { _, _ -> }
                                }
                            }
                        }
                    }
                }
            }
            fun checkLink(index: Int) {
                val step = walk.items[index]
                val id = requireNotNull(step.linkId)
                val src = requireNotNull(catalog.sourceById(id))
                val article = src.provisions.single { it.article == step.linkArticle }
                val before = requests.size
                compose.onNodeWithTag("step-$id-" + article.article).performScrollTo().performClick()
                compose.runOnIdle {
                    assertEquals(before + 1, requests.size)
                    val request = requests.last()
                    assertEquals(android.content.Intent.ACTION_VIEW, request.action)
                    assertEquals(src.url.substringBefore('#') + "#page=" + article.page, request.dataString)
                    assertNull(request.extras)
                    assertNull(request.clipData)
                }
            }
            for (index in linked) checkLink(index)
            if (sequence == null) continue
            for (index in linked) {
                compose.runOnIdle {
                    page.value = index
                    history.value = false
                }
                for (id in walk.items[index].sourceIds.filterNot { it == walk.items[index].linkId }) {
                    compose.onNodeWithTag("source-$id").assertHasClickAction()
                }
                checkLink(index)
                compose.runOnIdle { history.value = true }
                compose.onNodeWithTag("chat-sources-$index").performScrollTo().performClick()
                checkLink(index)
            }
        }
        assertTrue(requests.size > 1)
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun everyWalkthroughHasReadableStepsAndNamedLinksInAllLanguages() = fixture { scenario ->
        val catalog = app.catalogRepository.loadActiveCatalog()
        val guides = catalog.procedures.filter { it.walkthrough != null }
        assertTrue(guides.isNotEmpty())
        fun fits(expected: String, label: String) {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(expected, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(label, it(layouts)) }
            val result = layouts.single()
            assertFalse("$label ${result.size}", result.hasVisualOverflow)
            assertEquals(label, expected.length, result.getLineEnd(result.lineCount - 1))
        }
        try {
            for (code in listOf("el", "en", "sq", "ro", "bg", "sr", "tr")) {
                val config = Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(code)) }
                val resources = app.createConfigurationContext(config).resources
                Translations.load(app, code)
                fun localized(el: String, en: String): String =
                    if (code == "el") el else gr.myrights.app.ui.tr(en)
                for (p in guides) {
                    val walk = requireNotNull(p.walkthrough)
                    scenario.onActivity { activity ->
                        activity.setContent {
                            CompositionLocalProvider(LocalLanguage provides code, LocalResources provides resources,
                                LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                                MyRightsTheme {
                                    Column(Modifier.width(244.dp).verticalScroll(rememberScrollState())) {
                                        GuideSteps(walk, catalog, code == "el")
                                    }
                                }
                            }
                        }
                    }
                    compose.waitForIdle()
                    for (step in walk.items) {
                        fits(localized(step.textEl, step.textEn), "$code ${p.id}")
                        step.linkId?.let { id ->
                            val source = requireNotNull(catalog.sourceById(id))
                            val article = step.linkArticle?.let { value -> source.provisions.single { it.article == value } }
                            val title = sourceButtonLabel(if (article == null) localized(source.titleEl, source.titleEn)
                                else stepArticleTitle(source, article, code == "el"))
                            val tag = if (article == null) "source-$id" else "step-$id-" + article.article
                            fits(title, "$code $id")
                            compose.onNode(hasTestTag(tag) and androidx.compose.ui.test.hasText(title))
                                .performScrollTo().assertIsDisplayed().assertHasClickAction()
                        }
                    }
                }
            }
        } finally {
            Translations.load(app, "el")
        }
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun gazetteReadingStaysSeparateFromCaseFacts() = fixture { scenario ->
        assumeTrue(InstrumentationRegistry.getArguments().getString("gazetteFixture") == "true")
        check(BuildConfig.PRIVATE_GAZETTE)
        compose.onNode(hasTextExactly("Φορείς") or hasContentDescription("Φορείς")).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("source-library").performScrollTo().performClick()
        val list = compose.onNodeWithTag("library-list")
        if (compose.onAllNodes(hasTestTag("library-choose")).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithTag("library-choose").performScrollTo().performClick()
        }
        compose.waitUntil(8000) {
            compose.onAllNodes(hasTestTag("library-Gazette")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("library-Gazette").performScrollTo().performClick()
        compose.onNodeWithText("Αριθμός νόμου, έτος ή ημερομηνία δημοσίευσης").performScrollTo().assertIsDisplayed()
        fun search(text: String) {
            list.performScrollToIndex(0)
            compose.onNodeWithTag("library-search").performScrollTo().performTextReplacement(text)
            compose.waitForIdle()
            list.performScrollToIndex(1)
        }
        search("Ν. 2251/1994")
        compose.onNodeWithText("Νόμος 2251/1994").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("ΦΕΚ Α΄ 191", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("PDF · Σελίδα 1 από\u00a012").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("source-gazette-2251").performScrollTo().assertHasClickAction()
        // A valid but unrelated statute from the private archive must stay out.
        for (miss in listOf("2251/1995", "2848/2000")) {
            search(miss)
            compose.onNodeWithText("Δεν βρέθηκε νόμος στο ευρετήριο.").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("source-gazette-2848").assertDoesNotExist()
        }
        search("22/01/2003")
        compose.onNodeWithText("Νόμος 3094/2003").performScrollTo().assertIsDisplayed()
        search("4967/2022")
        compose.onNodeWithText("PDF · Σελίδα 1 από\u00a020").performScrollTo().assertIsDisplayed()
        search("5317/2026")
        compose.onNodeWithText("ΦΕΚ Α΄ 108", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Πίσω").performClick()
        compose.waitForIdle()
        compose.onNode(hasTextExactly("Αρχική") or hasContentDescription("Αρχική")).performClick()
        compose.waitForIdle()
        openAssistant(scenario)
        compose.onNodeWithText("Μήνυμα").performTextInput("Πού θα βρω τον ν. 2251/1994;")
        compose.onNodeWithContentDescription("Αποστολή").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("source-gazette-2251").performScrollTo().assertHasClickAction()
        compose.onNodeWithText("2251/1994 · Δεν βρέθηκε στη βιβλιοθήκη").assertDoesNotExist()
        scenario.onActivity {
            val chat = ViewModelProvider(it)[Session::class.java].intake.chat
            assertTrue(chat.intake.facts().isEmpty())
            assertNull(chat.turns.last().generatedBy)
        }
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun findAGuideByLawWithoutStartingACase() = fixture {
        compose.onNodeWithText("Φορείς").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("source-library").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("library-TimeLimits").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText("Αναζήτηση θέματος, νόμου ή πηγής").performTextInput("Ν. 5104/2024")
        compose.waitForIdle()
        val title = "Ενδικοφανής προσφυγή για φορολογική πράξη"
        compose.onNodeWithText(title).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("ποια πράξη ή παράλειψη", substring = true).performScrollTo().assertIsDisplayed()
        for (id in listOf("src_aade_digital_appeal", "src_gov_document_certification", "src_aade_ded")) {
            compose.onNodeWithTag("source-" + id).performScrollTo().assertIsDisplayed().assertHasClickAction()
        }
        compose.onNodeWithText("τον αριθμό πρωτοκόλλου και την ημερομηνία", substring = true)
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Ν. 5104/2024 · Ενδικοφανής προσφυγή").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(title).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("library-Guides").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText(title).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Αναζήτηση θέματος, νόμου ή πηγής").performScrollTo().performTextReplacement("Ν. 5104/1994")
        compose.onNodeWithText("Δεν βρέθηκε οδηγός").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Εκκαθάριση αναζήτησης").performScrollTo().performClick()
        compose.onNodeWithText("Δεν βρέθηκε οδηγός").assertDoesNotExist()
        compose.onNodeWithTag("library-Sources").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("library-search").performTextReplacement("celex:32016R0679")
        compose.waitForIdle()
        compose.onNodeWithText("CELEX 32016R0679").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("source-src_gdpr_2016_679").performScrollTo().assertHasClickAction()
        compose.onNodeWithTag("library-search").performTextReplacement("02011L0083-20260927")
        compose.waitForIdle()
        compose.onNodeWithText("Ενοποιημένο κείμενο 27.09.2026", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("source-src_eu_2011_83").performScrollTo().assertHasClickAction()
        compose.onNodeWithTag("source-src_rights_2011").assertDoesNotExist()
        compose.onNodeWithTag("library-search").performTextReplacement("32011L0083")
        compose.waitForIdle()
        compose.onNodeWithTag("source-src_rights_2011").performScrollTo().assertHasClickAction()
        compose.onNodeWithTag("source-src_eu_2011_83").assertDoesNotExist()
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun fastTabChangesEndOnOnePageAndBackReturnsHome() = fixture { scenario ->
        val positions = listOf("Αρχική", "Υποθέσεις", "Φορείς", "Ρυθμίσεις").map {
            compose.onNodeWithText(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.center
        }
        // Send one burst to the same Compose root, without waiting for animations
        // or consulting an accessibility snapshot between taps.
        compose.onRoot().performTouchInput {
            for (start in positions.indices) for (other in positions.indices) {
                if (start == other) continue
                click(positions[start])
                click(positions[other])
            }
            click(positions.last())
        }
        compose.waitForIdle()
        compose.onNodeWithText("Δικαιώματα Pro").assertIsDisplayed()
        scenario.onActivity { assertEquals(3, ViewModelProvider(it)[Session::class.java].tab) }
        device.pressBack()
        compose.waitForIdle()
        assertTrue(device.wait(Until.hasObject(By.text("Τι συνέβη;")), 8000))
    }
}
