package gr.myrights.app.billing

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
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
import java.lang.ref.WeakReference

enum class StoreMessage { UNAVAILABLE, RESTORE_OFFLINE, NOT_FOUND, PENDING, FAILED }

data class BillingState(
    val isProUnlocked: Boolean = false,
    val formattedPrice: String? = null,
    val isConnected: Boolean = false,
    val statusMessage: StoreMessage? = null,
    val checkingOffer: Boolean = false
)

/** One application-scoped client. All calls and Play callbacks run on the main thread. */
class PlayBillingManager(
    context: Context,
    private val vaultStore: VaultStore
) : PurchasesUpdatedListener {

    companion object {
        const val PRO_SKU_ID = "myrights_pro_lifetime"
        const val FREE_MAX_ACTIVE_CASES = 2
    }

    private val app = context.applicationContext as Application
    private val lifecycle = BillingLifecycle(::queryProductAndPurchases)
    private val handler = Handler(Looper.getMainLooper())
    private val acknowledgements = mutableMapOf<String, Any>()
    private val _state = MutableStateFlow(BillingState(isProUnlocked = vaultStore.isProCached()))
    val state: StateFlow<BillingState> = _state.asStateFlow()

    private val billingClient = BillingClient.newBuilder(app)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()
        )
        .enableAutoServiceReconnection()
        .build()

    private var closed = false
    private var connecting = false
    private var setupComplete = false
    private var restoreRequested = false
    private var displayedOffer: OfferQuote? = null
    // A later restore, purchase or checkout must supersede older inventory and price callbacks.
    private var revision = 0L

    init {
        app.registerActivityLifecycleCallbacks(lifecycle)
    }

    fun connect() = queryProductAndPurchases()

    fun queryProductAndPurchases() {
        if (vaultStore.isOnboardingAccepted()) refresh()
    }

    fun restorePurchases() = refresh(manual = true)

    private fun refresh(manual: Boolean = false, allowAckRecheck: Boolean = true) {
        if (closed) return
        restoreRequested = restoreRequested || manual
        _state.value = state.value.startOfferCheck(billingClient.isReady)
        if (connecting) return
        if (setupComplete) {
            // Even when disconnected, making an API call lets Play reconnect automatically.
            queryInventory(allowAckRecheck)
            return
        }
        connecting = true
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (closed) return
                connecting = false
                setupComplete = billingResult.responseCode == BillingResponseCode.OK
                if (setupComplete) queryInventory(allowAckRecheck) else applyOwnership(Ownership.Unknown)
            }

            override fun onBillingServiceDisconnected() {
                if (closed) return
                _state.value = state.value.finishOfferCheck(false, null)
            }
        })
    }

    private fun queryInventory(allowAckRecheck: Boolean) {
        val request = ++revision
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        billingClient.queryPurchasesAsync(params) { result, purchases ->
            if (request != revision || closed) return@queryPurchasesAsync
            if (result.responseCode != BillingResponseCode.OK) {
                applyOwnership(Ownership.Unknown)
                return@queryPurchasesAsync
            }
            applyOwnership(ownership(purchases, fullInventory = true), allowAckRecheck)
        }
    }

    private fun ownership(purchases: List<Purchase>, fullInventory: Boolean): Ownership =
        resolveOwnership(app.packageName, purchases.map {
            Receipt(it.packageName, it.productsList.map { item -> item.productId },
                it.purchaseState, it.purchaseToken, it.isAcknowledged)
        }, fullInventory)

    private fun applyOwnership(ownership: Ownership, allowAckRecheck: Boolean = true) {
        val request = ++revision
        val next = state.value.reconcile(ownership, restoreRequested, billingClient.isReady)
        restoreRequested = false
        _state.value = next
        if (ownership == Ownership.Unknown) return
        if (vaultStore.isProCached() != next.isProUnlocked) vaultStore.setProCached(next.isProUnlocked)

        val outstanding = (ownership as? Ownership.Owned)?.toAcknowledge.orEmpty()
        acknowledgements.keys.retainAll(outstanding)
        outstanding.forEach { token ->
            if (token !in acknowledgements) {
                val job = Any()
                acknowledgements[token] = job
                acknowledge(token, job, allowAckRecheck)
            }
        }
        if (ownership == Ownership.Absent) queryOffer(request)
    }

    // Only keep the displayed terms. Fetch a fresh, unambiguous lifetime offer on each tap.
    private fun queryOffer(
        request: Long, host: WeakReference<Activity>? = null, consent: CheckoutConsent? = null
    ) {
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(PRO_SKU_ID)
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        val params = QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build()
        billingClient.queryProductDetailsAsync(params) { result, details ->
            if (request != revision || closed) return@queryProductDetailsAsync
            val pro = details.productDetailsList.singleOrNull {
                isOwnProProduct(app.packageName, it.packageName, it.productId, it.productType)
            }
            val offer = pro?.oneTimePurchaseOfferDetailsList?.singleOrNull()
            if (result.responseCode != BillingResponseCode.OK || !billingClient.isReady ||
                pro == null || offer == null || offer.formattedPrice.isBlank() || offer.priceCurrencyCode.isBlank() ||
                offer.rentalDetails != null || offer.preorderDetails != null
            ) {
                _state.value = state.value.finishOfferCheck(billingClient.isReady, null)
                return@queryProductDetailsAsync
            }
            val quote = OfferQuote(offer.formattedPrice, offer.priceCurrencyCode, offer.priceAmountMicros,
                offer.purchaseOptionId, offer.offerId)
            val activity = host?.get()
            if (consent?.take(quote) == true && activity is LifecycleOwner &&
                activity.lifecycle.currentState == Lifecycle.State.RESUMED &&
                !activity.isFinishing && !activity.isDestroyed
            ) {
                launch(activity, pro, offer)
            } else {
                // A price change requires a new user action.
                displayedOffer = quote
                _state.value = state.value.finishOfferCheck(true, offer.formattedPrice)
            }
        }
    }

    internal fun launchPurchaseFlow(activity: Activity, consent: CheckoutConsent) {
        val price = state.value.paywall().price ?: return
        val quote = displayedOffer ?: return
        if (closed || state.value.isProUnlocked || quote.formattedPrice != price || !consent.confirm(quote)) return
        _state.value = state.value.startOfferCheck(connected = true, forCheckout = true)
        queryOffer(++revision, WeakReference(activity), consent)
    }

    private fun launch(activity: Activity, product: ProductDetails, offer: ProductDetails.OneTimePurchaseOfferDetails) {
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(product)
            .apply { offer.offerToken?.takeIf { it.isNotBlank() }?.let { setOfferToken(it) } }
            .build()
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .build()
        val result = billingClient.launchBillingFlow(activity, params)
        if (result.responseCode != BillingResponseCode.OK) handleCheckoutError(result.responseCode)
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        if (closed) return
        if (billingResult.responseCode != BillingResponseCode.OK) {
            handleCheckoutError(billingResult.responseCode)
            return
        }
        val update = ownership(purchases.orEmpty(), fullInventory = false)
        if (update == Ownership.Unknown || (update == Ownership.Pending && state.value.isProUnlocked)) {
            refresh()
        } else {
            applyOwnership(update)
        }
    }

    private fun handleCheckoutError(response: Int) {
        _state.value = state.value.copy(statusMessage = checkoutErrorMessage(response))
        // Reconcile already-owned and ambiguous results. Never relaunch checkout automatically.
        refresh()
    }

    private fun acknowledge(token: String, job: Any, allowRecheck: Boolean, attempt: Int = 0) {
        if (acknowledgements[token] !== job) return
        val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(token).build()
        billingClient.acknowledgePurchase(params) { result ->
            if (acknowledgements[token] !== job) return@acknowledgePurchase
            val delay = acknowledgementRetryMillis(result.responseCode, attempt)
            if (delay != null) {
                handler.postDelayed({ acknowledge(token, job, allowRecheck, attempt + 1) }, delay)
                return@acknowledgePurchase
            }
            acknowledgements.remove(token)
            if (allowRecheck && result.responseCode == BillingResponseCode.ITEM_NOT_OWNED) {
                refresh(allowAckRecheck = false)
            }
        }
    }

    fun endConnection() {
        if (closed) return
        closed = true
        app.unregisterActivityLifecycleCallbacks(lifecycle)
        handler.removeCallbacksAndMessages(null)
        acknowledgements.clear()
        _state.value = state.value.finishOfferCheck(false, null)
        billingClient.endConnection()
    }
}
