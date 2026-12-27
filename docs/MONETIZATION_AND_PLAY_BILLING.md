# Monetization & Google Play Billing Specification

## Model

- One Google Play app offers free and Pro features without ads, subscriptions, app accounts or an entitlement server.
- Configure `myrights_pro_lifetime` as a non-consumable one-time product with one permanent **Buy** option. Keep rental, preorder and additional offers off this SKU.
- The proposed test price is €6.99. Play Console controls pricing. The app displays the localized price supplied by Play.

## Cost limits

The owner pays the [one-time Play Console registration fee](https://support.google.com/googleplay/android-developer/answer/6112435) and accepts [Google Play Billing commissions](https://support.google.com/googleplay/android-developer/answer/112622) on purchases. These are the only approved fees. Do not sign up for metered APIs, paid runners, hosted device farms, paid storage, subscriptions or model royalties. Reassess the cost of Actions before any visibility change. Standard runners for this public repository fall under [GitHub’s public repository terms](https://docs.github.com/en/billing/concepts/product-billing/github-actions).

Read the [component and transaction fee review](../licenses/GOOGLE_SDK_REVIEW.md) for the applicable scope and regional pricing. The app must remain usable without a paid service. Pro uses the price displayed by Play. Check the effective fee schedule and any other applicable obligations before launch. The cost decision does not authorize checkout, registration, publication or approval of third-party distribution terms.

## Free vs Pro Feature Matrix

| Feature | Free | Pro (`myrights_pro_lifetime`) |
| --- | :---: | :---: |
| Full Rights Graph routing (EL / EN / Greeklish) | ✓ | ✓ |
| Clarifying questions with "Unknown" abstention | ✓ | ✓ |
| 112 & Greek emergency helpline directory | ✓ | ✓ |
| Directory with 42 entries and reference links | ✓ | ✓ |
| Plain-text draft copy & safe handoff consent gate | ✓ | ✓ |
| Active cases in encrypted local vault | Up to **2** | **Unlimited** |
| Encrypted Evidence Vault attachments (SHA-256) | — | ✓ |
| Copy-safe image redaction tool (original untouched) | — | ✓ |
| PDF and ZIP export with individually selected redacted copies with origin metadata | — | ✓ |
| On-device verified deadline reminders (`WorkManager`) | — | ✓ |
| Password-protected backup and restore (SAF) | — | ✓ |
| Related procedures and editable event journal | — | ✓ |
| Future qualified local AI model pack support | — | ✓ (opt-in) |
| GDPR delete all local data | ✓ | ✓ |

## Ownership and checkout

The app uses [Play Billing Library 9.2.1](https://developer.android.com/google/play/billing/release-notes) under the Android SDK License Agreement recorded in `licenses/license-policy.json`. A single application-scoped client queries one-time purchases at setup, on return to the main activity and on manual restore. The library can reconnect on an API call after service loss. [Google’s integration guide](https://developer.android.com/google/play/billing/integrate) describes these lifecycle events and the payment states.

| What Play reports | App behavior |
| --- | --- |
| A purchased Pro item for this package with a nonblank token | Grant access. Acknowledge each outstanding token once per active attempt. Never consume a lifetime purchase. |
| Only a pending Pro payment | Show pending confirmation and withhold checkout and acknowledgement. Check again on return to the app. |
| A successful full inventory without Pro | Clear cached access. Show the missing-purchase message only after manual restore. |
| An unavailable inventory or invalid Pro record | Preserve current access and hide stale prices. Manual restore reports that Play could not confirm ownership. |
| An empty or unrelated purchase update, or an already-owned checkout response | Request a full inventory before deciding ownership. Never reopen checkout automatically. |

Checkout requires a connected store, confirmed absence of Pro and one eligible lifetime offer. The app fetches fresh details on tap and passes the [selected offer token](https://developer.android.com/google/play/billing/one-time-product-multi-purchase-options-offers) when supplied. The product must belong to this package, using the [Billing 9.2.1 ownership field](https://developer.android.com/reference/com/android/billingclient/api/ProductDetails#getPackageName()). A change to the amount, currency, displayed price, option or offer requires another tap. Closing the Pro screen invalidates a request still waiting for the quote. It cannot reverse a payment already handed off to Play. Cancellation returns to the store screen without a failed-payment message.

## Recovery limits

The app caches only the access flag in `pro_unlocked_cache`. Purchase tokens stay in memory. Device-side checks rely on Play Store data and provide no independent server validation. Refunds or account changes can take effect in the app only after Play returns an updated inventory. Losing Pro access leaves saved cases in place.

Google’s [acknowledgement window](https://developer.android.com/google/play/billing/integrate) starts when a payment becomes purchased and lasts three days for ordinary purchases. The app grants access first, then requests acknowledgement. It retries transient failures after 2, 4 and 8 seconds while the process lives. An item-no-longer-owned response triggers one inventory recheck to avoid a loop. Later foreground or restore queries retry outstanding purchases. A stopped process or prolonged outage can still lead to an automatic refund. See [Play’s error guidance](https://developer.android.com/google/play/billing/errors).

## Verification before release

Run `gradlew :apps:android:app:testDebugUnitTest --tests gr.myrights.app.billing.BillingPolicyTest` for local policy checks. Complete the following [Play tests](https://developer.android.com/google/play/billing/test) separately with a license tester and a build matching the Play Console package. The ordinary debug package adds `.debug`.

1. On a physical device, verify Play Store IPC in the offline build without Internet permission. Repeat on the reporting variant if distributed. Confirm the localized price, successful checkout and acknowledgement in Play. Repeat after reinstall and manual restore.
2. Exercise cancellation, immediate launch failure, repeated taps, unavailable products, changed pricing and an already-owned response. Check that the app never initiates a second payment on its own.
3. Use slow test cards for both approval and decline. Background or stop the app before the result, then return and confirm the correct access and acknowledgement state.
4. Simulate service loss and failed acknowledgement, reconnect, then check recovery. Revoke a test purchase, refresh the inventory and verify that access ends without deleting cases.
5. Have counsel review the digital content terms and withdrawal disclosures. The app does not assert that a purchase automatically waives withdrawal rights.
