package gr.myrights.app

import android.content.Context
import android.os.Build
import gr.myrights.app.ui.attachDelivery
import android.os.Bundle
import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import gr.myrights.app.ui.*
import gr.myrights.app.ui.theme.MyRightsTheme
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private var foreground = false
    private var erasing = false
    private val dialogWindows = mutableSetOf<Window>()
    internal var captureBlocked by mutableStateOf(true)
        private set

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        attachDelivery(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        applyFlagSecure(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(false)

        if (AppCompatDelegate.getApplicationLocales().isEmpty) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("el"))
        }

        val app = application as MyRightsApplication
        val settings = app.settings
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                launch {
                    snapshotFlow { settings.protectScreen }.collect { applyFlagSecure(it) }
                }
                // Recheck purchases on return to this activity or after the first
                // durable acknowledgement. Never start a check from Play's proxy.
                snapshotFlow { settings.current?.onboarding == true }.collect {
                    if (it) app.billingManager.queryProductAndPurchases()
                }
            }
        }

        Translations.load(this, AppCompatDelegate.getApplicationLocales().get(0)?.language ?: "el")
        setContent {
            val language = AppCompatDelegate.getApplicationLocales().get(0)?.language ?: "el"
            CompositionLocalProvider(
                LocalOptions provides (settings.current?.display ?: DisplayOptions()),
                LocalChange provides settings::changeDisplay,
                LocalLanguage provides language
            ) {
                MyRightsTheme {
                    SettingsGate(app) { saved ->
                        MyRightsAppRoot(
                            app = app,
                            activity = this,
                            flagSecure = saved.protectScreen,
                            onFlagSecureChanged = { enabled ->
                                if (enabled) applyFlagSecure(true)
                                if (enabled || foreground) settings.protect(enabled)
                            },
                            onLanguageChanged = { langTag ->
                                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(langTag))
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        foreground = true
        applyFlagSecure((application as MyRightsApplication).settings.protectScreen)
    }

    override fun onUserLeaveHint() {
        // For a user-initiated departure Android can warn us before onPause.
        // Set the flag immediately. Interruptions still go through onPause.
        applyFlagSecure(true)
        super.onUserLeaveHint()
    }

    override fun onPause() {
        foreground = false
        applyFlagSecure(true)
        super.onPause()
    }

    internal fun protectWhileErasing() {
        erasing = true
        applyFlagSecure(true)
    }

    internal fun followScreenProtection(child: Window): () -> Unit {
        dialogWindows.add(child)
        child.protectCapture(captureBlocked)
        return { dialogWindows.remove(child) }
    }

    private fun Window.protectCapture(enabled: Boolean) {
        val flag = WindowManager.LayoutParams.FLAG_SECURE
        if ((attributes.flags and flag != 0) != enabled) {
            if (enabled) addFlags(flag) else clearFlags(flag)
        }
    }

    private fun applyFlagSecure(enabled: Boolean) {
        val block = enabled || !foreground || erasing
        captureBlocked = block
        window.protectCapture(block)
        dialogWindows.forEach { it.protectCapture(block) }
    }
}
