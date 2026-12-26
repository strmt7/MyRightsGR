# Future Implementation Plan (Agent Handoff Guide)

> **Purpose:** Actionable, prioritized execution plan for future AI agents continuing **MyRightsGR / Δικαιώματα** from commit `v1.0.0-alpha`. Read [AGENTS.md](../AGENTS.md) and [docs/OPEN_DECISIONS.md](OPEN_DECISIONS.md) first.

## Workflow and product constraints

Choose research and navigation methods as needed. Optional helpers never gate a task. Keep the evidence needed to reproduce material findings.

1. **Workspace & Git:** Work locally in the repo root and commit frequently **directly to `main`** (owner-approved; **do not create extra branches** unless asked). Use **only the official `gh` CLI connector** with the authenticated owner’s GitHub noreply identity.
2. **Zero Personal Data Leaks:** Run `python tools/compliance/check_all.py` **before every commit**. Never commit real names, personal emails, usernames, local paths, AFM/AMKA, keystores, signing keys, or tokens. Keep placeholders (`[LEGAL_ENTITY_OR_OWNER_NAME]`, `[LEGAL_CONTACT_EMAIL]`, etc.) until the owner supplies approved public business details.
3. **Zero Mandatory Cost & Zero Backend:** No servers, no paid/freemium APIs, no analytics/telemetry, no cloud inference, no `services/api/`. Keep `tools:node="remove"` on `android.permission.INTERNET` in [AndroidManifest.xml](../apps/android/app/src/main/AndroidManifest.xml).
4. **100% Proprietary Commercial Licensing:** No GPL/AGPL/LGPL/MPL/SSPL/BSL/NC/research-only runtime dependencies and no verbatim CC-BY-SA text copied from Mitos or elsewhere.
5. **No Self-Approved Legal Rules:** AI agents **never** change `review_status` from `"draft_needs_legal_review"` to `"reviewed"` without documented sign-off by a qualified Greek lawyer.
6. **Truthful Verification:** Never claim a build, test, or device check passed unless it actually ran and exited 0.

## Baseline Status (Already Completed & Verified)

- `packages/domain`, `packages/rules`, `packages/retrieval`, `packages/adapters`, `packages/inference`: implemented and passing all JUnit tests (Gradle 9.4.1 / JDK 17 / Kotlin 2.3.20).
- `apps/android/app`: compiles cleanly (`:apps:android:app:assembleDebug` -> `BUILD SUCCESSFUL`), Greek default (`Δικαιώματα`) + English (`MyRightsGR`), Material 3 Compose UI, Android Keystore + Tink AES-256-GCM vault, copy-safe redaction, `PdfDocument` exporter with EU AI Act Art. 50 metadata, `WorkManager` reminders, Google Play Billing `9.2.1` (`myrights_pro_lifetime`), Ed25519 signed catalog importer, and **zero `android.permission.INTERNET`** in merged manifest.
- `data/`: 25 sources, 18 authorities, 32 procedures, 19 Rights Graph edges, 11 bilingual templates (`build_catalog.py --verify-only` passes; Ed25519 sign/verify roundtrip passes).
- `tests/golden/`: 224 synthetic seed scenarios passing (`run_bench.py`, 100% emergency recall, 100% abstention recall, 0 hallucinated citations).
- `tools/compliance/check_all.py`: passing.

---

## Prioritized Backlog

### Phase 1 — Immediate Hardening & Physical Device QA (P1)

1. **Physical Device / Emulator Smoke Test**
   - Install `app-debug.apk` on Android 8+ (API 26–36) devices.
   - Verify: Greek default launcher label `Δικαιώματα`, switching to English updates UI & launcher (`MyRightsGR`), onboarding/112/AI Act disclosure, free-tier 2-case cap, evidence import + copy-safe redaction (original unchanged!), PDF export opens cleanly, GDPR delete-all wipes vault & prefs.
   - **Critical test:** Verify **Google Play Billing `9.2.1`** purchase/restore flow using internal testing track **with `android.permission.INTERNET` removed (`tools:node="remove"`)**. If Play Store IPC requires removing any other transitive component or fails without `INTERNET`, document exact root cause and get owner decision before changing manifest policy.
2. **Code Quality & Warning Cleanup**
   - Replace deprecated `purchase.products` usage in [BillingManager.kt](../apps/android/app/src/main/java/gr/myrights/app/billing/BillingManager.kt) (lines ~112, ~146) when Play Billing 9.x exposes replacement.
   - Add Android unit/instrumented tests (`apps/android/app/src/test/` and `androidTest/`) covering `VaultStore` roundtrip, `CatalogRepository` Ed25519 verification/anti-rollback rejection, `PdfExporter`, and Compose UI smoke checks.
   - Enable **signed catalog import UI** in `SettingsTab` ([MyRightsAppRoot.kt](../apps/android/app/src/main/java/gr/myrights/app/ui/MyRightsAppRoot.kt)) via Android SAF (two-file picker or `.zip` bundle: `catalog.json` + `catalog_manifest.json`) once owner supplies offline Ed25519 public key.
3. **Full Transitive Dependency & License Lockfile Audit**
   - Generate Gradle dependency lockfile (`./gradlew dependencies --write-locks`) and update [licenses/sbom.spdx.json](../licenses/sbom.spdx.json) and [licenses/THIRD_PARTY_NOTICES.md](../licenses/THIRD_PARTY_NOTICES.md) with every transitive runtime artifact and license.
   - Bundle generated `assets/open_source_licenses.txt` (Apache-2.0 notices + MIT/BSD notices) and link it in `SettingsTab`.
   - Confirm with owner whether test-only `junit:junit:4.13.2` (EPL-1.0) should be replaced with Apache-2.0 `kotlin.test`.
