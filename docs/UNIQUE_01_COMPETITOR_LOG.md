# UNIQUE-01 Competitor & Differentiation Log

> **Policy (PDF A1):** *"Unknown does not mean no."* This log records verified findings through **2026-12-27** and marks unchecked channels transparently. Do **not** claim "world's first" or "guaranteed unique in Greece" until every channel below is audited directly.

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
| **Product Hunt** | [AirKaren](https://www.producthunt.com/products/airkaren) | The listing describes automated flight claims and follow-up with customer service | Flights | Unknown | Unknown | Unknown | Listing checked 2026-12-27 |
| **Product Hunt** | [ClaimCompass](https://www.producthunt.com/products/claimcompass) | Delayed and cancelled flight claims | Flights | Unknown | Unknown | Unknown | Listing checked 2026-12-27 |
| **CORDIS** | [MULTIDOOR](https://cordis.europa.eu/project/id/101069186) | Intake and recommendations for resolving disputes using information supplied by litigants | Research | Unknown | Unknown | Unknown | Objective checked 2026-12-27 |
| **CORDIS** | [DRA](https://cordis.europa.eu/project/id/101044195) | Research on access to justice and automation of dispute resolution | Research | Unknown | Unknown | Unknown | Objective checked 2026-12-27 |
| **Espacenet** | [Complaint resolution title search](https://worldwide.espacenet.com/patent/search?q=ti%3D%22complaint%20resolution%22) | Five result groups. See the two abstracts reviewed below | Unknown | Unknown | Unknown | Unknown | Direct check 2026-12-27 |

The consumer catalog points to the working government portal. Availability of a separate MyKataggelies app could not be confirmed. Legacy identifiers remain stable for saved cases.

These samples do not establish uniqueness, patent clearance or complete market coverage. Product descriptions and research objectives are evidence of stated scope only. The listings describe their own products. No test accounts or submissions were used.

## Patent sample on 27 December 2026

The worldwide Espacenet title query `ti="complaint resolution"` showed five result groups and twelve matching publications. Two US bibliographic records and abstracts were checked directly.

* [US2002010591A1, published 24 January 2002](https://worldwide.espacenet.com/patent/search/family/027394582/publication/US2002010591A1?q=ti%3D%22complaint%20resolution%22) describes preparing a merchant complaint and filing it through a service for registered users. This overlaps with complaint preparation. MyRightsGR has a local case folder and requires an explicit user handoff.
* [US11271796B2, published 8 March 2022](https://worldwide.espacenet.com/patent/search/family/080444528/publication/US11271796B2?q=ti%3D%22complaint%20resolution%22) concerns diagnosing wireless network problems using network and device information. MyRightsGR guides a subscriber through complaint steps without collecting network performance records.

A supplementary search for complaint handling found [EP1012766A4](https://patents.google.com/patent/EP1012766A4/en) describing a central system and remote terminals. These samples do not determine the scope, jurisdiction, enforceability or legal status of any claim. A freedom-to-operate opinion would require independent professional analysis.

## Target Differentiation Stack

**MyRightsGR / Δικαιώματα** targets the following capabilities in one offline-first Android app:
1. Cross-sector Greek & EU authority routing (42 directory entries, 61 draft procedures)
2. Deterministic 3-valued Rights Graph (`TRUE`/`FALSE`/`UNKNOWN`) with escalation & conflict edges
3. Source citations per claim + explicit unverified-deadline abstention
4. Local AES-256-GCM Evidence Vault + copy-safe redaction
5. Offline preview without a mandatory backend or cloud AI. Optional reporting builds follow the [consent policy](PRIVACY_AND_STORE_REVIEW.md).
6. Consent-hash-bound submission handoff state machine (`HANDOFF` ≠ `CONFIRMED`)
