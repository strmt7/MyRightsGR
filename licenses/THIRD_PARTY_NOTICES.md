# Third-Party Notices — MyRightsGR / Δικαιώματα

The proprietary source code and catalogs of **MyRightsGR / Δικαιώματα** are Copyright (c) 2026 `[LEGAL_ENTITY_OR_OWNER_NAME]`. All rights reserved.

The compiled Android application and local development tooling rely on unmodified third-party components listed below. **All runtime components must be audited again via Gradle dependency report & SPDX SBOM generation before every public release.**

## Android release dependencies

The [release lock](../apps/android/app/gradle.lockfile) lists direct and transitive components, including platform constraints. The [publisher metadata](runtime-metadata.json) records the source POM and digest for each coordinate. ListenableFuture inherits its license from the recorded Guava parent. The [SPDX inventory](sbom.spdx.json) and [in-app list](../apps/android/app/src/main/assets/open_source_licenses.txt) come from this same graph.

149 entries declare Apache-2.0. Seven declare Android SDK terms. Only the two Billing modules appear in the existing pending exception list. The five Google Play services entries require owner and legal review before distribution. The build includes the [Apache terms](Apache-2.0.txt) from AndroidX Core. Final packaged notices, upstream attribution and redistribution terms still require a human audit.

Regenerate the graph with ./gradlew :apps:android:app:dependencies --configuration releaseRuntimeClasspath --write-locks. Review changes in publisher metadata and run python tools/compliance/generate_sbom.py. CI checks the inventory and packaged list for drift.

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
