# Licensing Governance (`MyRightsGR / Δικαιώματα`)

> **Status:** Proprietary. Only the owner may exploit original material commercially. No public source licence.
> **Important:** Owner placeholders (`[LEGAL_ENTITY_OR_OWNER_NAME]`, `[LEGAL_CONTACT_EMAIL]`, `[REGISTERED_ADDRESS]`) must be populated and reviewed by a qualified Greek IP/commercial attorney prior to public launch.

## 1. Ownership Matrix

| Scope | Owner / License | Redistribution | Commercial Use |
| --- | --- | --- | --- |
| Original source code (`apps/`, `packages/`, `tools/`) | `[LEGAL_ENTITY_OR_OWNER_NAME]` — Proprietary (`LICENSE`) | Prohibited | Owner only |
| Original catalog rules, summaries, graph edges (`data/`) | `[LEGAL_ENTITY_OR_OWNER_NAME]` — Proprietary (`LICENSE`) (protected expression and qualifying database rights) | Prohibited | Owner only |
| Original bilingual letter templates (`data/templates/`) | `[LEGAL_ENTITY_OR_OWNER_NAME]` — Proprietary (`LICENSE`) | Prohibited | Owner only |
| Original tests & benchmarks (`tests/golden/`, `tests/device/`) | `[LEGAL_ENTITY_OR_OWNER_NAME]` — Proprietary (`LICENSE`) | Prohibited | Owner only |
| Compiled Android app distributed via Google Play | End-User License Agreement (`EULA_EN.md` / `EULA_EL.md`) | Prohibited | Owner only |
| Third-party runtime SDKs & libraries | Governed by their own licenses (`THIRD_PARTY_NOTICES.md`) | Per upstream license | Check each upstream grant |
| Official government URLs & statutory citations | Public facts/references only — no verbatim CC-BY-SA copying | Link-only | Allowed (factual reference) |

## 2. Why Source Catalog Avoids Copying Verbatim Mitos Text

Greek National Registry of Administrative Procedures (`mitos.gov.gr`) content may carry ShareAlike licensing terms (such as CC-BY-SA). To prevent copyleft/ShareAlike contamination of our proprietary commercial catalog:

- We **do not copy verbatim descriptions** from Mitos or other CC-BY-SA sources into `data/`.
- We author **original factual summaries, structured predicates, and checklists** in Greek and English, citing primary statutory identifiers and linking directly to the official authority URLs (`reuse_status = "original_summary_link_only"`).
- Any future dataset or external text requires an explicit license entry in `data/sources/` and approval in `licenses/license-policy.json`.

## 3. Repository access

Public visibility permits viewing and forking under applicable platform terms.
The repository grants no commercial or private source licence. The separate
end-user terms cover personal use of authorized binaries and correspondence.
This notice does not change rights independently granted under applicable law,
third-party licences, platform terms or earlier agreements.

## 4. Copyleft & Commercial Restriction Policy

See [license-policy.json](license-policy.json). Automated gate `tools/compliance/check_licenses.py` blocks:
- Strong/weak copyleft: `GPL-*`, `AGPL-*`, `LGPL-*`, `MPL-*`, `EUPL-*`, `CC-BY-SA-*`
- Commercial-hostile/restricted: `SSPL-*`, `BSL-*`, `CC-BY-NC-*`, `CC-BY-ND-*`, `RESEARCH-ONLY`, `UNKNOWN`, `PROPRIETARY-THIRD-PARTY` (except explicitly approved platform SDKs such as `Google-Play-Billing-SDK` under the Android SDK License Agreement).

Private evaluations have a separate [inventory](evaluation-metadata.json) and [Play SDK review](GOOGLE_SDK_REVIEW.md#on-demand-installation-in-private-evaluations). Their inclusion in a test bundle gives no production approval or right to relicense an upstream work.

## 5. End-User Legal Documents

- [Greek EULA & Terms (DRAFT)](EULA_EL.md)
- [English EULA & Terms (DRAFT)](EULA_EN.md)
- [Third-Party Notices](THIRD_PARTY_NOTICES.md)
