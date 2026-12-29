# Third-Party Notices — MyRightsGR / Δικαιώματα

The proprietary source code and catalogs of **MyRightsGR / Δικαιώματα** are Copyright (c) 2026 `[LEGAL_ENTITY_OR_OWNER_NAME]`. All rights reserved.

The compiled Android application and local development tooling rely on unmodified third-party components listed below. **All runtime components must be audited again via Gradle dependency report & SPDX SBOM generation before every public release.**

## Android release dependencies

The [offline release lock](../apps/android/app/gradle.lockfile) lists direct and transitive components, including platform constraints. The [publisher metadata](runtime-metadata.json) records the source POM and digest for each coordinate. ListenableFuture inherits its license from the recorded Guava parent. The [SPDX inventory](sbom.spdx.json) and [in-app list](../apps/android/app/src/main/assets/open_source_licenses.txt) come from this same graph. The separately configured reporting release uses its own [lock](../apps/android/app/reporting.lockfile), [SPDX inventory](reporting.spdx.json) and [list](../apps/android/app/src/reporting/assets/open_source_licenses.txt). Both use the same reviewed publisher records.

The offline graph has 158 entries, with 152 Apache-2.0 declarations and six Android SDK declarations. In the reporting graph of 186 entries, 178 declare Apache-2.0, one carries BSD-3-Clause and seven declare Android SDK terms. Read the [component review](GOOGLE_SDK_REVIEW.md) for all seven original components, including the removed Kotlin extension. The [platform list](license-policy.json) tracks the Billing client, five Play services modules and Firebase measurement connector. The owner still needs to accept the applicable terms for distribution.

The app includes the [Apache terms](Apache-2.0.txt) and the original embedded notices from the release archives. Gradle checks the [publisher digests](embedded-notices.json) before generating the offline documents. Never copy third-party contact details into the repository.

Regenerate the graph with ./gradlew :apps:android:app:dependencies --configuration releaseRuntimeClasspath --write-locks. Review changes in publisher metadata and run python tools/compliance/generate_sbom.py. CI checks the inventory and packaged list for drift.

## Test-Only Dependencies (Not Shipped in APK)

| Artifact | Pinned Version | License | Notes |
| --- | --- | --- | --- |
| `junit:junit` | `4.13.2` | EPL-1.0 | JVM and instrumentation tests only |
| AndroidX Compose UI Test JUnit4 | `1.13.1` via Compose BOM | Apache-2.0 | Debug instrumentation APK only |
| AndroidX UI Automator | `2.4.1` | Apache-2.0 | Debug instrumentation APK only |

Test APKs must remain separate from the distributable app. The release lock and inventory must exclude the test harness.

## Local Tooling (Not Shipped in APK)

| Tool / Package | License | Role |
| --- | --- | --- |
| Ruff 0.17.8 | MIT | Python correctness checks |
| actionlint 1.7.12 | MIT | Workflow diagnostics |
| Python 3.15 | PSF-2.0 | Local catalog build, validation, benchmark |
| `cryptography` | Apache-2.0 / BSD-3-Clause | Offline Ed25519 catalog signing & verification |
| `jsonschema` | MIT | Schema validation |
| Gradle | Apache-2.0 | Build system |
| Android Gradle Plugin | Apache-2.0 / Android SDK License | Build system |

## Optional on-device AI

LiteRT-LM 0.21.0 runs in the isolated Android assistant preview and debug builds. The [runtime](https://github.com/google-ai-edge/LiteRT-LM/tree/v0.21.0) is licensed under Apache 2.0. Review its native dependencies and notices separately before distribution. The offline application ships without model weights. A private Play evaluation can supply separately staged weights on request. The [model registry](../data/model_registry.json) records the artifact evaluated locally. A model licence does not approve the software, weights, output quality or redistribution of a future pack.

| Candidate | Reported License | Status |
| --- | --- | --- |
| `llama.cpp` | MIT | Planned NDK spike — not bundled yet |
| `Qwen/Qwen3.5-2B` | Apache-2.0 (model card) | Candidate baseline — NOT approved for production |
| `microsoft/Aion-1.0-Instruct-2.3B` | MIT (model card) | Greek language NOT confirmed in official card — NOT approved |

## Optional Play installation

The [additional archive inventory](evaluation-metadata.json) covers the assistant runtime, its supporting libraries and the Play Core clients used for private evaluations. The build obtains original third-party text from the pinned archives, including the native features. See the [Play component review](GOOGLE_SDK_REVIEW.md#on-demand-installation-in-private-evaluations) for redistribution, cost and native licence checks.

## Attribution Note

Apache-2.0 requires inclusion of copyright notices, license text, and any upstream `NOTICE` files in distributed binaries/documentation. Generate and verify the final bundled `assets/open_source_licenses.txt` prior to Google Play upload.
