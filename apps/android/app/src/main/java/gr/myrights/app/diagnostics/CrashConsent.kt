package gr.myrights.app.diagnostics

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.crashlytics.FirebaseCrashlytics
import gr.myrights.app.BuildConfig
import gr.myrights.app.security.VaultStore

internal interface CrashQueue {
    fun pending(ready: (Boolean?) -> Unit)
    fun send()
    fun discard()
}

internal enum class Sharing { Unavailable, Undecided, Declined, Allowed }

/**
 * All lifecycle and decision callbacks run on the main thread. The SDK's
 * automatic collection switch stays off, even for an opted-in installation.
 * Only a later launch within an uninterrupted grant can submit a report.
 */
internal class CrashConsent(
    private val scope: String?,
    saved: String?,
    private val persist: (String?) -> Boolean,
    private val initialize: () -> CrashQueue
) {
    private val first = "$scope:first"
    private val active = "$scope:active"
    private val declined = "$scope:declined"
    private var continuous = saved == active
    private var generation = 0
    private var queue: CrashQueue? = null
    private var attempted = false
    var choice by mutableStateOf(when {
        scope == null -> Sharing.Unavailable
        saved == first || continuous -> Sharing.Allowed
        saved == declined -> Sharing.Declined
        else -> Sharing.Undecided
    })
        private set
    var failed by mutableStateOf(false)
        private set

    fun start() {
        if (attempted || choice != Sharing.Allowed) return
        attempted = true
        val ticket = generation
        try {
            val client = initialize()
            queue = client
            var handled = false
            client.pending { hasReport ->
                if (handled || generation != ticket || choice != Sharing.Allowed) return@pending
                handled = true
                try {
                    if (hasReport == null) { failed = true; return@pending }
                    if (continuous && hasReport) client.send()
                    if (!continuous) {
                        // An old grant's queue must never cross a consent boundary.
                        // Deletion is asynchronous. Await a clean launch before arming.
                        if (hasReport) client.discard()
                        else if (!persist(active)) failed = true
                    }
                } catch (_: RuntimeException) { failed = true }
            }
        } catch (_: RuntimeException) { failed = true }
    }

    fun decide(allow: Boolean) {
        if (scope == null || (allow && choice == Sharing.Allowed)) return
        generation++
        continuous = false
        failed = false
        if (!allow) {
            choice = Sharing.Declined
            failed = !persist(declined)
            discard()
        } else if (persist(first)) {
            choice = Sharing.Allowed
            start()
        } else failed = true
    }

    // Vault erasure also clears the durable consent. Ignore in-flight callbacks.
    fun erased() {
        generation++
        continuous = false
        failed = false
        choice = if (scope == null) Sharing.Unavailable else Sharing.Undecided
        discard()
    }

    private fun discard() {
        try { queue?.discard() } catch (_: RuntimeException) { failed = true }
    }

    companion object {
        fun create(context: Context, vault: VaultStore): CrashConsent {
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
    }
}
