# Third-Party Notices — MyRightsGR / Δικαιώματα

The proprietary source code and catalogs of **MyRightsGR / Δικαιώματα** are Copyright (c) 2026 `[LEGAL_ENTITY_OR_OWNER_NAME]`. All rights reserved.

The compiled Android application and local development tooling rely on unmodified third-party components listed below. **All runtime components must be audited again via Gradle dependency report & SPDX SBOM generation before every public release.**

## Android Runtime Dependencies (Pinned)

| Artifact | Pinned Version | License | Commercial Use | Source / Notes |
| --- | --- | --- | --- | --- |
| `org.jetbrains.kotlin:kotlin-stdlib` | `2.3.20` | Apache-2.0 | Allowed | Kotlin Standard Library |
| `org.jetbrains.kotlinx:kotlinx-serialization-json` | `1.10.0` | Apache-2.0 | Allowed | JSON serialization (verify exact version resolved in Gradle lock) |
| `org.jetbrains.kotlinx:kotlinx-coroutines-android` | `1.10.2` | Apache-2.0 | Allowed | Structured concurrency (verify exact version resolved in Gradle lock) |
| `androidx.core:core-ktx` | `1.17.0` | Apache-2.0 | Allowed | AndroidX Core Kotlin extensions |
| `androidx.appcompat:appcompat` | `1.7.1` | Apache-2.0 | Allowed | Per-app locale support (`AppCompatDelegate.setApplicationLocales`) |
| `androidx.activity:activity-compose` | `1.11.0` | Apache-2.0 | Allowed | Jetpack Compose Activity integration |
| `androidx.lifecycle:lifecycle-runtime-ktx` | `2.9.4` | Apache-2.0 | Allowed | Lifecycle & ViewModel Compose support |
| `androidx.compose:compose-bom` | `2025.08.00` | Apache-2.0 | Allowed | Material 3, Foundation, UI, Icons |
| `androidx.work:work-runtime-ktx` | `2.10.5` | Apache-2.0 | Allowed | On-device deadline reminders (no push server) |
| `com.google.crypto.tink:tink-android` | `1.18.0` | Apache-2.0 | Allowed | AES-256-GCM AEAD + Ed25519 signature verification |
| `com.android.billingclient:billing-ktx` | `9.2.1` | Android SDK License Agreement | Allowed (Platform Policy) | Google Play Billing Library; explicit exception documented in `license-policy.json` |

## Test-Only Dependencies (Not Shipped in APK)

| Artifact | Pinned Version | License | Notes |
| --- | --- | --- | --- |
| `junit:junit` | `4.13.2` | EPL-1.0 (test-only) | **Note:** Test-only runner, NEVER packaged into APK/AAB. Listed separately to keep runtime artifacts strictly free of weak copyleft. |

> **Audit Action Item:** Verify whether the owner prefers replacing `junit:junit` (EPL-1.0, test-only) with Apache-2.0 `kotlin.test` or keeping it strictly scoped to `testImplementation` only (never shipped in binary).

## Local Tooling (Not Shipped in APK)

| Tool / Package | License | Role |
| --- | --- | --- |
| Python 3.11+ | PSF-2.0 | Local catalog build, validation, benchmark |
| `cryptography` | Apache-2.0 / BSD-3-Clause | Offline Ed25519 catalog signing & verification |
| `jsonschema` | MIT | Schema validation |
| Gradle | Apache-2.0 | Build system |
| Android Gradle Plugin | Apache-2.0 / Android SDK License | Build system |

## Optional Future On-Device AI Components (NOT Bundled in v1.0)

| Candidate | Reported License | Status |
| --- | --- | --- |
| `llama.cpp` | MIT | Planned NDK spike — not bundled yet |
| `Qwen/Qwen3.5-2B` | Apache-2.0 (model card) | Candidate baseline — NOT approved for production |
| `microsoft/Aion-1.0-Instruct-2.3B` | MIT (model card) | Greek language NOT confirmed in official card — NOT approved |

## Attribution Note

Apache-2.0 requires inclusion of copyright notices, license text, and any upstream `NOTICE` files in distributed binaries/documentation. Generate and verify the final bundled `assets/open_source_licenses.txt` prior to Google Play upload.
