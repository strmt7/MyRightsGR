# Monetization & Google Play Billing Specification

## Model

- **Single Android app** (NO separate free/paid APKs) distributed on Google Play.
- **Free to download**, zero ads, zero subscriptions, zero user accounts, zero entitlement server.
- **Single non-consumable one-time in-app purchase:** `myrights_pro_lifetime`
- **Suggested test price:** `€6.99` (within PDF B/19 range of `€4.99–€9.99`; adjustable anytime in Play Console without app updates).

## Free vs Pro Feature Matrix

| Feature | Free | Pro (`myrights_pro_lifetime`) |
| --- | :---: | :---: |
| Full Rights Graph routing (EL / EN / Greeklish) | ✓ | ✓ |
| Clarifying questions with "Unknown" abstention | ✓ | ✓ |
| 112 & Greek emergency helpline directory | ✓ | ✓ |
| Directory with 28 entries and reference links | ✓ | ✓ |
| Plain-text draft copy & safe handoff consent gate | ✓ | ✓ |
| Active cases in encrypted local vault | Up to **2** | **Unlimited** |
| Encrypted Evidence Vault attachments (SHA-256) | — | ✓ |
| Copy-safe image redaction tool (original untouched) | — | ✓ |
| PDF and redacted-only ZIP export with origin metadata | — | ✓ |
| On-device verified deadline reminders (`WorkManager`) | — | ✓ |
| Password-protected backup and restore (SAF) | — | ✓ |
| Related procedures and editable event journal | — | ✓ |
| Future qualified local AI model pack support | — | ✓ (opt-in) |
| GDPR delete all local data | ✓ | ✓ |

## Technical & Legal Notes

- **SDK:** `com.android.billingclient:billing-ktx:9.2.1` (Android SDK License Agreement; recorded in `licenses/license-policy.json`).
- **3-day acknowledgment:** Handled on-device via `billingClient.acknowledgePurchase(...)` immediately on `PURCHASED` state and idempotently on `restorePurchases()`.
- **Offline trade-off (zero-backend constraint):** Because the specification prohibits a developer backend/entitlement server, entitlement is verified directly against the local Play Store app and cached locally (`pro_unlocked_cache`). Advanced tampering resistance (e.g., server-side Play Developer API receipt validation) is intentionally deferred to preserve the zero-infrastructure-cost rule.
- **Before launch** have counsel review the digital content terms and withdrawal disclosures. Verify the actual checkout with a license tester. The app does not assert that a purchase automatically waives withdrawal rights.
- The purchase button requires a live product price and connected store. The app sends acknowledgement requests on eligible purchases. Validate successful acknowledgement, retries and refunds in Play before release.
