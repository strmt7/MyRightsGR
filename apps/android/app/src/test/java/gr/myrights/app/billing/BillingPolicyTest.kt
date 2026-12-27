package gr.myrights.app.billing

import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.Purchase.PurchaseState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BillingPolicyTest {
    private val app = "example.app"
    private val pro = PlayBillingManager.PRO_SKU_ID

    private fun receipt(
        token: String = "test-a",
        state: Int = PurchaseState.PURCHASED,
        acknowledged: Boolean = false,
        products: List<String> = listOf(pro),
        packageName: String = app
    ) = Receipt(packageName, products, state, token, acknowledged)

    @Test
    fun onlyACompleteInventoryCanRemoveAnAbsentEntitlement() {
        val cached = BillingState(isProUnlocked = true)
        for (receipts in listOf(emptyList(), listOf(receipt(products = listOf("other"))))) {
            val update = resolveOwnership(app, receipts, fullInventory = false)
            assertEquals(Ownership.Unknown, update)
            assertTrue(cached.reconcile(update, manualRestore = false, connected = true).isProUnlocked)
            val snapshot = resolveOwnership(app, receipts, fullInventory = true)
            assertEquals(Ownership.Absent, snapshot)
            val refreshed = cached.reconcile(snapshot, manualRestore = false, connected = true)
            assertFalse(refreshed.isProUnlocked)
            assertNull(refreshed.statusMessage)
            assertEquals(StoreMessage.NOT_FOUND, cached.reconcile(snapshot, true, true).statusMessage)
        }
    }

    @Test
    fun pendingDoesNotUnlockAcknowledgeOrOfferAnotherCheckout() {
        val pending = receipt(state = PurchaseState.PENDING)
        for (snapshot in listOf(false, true)) {
            val result = resolveOwnership(app, listOf(pending), snapshot)
            assertEquals(Ownership.Pending, result)
            val state = BillingState(formattedPrice = "€1").reconcile(result, true, true)
            assertFalse(state.isProUnlocked)
            assertNull(state.formattedPrice)
            assertEquals(StoreMessage.PENDING, state.statusMessage)
        }
    }

    @Test
    fun recheckingThePriceDoesNotImplyAFailureOrAllowASecondTap() {
        val offer = BillingState(formattedPrice = "€1", isConnected = true)
        val waiting = PaywallPresentation(null, null, checking = true)
        val checkout = offer.startOfferCheck(connected = true, forCheckout = true)
        assertNull(checkout.formattedPrice)
        assertEquals(waiting, checkout.paywall())
        assertEquals(waiting, offer.reconcile(Ownership.Absent, false, true).paywall())
        assertEquals(PaywallPresentation(null, StoreMessage.UNAVAILABLE), checkout.finishOfferCheck(true, null).paywall())
        assertEquals(PaywallPresentation(null, StoreMessage.UNAVAILABLE), checkout.finishOfferCheck(false, "€1").paywall())
        assertEquals(PaywallPresentation("€2", null), checkout.finishOfferCheck(true, "€2").paywall())
        val pending = offer.reconcile(Ownership.Pending, false, true)
        assertEquals(PaywallPresentation(null, StoreMessage.PENDING), pending.startOfferCheck(true).paywall())
    }

    @Test
    fun paywallShowsOneSpecificExplanationInsteadOfTheMissingPriceFallback() {
        val pending = BillingState().reconcile(Ownership.Pending, manualRestore = false, connected = true)
        val waiting = PaywallPresentation(null, StoreMessage.PENDING)
        assertEquals(waiting, pending.paywall())
        assertEquals(waiting, pending.copy(formattedPrice = "€1").paywall())
        assertEquals(waiting, pending.reconcile(Ownership.Unknown, false, false).paywall())
        for (message in listOf(StoreMessage.FAILED, StoreMessage.NOT_FOUND, StoreMessage.RESTORE_OFFLINE)) {
            assertEquals(PaywallPresentation(null, message), BillingState(statusMessage = message).paywall())
        }
    }

    @Test
    fun paywallOffersOnlyUsablePricesAndKeepsRestoreFeedbackForCachedOwners() {
        val offer = BillingState(formattedPrice = "€1", isConnected = true)
        val unavailable = PaywallPresentation(null, StoreMessage.UNAVAILABLE)
        assertEquals(unavailable, offer.copy(isConnected = false).paywall())
        assertEquals(unavailable, offer.copy(formattedPrice = " ").paywall())
        assertEquals(unavailable, offer.copy(statusMessage = StoreMessage.UNAVAILABLE).paywall())
        for (message in listOf(null, StoreMessage.FAILED, StoreMessage.NOT_FOUND)) {
            assertEquals(PaywallPresentation("€1", message), offer.copy(statusMessage = message).paywall())
        }
        val cached = offer.copy(isProUnlocked = true)
        assertEquals(PaywallPresentation(null, null), cached.reconcile(Ownership.Unknown, false, false).paywall())
        assertEquals(PaywallPresentation(null, StoreMessage.RESTORE_OFFLINE),
            cached.reconcile(Ownership.Unknown, true, false).paywall())
    }

    @Test
    fun foregroundCanPromotePendingToOwnedAndClearThePendingMessage() {
        val result = resolveOwnership(app, listOf(receipt()), fullInventory = true)
        assertEquals(setOf("test-a"), (result as Ownership.Owned).toAcknowledge)
        val state = BillingState(statusMessage = StoreMessage.PENDING).reconcile(result, false, true)
        assertTrue(state.isProUnlocked)
        assertNull(state.statusMessage)
    }

    @Test
    fun purchasedWinsOverPendingAndOnlyOutstandingProTokensAreAcknowledgedOnce() {
        val receipts = listOf(
            receipt(), receipt(), receipt("test-b", products = listOf("other", pro)),
            receipt("test-c", acknowledged = true), receipt("test-c"),
            receipt("test-d", PurchaseState.PENDING), receipt("test-e", products = listOf("other"))
        )
        for (order in listOf(receipts, receipts.reversed())) {
            val result = resolveOwnership(app, order, fullInventory = true)
            assertEquals(setOf("test-a", "test-b"), (result as Ownership.Owned).toAcknowledge)
        }
    }

    @Test
    fun alreadyAcknowledgedPurchaseStillRestoresAccess() {
        val result = resolveOwnership(app, listOf(receipt(acknowledged = true)), fullInventory = true)
        assertTrue((result as Ownership.Owned).toAcknowledge.isEmpty())
        assertTrue(BillingState().reconcile(result, true, true).isProUnlocked)
    }

    @Test
    fun malformedOrForeignPurchaseCannotChangeCachedAccess() {
        val invalid = listOf(
            receipt(token = " "), receipt(packageName = "another.app"),
            receipt(state = PurchaseState.UNSPECIFIED_STATE)
        )
        for (purchase in invalid) {
            val result = resolveOwnership(app, listOf(purchase), fullInventory = true)
            assertEquals(Ownership.Unknown, result)
            assertFalse(BillingState().reconcile(result, true, true).isProUnlocked)
            assertTrue(BillingState(isProUnlocked = true).reconcile(result, true, true).isProUnlocked)
        }
    }

    @Test
    fun restoreFailureKeepsTheCacheButDiscardsStalePricing() {
        val prior = BillingState(isProUnlocked = true, formattedPrice = "€1", isConnected = true)
        val result = prior.reconcile(Ownership.Unknown, manualRestore = true, connected = false)
        assertTrue(result.isProUnlocked)
        assertFalse(result.isConnected)
        assertNull(result.formattedPrice)
        assertEquals(StoreMessage.RESTORE_OFFLINE, result.statusMessage)
    }

    @Test
    fun cancellationAndAlreadyOwnedAreNotFailedPayments() {
        assertNull(checkoutErrorMessage(BillingResponseCode.USER_CANCELED))
        assertNull(checkoutErrorMessage(BillingResponseCode.ITEM_ALREADY_OWNED))
        val error = checkoutErrorMessage(BillingResponseCode.ERROR)
        assertEquals(StoreMessage.FAILED, error)
        assertEquals(error, BillingState(statusMessage = error).reconcile(Ownership.Absent, false, true).statusMessage)
    }

    @Test
    fun closingBeforeFreshDetailsArriveCancelsOnlyTheOldPaywall() {
        val quote = OfferQuote("€1", "EUR", 1_000_000, "lifetime", null)
        val old = CheckoutConsent()
        assertTrue(old.confirm(quote))
        old.close()
        val current = CheckoutConsent()
        assertTrue(current.confirm(quote))
        assertFalse(old.take(quote))
        assertFalse(old.confirm(quote))
        assertTrue(current.take(quote))
        assertFalse(current.take(quote))
        assertTrue(current.confirm(quote))
        assertFalse(current.take(quote.copy(amountMicros = 2_000_000)))
        assertFalse(current.take(quote))
    }

    @Test
    fun rejectForeignOrAmbiguousOffersWithTheSameProductId() {
        assertTrue(isOwnProProduct(app, app, pro, "inapp"))
        for (owner in listOf(null, "", "other.app")) {
            assertFalse(isOwnProProduct(app, owner, pro, "inapp"))
        }
        assertFalse(isOwnProProduct(app, app, pro, "subs"))
        assertFalse(isOwnProProduct(app, app, "different", "inapp"))
    }

    @Test
    fun quoteDistinguishesCurrencyAmountAndOfferEvenWhenLabelsMatch() {
        val quote = OfferQuote("1.00", "EUR", 1_000_000, "lifetime", null)
        assertNotEquals(quote, quote.copy(currency = "USD"))
        assertNotEquals(quote, quote.copy(amountMicros = 1_000_001))
        assertNotEquals(quote, quote.copy(purchaseOptionId = "other"))
        assertNotEquals(quote, quote.copy(offerId = "discount"))
    }

    @Test
    fun onlyTransientAcknowledgementFailuresReceiveBoundedBackoff() {
        for (code in listOf(BillingResponseCode.ERROR, BillingResponseCode.NETWORK_ERROR,
            BillingResponseCode.SERVICE_DISCONNECTED, BillingResponseCode.SERVICE_UNAVAILABLE)) {
            assertEquals(listOf(2_000L, 4_000L, 8_000L, null), (0..3).map { acknowledgementRetryMillis(code, it) })
        }
        for (code in listOf(BillingResponseCode.OK, BillingResponseCode.ITEM_NOT_OWNED,
            BillingResponseCode.DEVELOPER_ERROR, BillingResponseCode.USER_CANCELED)) {
            assertNull(acknowledgementRetryMillis(code, 0))
        }
    }
}
