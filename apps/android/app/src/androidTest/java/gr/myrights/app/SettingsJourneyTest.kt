package gr.myrights.app

import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import androidx.core.content.ContextCompat
import androidx.activity.compose.setContent
import android.content.res.Configuration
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
import gr.myrights.app.ui.LanguagePreference
import gr.myrights.app.ui.LocalLanguage
import java.util.Locale
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import gr.myrights.app.diagnostics.CrashConsent
import gr.myrights.app.diagnostics.CrashQueue
import gr.myrights.app.diagnostics.Sharing
import gr.myrights.app.ui.CrashPrompt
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
        val original = app.display.value
        val accepted = app.vaultStore.isOnboardingAccepted()
        try {
            app.vaultStore.setOnboardingAccepted(true)
            instrumentation.runOnMainSync { app.changeDisplay(DisplayOptions()) }
            greekScenario { scenario ->
                compose.waitForIdle()
                assertTrue(device.wait(Until.hasObject(By.text("Τι σας απασχολεί;")), 15000))
                block(scenario)
            }
        } finally {
            instrumentation.runOnMainSync { app.changeDisplay(original) }
            app.vaultStore.setOnboardingAccepted(accepted)
        }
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
        assertEquals(expected, app.display.value)
        assertEquals(expected, DisplayOptions.read(app.vaultStore.displayOptions()))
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
        compose.onNodeWithText("Συζήτηση").performClick()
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
        val saved = app.diagnostics.options
        val vault = app.vaultStore
        val permission = app.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
        try {
            vault.setOnboardingAccepted(false)
            scenario.recreate()
            compose.waitForIdle()
            tapSetting("Στοιχεία αναφοράς")
            tapSetting("Χωρίς προαιρετικά στοιχεία")
            scenario.recreate()
            compose.waitForIdle()
            assertFalse(vault.isOnboardingAccepted())
            val disabled = gr.myrights.app.ui.ReportOptions(version = false)
            assertEquals(disabled, gr.myrights.app.ui.ReportOptions.read(vault.reportOptions()))
            assertEquals(disabled, app.diagnostics.options)
            assertEquals(permission, app.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO))
            compose.onNodeWithText(ContextCompat.getString(app, R.string.accept_intro)).performClick()
            compose.waitForIdle()
            assertTrue(vault.isOnboardingAccepted())
            compose.onNodeWithText("Ρυθμίσεις").assertIsDisplayed()
        } finally {
            vault.setReportOptions(saved.encode())
            instrumentation.runOnMainSync { app.diagnostics.configure(saved) }
        }
    }

    @Test fun reportChoicesPersistAndCanBeWithdrawnWithoutChangingTheTheme() = fixture { scenario ->
        val saved = app.diagnostics.options
        val vault = app.vaultStore
        val defaults = gr.myrights.app.ui.ReportOptions()
        try {
            // Before Android 13 the application context can still use the system language.
            scenario.onActivity { activity ->
                app.diagnostics.configure(defaults)
                for (id in listOf(R.string.reminder_channel, R.string.reminder_body, R.string.app_name)) {
                    assertEquals(activity.getString(id), ContextCompat.getString(app, id))
                }
            }
            enterSettings()
            tapSetting("Αναφορές προβλημάτων")
            tapSetting("Στοιχεία αναφοράς")
            tapSetting(ContextCompat.getString(app, R.string.report_count))
            tapSetting("Στοιχεία οθόνης, γλώσσα και έκδοση Android")
            tapSetting("Αποθήκευση επιλογών")
            val enabled = defaults.copy(device = true, counters = true)
            assertEquals(enabled, gr.myrights.app.ui.ReportOptions.read(vault.reportOptions()))
            scenario.onActivity { app.diagnostics.voiceFailed() }
            scenario.recreate()
            compose.waitForIdle()
            tapSetting("Στοιχεία αναφοράς")
            tapSetting("Χωρίς προαιρετικά στοιχεία")
            val declined = defaults.copy(version = false)
            assertEquals(declined, gr.myrights.app.ui.ReportOptions.read(vault.reportOptions()))
            assertEquals(declined, app.diagnostics.options)
            assertEquals(0, app.diagnostics.voice)
            verify(DisplayOptions())
        } finally {
            vault.setReportOptions(saved.encode())
            instrumentation.runOnMainSync { app.diagnostics.configure(saved) }
        }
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
        press("Αιγαίο", expected.copy(palette = 1))
        press("Δαμασκηνί", expected.copy(palette = 2))
        press("Μεγαλύτερα γράμματα", expected.copy(large = true))
        press("Λιγότερη κίνηση", expected.copy(reduceMotion = true))
        device.pressBack()
        compose.waitForIdle()
        tapSetting("Αρχική οθόνη")
        press("Θέματα σε λίστα", expected.copy(list = true))
        press("Εικονίδια στα θέματα", expected.copy(icons = false))
        press("Παράδειγμα αναζήτησης", expected.copy(examples = false))
        press("Πεδίο αναζήτησης", expected.copy(showSearch = false))
        assertTrue(device.wait(Until.gone(By.text("Παράδειγμα αναζήτησης")), 5000))
        press("Συζήτηση", expected.copy(showChat = false))
        device.pressBack()
        compose.waitForIdle()
        tapSetting("Οδηγοί και φάκελοι")
        press("Ανοιχτές λίστες εγγράφων και πηγών", expected.copy(details = true))
        press("Φορείς με αλφαβητική σειρά", expected.copy(alphabetical = true))
        press("Πρώτα οι πρόσφατες αλλαγές", expected.copy(newest = false))
        press("Ονόματα φακέλων στη λίστα", expected.copy(showLabels = false))
        press("Πρόοδος συλλογής εγγράφων", expected.copy(showProgress = false))
        tapSetting("Αρχικές ρυθμίσεις εμφάνισης")
        tap("Άκυρο")
        verify(expected)
        scenario.recreate()
        compose.waitForIdle()
        verify(expected)
        device.pressBack()
        compose.waitForIdle()
        device.pressBack()
        compose.waitForIdle()
        assertTrue(device.wait(Until.hasObject(By.text("Τι σας απασχολεί;")), 8000))
        assertFalse(device.hasObject(By.text("Συζήτηση")))
        assertFalse(device.hasObject(By.text("Χωρίς ονόματα ή τηλέφωνα")))
        enterSettings()
        tapSetting("Εμφάνιση")
        tapSetting("Αρχικές ρυθμίσεις εμφάνισης")
        tap("Επαναφορά")
        verify(DisplayOptions())
        device.pressBack()
        compose.waitForIdle()
        device.pressBack()
        compose.waitForIdle()
        assertTrue(device.wait(Until.hasObject(By.text("Συζήτηση")), 8000))
        assertTrue(device.hasObject(By.text("Χωρίς ονόματα ή τηλέφωνα")))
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
        tapSetting("Αρχικές ρυθμίσεις εμφάνισης")
        tap("Επαναφορά")
        verify(choices)
        device.pressBack()
        compose.waitForIdle()
        tapSetting("Αντίγραφα και διαγραφή")
        compose.onNodeWithText("Διαγραφή δεδομένων από τη συσκευή").performScrollTo().assertIsDisplayed()
        assertTrue(com.google.firebase.FirebaseApp.getApps(app).isEmpty())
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
        compose.onNodeWithText("Τι μένει στο κινητό σας").assertIsDisplayed()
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
        assertTrue(com.google.firebase.FirebaseApp.getApps(app).isEmpty())
    }

    @Test fun conversationRunsOnDeviceAndCanBeInterruptedAndCleared() = fixture { scenario ->
        assumeTrue(InstrumentationRegistry.getArguments().getString("syntheticDialogue") == "true")
        lateinit var chat: gr.myrights.app.ui.ConversationState
        scenario.onActivity { chat = ViewModelProvider(it)[Session::class.java].intake.chat }
        compose.onNodeWithText("Συζήτηση").performClick()
        compose.waitForIdle()
        fun send(text: String) {
            compose.onNodeWithText("Το μήνυμά σας").performTextInput(text)
            compose.onNodeWithContentDescription("Αποστολή").performClick()
        }
        fun awaitReply(count: Int) {
            compose.waitUntil(90_000) { chat.turns.size == count }
            compose.waitForIdle()
            val last = chat.turns.last()
            assertNotNull(last.generatedBy)
            compose.onNodeWithText(last.text).performScrollTo().assertIsDisplayed()
            assertTrue(chat.intake.facts().isEmpty())
        }
        send("Το δέμα είχε ένα ρολόι. Το ρολόι ήταν σπασμένο. Γράψτε ένα μήνυμα στο κατάστημα.")
        awaitReply(2)
        send("Ποιο αντικείμενο ήταν σπασμένο;")
        awaitReply(4)
        assertTrue(chat.turns.last().text.contains("ρολόι", ignoreCase = true))
        send("Δώσε μου μια αναλυτική περιγραφή.")
        compose.onNodeWithText("Διακοπή").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Διαγραφή συζήτησης").performClick()
        compose.waitForIdle()
        assertTrue(chat.turns.isEmpty())
        send("κινδυνεύω τώρα")
        compose.waitForIdle()
        assertTrue(chat.urgent)
        assertEquals(1, chat.turns.size)
        assertTrue(chat.turns.single().mine)
        compose.onNodeWithText("Διακοπή").assertDoesNotExist()
    }

    @Test fun hidingVoiceAndClearingOnExitActuallyChangeConversationBehaviour() = fixture { scenario ->
        instrumentation.runOnMainSync { app.changeDisplay(DisplayOptions(voice = false, clearChat = true)) }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Φωνητική εισαγωγή").assertDoesNotExist()
        compose.onNodeWithText("Συζήτηση").performClick()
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
        compose.onNodeWithText("Τι σας απασχολεί;").assertIsDisplayed()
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
        tapSetting("Επιλογή και σειρά θεμάτων")
        val move = By.desc("Πιο πάνω · Δέματα")
        assertTrue(device.wait(Until.hasObject(By.text("Αρχική σειρά και επιλογή")), 6000))
        requireNotNull(device.wait(Until.findObject(move), 8000)) { "Parcel move control" }.click()
        compose.waitForIdle()
        val moved = DisplayOptions().move("courier", -1)
        verify(moved)
        device.waitForIdle(2000)
        tap("Αγορές")
        val hidden = moved.copy(shortcuts = moved.shortcuts - "consumer")
        verify(hidden)
        device.pressBack()
        compose.waitForIdle()
        device.pressBack()
        compose.waitForIdle()
        assertTrue(device.wait(Until.hasObject(By.text("Ρυθμίσεις")), 8000))
        device.pressBack()
        compose.waitForIdle()
        assertTrue(device.wait(Until.hasObject(By.text("Δέματα")), 8000))
        assertFalse(device.hasObject(By.text("Αγορές")))
        scenario.recreate()
        compose.waitForIdle()
        verify(hidden)
        tap("Όλα τα θέματα")
        scenario.onActivity { assertTrue(ViewModelProvider(it)[Session::class.java].intake.expanded) }
        assertTrue(hidden.topics(emptyList(), true).any { it.key == "consumer" })
    }

    @Test fun privacyIsAvailableOfflineWithoutOpeningPlayOrSendingAReport() = fixture { scenario ->
        enterSettings()
        tapSetting("Απόρρητο και διαγνωστικά")
        tapSetting("Πολιτική απορρήτου")
        compose.onNodeWithText("Τι μένει στο κινητό σας").assertIsDisplayed()
        scenario.recreate()
        compose.waitForIdle()
        compose.onNodeWithText("Τι μένει στο κινητό σας").assertIsDisplayed()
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
        }
        enterSettings()
        tapSetting("Σχετικά με την εφαρμογή")
        tapSetting("Άδειες λογισμικού")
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
        tapSetting("Αναφορές προβλημάτων")
        tap("Αναφορά προβλήματος")
        assertTrue(device.wait(Until.hasObject(By.text("Πού είναι το πρόβλημα;")), 8000))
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
        tapSetting("Έλεγχος αναφοράς")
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

    @Test fun guideRetainsAnswersAcrossEveryTabAndEmergencyOverlay() = fixture { scenario ->
        tap("Δέματα")
        val yes = compose.onNodeWithText("Ναι")
        yes.assertIsDisplayed().performTouchInput { click() }
        compose.waitForIdle()
        yes.assertIsSelected()
        scenario.onActivity {
            assertEquals("true", ViewModelProvider(it)[Session::class.java].intake.answers["prior_company_contact"])
        }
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
        for ((target, title) in listOf("Φάκελοι" to "Οι φάκελοί μου", "Φορείς" to "Φορείς και υπηρεσίες",
            "Ρυθμίσεις" to "Δικαιώματα Pro", "Αρχική" to "Αλλαγή απαντήσεων")) {
            tap(target)
            assertTrue(target, device.wait(Until.hasObject(By.text(title)), 8000))
        }
        scenario.onActivity {
            val input = ViewModelProvider(it)[Session::class.java].intake
            assertEquals(Stage.Results, input.stage)
            assertEquals("true", input.answers["prior_company_contact"])
        }
        device.pressBack()
        compose.waitForIdle()
        assertTrue(device.wait(Until.hasObject(By.text("Ναι")), 8000))
        compose.onNodeWithText("Ναι").assertIsSelected()
        device.pressBack()
        compose.waitForIdle()
        assertTrue(device.wait(Until.hasObject(By.text("Τι σας απασχολεί;")), 8000))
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
                labels[i].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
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
    }

    @Test fun searchingForOneDivisionKeepsBothRevenueLinksInsideOneCard() = fixture {
        compose.onNodeWithText("Φορείς").performClick()
        compose.onNodeWithText("Φορείς · 31").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Όνομα φορέα ή ιστοσελίδα").performTextInput("ΔΕΔ")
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

    @Test fun findAGuideByLawWithoutStartingACase() = fixture {
        compose.onNodeWithText("Φορείς").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("source-library").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("library-TimeLimits").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText("Θέμα, νόμος ή πηγή").performTextInput("5104")
        compose.waitForIdle()
        val title = "Ενδικοφανής προσφυγή για φορολογική πράξη"
        compose.onNodeWithText(title).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Για κάθε λόγο προσφυγής", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Ν. 5104/2024 · Ενδικοφανής προσφυγή").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(title).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("library-Guides").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText(title).performScrollTo().assertIsDisplayed()
        assertTrue(app.vaultStore.loadCases().isEmpty())
    }

    @Test fun fastTabChangesEndOnOnePageAndBackReturnsHome() = fixture { scenario ->
        val positions = listOf("Αρχική", "Φάκελοι", "Φορείς", "Ρυθμίσεις").map {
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
        assertTrue(device.wait(Until.hasObject(By.text("Τι σας απασχολεί;")), 8000))
    }
}