4. **Encrypted Backup Restore Flow**
   - Implement matching **decrypt/import encrypted backup** in [VaultStore.kt](../apps/android/app/src/main/java/gr/myrights/app/security/VaultStore.kt) (currently export-only) with passphrase-wrapped envelope (e.g., Argon2id/PBKDF2 + AES-256-GCM) so backups survive device replacement where Android Keystore keys are unavailable!

### Phase 2 — Catalog Expansion, UX Polish & Full Test Matrix (P1.5)

5. **Expand Greek Consumer & Citizen Procedures (32 -> 60+)**
   - Add verified procedures (still `review_status = "draft_needs_legal_review"` until lawyer signs off!) for:
     - Maritime/ferry passenger rights (EU 1177/2010), rail/bus passenger rights
     - Tenancy/lease disputes & deposits (Greek Civil Code references)
     - Package travel (Directive (EU) 2015/2302)
     - Medical/patient rights & hospital complaints
     - Bank of Greece consumer supervision nuances (distinguished from HOBIS & Synigoros)
     - E-commerce geo-blocking, unfair contract terms, debt-collection harassment (Law 3758/2009)
   - Add matching bilingual claim templates in [data/templates/templates.json](../data/templates/templates.json) and graph edges in [data/procedures/edges.json](../data/procedures/edges.json).
6. **Multi-Step Escalation Planner & Full Timeline UI (Pro)**
   - Surface `escalates_to`, `alternative_to`, and `conflicts_with` graph edges directly in `CaseDetailDialog` so users can visually see Step 1 -> Step 2 (e.g., Merchant -> Ombudsman vs MyKataggelies, Telecom -> EETT, Airline -> HCAA).
   - Add full timeline event creation/editing & protocol attachment receipt linking.
7. **Accessibility (WCAG AA) & UX Audit**
   - Ensure full TalkBack `contentDescription` labels in Greek & English, 48dp minimum touch targets, dynamic font-scaling resilience, dark mode contrast audit.
8. **Full Export Packet (ZIP)**
   - Add ZIP packet exporter combining: formatted PDF, redacted evidence copies, JSON case summary, plain-text checklist, and EU AI Act Art. 50 origin manifest.

### Phase 3 — Optional On-Device Local AI (P2 — Post-v1.0 Only)

9. **Model Evaluation Gate (do NOT enable before passing all checks)**
   - Re-check candidate models released in the last 60 days prior to release. Verify weights, tokenizer, quantization, and redistribution licenses against [licenses/license-policy.json](../licenses/license-policy.json).
   - Implement optional Android NDK spike for `llama.cpp` (MIT) behind `LocalInferenceEngine` interface in `packages/inference/`.
   - Profile on physical **4 / 6 / 8 / 12 GB RAM** Android devices following [tests/device/DEVICE_PROFILING_PROTOCOL.md](../tests/device/DEVICE_PROFILING_PROTOCOL.md) (cold/warm start, peak RSS, TTFT, p50/p95 latency, tokens/s, thermal throttling, 20–30 consecutive cases, 0 OOM).
   - Keep `deterministic_fallback` always available; enforce `CitationValidator` and strict `AI_EXTRACTED_UNCONFIRMED` vs `USER_CONFIRMED` separation.
10. **Expand GreekRightsBench & Red-Team Suite**
    - Expand [tests/golden/golden_cases.json](../tests/golden/golden_cases.json) from 224 seed cases to **≥2,000 stratified, independently reviewed scenarios** (EL, EN, Greeklish, typos, ambiguous jurisdiction, OCR noise, deadline edge cases, conflicts).
    - Add AI red-team fixtures (prompt injection inside PDFs, spoofed recipient instructions, fake statutory citations, sensitive third-party PII).

### Phase 4 — Legal Review, Security Signing & Google Play Launch (P3)

11. **Owner & Legal Gates (Blocked on Human Action)**
    - Switch `MyRightsGR` to **Private**.
    - Replace all `[LEGAL_ENTITY_OR_OWNER_NAME]`, `[REGISTERED_ADDRESS]`, `[LEGAL_CONTACT_EMAIL]`, and `[SECURITY_CONTACT_EMAIL]` placeholders.
    - Obtain qualified Greek attorney sign-off on all catalog rules, deadlines, `LICENSE`, `EULA_EL.md`, `EULA_EN.md`, `PRIVACY_POLICY_EL_EN.md`, GDPR DPIA screening, and EU AI Act Art. 50 assessment.
    - Complete remaining UNIQUE-01 checks (Product Hunt, CORDIS, Espacenet).
12. **Release Signing & Play Console Submission**
    - Generate offline Android upload/release keystore (never commit!) and offline Ed25519 catalog-signing keypair (pin public key in `CatalogRepository.kt`).
    - Configure `myrights_pro_lifetime` SKU in Google Play Console, Data Safety form (zero data collected), tax/VAT compliance, and closed beta testing (20 citizens + 5 domain experts per spec B/19).

---

## Standard Verification Commands (Run Before Every Push to `main`)

```powershell
python tools/catalog_build/build_catalog.py --verify-only
python tools/ingest/check_sources.py
python tools/benchmark/run_bench.py
python tools/compliance/generate_sbom.py
python tools/compliance/check_all.py

# Gradle (set JAVA_HOME to JDK 17 and ANDROID_HOME to Android SDK)
gradlew :packages:domain:test :packages:rules:test :packages:retrieval:test :packages:adapters:test :packages:inference:test :apps:android:app:assembleDebug --no-daemon
```
