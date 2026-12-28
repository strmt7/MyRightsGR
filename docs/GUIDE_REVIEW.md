# Review of the offline guides

27 December 2026 · Catalogue 2026.12.27.6 · Engineering and editorial review. Independent legal and language decisions remain open.

## What readers can do

In the directory, open Sources. The guide view lists all 61 procedures without asking for case details. The time limit view lists 24 procedures with timing notes, including repeat guidance for later steps in the same dispute. Search accepts a subject, guide title or law number. These notes describe who must act, the relevant event and exceptions. They cannot establish an individual date. A missing note does not mean there is no deadline.

For each guide, compare its title, initial action, exceptions, evidence, next step or time limit, precise reading link and any template. Open the source in its own browser before acting. A source may be an explanatory document. The filing method, recipient, form, authentication and evidence must be verified separately. A guide remaining readable after expiry does not authorise a deadline or a submission. The app suppresses additional timing advice and follow-up instructions when the underlying review date passes.

## Coverage checks

The catalogue contains 89 sources. Each guide must have a reading link, a cited legal text, an evidence list and a next step distinct from the opening summary. The build checks these requirements in Greek and English. The language tests check coverage of the additional five languages. A statute link may open the original publication. A reader still needs the version in force on the relevant date. In particular, the e-EFKA pension and lump-sum appeal procedure cannot establish the route for every other insurance decision.

The 27 December development check obtained HTTP 200 responses for 110 distinct HTTPS addresses across sources, authority pages and handoff links, counting page fragments once. It also checked the stored digests against 19 distinct Government Gazette PDFs. An HTTP response does not establish that a specific form is available, a PDF reader honors a page fragment, a site accepts a request or a legal interpretation is correct.

The category browser offers the guides even when answers are missing or no rule applies. Reading them never creates a case. Emergency help remains separate. When checking search, try a correct number and year, a reversed pair and numbers from different references in the same entry.

## Letters and external actions

A reviewed guide can offer a local letter only when its own template and cited sources pass review. An information-only guide has no electronic submission route. A user can still work on notes while a letter is unavailable. A published catalogue must pass independent review and signature checks before any of these letters can be relied on.

For each language compare the letter and subject with the guide, recipient, actual role of the sender and intended remedy. The test suite fills the fields with artificial values and removes each one in turn. It also checks field labels left in a saved draft after a language change. The editor flags unfinished fields and blocks email until they are addressed. The user can save a work in progress. A browser action opens a website without sending the draft. Neither action establishes that a complaint was filed.

## Findings to reconcile with a qualified reviewer

