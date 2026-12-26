# MyRightsGR / Δικαιώματα

**Greek and English Android preview for organising consumer and public-service cases in Greece.** The app is privately developed. It does not provide legal advice or represent a government body. In immediate danger call **112**.

The initial language is Greek. Switch to English with the globe button. Describe a problem without identifiers or choose a category directly. Search ranks categories on the device. Confirm the facts you know. Missing critical facts can leave a case without a match.

The bundled catalog contains 61 draft procedures, 42 source references, 28 directory entries, 27 relationships and 42 bilingual templates. Some entries point to official reading material only. No public release or qualified legal approval has been granted. Check [release gates](docs/RELEASE_CHECKLIST.md) and [implementation status](docs/FUTURE_IMPLEMENTATION_PLAN.md).

## Privacy and capabilities

- Kotlin and Compose for Android 8 and later. No mandatory backend, account, cloud inference, ads or telemetry. External sites and the phone dialer open only through user actions.
- Local three-valued rules, Greek and Greeklish search, evidence checklists and source references. An unreviewed route cannot activate generated legal claims, submission handoff or verified reminders.
- Search active or closed cases by label or procedure. Save a private bilingual preparation checklist. A tick records personal progress and never attaches or certifies evidence. Labels and ticks stay out of PDF and ZIP exports.
- Encrypted local cases and optional password-protected backup. Device loss without a portable backup can mean permanent data loss. Review the draft before exporting a PDF or ZIP. The ZIP starts with no images selected. Only explicitly chosen redacted copies can be included. Both formats leave the encrypted vault without encryption.
- Two active cases in the free tier. The optional one-time Pro product covers unlimited cases, evidence, redacted copies, timeline editing, PDF and ZIP export and portable backup. Availability and price come from Google Play. Purchase and restoration still need live store testing.
- Proprietary software. See [LICENSE](LICENSE), [licensing](licenses/LICENSING.md) and [third-party notices](licenses/THIRD_PARTY_NOTICES.md).

## Repository Layout

```text
apps/android/          Native Android app (Kotlin + Jetpack Compose, Material 3)
packages/domain/       Pure Kotlin domain entities, 3-valued logic, state machines, consent hash
packages/rules/        Deterministic Rights Graph engine, cycle/conflict/deadline/freshness guards
packages/retrieval/    Greek/Greeklish normalizer, emergency detector, BM25 + RRF retrieval
packages/adapters/     Submission adapters, official domain allowlist, safety gate
packages/inference/    Deterministic fallback, citation validator, device profiler, SLM registry
data/schemas/          JSON Schemas for catalog, sources, authorities, procedures, golden tests
data/sources/          Primary source registry (URLs, reuse status, legal refs, review status)
data/authorities/      Greek and EU reference directory (EL/EN)
data/procedures/       Draft procedures, 3-valued rules, and graph edges (EL/EN)
data/templates/        Bilingual claim/complaint/GDPR letter templates (EL/EN)
tools/ingest/          Local source/URL/schema verification tooling (not a server)
tools/catalog_build/   Catalog bundler + Ed25519 manifest signer & verifier
tools/benchmark/       GreekRightsBench evaluator (coverage, abstention, accuracy, 95% Wilson CI)
tools/compliance/      License policy gate, SPDX SBOM generator, zero-cost & leak checks
tests/golden/          Stratified golden test cases (EL, EN, Greeklish, ambiguous, expired)
tests/device/          Physical device profiling protocol & CSV templates (4/6/8/12 GB RAM)
docs/                  ADRs, Threat Model, GDPR/DPIA, AI Act Art. 50, UNIQUE-01, Privacy, Terms
licenses/              Proprietary licensing docs, bilingual EULAs, third-party notices, policy
```

## Development and verification

Use JDK 17, the checked-in wrapper, Android SDK 37.2 and Build Tools 37.0.0. The Python checks use the packages pinned in [tools/requirements.txt](tools/requirements.txt). See the [verification commands](docs/FUTURE_IMPLEMENTATION_PLAN.md#verification) and [device review](docs/ANDROID_REVIEW.md). Optional research and indexing assistants are interchangeable.

The synthetic suite covers 332 examples. It replays 112 distinct sets of confirmed facts. The [seed interpretation](docs/FUTURE_IMPLEMENTATION_PLAN.md#reading-the-seed-results) explains the 35 examples with earlier contact steps. It cannot certify legal correctness, recognition of free text, live authority responses, accessibility or performance on physical devices.
