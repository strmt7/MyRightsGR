package gr.myrights.app

import android.app.Application
import android.content.Context
import gr.myrights.app.ui.installDelivery
import gr.myrights.app.ui.restoreDelivery
import gr.myrights.app.billing.PlayBillingManager
import gr.myrights.app.data.CatalogRepository
import gr.myrights.app.diagnostics.CrashConsent
import gr.myrights.app.security.VaultStore
import gr.myrights.app.ui.ReportDiagnostics

class MyRightsApplication : Application() {
    lateinit var catalogRepository: CatalogRepository
        private set
    lateinit var vaultStore: VaultStore
        private set
    lateinit var billingManager: PlayBillingManager
        private set
    internal lateinit var crashConsent: CrashConsent
        private set
    internal lateinit var settings: SettingsStore
        private set
    internal val diagnostics = ReportDiagnostics()

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        installDelivery(this)
    }

    override fun onCreate() {
        super.onCreate()
        restoreDelivery(this)
        settings = SettingsStore(settingsDataStore(this), diagnostics)
        settings.load()
        catalogRepository = CatalogRepository(this)
        vaultStore = VaultStore(this)
        crashConsent = CrashConsent.create(this, vaultStore)
        crashConsent.start()
        billingManager = PlayBillingManager(this, vaultStore) { settings.current?.onboarding == true }
    }

    override fun onTerminate() {
        billingManager.endConnection()
        super.onTerminate()
    }
}
