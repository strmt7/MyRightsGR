package gr.myrights.app.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import gr.myrights.app.security.VaultStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BillingState(
    val isProUnlocked: Boolean = false,
    val formattedPrice: String = "€6.99",
    val isConnected: Boolean = false,
    val statusMessage: String? = null
)

/**
 * On-device Google Play Billing Library 9.2.1 manager.
 * Zero developer entitlement server — complies strictly with zero-backend policy.
 * Non-consumable SKU: myrights_pro_lifetime
 */
class PlayBillingManager(
    private val context: Context,
    private val vaultStore: VaultStore
) : PurchasesUpdatedListener {

    companion object {
        const val PRO_SKU_ID = "myrights_pro_lifetime"
        const val FREE_MAX_ACTIVE_CASES = 2
    }

    private val _state = MutableStateFlow(BillingState(isProUnlocked = vaultStore.isProCached()))
    val state: StateFlow<BillingState> = _state.asStateFlow()

    private var productDetails: ProductDetails? = null

    private val billingClient: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()
        )
        .enableAutoServiceReconnection()
        .build()

    fun connect() {
        if (billingClient.isReady) {
            queryProductAndPurchases()
            return
        }
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    _state.value = _state.value.copy(isConnected = true)
                    queryProductAndPurchases()
                } else {
                    _state.value = _state.value.copy(
                        isConnected = false,
                        statusMessage = "Play Store unavailable (offline mode active)."
                    )
                }
            }

            override fun onBillingServiceDisconnected() {
                _state.value = _state.value.copy(isConnected = false)
            }
        })
    }

    fun queryProductAndPurchases() {
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRO_SKU_ID)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder().setProductList(productList).build()
        billingClient.queryProductDetailsAsync(params) { result, detailsList ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val details = detailsList.productDetailsList.firstOrNull()
                productDetails = details
                val price = details?.oneTimePurchaseOfferDetails?.formattedPrice
                if (price != null) {
                    _state.value = _state.value.copy(formattedPrice = price)
                }
            }
        }
        restorePurchases()
    }

    fun restorePurchases() {
        if (!billingClient.isReady) {
            _state.value = _state.value.copy(statusMessage = "Play Store connection required to restore.")
            return
        }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        billingClient.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val owned = purchases.filter { purchase ->
                    purchase.containsPro() && purchase.purchaseState == Purchase.PurchaseState.PURCHASED
                }
                if (owned.isNotEmpty()) {
                    owned.filterNot { it.isAcknowledged }.forEach { acknowledge(it) }
                    unlockPro()
                } else {
                    vaultStore.setProCached(false)
                    _state.value = _state.value.copy(isProUnlocked = false, statusMessage = "No active Pro purchase found.")
                }
            }
        }
    }

    private fun Purchase.containsPro() = productsList.any { it.productId == PRO_SKU_ID }

    fun launchPurchaseFlow(activity: Activity) {
        val details = productDetails
        if (!billingClient.isReady || details == null) {
            _state.value = _state.value.copy(
                statusMessage = "Google Play product not available yet (configure SKU '$PRO_SKU_ID' in Play Console)."
            )
            return
        }
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .build()
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .build()
        billingClient.launchBillingFlow(activity, flowParams)
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases.orEmpty().forEach { purchase ->
                    if (purchase.containsPro()) {
                        when (purchase.purchaseState) {
                            Purchase.PurchaseState.PURCHASED -> {
                                if (!purchase.isAcknowledged) acknowledge(purchase)
                                unlockPro()
                            }
                            Purchase.PurchaseState.PENDING -> {
                                _state.value = _state.value.copy(statusMessage = "Purchase pending confirmation.")
                            }
                            else -> Unit
                        }
                    }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _state.value = _state.value.copy(statusMessage = null)
            }
            else -> {
                _state.value = _state.value.copy(statusMessage = billingResult.debugMessage.ifBlank { "Purchase failed." })
            }
        }
    }

    private fun acknowledge(purchase: Purchase) {
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        billingClient.acknowledgePurchase(params) { /* Handled idempotently on next restore if offline */ }
    }

    private fun unlockPro() {
        vaultStore.setProCached(true)
        _state.value = _state.value.copy(isProUnlocked = true, statusMessage = null)
    }

    fun endConnection() {
        billingClient.endConnection()
    }
}
