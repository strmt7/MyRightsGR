# Threat Model, GDPR DPIA Screening & EU AI Act Assessment

## 1. Threat Model (per PDF A5 / B15 / B27)

| Threat | Mitigation Implemented | Residual Risk / Follow-Up |
| --- | --- | --- |
| Device theft / unauthorized disk access | Tink AES-256-GCM + Android Keystore MasterKey; `FLAG_SECURE` on at start and restored on pause, foreground capture preference stored locally, blocked by default | Physical unlock by attacker; OS device lock required |
| OS cloud backup leak of sensitive cases | `allowBackup="false"` + `dataExtractionRules` + `fullBackupContent` exclude all data | Check device transfers on each supported OS. Files saved to external providers follow their own backup policies. |
| Phishing / malicious redirect to fake authority | `DomainAllowlistValidator` enforces HTTPS, exact `official_domain`, blocks userInfo tricks & Taxisnet automation | Owner must keep `official_domain` entries reviewed |
| Duplicate filing on uncertain network outcome | `CaseState.UNKNOWN` forbids transition back to `HANDOFF`; manual reconciliation required | User must check email/portal before re-submitting |
| Unauthorized silent submission | `auto_submit_supported=false` enforced by catalog validator & `SubmissionSafetyGate`; SHA-256 `ConsentToken` | None |
| Tampered / downgraded catalog update | Ed25519 signature check + SHA-256 + byte-size + anti-rollback version check; fails closed with no pinned key | Owner must generate offline Ed25519 keypair before remote updates |
| Unverified / hallucinated legal citation or deadline | Deterministic engine default; `CitationValidator` blocks unknown IDs/URLs; `DeadlineCalculator` refuses unknown dates & unverified rules | Legal rules require qualified Greek lawyer review (`draft_needs_legal_review`) |
| Third-party data leak in evidence attachments | Copy-safe `RedactionDialog` burns opaque black rectangles into separate encrypted PNG copy | User remains responsible for reviewing attachments before sending |
| Prompt injection via PDF/text (future local AI) | Future SLM sandboxed with zero network/filesystem/credential access; `AI_EXTRACTED_UNCONFIRMED` separated from `USER_CONFIRMED` | Must run AI red-team suite before enabling any SLM |
| Supply-chain / copyleft contamination | Pinned versions in `libs.versions.toml`, `license-policy.json`, `check_all.py`, SPDX 2.3 SBOM | Re-audit full transitive Gradle lockfile before Play Store upload |
| Personal data leak in Git repo | `.gitleaks.toml` + `check_all.py` scan for personal names, emails, private keys, AMKA, local paths | Keep signing material and personal inputs outside Git. Review visibility and hosting costs with the publisher. |

## 2. GDPR / DPIA Screening (Regulation (EU) 2016/679)

- **Developer as Controller?** Because zero case data reaches the developer, developer processing is minimized to app distribution, customer support inquiries voluntarily sent by users, and Play Store aggregate billing reports. However, local processing does **not** automatically exempt an app from all GDPR obligations (PDF A5/B15).
- **Sensitive / Special Category Data (Art. 9):** Users may voluntarily store health/medical or legal-dispute attachments inside their encrypted local vault (e.g., private insurance or EFET food poisoning cases). Mitigations: local-only AES-256-GCM encryption, explicit minimization warnings, copy-safe redaction tool, zero telemetry, zero cloud backup, instant Delete All Data.
- **DPIA Screening (Art. 35):** Formal sign-off by a Greek data-protection specialist is recommended before public release, especially prior to enabling any optional on-device AI extraction of user documents.

## 3. EU AI Act Assessment (Regulation (EU) 2024/1689 — Article 50)

- **Effective status (Dec 2026):** Article 50 transparency obligations took effect **August 2, 2026** (transition ended December 2, 2026).
- **Current v1.0-alpha classification:** Uses a **deterministic rule engine** (`production_ai_enabled: false`) — no generative model runs in production.
- **Controls implemented proactively:**
  - Upfront disclosure during onboarding & Settings (`ai_act_notice`).
  - Clear labeling of every draft as `DETERMINISTIC_TEMPLATE` (vs future `AI_ASSISTED_VERIFIED`).
  - Machine-readable origin tag embedded in exported PDFs (`x-myrightsgr-origin: DETERMINISTIC_TEMPLATE | catalog=... | EU AI Act 2024/1689 Art.50`).
  - When/if an optional on-device SLM is enabled in a future release, Article 50(1) upfront AI-interaction notice and Article 50(2) machine-readable marking are already wired into `OriginMetadata` and the UI.
- **High-risk check (Annex III):** Consumer self-help / organizational routing tool is **not** intended for judicial authorities interpreting law in court proceedings. Formal intended-purpose legal review remains required before commercial launch.
