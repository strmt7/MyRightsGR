package gr.myrights.app

import android.app.Application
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

    override fun onCreate() {
        super.onCreate()
        catalogRepository = CatalogRepository(this)
        vaultStore = VaultStore(this)
        billingManager = PlayBillingManager(this, vaultStore)
        billingManager.connect()
    }

    override fun onTerminate() {
        billingManager.endConnection()
        super.onTerminate()
    }
}
