package gr.myrights.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.play.core.assetpacks.AssetPackManagerFactory
import gr.myrights.app.ui.DisplayOptions
import gr.myrights.app.ui.LocalModels
import gr.myrights.app.ui.ModelPack
import gr.myrights.app.ui.engineAvailable
import gr.myrights.app.ui.playItems
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Requires bundletool --local-testing on a dedicated, disposable debug installation. */
@RunWith(AndroidJUnit4::class)
class PlayDeliveryTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as MyRightsApplication
    private val args get() = InstrumentationRegistry.getArguments()

    private fun fixture(block: (ActivityScenario<MainActivity>) -> Unit) {
        assumeTrue(app.packageName.endsWith(".debug") && args.getString("disposableVault") == "true" &&
            args.getString("localPlay") == "true" && app.vaultStore.loadCases().isEmpty())
        check(app.getExternalFilesDir(null)?.resolve("local_testing")?.isDirectory == true)
        val before = app.committed()
        try {
            app.setFixture { it.copy(onboarding = true, display = DisplayOptions()) }
            greekScenario { scenario ->
                compose.waitUntil(15000) { compose.onAllNodesWithText("Ρυθμίσεις").fetchSemanticsNodes().isNotEmpty() }
                block(scenario)
            }
        } finally {
            app.setFixture { before }
        }
    }

    private fun tap(id: String) {
        compose.onNodeWithTag(id).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun present(id: String) = compose.onAllNodesWithTag(id).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(id: String, timeout: Long = 15000) {
        compose.waitUntil(timeout) { present(id) }
        compose.onNodeWithTag(id).performScrollTo().assertIsDisplayed()
    }

    private fun downloads() {
        compose.onNodeWithText("Ρυθμίσεις").performClick()
        compose.onNodeWithText("Λήψεις").performScrollTo().performClick()
        compose.waitForIdle()
    }

    @Test fun downloadFindAndRemoveLawIndexWithoutEnablingAssistant() = fixture { scenario ->
        val initial = engineAvailable
        check(app.playItems().any { it.id == "laws" })
        downloads()
        waitFor("download-laws")
        tap("download-laws")
        compose.onNodeWithText("Ακύρωση").performScrollTo().performClick()
        waitFor("download-laws")
        compose.onNodeWithTag("installed-laws").assertDoesNotExist()
        tap("download-laws")
        tap("confirm-download")
        waitFor("installed-laws", 60000)
        assertEquals(initial, engineAvailable)
        scenario.recreate()
        compose.waitForIdle()
        if (present("installed-laws")) compose.onNodeWithContentDescription("Πίσω").performClick()
        compose.onNode(hasTextExactly("Φορείς") or hasContentDescription("Φορείς")).performClick()
        tap("source-library")
        if (present("library-choose")) tap("library-choose")
        waitFor("library-Gazette")
        tap("library-Gazette")
        compose.onNodeWithTag("library-search").performScrollTo().performTextReplacement("2251/1994")
        compose.onNodeWithTag("library-list").performScrollToIndex(1)
        compose.onNodeWithTag("source-gazette-2251").performScrollTo().assertHasClickAction()
        compose.onNodeWithContentDescription("Πίσω").performClick()
        downloads()
        waitFor("installed-laws")
        tap("remove-laws")
        tap("confirm-download")
        waitFor("download-laws")
        assertEquals(initial, engineAvailable)
    }

    @Test fun featureLoadsOnlyAfterConfirmation() = fixture { scenario ->
        check(!engineAvailable && LocalModels.supported(app).isNotEmpty())
        downloads()
        waitFor("download-conversation")
        tap("download-conversation")
        compose.onNodeWithText("Ακύρωση").performScrollTo().performClick()
        waitFor("download-conversation")
        assertFalse(engineAvailable)
        tap("download-conversation")
        tap("confirm-download")
        waitFor("installed-conversation", 90000)
        assertTrue(engineAvailable)
        scenario.recreate()
        compose.waitForIdle()
        assertTrue(engineAvailable)
    }

    @Test fun anInterruptedModelCanBeCleanedUpWithoutReplacingTheActiveOne() = fixture {
        assumeTrue(args.getString("modelDelivery") == "true")
        val item = app.playItems().single { it.model == ModelPack.GemmaLarge }
        check(engineAvailable && item.model in LocalModels.supported(app))
        val prior = LocalModels.inventory(app)
        val assets = AssetPackManagerFactory.getInstance(app)
        check(item.names.none { assets.getPackLocation(it) != null })
        // Recreate a partial transfer using the real local-testing implementation.
        val first = item.names.first()
        val fetch = assets.fetch(listOf(first))
        compose.waitUntil(90_000) { fetch.isComplete && assets.getPackLocation(first) != null }
        assertTrue(fetch.isSuccessful)
        downloads()
        waitFor("remove-e4b")
        tap("remove-e4b")
        compose.onNodeWithText("Ακύρωση").performScrollTo().performClick()
        waitFor("remove-e4b")
        tap("remove-e4b")
        tap("confirm-download")
        compose.waitUntil(60_000) { !present("remove-e4b") && !present("delivery-progress") }
        assertTrue(item.names.none { assets.getPackLocation(it) != null })
        assertEquals(prior, LocalModels.inventory(app))
    }

    @Test fun manageAndRemoveTheDisposableTestModel() = fixture {
        assumeTrue(args.getString("removeTestModel") == "true")
        check(engineAvailable && LocalModels.installed(app) == ModelPack.GemmaLarge)
        downloads()
        waitFor("delivery-manage")
        tap("delivery-manage")
        compose.onNodeWithText("Διαχείριση μοντέλου").performScrollTo().performClick()
        val erase = "Διαγραφή μοντέλου"
        compose.onNodeWithText(erase).performScrollTo().performClick()
        compose.onNodeWithText("Κλείσιμο").performClick()
        compose.onNodeWithText(erase).assertDoesNotExist()
        assertEquals(ModelPack.GemmaLarge, LocalModels.installed(app))
        compose.onNodeWithText("Διαχείριση μοντέλου").performScrollTo().performClick()
        compose.onNodeWithText(erase).performScrollTo().performClick()
        compose.onNodeWithText(erase).performClick()
        compose.waitUntil(30_000) { !LocalModels.inventory(app).hasFiles }
        assertNull(LocalModels.installed(app))
        assertTrue(engineAvailable)
    }

    @Test fun installRealModelThroughPlay() = fixture {
        assumeTrue(args.getString("modelDelivery") == "true")
        val item = app.playItems().single { it.model == ModelPack.GemmaLarge }
        check(engineAvailable && item.model in LocalModels.supported(app) && !LocalModels.inventory(app).hasFiles)
        downloads()
        waitFor("download-e4b")
        tap("download-e4b")
        tap("confirm-download")
        waitFor("installed-e4b", 15 * 60 * 1000L)
        assertEquals(ModelPack.GemmaLarge, LocalModels.installed(app))
        compose.onNodeWithTag("remove-e4b").assertDoesNotExist()
        compose.onNodeWithTag("delivery-notice").assertDoesNotExist()
    }
}
