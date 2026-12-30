# MyRightsGR / Δικαιώματα

**An Android preview for people dealing with a purchase, a bill or a public service in Greece.** MyRightsGR is independent. It provides general information and cannot offer legal advice. In immediate danger call **112**.

Start with a short description, such as “Το δέμα μου ήρθε χτυπημένο”, or pick a topic. Leave out names and contact details. The app suggests topics on the phone and asks what happened. If you’re unsure, leave the question open. You can check the source and save a private checklist before you contact anyone.

The [offline assistant preview](docs/MOBILE_MODEL_REVIEW.md) can write and revise messages, arrange events and answer follow-up questions. It uses a separately imported model on supported phones. The standard build keeps the guided conversation.

Greek is the default. Tap the flag to choose Ελληνικά, English, Shqip, Română, Български, Српски or Türkçe. The five additional translations still need native and legal review. Official source documents remain in their original languages.

Under Services, open Sources to browse all guides or search by topic, law or time limit. Reading is available without starting a case. See the [guide review](docs/GUIDE_REVIEW.md).

The offline catalog contains 106 draft procedures, 292 sources, 43 directory entries under 31 headings, 29 relationships and 53 templates. There are step-by-step guides for 97 procedures. Some entries point to official reading material only. This catalog covers selected situations. It does not contain every Greek law, circular or authority. See the [release checklist](docs/RELEASE_CHECKLIST.md) and [deployment decision and plan](docs/FUTURE_IMPLEMENTATION_PLAN.md).

## Privacy and capabilities

- Kotlin and Compose for Android 8 and later. No mandatory backend, account, cloud inference, ads or telemetry. External sites and the phone dialer open only through user actions.
- Dictate a draft on supported Android 12+ devices, check it and add it to your message. Typing remains available. The [model trials](docs/MOBILE_MODEL_REVIEW.md) are separate from dictation.
- Control the microphone button and automatic clearing of chats under Settings → Privacy and diagnostics. Resetting appearance leaves both choices intact.
- Local three-valued rules, Greek and Greeklish search, evidence checklists and source references. An unreviewed route cannot activate generated legal claims, submission handoff or verified reminders.
- Search active or closed cases by label or procedure. Save a private preparation checklist. A tick records personal progress and never attaches or certifies evidence. Labels and ticks stay out of PDF and ZIP exports.
- Use Settings to reorder or hide home topics, adjust colours, type and motion, or change screenshot protection. Hidden topics remain available under All topics.
- Open Settings → Problem reports to choose details, check a preview and save a text file. Nothing sends that file on your behalf.
- [Crash diagnostics](docs/PRIVACY_AND_STORE_REVIEW.md) are separate. Android vitals follows the Android setting. The standard preview has no direct Internet permission. A separately configured release can offer Firebase Crashlytics with opt-in and withdrawal.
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
tests/device/          Emulator visual checks and physical device profiling protocol
docs/                  ADRs, Threat Model, GDPR/DPIA, AI Act Art. 50, UNIQUE-01, Privacy, Terms
licenses/              Proprietary licensing docs, bilingual EULAs, third-party notices, policy
```

## Development and verification

Use JDK 17, the checked-in wrapper, Android SDK 37.2 and Build Tools 37.0.0. The Python checks use the packages pinned in [tools/requirements.txt](tools/requirements.txt). See the [verification commands](docs/FUTURE_IMPLEMENTATION_PLAN.md#verification) and [device review](docs/ANDROID_REVIEW.md). Optional research and indexing assistants are interchangeable.

The synthetic suite covers 367 examples. It replays 149 distinct sets of confirmed facts. The [seed interpretation](docs/FUTURE_IMPLEMENTATION_PLAN.md#reading-the-seed-results) explains the 28 examples with earlier contact steps. It cannot certify legal correctness, recognition of free text, live authority responses, accessibility or performance on physical devices.
