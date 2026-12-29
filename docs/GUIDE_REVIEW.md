# Review of the offline guides

29 December 2026 · Catalogue 2026.12.29.1 · Engineering and editorial review. Independent legal and language decisions remain open.

## What readers can do

In the directory, open Sources. The guide view lists all 61 procedures without asking for case details. The time limit view lists 24 procedures with timing notes, including repeat guidance for later steps in the same dispute. Search accepts a subject, guide title or law number. These notes describe who must act, the relevant event and exceptions. They cannot establish an individual date. A missing note does not mean there is no deadline.

For each guide, compare its title, initial action, exceptions, evidence, next step or time limit, precise reading link and any template. Open the source in its own browser before acting. A source may be an explanatory document. The filing method, recipient, form, authentication and evidence must be verified separately. A guide remaining readable after expiry does not authorise a deadline or a submission. The app suppresses additional timing advice and follow-up instructions when the underlying review date passes.

### Following a guide

In chat, test a sequence with “Και μετά;”, “previous step”, “vima 3” and “όλα τα βήματα”. After asking for sources, check that the next step follows the one last shown. Edit a relative instruction and verify that it runs once from the previous position. Ask for a step outside the range, try a different procedure and check that alternatives remain separate. Open the references on an older reply and compare them with that step’s source IDs. Navigation must never complete a task or add an answer to a case.

Type a short answer while a question is visible, inspect the proposed choice and change it before confirming. Try “ne”, a sentence that includes a negation, a date that cannot exist and a message about immediate danger. A location cannot be inferred. Free text and generated replies must never be treated as confirmation.

Eight expanded guides contain 34 instructions. The tax and e-EFKA guides show the order of the steps. The neighbourhood and online crime guides show alternatives. Open the guide from the topic list, a matching result, a saved case for this catalogue or the assistant’s next-step control. Check that the service button sits under its instruction and that the full references are still available. A button opens only a fixed reading address. No answer or attachment goes with it.

