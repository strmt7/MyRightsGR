package gr.myrights.app

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import gr.myrights.app.ui.DisplayOptions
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

    internal val display = mutableStateOf(DisplayOptions())
    internal fun changeDisplay(value: DisplayOptions) {
        display.value = value.clean()
        vaultStore.updateDisplayOptions(DisplayOptions.encode(display.value))
    }

    override fun onCreate() {
        super.onCreate()
        catalogRepository = CatalogRepository(this)
        vaultStore = VaultStore(this)
        display.value = DisplayOptions.read(vaultStore.displayOptions())
        billingManager = PlayBillingManager(this, vaultStore)
        billingManager.connect()
    }

    override fun onTerminate() {
        billingManager.endConnection()
        super.onTerminate()
    }
}
