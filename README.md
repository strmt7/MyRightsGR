# MyRightsGR / Δικαιώματα

**Proprietary commercial Android application for Greek consumer and citizen rights routing, case management, evidence vaulting, and verified official claim handoff.**

> **Notice:** This repository contains proprietary, all-rights-reserved commercial software. See [LICENSE](LICENSE) and [licenses/LICENSING.md](licenses/LICENSING.md). No rights are granted to copy, modify, redistribute, fork for reuse, or train AI models on this software.
>
> **Important legal disclaimer:** MyRightsGR / Δικαιώματα is a private informational and organizational software tool. It is **not** a law firm, does **not** provide legal advice, does **not** represent users, and is **not** affiliated with or operated by any Greek or EU government agency. In immediate danger, call **112**.

## Languages & App Names

- **Greek (default):** `Δικαιώματα`
- **English:** `MyRightsGR`

## Core Architecture (Local-First, Zero Infrastructure Cost)

Built strictly on the design specification *ΔΙΚΑΙΩΜΑ ΜΟΥ | v4.0* with zero mandatory backend, zero paid APIs, zero user accounts, and zero telemetry:

- **Deterministic Rights Graph Engine (`packages/rules`)** with 3-valued logic (`TRUE`, `FALSE`, `UNKNOWN`), cycle detection, conflict checks, and abstention when critical facts are missing.
- **Verified Bilingual Catalog (`data/`)** covering 18 Greek & EU authorities, 32+ procedures, legal citations, deadlines, exclusions, capability matrices, and 15+ bilingual claim templates.
- **Greek & Greeklish Retrieval (`packages/retrieval`)** with tonos-insensitive normalization, Greeklish transliteration, BM25 scoring, and RRF fusion hook for future local embeddings.
- **Safe Submission Handoff (`packages/adapters`)** with strict domain allowlisting, SHA-256 consent token binding, and explicit state machine (`DRAFT → NEEDS_INFO → READY → APPROVED → HANDOFF → CONFIRMED / UNKNOWN / FAILED`).
- **On-Device Inference Interface (`packages/inference`)** defaulting to a 100% deterministic non-AI engine, with strict citation validation, device RAM tier profiling, and `model_registry.json` gating for future local SLMs.
- **Native Android App (`apps/android`)** using Kotlin, Jetpack Compose, Material 3, Android Keystore AES-256-GCM encryption, `PdfDocument` export (with EU AI Act Art. 50 origin metadata), `WorkManager` local reminders, Ed25519 signed catalog import, and Google Play Billing Library 9.2.1 (`myrights_pro_lifetime` one-time unlock).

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
data/authorities/      Verified Greek & EU authorities catalog (EL/EN)
data/procedures/       Verified procedures, 3-valued rules, and graph edges (EL/EN)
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

## Status & Pre-Launch Gates

This repository implements the complete software architecture, core engines, Android app, bilingual catalog, tooling, and compliance documentation. **Public release remains blocked** until the owner completes the manual gates tracked in [docs/OPEN_DECISIONS.md](docs/OPEN_DECISIONS.md) and [docs/RELEASE_CHECKLIST.md](docs/RELEASE_CHECKLIST.md):

- Independent qualified Greek legal review of all catalog rules, deadlines, EULA, Privacy Policy, and Terms of Service.
- Filling in the owner's legal entity / contact details (placeholders currently used to prevent any personal data leak).
- Converting the GitHub repository to **Private** (recommended for proprietary commercial source).
- Live Google Play Console setup (`myrights_pro_lifetime` SKU, app signing, Data Safety form, legal disclosures).
- Final UNIQUE-01 market verification & expansion of `tests/golden/` from initial 200+ seed scenarios to ≥2,000 lawyer-reviewed scenarios.