* For [tax appeals](https://www.aade.gr/endikofaneis-prosfyges), compare [A.1165/2022](https://www.aade.gr/egkyklioi-kai-apofaseis/1165-22-11-2022) with the current Code and check the document certification requirements and filing receipt.
* For [e-EFKA administrative appeals](https://mitos.gov.gr/index.php/ΔΔ:Άσκηση_ενδικοφανούς_προσφυγής_κατά_Διοικητικής_Πράξης_του_e-ΕΦΚΑ), distinguish the issuing office from the local office lookup. Check the separate pension and lump-sum procedure and the decision itself. No form or time limit applies to every type of decision.
* For local problems, match building work, café seating, beach access, [regional environmental reporting](https://www.gov.gr/el/services/1000817/anaphora-kataggelia-gia-themata-periballontos-kai-klimatikes-allages) and [quiet hours](https://www.astynomia.gr/odigos-tou-politi/chrisimes-symvoules/diafores/poies-einai-oi-ores-koinis-isychias/) to their own sources. Check [Law 5305/2026, Article 19](https://api.et.gr/apiLAW/1/2026/5305/pdf#page=12) for the change to MyStreet.
* For [online crime](https://cybercrimeunit.gov.gr/instructions/), check the three named reporting services, steps for immediate financial loss and any separate requirement to attend or file a complaint.
* For a [phone or internet complaint](https://www.eett.gr/katanalotes/tilefonia-amp-diadiktyo/diacheirisi-kataggelion/), first check the written complaint, the unresolved issue and the unique provider reference. Compare the [EETT form](https://www.eett.gr/katanalotes/tilefonia-amp-diadiktyo/diacheirisi-kataggelion/ypovoli-kataggelias-gia-tilefonia-amp-diadiktyo/) with [Article 133](https://api.et.gr/apiLAW/1/2020/4727/pdf#page=78) on separate mediation.
* For [postal services](https://www.eett.gr/katanalotes/tachydromikes-ypiresies/diacheirisi-kataggelion/), confirm the time of the written complaint and the request to convene the carrier’s committee before recommending escalation. Check [Article 14](https://api.et.gr/apiLAW/1/2012/4053/pdf#page=8) and the [postal form](https://www.eett.gr/katanalotes/tachydromikes-ypiresies/diacheirisi-kataggelion/ypovoli-kataggelias-tachydromikon-ypiresion/). A request to the committee and receipt of its findings are different events.

The review digest covers the order, alternatives, per-step citations, link destinations and each translation. The builder checks unique steps and links and requires each link to have a citation in its own step. The Android importer checks the same relationships. Old packages without expanded steps use the concise follow-up. Stale instructions stay hidden. Run `SettingsJourneyTest#everyWalkthroughHasReadableStepsAndNamedLinksInAllLanguages` with `disposableVault=true` to test layout at double font scale and 244 dp of content width.

## Private law index

On an authorised evaluation device, go to **Directory → Sources → Laws**. At a large text size, open the selected filter to see the other choices. Enter a law number, a number and year, a year of publication or a date. A bare year can also match a law number. Add the law prefix to specify a number. The list is ordered by descending law number. Dates can be out of order. An issue may contain several laws starting on different pages.

Chat also accepts an explicit citation such as “Πού θα βρω τον ν. 2848/2000;”. Check issue A 237, dated 31 October 2000, PDF page 5 of 12. The previous law begins on page 1. The link opens the original Greek issue in an external viewer only on request. The viewer may ignore the page fragment. The lookup works offline. Opening the PDF may require Internet access. The app supplies only the fixed publication URL. It never includes the prompt or case details in that link.

This is a numerical publication index. It does not contain a full text search, translations of the statutes, later amendments or a decision about which law applies. Missing results can reflect the limited range, missing evidence or a different instrument. No result can add a confirmed fact, assign a recipient or set a deadline.

### Reproduce a private evaluation

1. Use a private archive with a contiguous checked register, dated publication records, page receipts and original PDFs. The [exporter](../tools/ingest/export_gazette.py) checks the selected range against the complete register, rehashes each distinct file and checks the database again. Supply the actual endpoints from that register. Choose a new output file outside both the archive and repository.
2. Run the following in a local shell with the indicated environment variables. Keep the local build outputs and configuration private.

```sh
python tools/ingest/export_gazette.py --archive "$ARCHIVE" --output "$INDEX" --first "$FIRST" --last "$LAST" --cutoff 2026-12-27
./gradlew --offline --max-workers=1 "-PmyrightsGazette=$INDEX" :apps:android:app:assembleDebug :apps:android:app:assembleDebugAndroidTest :apps:android:app:assembleAssistant :apps:android:app:bundleRelease
```

3. Use a disposable debug install with an empty vault. Run `SettingsJourneyTest#gazetteReadingStaysSeparateFromCaseFacts` with `disposableVault=true` and `gazetteFixture=true` only when the index includes the original 1997–2026 test references. Set `gazette1996=true` to check two additional second titles, [Law 2378 in A 36](https://api.et.gr/apiFEK/1/1996/36/pdf#page=4) and [Law 2433 in A 180](https://api.et.gr/apiFEK/1/1996/180/pdf#page=3), when that year is present. Verify wrong years, dates and multi-law issues. No browser launch is required for this test. Validate the original PDFs separately.
4. Check that the selected debug and assistant APKs contain exactly the supplied `assets/gazette.mrg`. Build again without the property and check that neither contains it. The release bundle must exclude it in both builds. A checksum detects transfer damage. It cannot certify authorship, legal accuracy, rights or currency.

The [official API](https://search.et.gr/el/ypiresia-api-fek/) documents access to issues. Review the [site terms](https://search.et.gr/el/oroi-xrisis/), rights in individual works and database reuse separately before any distribution or training. The private file contains numerical metadata and integrity digests only. Keep the original material, local index, paths, receipts and any device captures outside version control.

## Coverage checks

The catalogue contains 102 sources. Each guide must have a reading link, a cited legal text, an evidence list and a next step distinct from the opening summary. The build checks these requirements in Greek and English. The language tests check coverage of the additional five languages. A statute link may open the original publication. A reader still needs the version in force on the relevant date. In particular, the e-EFKA pension and lump-sum appeal procedure cannot establish the route for every other insurance decision.

The 27 December development check obtained HTTP 200 responses for 110 distinct HTTPS addresses across sources, authority pages and handoff links, counting page fragments once. It also checked the stored digests against 19 distinct Government Gazette PDFs. An HTTP response does not establish that a specific form is available, a PDF reader honors a page fragment, a site accepts a request or a legal interpretation is correct.

The category browser offers the guides even when answers are missing or no rule applies. Reading them never creates a case. Emergency help remains separate. When checking search, try a correct number and year, a reversed pair and numbers from different references in the same entry.

## Letters and external actions

A reviewed guide can offer a local letter only when its own template and cited sources pass review. An information-only guide has no electronic submission route. A user can still work on notes while a letter is unavailable. A published catalogue must pass independent review and signature checks before any of these letters can be relied on.

For the EETT forms, compare the live summary field and its current character limit with the case editor. The 29 December check found 1500 for phone and internet and 1000 for postal services. Each form accepted up to five supporting files of up to 2 MB each. Verify the form again at filing. The counter measures the selected text, or the full draft without a selection. Check multiline text and characters outside the basic multilingual plane. Copying an excerpt must preserve the letter for saving and export. Private notes can exceed the summary limit. No counter may appear for an expired, superseded or different form.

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
