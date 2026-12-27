# Release Checklist (P0–P3 Gates — Do Not Publish Until All Pass)

## P0 — Foundations
- [x] Monorepo layout mirroring PDF B/17 (no `services/api`)
- [x] Proprietary `LICENSE`, bilingual EULAs, `license-policy.json`, `THIRD_PARTY_NOTICES.md`
- [x] Zero-leak / zero-cost / license compliance script (`tools/compliance/check_all.py`)
- [x] Validated catalog structure with 42 directory entries, 61 draft procedures, 60 references and 50 templates
- [x] Deterministic Rights Graph engine + golden test suite (332 synthetic scenarios)
- [ ] Owner decides on visibility after reviewing repository access and the [no-cost CI conditions](LAUNCH_EVIDENCE.md)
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
- [ ] Complete physical accessibility, resilience and performance qualification with [device procedures](ANDROID_REVIEW.md)

- [x] Add first-run and Settings controls for local report defaults and introduce reviewed voice input on supported devices
- [ ] Verify on-device voice recognition on physical hardware and finish the [privacy, consumer and store review](PRIVACY_AND_STORE_REVIEW.md)

## P2 — Optional local models
- [x] Compare [small models](MOBILE_MODEL_REVIEW.md) and keep unsuccessful candidates out of the release build
- [x] Run a real multi-turn [emulator conversation and screen test](MOBILE_MODEL_REVIEW.md) on the high-memory tier
- [ ] Qualify the exact assistant APK, notices, models and output marking independently before distribution
- [ ] Physical Android profiling on 4 / 6 / 8 / 12 GB RAM devices (`tests/device/`)
- [ ] Expand `tests/golden/` from 332 synthetic cases to ≥2,000 lawyer-reviewed cases
- [ ] AI red-team test suite (PDF injection, fake citations, recipient spoofing)

## P3 — Production Launch
- [x] Prepare the [offline legal review reader and launch checks](LAUNCH_EVIDENCE.md) and show the draft privacy policy in Settings in all seven languages
- [ ] Publish the approved privacy policy at an accessible public URL and confirm the store listing, business contact and app agree
- [ ] Independent Greek legal review & sign-off of all rules (`review_status = "reviewed"`)
- [ ] Replace all `[LEGAL_ENTITY_OR_OWNER_NAME]` / email placeholders
- [x] Extend the Product Hunt and CORDIS sample and check a bounded Espacenet sample in [UNIQUE-01](UNIQUE_01_COMPETITOR_LOG.md)
- [ ] Provision offline Ed25519 catalog-signing keypair & pin the public verification key as `catalog_public.b64`
- [ ] Provision offline Android release keystore & enable Play App Signing
- [ ] Create `myrights_pro_lifetime` in Google Play Console & complete Data Safety + Tax setup
- [ ] Verify that the offline bundle has no Internet permission and test Play Billing IPC on a real device
- [ ] For an optional configured build verify the [crash reporting checks](PRIVACY_AND_STORE_REVIEW.md), including network traces, disclosure, revocation and no-billing project settings
- [ ] Verify the production build and R8 mapping in Play Console and inspect Android vitals after approved deployment
- [ ] User interviews (20 citizens, 5 domain experts per PDF B/19) & closed beta pilot
