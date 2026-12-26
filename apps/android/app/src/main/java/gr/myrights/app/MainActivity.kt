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
import gr.myrights.app.ui.MyRightsAppRoot
import gr.myrights.app.ui.theme.MyRightsTheme

class MainActivity : AppCompatActivity() {

    // Capture permission belongs only to the current foreground activity.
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

        setContent {
            MyRightsTheme {
                MyRightsAppRoot(
                    app = app,
                    activity = this,
                    flagSecure = protectionEnabled,
                    onFlagSecureChanged = { enabled ->
                        if (enabled || lifecycle.currentState == Lifecycle.State.RESUMED) {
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