| Topic | What changed and what to verify |
| --- | --- |
| Withdrawal | [Law 4933/2022, Articles 3ε through 3ιβ of the consumer law](https://api.et.gr/apiLAW/1/2022/4933/pdf#page=15) distinguishes the ordinary 14 days from 30 for specified sales visits and excursions. Check separate deliveries, recurring supplies, missing information, exceptions, service completion and digital supply. [Law 5317/2026, Article 69](https://api.et.gr/apiLAW/1/2026/5317/pdf#page=63) adds an online route. Keep the dated acknowledgement. |
| Faulty goods | [Civil Code Articles 545 and 554–555](https://api.et.gr/apiLAW/1/2022/4967/pdf#page=13) address early defects, remedies and limitation. Check a significant defect, prompt notification, any pause or interruption and ongoing digital supply. [Article 102](https://api.et.gr/apiLAW/1/2026/5317/pdf#page=91) and [Article 143(3)](https://api.et.gr/apiLAW/1/2026/5317/pdf#page=122) require checking both contract date and choice of repair. A commercial warranty is separate. |
| Tax and social insurance | [Tax Procedure Code Article 72(1)](https://api.et.gr/apiLAW/1/2024/5104/pdf#page=44) and the [AADE service](https://www.aade.gr/endikofaneis-prosfyges) require attention to the issuing service, formal service or omission, residence, the August pause and exclusions. Verify the decision, method of notification and filing instructions separately for e-EFKA. No generic petition for either appeal. |
| Data rights and insurance | Check [which data complaint applies](https://www.dpa.gr/el/polites/katagelia_stin_arxi). An unsatisfactory response and a missed response period are different events. Distinguish the [insurer’s response](https://www.bankofgreece.gr/kiries-leitourgies/epopteia/epopteia-idiwtikhs-asfalishs/kataggelies-aitiaseis-idiwtikh-asfalish), the [Consumer Ombudsman](https://www.synigoroskatanaloti.gr/el/ypoboli-anaforas) and the insurance claim itself. |
| Transport | Compare the operator, ticket issuer and terminal operator for [ferry complaints](https://passengersynanp.yna.gov.gr/parapona/). Check the incident date for [rail](https://europa.eu/youreurope/citizens/travel/passenger-rights/rail/) and scheduled service for [coach](https://europa.eu/youreurope/citizens/travel/passenger-rights/bus-and-coach/index_en.htm). Confirm coverage, exemptions and any separate compensation or court period. Check carrier and territorial competence for [aviation](https://hcaa.gov.gr/el/diadikasia-ypobolis-kataggelias). |
| Local services | Separate [MyStreet](https://www.gov.gr/el/services/1001898/mystreet-app), [MyCoast](https://www.gov.gr/el/services/1001693/mycoast-app), planning and other local offices. The [EYATH example](https://www.eyath.gr/sychnes-erotiseis/) applies only to its service area. Check the supplier before using [MyRAAEY](https://my.rae.gr/) and distinguish the mediation step. |
| Scope across all other topics | Check the exact facts for each remedy. Verify first contact, standing, exclusions, location, escalation and what the institution can actually decide. Recheck all relationships, legal references and letters, including those for telecoms, parcels, health, housing, employment, banking, debts, unfair terms, package travel, cross-border purchases and emergency help. |

## Evidence and limits

- With a local LawsGR collection, run `python tools/ingest/check_sources.py --archive PATH`. The checker opens the index read-only, hashes each pinned PDF once and checks the target page against an in-range official record. A matching Gazette issue can stand in for the law endpoint when its printed heading and hash agree. Read the actual page, including any scans, and check subsequent amendments. The index alone cannot establish what the page says.
- For a separate evidence folder, use `python tools/ingest/check_sources.py --evidence-dir PATH` with privately retained files named `fek-NUMBER.pdf`. The offline check cannot establish reachability, current consolidation or legal applicability. EUR-Lex can require browser verification. Check the actual content, official destination and any new amendments before relying on a page.
- The [review reader](LAUNCH_EVIDENCE.md) binds the review copy to a committed revision. Retain the actual reviewer decisions, dates, scope and evidence privately. A changed text, form, destination, law or SDK needs a fresh review of its effects. Related guide IDs may describe the old rule for compatibility with existing cases.
- Coverage checks compare locale keys, numbers, field markers and official identifiers. Targeted wording checks protect warnings concerning third parties and medical data. These tests cannot assess legal meaning or idiomatic language. Have reviewers check the seven languages in context, including speech, exclusions, recipient names and exported drafts. Never mark a record reviewed merely because tests pass.

## Before offering Pro

Review the [Greek](../licenses/EULA_EL.md) and [English](../licenses/EULA_EN.md) terms, the seven short purchase disclosures and the real Play checkout together. Confirm seller and publisher roles in each territory, identity, contact channels, taxes, price, device requirements, support period, updates, complaints, remedies, applicable law and jurisdiction. Verify the actual receipt, model withdrawal form, online withdrawal function where required and durable confirmation. Do not rely on early loss of withdrawal without evidence of every condition. Check [Rome I Article 6](https://eur-lex.europa.eu/eli/reg/2008/593/2008-07-24/eng) and [Brussels I bis Articles 17–19](https://eur-lex.europa.eu/eli/reg/2012/1215/2015-02-26/eng).

Confirm the actual [data flows](PRIVACY_AND_STORE_REVIEW.md), controller roles, necessity of each operation, lawful bases, special categories, criminal-offence data, children, retention, rights handling, recipients and any transfers or safeguards before publishing the notice. Assess [terminal storage](https://www.dpa.gr/el/cookies/plirofories/whatis_cookies) separately from the GDPR basis. Keep optional diagnostics opt-in. The local preview has no Firebase project. No test establishes store approval, legal sign-off or approval of a publisher identity.
