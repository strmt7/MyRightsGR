# Future Implementation Plan (Agent Handoff Guide)

> **Purpose:** Actionable, prioritized execution plan for future AI agents continuing **MyRightsGR / Δικαιώματα** on `main`. Read [AGENTS.md](../AGENTS.md) and [docs/OPEN_DECISIONS.md](OPEN_DECISIONS.md) first.

## Workflow and product constraints

Choose research and navigation methods as needed. Optional helpers never gate a task. Keep the evidence needed to reproduce material findings.

1. **Workspace & Git:** Work locally in the repo root and commit frequently **directly to `main`** (owner-approved; **do not create extra branches** unless asked). Use **only the official `gh` CLI connector** with the authenticated owner’s GitHub noreply identity.
2. **Zero Personal Data Leaks:** Run `python tools/compliance/check_all.py` **before every commit**. Never commit real names, personal emails, usernames, local paths, AFM/AMKA, keystores, signing keys, or tokens. Keep placeholders (`[LEGAL_ENTITY_OR_OWNER_NAME]`, `[LEGAL_CONTACT_EMAIL]`, etc.) until the owner supplies approved public business details.
3. **Costs and privacy** Keep the app serverless. No paid services, app accounts, analytics or cloud inference. Keep the standard preview offline. Follow the [diagnostics boundary](../AGENTS.md) for Android vitals and optional Crashlytics.
4. **100% Proprietary Commercial Licensing:** No GPL/AGPL/LGPL/MPL/SSPL/BSL/NC/research-only runtime dependencies and no verbatim CC-BY-SA text copied from Mitos or elsewhere.
5. **No Self-Approved Legal Rules:** AI agents **never** change `review_status` from `"draft_needs_legal_review"` to `"reviewed"` without documented sign-off by a qualified Greek lawyer.
6. **Truthful Verification:** Never claim a build, test, or device check passed unless it actually ran and exited 0.

## Writing and testing each language

