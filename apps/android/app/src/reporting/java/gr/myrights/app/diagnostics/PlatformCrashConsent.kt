package gr.myrights.app.diagnostics

import android.content.Context
import gr.myrights.app.security.VaultStore
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.crashlytics.FirebaseCrashlytics
import gr.myrights.app.BuildConfig

internal fun platformCrashConsent(context: Context, vault: VaultStore): CrashConsent {
    val options = if (BuildConfig.CRASH_REPORTS_CONFIGURED)
        FirebaseOptions.fromResource(context) else null
    // Change the revision on any material change to recipients or purposes.
    val scope = options?.let { "v1:" + it.applicationId }
    return CrashConsent(scope, vault.crashChoice(), vault::saveCrashChoice) {
        FirebaseApp.initializeApp(context, checkNotNull(options))
        val sdk = FirebaseCrashlytics.getInstance()
        check(!sdk.isCrashlyticsCollectionEnabled)
        object : CrashQueue {
            override fun pending(ready: (Boolean?) -> Unit) {
                sdk.checkForUnsentReports().addOnCompleteListener { ready(if (it.isSuccessful) it.result else null) }
            }
            override fun send() = sdk.sendUnsentReports()
            override fun discard() = sdk.deleteUnsentReports()
        }
    }
}
