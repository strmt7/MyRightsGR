package gr.myrights.app

import android.app.Application
import gr.myrights.app.diagnostics.CrashConsent
import androidx.compose.runtime.mutableStateOf
import gr.myrights.app.ui.DisplayOptions
import gr.myrights.app.ui.ReportDiagnostics
import gr.myrights.app.ui.ReportOptions
import gr.myrights.app.billing.PlayBillingManager
import gr.myrights.app.data.CatalogRepository
import gr.myrights.app.security.VaultStore

class MyRightsApplication : Application() {
    lateinit var catalogRepository: CatalogRepository
        private set
    lateinit var vaultStore: VaultStore
        private set
    lateinit var billingManager: PlayBillingManager
        private set

    internal lateinit var crashConsent: CrashConsent
        private set
    internal val diagnostics = ReportDiagnostics()
    internal val display = mutableStateOf(DisplayOptions())
    internal fun changeDisplay(value: DisplayOptions) {
        display.value = value.clean()
        vaultStore.updateDisplayOptions(DisplayOptions.encode(display.value))
    }

    override fun onCreate() {
        super.onCreate()
        catalogRepository = CatalogRepository(this)
        vaultStore = VaultStore(this)
        crashConsent = CrashConsent.create(this, vaultStore)
        crashConsent.start()
        diagnostics.configure(ReportOptions.read(vaultStore.reportOptions()))
        display.value = DisplayOptions.read(vaultStore.displayOptions())
        billingManager = PlayBillingManager(this, vaultStore)
    }

    override fun onTerminate() {
        billingManager.endConnection()
        super.onTerminate()
    }
}
