package gr.myrights.app.diagnostics

import android.content.Context
import gr.myrights.app.security.VaultStore

// No SDK, configuration lookup or consent read in an offline binary.
@Suppress("UNUSED_PARAMETER")
internal fun platformCrashConsent(context: Context, vault: VaultStore): CrashConsent =
    CrashConsent(null, null, { false }) { error("Crash reporting is not packaged") }
