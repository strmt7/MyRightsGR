# UNIQUE-01 Competitor & Differentiation Log

> **Policy (PDF A1):** *"Unknown does not mean no."* This log records verified findings through **2026-12-26** and marks unchecked channels transparently. Do **not** claim "world's first" or "guaranteed unique in Greece" until every channel below is audited directly.

| Product / Platform | URL | Scope Observed | Cross-Sector GR Routing | Rights Graph / 3-Valued Logic | Evidence Vault + Redaction | Local-First / Zero Cloud | Status |
| --- | --- | --- | :---: | :---: | :---: | :---: | --- |
| **Greek consumer complaints portal** | [Gov.gr service description](https://www.gov.gr/el/services/1001930/kataggelia-katanalote) · [Service](https://kataggelies.mindev.gov.gr/) | Official online consumer reporting, including anonymous reports | Consumer matters | Unknown | Unknown | Web portal | Checked 2026-12-26 |
| **HDPA Assistant (ΑΠΔΠΧ)** | `https://www.dpa.gr/` | Official GDPR complaint eligibility & required-info assistant | No (GDPR only) | Partial (GDPR only) | No | No (web portal) | Referenced in spec v4.0 |
| **Mitos (ΕΜΔΔ)** | `https://mitos.gov.gr/` | National registry of administrative procedures + `/v1` JSON API (requires API key via email) | Reference registry | No | No | No (gov portal) | Verified via web search (2026-12-24) |
| **EKPOIZO** | `https://www.ekpizo.gr/` | Consumer NGO providing guidance & legal support to members | Consumer focus | No | No | N/A | Verified via web search (2026-12-24) |
| **DoNotPay** | Play / App Store | General complaint drafting/forwarding (English-focused; Greek not confirmed on App Store) | Overlap in concept | Unknown | Unknown | No (cloud) | Referenced in spec v4.0 |
| **Product Hunt** | [DoNotPay](https://www.producthunt.com/products/donotpay) | Related consumer automation listing | Unknown | Unknown | Unknown | Unknown | Sample checked 2026-12-26 |
| **CORDIS** | [NEMESIS](https://cordis.europa.eu/project/id/890793) | Research on online dispute resolution | Unknown | Unknown | Unknown | Unknown | Sample checked 2026-12-26 |
| **Product Hunt** | [Sincerely Karen](https://www.producthunt.com/products/sincerely-karen-complaint-generator) | Advertises AI complaint drafting | Unknown | Unknown | Unknown | Unknown | Listing checked 2026-12-26 |
| **CORDIS** | [CCFORM](https://cordis.europa.eu/project/id/IST-2001-34908) | European project on multilingual complaint forms and resolution workflows | Unknown | Unknown | Unknown | Unknown | Project description checked 2026-12-26 |
| **Espacenet** | [Patent search](https://worldwide.espacenet.com/) | Search for consumer complaints was inaccessible on 2026-12-26 | Unknown | Unknown | Unknown | Unknown | Pending direct check |

The consumer catalog points to the working government portal. Availability of a separate MyKataggelies app could not be confirmed. Legacy identifiers remain stable for saved cases.

These samples do not establish uniqueness, patent clearance or complete market coverage. Product descriptions and research objectives are evidence of stated scope only. Complete the Espacenet check separately and record search terms, jurisdictions, dates and relevant publications.

## Target Differentiation Stack

**MyRightsGR / Δικαιώματα** targets the following capabilities in one offline-first Greek/English Android app:
1. Cross-sector Greek & EU authority routing (28 directory entries, 61 draft procedures)
2. Deterministic 3-valued Rights Graph (`TRUE`/`FALSE`/`UNKNOWN`) with escalation & conflict edges
3. Source citations per claim + explicit unverified-deadline abstention
4. Local AES-256-GCM Evidence Vault + copy-safe redaction
5. Zero mandatory backend / zero cloud AI / zero telemetry / no `INTERNET` permission
6. Consent-hash-bound submission handoff state machine (`HANDOFF` ≠ `CONFIRMED`)
