# Threat Model, GDPR DPIA Screening & EU AI Act Assessment

## 1. Threat Model (per PDF A5 / B15 / B27)

| Threat | Mitigation Implemented | Residual Risk / Follow-Up |
| --- | --- | --- |
| Device theft or disk access | The vault uses Tink AES-256-GCM with an Android Keystore master key. | Use a device lock. [Hardware protection](https://developer.android.com/privacy-and-security/keystore) depends on the device. Exports follow the destination’s controls. |
| Screen capture | Foreground captures are blocked by default. The activity restores `FLAG_SECURE` on pause and tracks open dialogs. | A previously allowed frame can remain visible during a transition. [Check real devices](ANDROID_REVIEW.md#customisation-and-conversation-checks) and avoid claims of universal protection. |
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

### Conversation boundaries

A warning can interrupt an attempted chat message or edit before it joins the conversation or reaches inference. The warning offers independent fraud and banking guides. Immediate danger takes priority. A blocked edit must preserve the earlier message and confirmed answers. Asking who received a draft cannot set delivery status or create a case event.

This is a language filter for common passwords, PINs and verification codes. It may miss unlabeled values, unfamiliar wording and other personal data. It may also interrupt a legitimate description of fraud. It cannot retract input from the keyboard, clipboard, accessibility or speech providers, guarantee memory erasure, or protect unrelated forms. Review both missed disclosures and false alarms with synthetic examples. Never collect actual blocked text for that review.

## 2. GDPR / DPIA Screening (Regulation (EU) 2016/679)

See the [data flows and publication review](PRIVACY_AND_STORE_REVIEW.md). The publisher must assess each purpose, the roles of the platform and any service providers, and risks from sensitive cases, voice, support and exported copies. The app does not upload case records. Local processing can still create legal duties. The assessment of whether a DPIA is required remains open. Erasing a case cannot recall exports, screen captures or any information already shared outside the app.

## 3. EU AI Act Assessment (Regulation (EU) 2024/1689 — Article 50)

- Check timing and exceptions against the [Commission guidance](https://digital-strategy.ec.europa.eu/en/faqs/transparency-obligations-under-article-50-ai-act) and the precise product made available.
- **Current v1.0-alpha classification:** Uses a **deterministic rule engine** (`production_ai_enabled: false`) — no generative model runs in production.
- **Controls implemented proactively:**
  - Upfront disclosure during onboarding & Settings (`ai_act_notice`).
  - Clear labeling of every draft as `DETERMINISTIC_TEMPLATE` (vs future `AI_ASSISTED_VERIFIED`).
  - Machine-readable origin tag embedded in exported PDFs (`x-myrightsgr-origin: DETERMINISTIC_TEMPLATE | catalog=... | EU AI Act 2024/1689 Art.50`).
  - The offline assistant test build identifies AI in the import screen, conversation and generated turns. Its in-memory turn records distinguish the generating model from user and guide text. They are excluded from cases, exports, crash reports and handoff. The local file picker requests a device file, the private copy is excluded from backup and the native cache is removed with the model. The user retains the original file.
  - Before distributing a generative assistant, review Article 50 for each operator, the interaction notice, actual outputs, marking, accessibility and potential exceptions. Test the final files independently.
- **High-risk check (Annex III):** Consumer self-help / organizational routing tool is **not** intended for judicial authorities interpreting law in court proceedings. Formal intended-purpose legal review remains required before commercial launch.
