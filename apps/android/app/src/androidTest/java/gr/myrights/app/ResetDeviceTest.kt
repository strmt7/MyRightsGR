package gr.myrights.app

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import gr.myrights.app.ui.AssistantFiles
import gr.myrights.app.ui.DisplayOptions
import gr.myrights.domain.CaseRecord
import java.io.File
import java.security.KeyStore
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

// The host driver performs the actual taps after instrumentation exits.
// Android's reset terminates the app, including its instrumentation process.
@RunWith(AndroidJUnit4::class)
class ResetDeviceTest {
    @Test fun checkAcrossProcessDeath() {
        val args = InstrumentationRegistry.getArguments()
        val stage = args.getString("resetStage")
        assumeTrue(stage in setOf("prepare", "check", "after") && args.getString("disposableVault") == "true")
        val run = checkNotNull(args.getString("resetRun"))
        check(Regex("[a-f0-9]{32}").matches(run))
        val inst = InstrumentationRegistry.getInstrumentation()
        val app = inst.targetContext.applicationContext as MyRightsApplication
        check(BuildConfig.DEBUG && app.packageName == "gr.myrights.app.debug")
        val vault = app.vaultStore
        val files = AssistantFiles(app.noBackupFilesDir, app.cacheDir)
        val evidence = File(app.filesDir, "evidence_vault")
        val original = File(app.cacheDir, "test-$run.pdf")
        val cache = File(files.cache, "prepared")
        val options = DisplayOptions(voice = false, clearChat = true)
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        fun notifications() = Build.VERSION.SDK_INT >= 33 &&
            app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        when (stage) {
            "prepare" -> {
                check(vault.loadCases().isEmpty() && !files.hasFiles() && evidence.listFiles()?.isEmpty() == true)
                check(original.createNewFile())
                original.writeText(run)
                val attachment = vault.importEvidence(Uri.fromFile(original), "synthetic.pdf", "application/pdf").getOrThrow()
                vault.addCase(emptyList(), CaseRecord(run, "", "", "p", "a", "1",
                    createdAtIso = "", updatedAtIso = "", evidence = listOf(attachment)))
                app.committed()
                inst.runOnMainSync {
                    app.settings.acknowledge()
                    app.settings.protect(false)
                    app.settings.changeDisplay { it.copy(voice = false) }
                    app.settings.changeDisplay { it.copy(clearChat = true) }
                }
                val saved = app.committed()
                assertTrue(saved.onboarding)
                assertFalse(saved.protectScreen)
                assertEquals(options, saved.display)
                files.partial.writeText(run)
                files.model.writeText(run)
                check(files.cache.mkdir())
                cache.writeText(run)
            }
            "check" -> {
                val record = vault.loadCases().single()
                assertEquals(run, record.id)
                assertArrayEquals(run.toByteArray(), vault.readEvidenceBytes(record.evidence.single()))
                assertTrue(store.containsAlias("myrights_master_key"))
                assertTrue(app.committed().onboarding)
                assertFalse(app.committed().protectScreen)
                assertEquals(options, app.committed().display)
                for (file in listOf(original, files.model, files.partial, cache)) assertEquals(run, file.readText())
                if (Build.VERSION.SDK_INT >= 33) assertTrue(notifications())
            }
            "after" -> {
                assertTrue(vault.loadCases().isEmpty())
                assertFalse(File(app.filesDir, "cases_vault.enc").exists())
                assertTrue(evidence.listFiles()?.isEmpty() == true)
                assertFalse(store.containsAlias("myrights_master_key"))
                assertFalse(app.committed().onboarding)
                assertTrue(app.committed().protectScreen)
                assertEquals(DisplayOptions(), app.committed().display)
                assertFalse(original.exists() || files.hasFiles())
                if (Build.VERSION.SDK_INT >= 33) assertFalse(notifications())
            }
        }
        if (stage != "prepare") {
            ActivityScenario.launch(MainActivity::class.java).use { activity ->
                activity.onActivity {
                    val protected = it.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
                    assertEquals(stage == "after", protected)
                }
            }
        }
    }
}
