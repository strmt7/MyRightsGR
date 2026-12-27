# AGENTS.md — MyRightsGR / Δικαιώματα

## Non-Negotiable Principles

1. **Zero mandatory infrastructure cost.** No backend servers, no paid APIs, no freemium APIs with forced payment, no user accounts, no advertising or product analytics, no cloud inference, no cloud backup of user cases.
2. **100% proprietary commercial ownership.** The owner reserves all rights (see `LICENSE` and `licenses/LICENSING.md`). Do not add GPL, AGPL, LGPL, MPL, SSPL, BSL, NC, research-only, or unknown-license runtime dependencies or verbatim share-alike (e.g., CC-BY-SA) data.
3. **Zero personal data leaks.** Never commit real names, personal emails, phone numbers, AFM/AMKA, signing keys, local user paths, or real consumer complaints. Use placeholders such as `[LEGAL_ENTITY_OR_OWNER_NAME]` and `[LEGAL_CONTACT_EMAIL]` until the owner supplies approved public business details.
4. **Abstain rather than hallucinate.** Use 3-valued logic (`TRUE`, `FALSE`, `UNKNOWN`). Every routing result, deadline, and drafted claim must cite verified `source_id` / `rule_id` / `procedure_id` entries. Unknown dates or unverified rules never produce fabricated deadlines.
5. **Explicit human consent before handoff.** Consent is bound to a SHA-256 hash of recipient + body + attachments + `catalog_version`. Browser or email client launch never marks a case as submitted. `UNKNOWN` delivery state never auto-retries. Never automate Taxisnet, MFA, or CAPTCHA.
6. **Legal & AI Act transparency.** Not a lawyer, not legal advice, not a government service. Always show 112/emergency info in urgent situations. Comply with EU AI Act Regulation (EU) 2024/1689 Art. 50 transparency and machine-readable origin metadata.
7. **GitHub discipline.** Use only the official `gh` CLI connector for GitHub operations. Do not invent commit author identities. Do not change repository visibility, push to `main`, create releases, or open issues without explicit owner approval.
8. **AI agents cannot self-approve legal rules.** All catalog rules with real legal effect require qualified Greek legal review before public release (`review_status = "reviewed"`).

## Diagnostics boundary

Use Android vitals through Play Console under the device owner's platform choice. The only permitted in-app reporting service is optional Firebase Crashlytics on the no-billing Spark plan. The default preview must have no direct Internet permission, no Firebase initialization and no cloud credentials. Only the explicitly configured release may connect after separate, informed, revocable opt-in. Keep SDK auto-start, automatic collection, Analytics, breadcrumbs and Sessions off. Never add custom data, user identifiers, case details, transcripts, attachments or logs. Never use user content to train a model. Local support exports remain user-controlled and independent of both crash channels.

Keep the Firebase project file outside Git. Do not create a project, enable billing, upload mappings or transfer data without owner approval. Require a release-specific privacy and terms review, a verified consent flow and disposable end-to-end testing before distribution. See [the launch checks](docs/PRIVACY_AND_STORE_REVIEW.md).

## Choosing a workflow

Research, search and writing aids are optional. Choose tools that fit the task and
confirm findings in the relevant source, tests or built app. If a helper is
unavailable, use another method and explain any material gap. Keep local evidence,
other repositories and personal paths out of commits. The owner authorizes
development on main only through the official GitHub CLI. This does not authorize
a public release, visibility changes or standing permission to rewrite history.

## Verification Commands

- Python schema/catalog/compliance/golden checks:
  - `python tools/compliance/check_all.py`
  - `python tools/catalog_build/build_catalog.py --verify-only`
  - `python tools/benchmark/run_bench.py`
- Kotlin core & Android build/tests (from repo root):
  - `gradlew :packages:domain:test :packages:rules:test :packages:retrieval:test :packages:adapters:test :packages:inference:test`
  - `gradlew :apps:android:app:testDebugUnitTest`
  - `gradlew :apps:android:app:assembleDebug`

## Truthful Reporting

Distinguish verified facts from drafts/interpretations. Never claim a check passed unless it actually ran and exited 0. Never invent benchmark scores, legal approvals, or competitor uniqueness claims.
