package gr.myrights.app.billing

import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.Purchase.PurchaseState

// Keep receipts in memory only. Avoid data-class toString() exposing a purchase token.
internal class Receipt(
    val packageName: String,
    val products: List<String>,
    val state: Int,
    val token: String,
    val acknowledged: Boolean
)

internal sealed interface Ownership {
    class Owned(val toAcknowledge: Set<String>) : Ownership
    data object Pending : Ownership
    data object Absent : Ownership
    data object Unknown : Ownership
}

/** An unavailable or malformed inventory cannot authorize a checkout or change cached access. */
internal fun BillingState.reconcile(
    ownership: Ownership,
    manualRestore: Boolean,
    connected: Boolean
): BillingState {
    val message = when (ownership) {
        is Ownership.Owned -> null
        Ownership.Pending -> StoreMessage.PENDING
        Ownership.Absent -> if (manualRestore) StoreMessage.NOT_FOUND
            else statusMessage?.takeIf { it == StoreMessage.FAILED }
        Ownership.Unknown -> when {
            manualRestore -> StoreMessage.RESTORE_OFFLINE
            statusMessage == StoreMessage.PENDING || statusMessage == StoreMessage.FAILED -> statusMessage
            else -> StoreMessage.UNAVAILABLE
        }
    }
    return BillingState(
        isProUnlocked = if (ownership == Ownership.Unknown) isProUnlocked else ownership is Ownership.Owned,
        isConnected = connected,
        statusMessage = message,
        checkingOffer = ownership == Ownership.Absent
    )
}

internal fun checkoutErrorMessage(response: Int): StoreMessage? = when (response) {
    BillingResponseCode.ITEM_ALREADY_OWNED, BillingResponseCode.USER_CANCELED -> null
    else -> StoreMessage.FAILED
}

internal fun BillingState.startOfferCheck(connected: Boolean, forCheckout: Boolean = false) = copy(
    isConnected = connected,
    formattedPrice = null,
    checkingOffer = true,
    statusMessage = if (forCheckout || statusMessage == StoreMessage.UNAVAILABLE) null else statusMessage,
)

internal fun BillingState.finishOfferCheck(connected: Boolean, price: String?) = copy(
    isConnected = connected,
    checkingOffer = false,
    formattedPrice = price?.takeIf { connected && it.isNotBlank() },
)

internal data class PaywallPresentation(
    val price: String?,
    val message: StoreMessage?,
    val checking: Boolean = false,
)

/** A missing price is a fallback, never a second explanation for the same payment. */
internal fun BillingState.paywall(): PaywallPresentation {
    if (checkingOffer && !isProUnlocked) {
        return PaywallPresentation(null, statusMessage, checking = statusMessage == null)
    }
    val price = when (statusMessage) {
        StoreMessage.PENDING, StoreMessage.RESTORE_OFFLINE, StoreMessage.UNAVAILABLE -> null
        StoreMessage.FAILED, StoreMessage.NOT_FOUND, null ->
            formattedPrice?.takeIf { !isProUnlocked && isConnected && it.isNotBlank() }
    }
    val message = when (statusMessage) {
        StoreMessage.UNAVAILABLE, null -> StoreMessage.UNAVAILABLE.takeIf { !isProUnlocked && price == null }
        else -> statusMessage
    }
    return PaywallPresentation(price, message)
}

/** Match the actual terms even if two currencies share a symbol. Never cache ProductDetails. */
internal data class OfferQuote(
    val formattedPrice: String,
    val currency: String,
    val amountMicros: Long,
    val purchaseOptionId: String?,
    val offerId: String?
)

/** One paywall instance. Closing the page cancels only a launch that has not reached Play yet. */
internal class CheckoutConsent {
    private var closed = false
    private var quote: OfferQuote? = null

    fun confirm(value: OfferQuote): Boolean {
        if (closed) return false
        quote = value
        return true
    }

    fun take(fresh: OfferQuote): Boolean {
        val accepted = quote
        quote = null
        return !closed && accepted == fresh
    }

    fun close() {
        closed = true
        quote = null
    }
}

internal fun isOwnProProduct(packageName: String, owner: String?, id: String, type: String): Boolean =
    packageName.isNotBlank() && packageName == owner && id == PlayBillingManager.PRO_SKU_ID &&
        type == com.android.billingclient.api.BillingClient.ProductType.INAPP

/** A listener reports changes. Only an authoritative inventory can establish absence. */
internal fun resolveOwnership(
    packageName: String,
    receipts: List<Receipt>,
    fullInventory: Boolean
): Ownership {
    val matching = receipts.filter { PlayBillingManager.PRO_SKU_ID in it.products }
    if (matching.isEmpty()) return if (fullInventory) Ownership.Absent else Ownership.Unknown
    val valid = matching.filter { it.packageName == packageName && it.token.isNotBlank() }
    val owned = valid.filter { it.state == PurchaseState.PURCHASED }
    if (owned.isNotEmpty()) {
        val acknowledged = owned.filter { it.acknowledged }.mapTo(mutableSetOf()) { it.token }
        return Ownership.Owned(owned.mapTo(mutableSetOf()) { it.token } - acknowledged)
    }
    if (valid.size != matching.size || valid.any { it.state != PurchaseState.PENDING }) {
        return Ownership.Unknown
    }
    return Ownership.Pending
}

/** Null means defer to the next independent Play inventory refresh. */
internal fun acknowledgementRetryMillis(response: Int, attempt: Int): Long? {
    if (attempt !in 0..2) return null
    return when (response) {
        BillingResponseCode.NETWORK_ERROR, BillingResponseCode.SERVICE_DISCONNECTED,
        BillingResponseCode.SERVICE_UNAVAILABLE, BillingResponseCode.ERROR -> 2_000L shl attempt
        else -> null
    }
}
