# Release checklist

**Distribution blocked.** See the [deployment decision and work order](FUTURE_IMPLEMENTATION_PLAN.md). Completed checks describe development evidence. Repeat applicable tests against the signed candidate and record decisions privately with its revision and digest.

## P0 — Foundations
- [x] Monorepo layout mirroring PDF B/17 (no `services/api`)
- [x] Proprietary `LICENSE`, bilingual EULAs, `license-policy.json`, `THIRD_PARTY_NOTICES.md`
- [x] Zero-leak / zero-cost / license compliance script (`tools/compliance/check_all.py`)
- [x] Validated catalog structure with 43 directory entries under 31 headings, 76 draft procedures, 191 sources and 52 templates
- [x] Deterministic Rights Graph engine + golden test suite (367 synthetic scenarios)
- [ ] Owner reviews repository access and the [no-cost CI conditions](LAUNCH_EVIDENCE.md)
- [ ] Owner confirms ADR-001 (Native Android Kotlin/Compose) and `applicationId`

## P1 — Case Management & Security
- [x] Android Keystore + Tink AES-256-GCM encrypted vault
- [x] Copy-safe image redaction dialog (original untouched)
- [x] Built-in `PdfDocument` exporter with EU AI Act Art. 50 origin metadata
- [x] On-device `WorkManager` deadline reminders (verified deadlines only)
- [x] SHA-256 `ConsentToken` handoff gate & `UNKNOWN` retry blocker
- [x] Greek (`Δικαιώματα`) default + English (`MyRightsGR`) localization + `locales_config.xml`
- [x] Google Play Billing 9.2.1 integration (`myrights_pro_lifetime`)
- [x] Full Gradle debug build (`:apps:android:app:assembleDebug` succeeded, physical qualification pending)
- [x] Generate release lock, publisher license inventory, SPDX file and bundled notices
- [x] Implement encrypted portable restore, timeline and copy-only ZIP evidence export
- [x] Exercise the original five instrumentation tests on disposable API 26, 36 and 37.2 emulators and inspect the alpha bundle locally
- [x] Run the original twelve checks per emulator on APIs 26, 36 and 37.2 with synthetic data, including stale edits, export selection and the seller picker. The checklist test uses the toolbar to avoid the soft keyboard consuming system Back. The expanded suite adds an image editing recreation check, first verified on API 26.
- [ ] Review the Albanian, Romanian, Bulgarian, Serbian and Turkish drafts with native speakers and qualified reviewers, including procedural and emergency wording
- [x] [Audit the seven original Google components](../licenses/GOOGLE_SDK_REVIEW.md), remove the unused Billing extension and verify embedded publisher notices
- [ ] Publisher accepts the applicable distribution terms and confirms final attribution
- [ ] Verify a clean build with the [bundle checker](../tools/compliance/check_release_bundle.py) using `--production` against the signed candidate
- [ ] Verify native libraries and install the final candidate on [16 KB devices](ANDROID_REVIEW.md#native-libraries-and-16-kb-devices), including arm64
- [ ] Complete physical accessibility, resilience and performance qualification with [device procedures](ANDROID_REVIEW.md)

- [x] Add first-run and Settings controls for local report defaults and introduce reviewed voice input on supported devices
- [ ] Verify on-device voice recognition on physical hardware and finish the [privacy, consumer and store review](PRIVACY_AND_STORE_REVIEW.md)

## P2 — On-device conversation and the legal collection
- [x] Compare [small models](MOBILE_MODEL_REVIEW.md) and keep unsuccessful candidates out of the release build
- [x] Run a real multi-turn [emulator conversation and screen test](MOBILE_MODEL_REVIEW.md) on the high-memory tier
- [ ] Qualify the exact assistant APK, notices, models and output marking independently before distribution
- [ ] Exercise an optimized assistant distribution build, including the fallback with no compatible model. The current release AAB disables generation
- [ ] Confirm effective in-app reporting of unsafe AI outputs under the [Play policy](https://support.google.com/googleplay/android-developer/answer/13985936?hl=en), with informed consent, no transcript collection and no paid service
- [ ] Compare cold and warm response times, factual corrections, ambiguous questions, drafting, and refusals on independent Greek, Greeklish and English examples
- [ ] Reconcile the archive through 27 December 2026 by publisher, series, year, gaps, ambiguous dates, access and reuse rights
- [ ] Verify OCR samples, provenance and compressed storage before connecting eligible texts, amendments and translations to the assistant
- [ ] Physical Android profiling on 4 / 6 / 8 / 12 GB RAM devices (`tests/device/`)
- [ ] Expand `tests/golden/` from 367 synthetic cases to ≥2,000 lawyer-reviewed cases
- [ ] AI red-team test suite (PDF injection, fake citations, recipient spoofing)

## P3 — Production Launch
- [x] Prepare the [offline legal review reader and launch checks](LAUNCH_EVIDENCE.md) and show the draft privacy policy in Settings in all seven languages
- [ ] Publish the approved privacy policy at an accessible public URL and confirm the store listing, business contact and app agree
- [x] Exercise review, staging, signing and rejection of changed or stale evidence with fictional inputs
- [ ] Reconcile the independent review digest and signed production catalog with the actual distribution assets
- [ ] Independent Greek legal review of all 191 sources, 76 procedures, 52 templates, 27 timing notes, eligibility and destinations
- [ ] Walk through each guide and applicable channel in all languages with verified results, including information-only destinations
- [ ] Verify full reset, launcher upgrade, storage failures, offline recovery and screen capture controls on the delivery build
- [ ] Replace all `[LEGAL_ENTITY_OR_OWNER_NAME]` / email placeholders
- [x] Extend the Product Hunt and CORDIS sample and check a bounded Espacenet sample in [UNIQUE-01](UNIQUE_01_COMPETITOR_LOG.md)
- [ ] Provision offline Ed25519 catalog-signing keypair & pin the public verification key as `catalog_public.b64`
- [ ] Provision offline Android release keystore & enable Play App Signing
- [ ] Create `myrights_pro_lifetime` in Google Play Console & complete Data Safety + Tax setup
- [ ] Record the origin of each store image and video and complete the applicable [Play asset declarations](https://support.google.com/googleplay/android-developer/answer/17262077?hl=en)
- [ ] Complete the government information declaration, include visible sources and independent-app disclosure, and check any account-specific [closed test](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en)
- [ ] Verify that the offline bundle has no Internet permission and test Play Billing IPC on a real device
- [ ] For an optional configured build verify the [crash reporting checks](PRIVACY_AND_STORE_REVIEW.md), including network traces, disclosure, revocation and no-billing project settings
- [ ] Verify the production build and R8 mapping in Play Console and inspect Android vitals after approved deployment
- [ ] User interviews (20 citizens, 5 domain experts per PDF B/19) & closed beta pilot
- [ ] Obtain explicit publisher approval for the specific Play rollout after the evidence is reconciled
