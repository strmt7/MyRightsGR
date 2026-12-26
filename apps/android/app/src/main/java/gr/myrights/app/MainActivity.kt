package gr.myrights.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import gr.myrights.app.ui.MyRightsAppRoot
import gr.myrights.app.ui.theme.MyRightsTheme

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Default to Greek (el) on first launch if no app locale explicitly selected
        if (AppCompatDelegate.getApplicationLocales().isEmpty) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("el"))
        }

        val app = application as MyRightsApplication
        applyFlagSecure(app.vaultStore.isFlagSecureEnabled())

        setContent {
            MyRightsTheme {
                MyRightsAppRoot(
                    app = app,
                    activity = this,
                    onFlagSecureChanged = { enabled ->
                        app.vaultStore.setFlagSecureEnabled(enabled)
                        applyFlagSecure(enabled)
                    },
                    onLanguageChanged = { langTag ->
                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(langTag))
                    }
                )
            }
        }
    }

    private fun applyFlagSecure(enabled: Boolean) {
        if (enabled) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
