package gr.myrights.app

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import gr.myrights.app.ui.*
import androidx.compose.runtime.CompositionLocalProvider
import gr.myrights.app.ui.theme.MyRightsTheme

class MainActivity : AppCompatActivity() {

    // Always protect background windows, independently of the foreground preference.
    private var protectionEnabled by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        applyFlagSecure(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(false)

        // Default to Greek (el) on first launch if no app locale explicitly selected
        if (AppCompatDelegate.getApplicationLocales().isEmpty) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("el"))
        }

        val app = application as MyRightsApplication

        Translations.load(this, AppCompatDelegate.getApplicationLocales().get(0)?.language ?: "el")
        setContent {
            val options by app.display
            val language = AppCompatDelegate.getApplicationLocales().get(0)?.language ?: "el"
            CompositionLocalProvider(LocalOptions provides options, LocalChange provides app::changeDisplay,
                LocalLanguage provides language) {
                MyRightsTheme {
                    MyRightsAppRoot(
                        app = app,
                        activity = this,
                        flagSecure = protectionEnabled,
                        onFlagSecureChanged = { enabled ->
                            if (enabled || lifecycle.currentState == Lifecycle.State.RESUMED) {
                                app.vaultStore.setScreenshotProtection(enabled)
                                applyFlagSecure(enabled)
                            }
                        },
                        onLanguageChanged = { langTag ->
                            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(langTag))
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyFlagSecure((application as MyRightsApplication).vaultStore.screenshotProtection())
    }

    override fun onPause() {
        if (!protectionEnabled) applyFlagSecure(true)
        super.onPause()
    }

    private fun applyFlagSecure(enabled: Boolean) {
        protectionEnabled = enabled
        if (enabled) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