Start a Greek journey with a real question someone in Greece might ask, such as “Μου ήρθε διπλός λογαριασμός. Πού να απευθυνθώ;” Write the English journey separately. Read both aloud, including the empty states, errors, spending decisions and the final handoff. Use plain words for actions and keep official names and citations where readers can check them. See the [Greek public service writing guides](https://guide.services.gov.gr/docs/library).

The offline catalog includes 61 procedures, 50 templates and 60 sources. Review the five additional languages in each flow, including emergency text, conditions and placeholders. Recheck the [consumer complaint portal](https://kataggelies.mindev.gov.gr/), [air passenger complaint procedure](https://hcaa.gov.gr/el/diadikasia-ypobolis-kataggelias) and [cybercrime directorate](https://www.astynomia.gr/elliniki-astynomia/eidikes-ypiresies/diefthynsi-dioxis-kyvernoegklimatos/) when routes change. Stable internal identifiers may predate the current service name. Neither a source check nor a copy edit approves a legal rule.

For each revision, test exact topic names and everyday descriptions in both languages. Compare the recipient, prerequisites, evidence, placeholders and consequences of each draft. Try a narrow screen at [200% font size](https://developer.android.com/about/versions/14/features#non-linear-font-scaling). Ask Greek and English readers to explain what happens next in their own words, including what has been sent and what remains on the phone. Record comprehension gaps separately from legal review.

## Implementation status on 27 December 2026

This remains an alpha. No source, procedure, deadline, license or public filing channel has gained qualified legal approval through software testing.

| Area | Implemented | Further work |
| --- | --- | --- |
| Android | Adaptive phone and tablet navigation, localized onboarding, 112 directory, editable drafts, private preparation checklists, archive and unsaved change confirmation | Physical phone and tablet trials, TalkBack and switch access, frame timing under controlled load |
| Preferences and reporting | Language menu, home tile order and visibility, display controls, screenshot protection, local report preview and export | Verify handoffs with an approved public support channel before enabling any delivery |
| Assistant | [Offline multi-turn preview](MOBILE_MODEL_REVIEW.md) with separate guided routing, source lookup, local model import and removal | Validate Greek, Greeklish and English on physical devices. Review language quality, native dependencies, output marking and memory pressure before distribution |
| Catalog | 60 references, 42 directory entries, 61 procedures, 27 links, 50 templates. Added ferries, trains, coaches, packages, leases, hospital rights, banking oversight, geo-blocking, contract terms and debt contacts | Confirm actual jurisdiction, exceptions, time limits, handoff targets and ongoing validity with a qualified Greek reviewer |
| Search and routing | Local Greek, Greeklish and English topic ranking, explicit category and relevant questions. Dates must parse. Source identifiers and exclusions are visible | Review false matches and missing information with domain experts. Read-only guides never use the information publisher as a submission recipient |
| Case tools | Event journal, receipt linking, alternatives, escalations, conflicts, PDF and ZIP export with individually selected redacted copies, encrypted backup and restore, explicit deletion | Validate complete workflows on physical devices and with Play entitlements. Avoid overwriting existing cases during restore |
| Billing | One-time product, current product list API, store-driven pricing, resume checks, reconnect and restore | [License tester and internal track exercises](https://developer.android.com/google/play/billing/test) including cancellation, refund, pending, reconnection and purchase acknowledgement without the internet permission |
| Catalog authenticity | Two-file picker, signed version and digest verification with disposable test keys, rollback checks | Owner-controlled offline key and public verification pin. Import stays unavailable until provisioned |
| Licensing | Release lock, publisher metadata, SPDX inventory and bundled notices | Decide the Android SDK exceptions, final attribution and test-only JUnit license. See [notices](../licenses/THIRD_PARTY_NOTICES.md) |
| Testing | Python evaluator and actual Kotlin engine replay the same 332 synthetic scenarios. The evaluator distinguishes exact sets and expected subsets and checks that routed IDs have known source references | Keep testing the separation of earlier contacts from follow-up options. Collect at least 2,000 independently reviewed multilingual, ambiguous, noisy and adversarial examples before claiming the plan’s qualification target |

### Reading the seed results

The 332 examples contain only 112 distinct confirmed fact sets. Several inputs differ by wording or a suffix. The reported coverage and Wilson interval describe this synthetic file only. Neither measures real-world accuracy. Use the independent review target below for qualification.

The 26 December second revision treats four earlier public administration examples and two SOLVIT examples as missing jurisdiction facts. The inputs were preserved. Ten additional examples separate Greek administration, another EU or EEA authority and a possible EU rights issue, prior court action, unsupported situations and unknown details. See [the European Commission's SOLVIT explanation](https://ec.europa.eu/solvit/what-is-solvit/index_el.htm). The new questions are draft safeguards and do not establish jurisdiction.

Revision 3 adds 30 boundary cases. The shopping and banking examples now carry explicit confirmations for the relevant seller, personal purpose, prior complaint and eligibility conditions. Separate negative examples retain the older incomplete fact patterns. A previous yes or no answer about another EU country cannot establish the trader’s location. A current court status cannot rule out a previous decision.

- The [Consumer Ombudsman](https://www.synigoroskatanaloti.gr/el/ypoboli-anaforas) describes territorial, documentation and court exclusions. The domestic path asks whether proceedings ever started.
- [ECC Greece](https://www.eccgreece.gr/el/syhnes-erotiseis) lists residence in Greece and traders in another EU country, Norway, Iceland or the UK. Its [filing criteria](https://www.eccgreece.gr/about-us/complaint-submission) also address prior attempts, evidence, pending litigation and subject exclusions. Some exclusions remain warnings that require individual review.
- The [Financial Ombudsman](https://hobis.gr/i-armodiotita-mas/) discusses participating providers, current and previous examination by courts or other dispute resolution bodies, commercial policy and debt restructuring. The bank oversight guide is informational. ECC Greece and financial mediation now have separate draft request templates.

In 35 examples the full procedure set includes an earlier contact step. Only a confirmed prior contact and a matching follow-up connected by an explicitly marked edge can move that step below the follow-up. Both remain visible. In the other 297 examples the full set matches the expected set. The Python and Kotlin checks fail on an unexpected primary option. Recheck the reasoning with domain experts.

### Files and recovery

A completed mask stays in activity memory across configuration changes. It belongs to one case, image and digest. A new selection starts empty. A drag in progress and an interrupted save can be cancelled on rotation. Verify that a saved copy exists before relying on it. Unsaved masks do not survive process termination. See [Android state guidance](https://developer.android.com/develop/ui/compose/state-saving).

For [pending Play payments](https://developer.android.com/google/play/billing/integrate#pending), the screen shows a single status without a purchase offer. Exercise resolution, restore, acknowledgement and refund on a real Play test track.

Case edits compare the original record with the latest vault contents under the same lock as the write. A stale snapshot cannot recreate a deleted case or silently discard newer evidence. A failed attachment commit removes only the rejected staging file. Changes to other records survive.

The preview shows the draft and allows per-copy selection. The app checks each selected copy before writing, verifies it again while streaming and checks the length and digest of the saved file on readback. A write-only provider can leave an unverified result. Cleanup is limited to a newly created, initially empty document whose provider supports deletion. Keep originals until a restore succeeds. Backup and restore use [separate activity result launchers](https://developer.android.com/training/basics/intents/result) to preserve direction across recreation. A backup includes originals and encrypted case data.

### Deadlines, handoff and reminders

Version 2026.12.26.3 clears ten provisional verification flags. All eleven deadline records are unverified. Keep the candidate amounts and notes for independent assessment only. A number of calendar days cannot represent statutory months, years, holidays or extensions. The calculator abstains on working-day rules until an appropriate calendar and reviewed method exist.

The reviewed path requires a current catalog, a matching procedure and reviewed sources within their effective and review dates. Templates default to unreviewed. A reminder needs the specific trigger fact confirmed by the user. Generic incident dates cannot substitute for delivery or notice. Only supported events have an input field. The scheduled job gets the opaque case ID, reloads the encrypted case and rechecks the rule, work ID, version and date before posting a generic notice. The intended reminder time is 09:00 in Athens three calendar days earlier. [WorkManager can delay execution](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work). The app suppresses late notices on or after the due date. Test [notification permission](https://developer.android.com/develop/ui/views/notifications/notification-permission), revoked access, reboot and time-zone changes before production. Synthetic unit tests do not establish device delivery.

### Catalog review

The records in `data/` are the editable sources. Rebuild the packaged assets with `python tools/catalog_build/build_catalog.py` after a version increment. The first three fields of the catalog version set the reproducible UTC issue date. An undated web reference can have a null effective date. Retrieval dates record source work, never statutory commencement. A reference-only identifier is not a digest of a remote page.

Check each linked source and each actual contact before review. Resolve old broad homepage links, document differences between official information, competent recipients and channels, and retain qualified sign-off outside public source control. The system must abstain on unsupported facts. A link or operator launch never proves delivery.

### Phase 3 — Optional On-Device Local AI (P2 — Post-v1.0 Only)

9. **Model Evaluation Gate (do NOT enable before passing all checks)**
   - Re-check candidate models released in the last 60 days prior to release. Verify weights, tokenizer, quantization, and redistribution licenses against [licenses/license-policy.json](../licenses/license-policy.json).
   - Implement optional Android NDK spike for `llama.cpp` (MIT) behind `LocalInferenceEngine` interface in `packages/inference/`.
   - Profile on physical **4 / 6 / 8 / 12 GB RAM** Android devices following [tests/device/DEVICE_PROFILING_PROTOCOL.md](../tests/device/DEVICE_PROFILING_PROTOCOL.md) (cold/warm start, peak RSS, TTFT, p50/p95 latency, tokens/s, thermal throttling, 20–30 consecutive cases, 0 OOM).
   - Keep `deterministic_fallback` always available; enforce `CitationValidator` and strict `AI_EXTRACTED_UNCONFIRMED` vs `USER_CONFIRMED` separation.
10. **Expand GreekRightsBench & Red-Team Suite**
    - Expand [tests/golden/golden_cases.json](../tests/golden/golden_cases.json) from 332 synthetic cases to **≥2,000 stratified, independently reviewed scenarios** (EL, EN, Greeklish, typos, ambiguous jurisdiction, OCR noise, deadline edge cases, conflicts).
    - Add AI red-team fixtures (prompt injection inside PDFs, spoofed recipient instructions, fake statutory citations, sensitive third-party PII).

### Phase 4 — Legal Review, Security Signing & Google Play Launch (P3)

11. **Owner & Legal Gates (Blocked on Human Action)**
    - Switch `MyRightsGR` to **Private**.
    - Replace all `[LEGAL_ENTITY_OR_OWNER_NAME]`, `[REGISTERED_ADDRESS]`, `[LEGAL_CONTACT_EMAIL]`, and `[SECURITY_CONTACT_EMAIL]` placeholders.
    - Obtain qualified Greek attorney sign-off on all catalog rules, deadlines, `LICENSE`, `EULA_EL.md`, `EULA_EN.md`, `PRIVACY_POLICY_EL_EN.md`, GDPR DPIA screening, and EU AI Act Art. 50 assessment.
    - Revisit the [sample of products, research and patent publications](UNIQUE_01_COMPETITOR_LOG.md) if the sales model changes. Avoid claims of uniqueness or patent clearance.
12. **Release Signing & Play Console Submission**
    - Generate offline Android upload/release keystore (never commit!) and offline Ed25519 catalog-signing keypair (pin the public verification key as `catalog_public.b64`).
    - Configure `myrights_pro_lifetime` SKU in Google Play Console, Data Safety form after verifying SDK behaviour and exports, tax/VAT compliance, and closed beta testing (20 citizens + 5 domain experts per spec B/19).

---

## Verification

```powershell
python tools/catalog_build/build_catalog.py --verify-only
python tools/ingest/check_sources.py
python tests/golden/generate_seed_cases.py --check
python tools/benchmark/run_bench.py
python tools/compliance/generate_sbom.py
python tools/compliance/generate_sbom.py --check
python tools/compliance/check_all.py
python tools/catalog_build/test_signing.py

# Gradle (set JAVA_HOME to JDK 17 and ANDROID_HOME to Android SDK)
./gradlew :packages:domain:test :packages:rules:test :packages:retrieval:test :packages:adapters:test :packages:inference:test :apps:android:app:testDebugUnitTest :apps:android:app:assembleDebug :apps:android:app:assembleDebugAndroidTest --no-daemon
```

For a release rehearsal run the following in a clean checkout. Use a verified local [bundletool](https://developer.android.com/tools/bundletool) jar. On a busy workstation add `--max-workers=2 --no-parallel` to Gradle and run one disposable emulator at a time.

```powershell
./gradlew :apps:android:app:lintDebug :apps:android:app:lintRelease :apps:android:app:assembleRelease :apps:android:app:bundleRelease
python tools/compliance/check_release_bundle.py --bundletool "$env:BUNDLETOOL_JAR"
```

Record the source revision, AAB digest, checks and review status locally. This command checks the bundle and its embedded assets. It cannot authorize distribution, validate legal approvals or prove the origin of arbitrary compiled code.
