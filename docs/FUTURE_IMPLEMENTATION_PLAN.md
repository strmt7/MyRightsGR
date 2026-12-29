# Implementation and release plan

## Deployment decision on 28 December 2026

**Internal preview only. Public distribution is blocked.** The [audited revision](https://github.com/strmt7/MyRightsGR/commit/b3ddb60058ca45f7a4f64a03dc841670b5a8e09303163ab5e36b60682a991031) passed local packaging checks for the assistant APK and release AAB. All three Android lint variants reported no issues. The same AAB failed the production check with 15 findings. That count includes six documents awaiting publisher details. It excludes device, language, store, AI and coverage decisions. Treat it as a list of failed checks, never as a percentage of work remaining.

| Build or data | Verified at this revision | Consequence |
| --- | --- | --- |
| Android | `gr.myrights.app` version `1.0.0-alpha.4`, code 4, minimum API 26, target 37. The active target exceeds the current [Play minimum](https://developer.android.com/google/play/requirements/target-sdk). | Keep the alpha label until qualification. Rebuild, sign and repeat verification for the final source and actual distribution variant. |
| Assistant APK | Test-signed, separate model import, no direct Internet permission. Earlier debug builds demonstrated multi-turn generation on an emulator. This private preview also includes the numerical Gazette index. | Useful for controlled evaluation. Do not distribute the test key or advertise a production chatbot. |
| Release AAB | Unsigned. The [release runtime](../apps/android/app/src/release/java/gr/myrights/app/ui/AssistantProvider.kt) disables generation. The ordinary build excludes cloud reporting. | This artifact cannot deliver the requested assistant. Keep the guided fallback while qualifying the conversational release. |
| Catalog `2026.12.27.6` | 89 sources, 61 procedures in 24 categories and 50 templates. **Zero of these 200 records have recorded review.** There are 42 directory entries under 31 headings, plus 27 relationships. | Draft guides and private preparation are available. [ReviewPolicy](../packages/rules/src/main/kotlin/gr/myrights/rules/ReviewPolicy.kt) withholds reviewed letters, formal handoff and calculated reminders. |
| Time limits | All 24 rules are unverified. Five use days, 13 months and six years. 88 sources and 60 procedures are due for review on 24 January 2027. The package expires on 27 March 2027 at 00:00 UTC. | Recheck before those dates. A later package expiry cannot extend an individual review. Never approximate months or years as days. |
| Evidence | 332 synthetic cases replay 112 distinct confirmed fact sets. Five additional locale dictionaries each contain 1,343 entries. | These counts measure fixture and key coverage. They cannot establish legal accuracy or natural wording. |

The full target includes a conversational assistant, multilingual legal research and a maintained archive through **27 December 2026**. A guide-only launch would change that scope and needs a separate owner decision. No public release date is committed. A date depends on legal and language review, source coverage, physical device results and the publisher's Play account. Keep internal testing available while that work proceeds.

### Critical path

The [checklist](RELEASE_CHECKLIST.md) has 33 open items at this audit, including conditional items for optional builds. The checks overlap and differ in scope. For planning, allow months for the full product. A narrower launch would still need weeks of review, device and store work. Neither estimate is a commitment. The archive has no defensible completion date yet.

| Start now | Exit condition | What depends on it |
| --- | --- | --- |
| Publisher decisions and legal review | Approved identity, terms, support and reporting channels, distribution rights, reviewed content and public policy | Final text, signed catalog, Play declarations and a production assistant |
| Engineering and language review | Verified guide destinations, multilingual corrections, timing rules, independent assistant trials and a tested fallback | A candidate suitable for physical device and user testing |
| Legal archive | Per-source coverage and exceptions, checked originals, sampled OCR, reuse decisions and versioned translations | Reliable multilingual reading, retrieval and any approved training |
| Device and Play preparation | Representative devices, eligible testers, purchase and entitlement checks, upload certificate and signing plan | Signed candidate, applicable closed test and production access |

The 15 automatic findings break down into one prerelease version, one missing upload certificate fingerprint, four catalog status and review failures, three catalog signature and key failures, and six unresolved publisher documents. Passing that check alone cannot qualify AI output, distribution rights, the completeness of a guide or a purchase flow.

### Engineering progress since the initial audit

On 29 December, the assistant gained a step-by-step view of sourced instructions. It supports follow-up questions about the next or previous step, a numbered step and a return to the whole guide. A change of procedure or confirmed facts invalidates the bookmark. A typed answer to a visible guide question needs confirmation. An impossible date stays editable. Qualify these flows both with and without the language model. This work does not enable generation in the production bundle.

The review workflow now binds decisions to the reviewed catalog and localized legal wording. Settings migration and a full data reset were exercised at both ends of the supported Android range. The release checker inspects the native libraries and Android bundle configuration for 16 KiB compatibility. An earlier preview opened on Android 17 with 16 KiB pages. The new library journey also passed on a narrow phone with 200% text, in landscape and at tablet width on the emulator. These checks cover separate artifacts. Repeat the necessary journeys on a signed candidate and physical phones.

The [assistant trials](MOBILE_MODEL_REVIEW.md) exposed false statements about contacting a recipient. Test the direct explanation for send requests, visible unsent status, first-person contact and corrections, including declined or missed actions, in the next independent language review. The generative Play build and its in-app report channel are still open decisions.

The screenshot setting now covers windows already on screen when the choice changes. Capture checks with synthetic content passed on Android 8 and Android 17 emulators. Verify compositor timing during app switching on physical devices, including vendor launchers and screen recorders. The assistant now handles corrections to whole-item delivery counts. Review its assumptions about partial deliveries, corrections and changes of subject with independent examples.

A [private Gazette evaluation](GUIDE_REVIEW.md#private-law-index) links the library and chat to original Greek issues by number, date and title page. The first checked snapshot spans 2,919 consecutive law numbers from 2453/1997 to 5371/2026 across 2,915 distinct PDFs. This does not measure overall coverage. Keep the index out of the release until the source, reuse rights and review requirements are resolved. No OCR, consolidated law, translated legislation or model training follows from a successful lookup.

## Work in order

### 1. Remove engineering obstacles to review

1. **Catalog production path.** The [builder](../tools/catalog_build/build_catalog.py) now checks an explicit [review record](LAUNCH_EVIDENCE.md#reproduce-the-reviewed-input) against the source, translations and individual approvals. Synthetic tests exercise a signed package, changes and expiry. The actual catalog remains a draft. Obtain the real review, verify the approved inputs and repeat the check on the exact signed distribution bundle.
2. **Case journeys.** Audit all 76 procedures from a natural question to the next specific action, required evidence, legal text and official destination in each language. There are 35 information-only paths, 27 web paths, 12 mail paths, one manual fallback and one emergency path. Twelve mail paths need the user's actual counterparty. Keep these separate from information publishers. Record an explicit stopping point where no electronic channel exists. Include missing facts, exclusions, corrections, inaccessible links and cancellations.
3. **Privacy and recovery.** The [disposable Android upgrade and reset](ANDROID_REVIEW.md#settings-upgrades-and-erasure) now cover the vault, key, attachment, settings, notification permission, model and derived cache. Check active reminders, ongoing inference and imports, storage exhaustion, retained external exports and relaunch on production devices. Recheck actual screenshot capture on each supported device family.
4. **Review material.** Regenerate the [offline reader](LAUNCH_EVIDENCE.md) and review all 532 guide and 364 template language variants. Compare each reading link and recipient in the original language. Present unverified conditions and missing evidence separately. A working link is insufficient proof of jurisdiction.

#### First guide walkthroughs

Seven information-only guides have no template. Test the three listed below, reporting content, contesting a platform decision, finding a coordinator outside Greece and checking loan records already supplied. All seven have reading links. Check what someone can actually do after reading the instructions. A template is appropriate only where the recipient accepts that format.

| Guide | What the reviewer needs to demonstrate |
| --- | --- |
| Tax appeal (`proc_aade_ded_appeal`) | Identify the act, date and applicable route. Distinguish the official submission service from supporting information. Show what proves receipt. |
| e-EFKA objection (`proc_efka_tde_objection`) | Confirm which decision types the source covers. Show how to identify the competent office and what to do if the decision falls outside that scope. |
| Building, public space and pollution reports (`proc_ydom_municipality_env`) | Check each type of incident separately. Verify local responsibility and the correct destination for the selected municipality. Split the guide if one path cannot handle these differences. |

Then check the 28 information-only guides that have templates. Demonstrate where the user takes each document and how the app handles an unknown recipient. For the manual cybercrime route, confirm the official next step and evidence-preservation instructions. For all 29 relationships, test both directions where relevant and ensure an alternative is never described as a required escalation.

#### Progress on 29 December

The first eight [walkthroughs](GUIDE_REVIEW.md#following-a-guide) include both the provider and escalation stages for telecommunications and postal services. A written complaint alone could previously cause an escalation suggestion. The guide and chat now ask for the remaining facts. Check unresolved problems, negative answers, missing references, the postal committee step and later corrections. The 15 positive EETT examples in the synthetic seed now supply those confirmations. A separate test checks all 108 combinations of true, false and unknown for these two paths. Compare results only against the corresponding revision.

Three more walkthroughs distinguish first contact, energy complaint follow-up, mediation and the alternatives for a water bill. The supplier and portal answers have nine combinations including omissions. A change to an earlier answer clears a hidden portal answer. A different domain used by the same authority requires the exact service address and a supporting link in the procedure. Keep these records in the independent legal review.

The emergency screen now offers a blank text message to 112 and a fallback for devices without a compatible app. Seven shopping guides distinguish requests to traders, withdrawal, remedies for goods and digital services, domestic mediation, market supervision and cross-border complaints. Data protection and online services now distinguish first requests, kinds of complaints, four information systems and the respective responsibilities of platforms and public authorities. Geo-blocking guides distinguish an information request when no purchase could be made from mediation after a transaction. Financial guides now separate bank and payment complaints, financial mediation, private insurance, loan records and calls about arrears. The running total is **47 of 76 guides with 276 sourced steps**. Review the remaining 29 in the same way, including exits that depend on answers the app cannot establish. Require a walkthrough on every new packaged guide once all 76 have one.

In 19 letters, twelve distinct fields replace the shared reference prompt. Loan record requests also have separate postal and email fields. The insurance form has a policy field. Exercise all 364 template and language combinations. Keep testing the actual editor after an upgrade and language change. A successful render cannot authorise a letter or delivery.

The private publication register now covers 3093 consecutive law numbers, 2279/1995 through 5371/2026, across 3074 distinct PDFs. The private Android test index last packaged starts in 1996. A continuous range of numbered laws does not establish coverage of circulars, decrees, amendments or all official publications. Continue independent source discovery, readback and reconciliation before OCR. Keep the public package independent of the private files.

### 2. Qualify the assistant and the legal collection

The [December 29 assistant changes](MOBILE_MODEL_REVIEW.md#following-a-changing-account) passed fourteen synthetic dialogue groups and three UI journeys on an emulator in the [later trial](MOBILE_MODEL_REVIEW.md#summaries-corrected-drafts-and-translations). Maintain separate trials for the first answer and subsequent turns. Verify changes in user intent, unanswered questions and the cost of loading on real hardware. Independent evaluation of unseen examples remains open.

| Work | Evidence required before it can ship |
| --- | --- |
| Natural dialogue | Judge Greek, Greeklish and English by meaning, person, negation, corrections, ambiguity, missing facts, requested action and natural phrasing. Include unseen scenarios and independent language review. A response containing the right noun can still answer the wrong question. Compare changes against the last accepted build and reject regressions. |
| Accuracy and safety | Exercise urgent messages, invented references, false filing claims, mixed-language changes, unsupported requests and conflicting evidence. Keep unconfirmed details outside case facts. Only reviewed rules, procedures and sources may establish recipients, claims and deadlines. Verify attribution for chat and exported text. |
| Model, latency and availability | Compare the [actual candidates](MOBILE_MODEL_REVIEW.md) with the same workload. Distinguish cold file verification, initialization, first output, complete response and reopening. Profile physical 4, 6, 8 and 12 GB devices for latency, memory, heat, cancellation and repeated use. Keep the assisted path available without model files. A smaller generator still needs to pass quality and licensing checks. |
| Production integration | Audit the exact runtime, native libraries, model licenses, attribution, acquisition and offline storage. Verify a signed, optimized candidate with an approved model and without one. Check the [Play AI reporting rule](https://support.google.com/googleplay/android-developer/answer/13985936?hl=en) and demonstrate in-app flagging to the developer with explicit consent and no case or transcript collection. The current local report file and crash diagnostics do not establish this flow. Resolve delivery under the cost and privacy constraints before enabling generation. |
| Collection | Keep originals and personal data out of Git. Inventory official publishers, series and time ranges, validate file identity, reconcile alternatives and report unavailable, undated or restricted material separately. Require a reproducible gap report by source and year. A contiguous run of statute numbers cannot establish coverage of circulars, subordinate acts or case law. |
| OCR and mobile access | Complete the requested collection stage before Muse OCR. Preserve originals, page provenance and compressed text. Sample by year, scan quality, layout and source, including numbers, dates and cross-references. Reconcile amendments, effective dates and reuse rights. Publish only eligible, reviewed extracts and translations with a route back to the original. Evaluate retrieval and any approved training separately. Never train on user material. |

### 3. Start independent reviews early

- **Qualified Greek reviewer** checks each cited text, amendment, source, procedure, exception, deadline, template, authority and handoff against the reviewed revision. Retain the signed decisions privately. Confirm obligations for consumer terms, privacy, the [Greek data protection impact assessment](https://www.dpa.gr/el/foreis/ektimisi_adiktipou_kai_diavouleush/ektimisi_adiktipou) and [AI transparency](https://ai-act-service-desk.ec.europa.eu/en/ai-act/article-50).
- **Language reviewers** check all seven interfaces, notices, emergency wording, letters and guide steps in context. Verify that users can tell what was saved, what was sent and who receives it. Keep translations distinguishable from official legal texts.
- **Publisher** confirms package ownership, approved public identity, support and security channels, attribution, price and the Pro entitlement matrix. Review the [seven SDK decisions](../licenses/GOOGLE_SDK_REVIEW.md). Keep spending limited to the approved Play registration fee and Play commissions. Evaluate any paid dependency or third-party terms before adoption.
- **Engineering and reviewers** work toward the original qualification targets of 2,000 independently reviewed scenarios and a pilot with 20 citizens and five specialists. Keep user testing, legal review and Google's account-specific testing requirements distinct.

### 4. Test the actual candidate, then decide on distribution

1. Run clean builds, [Android device journeys](ANDROID_REVIEW.md), accessibility, large fonts, tablet and narrow layouts, upgrades, launcher icon replacement, language changes, voice permissions, interrupted backup and restore, and adverse storage conditions. Capture results on current and minimum Android releases and representative physical devices. Inspect the on-screen result as well as automation.
2. Keep the offline variant as the default. Do not provision Firebase. If the owner later supplies an approved free project, verify the [separate reporting variant](PRIVACY_AND_STORE_REVIEW.md), consent refusal and withdrawal, network behavior, inventory and data disclosures. Keep Android vitals separate.
3. The owner provisions the two independent signing systems offline. Verify the approved catalog public pin, upload certificate and signed AAB per [launch evidence](LAUNCH_EVIDENCE.md). Run the production gate on that **exact** bundle. Archive only non-sensitive build evidence and retain private credentials off Git.
4. Check the listing links, independent status and [government declaration](https://support.google.com/googleplay/android-developer/answer/9514050?hl=en), approved public privacy URL, [Data safety](https://support.google.com/googleplay/android-developer/answer/10787469?hl=en), content rating, distribution regions, merchant and tax setup. Confirm the permanent product and exercise [license tester purchases](https://developer.android.com/google/play/billing/test), pending approval, acknowledgement, cancellation, restore, refund and revocation without real charges.
5. Check the actual account's [production access requirements](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en). Personal accounts created after 13 November 2023 need at least 12 continuous opted-in testers for 14 days before applying. Allow time for review. Do not infer this account's eligibility from emulator sign-in.
6. Reconcile all [release checks](RELEASE_CHECKLIST.md) with the final revision. Confirm Play-delivered installation, support, rollback or forward-fix arrangements and an owner-approved rollout. Only the publisher can authorize distribution. After any authorized rollout, monitor Android vitals and check for source changes.

## Workflow and product constraints

Choose research and navigation methods as needed. Optional helpers never gate a task. Keep the evidence needed to reproduce material findings.

1. **Workspace & Git:** Work locally in the repo root and commit frequently **directly to `main`** (owner-approved; **do not create extra branches** unless asked). Use **only the official `gh` CLI connector** with the authenticated owner’s GitHub noreply identity.
2. **Zero Personal Data Leaks:** Run `python tools/compliance/check_all.py` **before every commit**. Never commit real names, personal emails, usernames, local paths, AFM/AMKA, keystores, signing keys, or tokens. Keep placeholders (`[LEGAL_ENTITY_OR_OWNER_NAME]`, `[LEGAL_CONTACT_EMAIL]`, etc.) until the owner supplies approved public business details.
3. **Costs and privacy** Keep the app serverless. No paid services, app accounts, analytics or cloud inference. Keep the standard preview offline. Follow the [diagnostics boundary](../AGENTS.md) for Android vitals and optional Crashlytics.
4. **100% Proprietary Commercial Licensing:** No GPL/AGPL/LGPL/MPL/SSPL/BSL/NC/research-only runtime dependencies and no verbatim CC-BY-SA text copied from Mitos or elsewhere.
5. **No Self-Approved Legal Rules:** AI agents **never** change `review_status` from `"draft_needs_legal_review"` to `"reviewed"` without documented sign-off by a qualified Greek lawyer.
6. **Truthful Verification:** Never claim a build, test, or device check passed unless it actually ran and exited 0.

## Writing and testing each language

Start a Greek journey with a real question someone in Greece might ask, such as “Μου ήρθε διπλός λογαριασμός. Πού να απευθυνθώ;” Write the English journey separately. Read both aloud, including the empty states, errors, spending decisions and the final handoff. Use plain words for actions and keep official names and citations where readers can check them. See the [Greek public service writing guides](https://guide.services.gov.gr/docs/library).

The offline catalog includes 76 procedures, 52 templates and 191 sources. Review the five additional languages in each flow, including emergency text, conditions and placeholders. Recheck the [consumer complaint portal](https://kataggelies.mindev.gov.gr/), [air passenger complaint procedure](https://hcaa.gov.gr/el/diadikasia-ypobolis-kataggelias) and [cybercrime directorate](https://www.astynomia.gr/elliniki-astynomia/eidikes-ypiresies/diefthynsi-dioxis-kyvernoegklimatos/) when routes change. Stable internal identifiers may predate the current service name. Neither a source check nor a copy edit approves a legal rule.

For each revision, test exact topic names and everyday descriptions in both languages. Compare the recipient, prerequisites, evidence, placeholders and consequences of each draft. Try a narrow screen at [200% font size](https://developer.android.com/about/versions/14/features#non-linear-font-scaling). Ask Greek and English readers to explain what happens next in their own words, including what has been sent and what remains on the phone. Record comprehension gaps separately from legal review.

### Reading the seed results

The 367 examples contain only 149 distinct confirmed fact sets. Several inputs differ by wording or a suffix. The reported coverage and Wilson interval describe this synthetic file only. Neither measures real-world accuracy. Use the independent review target below for qualification.

The 26 December second revision treats four earlier public administration examples and two SOLVIT examples as missing jurisdiction facts. The inputs were preserved. Ten additional examples separate Greek administration, another EU or EEA authority and a possible EU rights issue, prior court action, unsupported situations and unknown details. See [the European Commission's SOLVIT explanation](https://ec.europa.eu/solvit/what-is-solvit/index_el.htm). The new questions are draft safeguards and do not establish jurisdiction.

Revision 3 adds 30 boundary cases. The shopping and banking examples now carry explicit confirmations for the relevant seller, personal purpose, prior complaint and eligibility conditions. Separate negative examples retain the older incomplete fact patterns. A previous yes or no answer about another EU country cannot establish the trader’s location. A current court status cannot rule out a previous decision.

- The [Consumer Ombudsman](https://www.synigoroskatanaloti.gr/el/ypoboli-anaforas) describes territorial, documentation and court exclusions. The domestic path asks whether proceedings ever started.
- [ECC Greece](https://www.eccgreece.gr/el/syhnes-erotiseis) lists residence in Greece and traders in another EU country, Norway, Iceland or the UK. Its [filing criteria](https://www.eccgreece.gr/about-us/complaint-submission) also address prior attempts, evidence, pending litigation and subject exclusions. Some exclusions remain warnings that require individual review.
- The [Financial Ombudsman](https://hobis.gr/i-armodiotita-mas/) discusses participating providers, current and previous examination by courts or other dispute resolution bodies, commercial policy and debt restructuring. The commercial bank report now opens the corresponding supervisory form. A separate information path explains how to seek mediation. ECC Greece and financial mediation now have separate draft request templates.

In 28 examples the full procedure set includes an earlier contact step. Only a confirmed prior contact and a matching follow-up connected by an explicitly marked edge can move that step below the follow-up. Both remain visible. In the other 339 examples the full set matches the expected set. The Python and Kotlin checks fail on an unexpected primary option. Recheck the reasoning with domain experts.

### Files and recovery

A completed mask stays in activity memory across configuration changes. It belongs to one case, image and digest. A new selection starts empty. A drag in progress and an interrupted save can be cancelled on rotation. Verify that a saved copy exists before relying on it. Unsaved masks do not survive process termination. See [Android state guidance](https://developer.android.com/develop/ui/compose/state-saving).

For [pending Play payments](https://developer.android.com/google/play/billing/integrate#pending), the screen shows a single status without a purchase offer. Exercise resolution, restore, acknowledgement and refund on a real Play test track.

Case edits compare the original record with the latest vault contents under the same lock as the write. A stale snapshot cannot recreate a deleted case or silently discard newer evidence. A failed attachment commit removes only the rejected staging file. Changes to other records survive.

The preview shows the draft and allows per-copy selection. The app checks each selected copy before writing, verifies it again while streaming and checks the length and digest of the saved file on readback. A write-only provider can leave an unverified result. Cleanup is limited to a newly created, initially empty document whose provider supports deletion. Keep originals until a restore succeeds. Backup and restore use [separate activity result launchers](https://developer.android.com/training/basics/intents/result) to preserve direction across recreation. A backup includes originals and encrypted case data.

### Deadlines, handoff and reminders

All deadline records in version 2026.12.27.6 are unverified. Keep the candidate amounts and notes for independent assessment only. A number of calendar days cannot represent statutory months, years, holidays or extensions. The calculator abstains on working-day rules until an appropriate calendar and reviewed method exist.

The reviewed path requires a current catalog, a matching procedure and reviewed sources within their effective and review dates. Templates default to unreviewed. A reminder needs the specific trigger fact confirmed by the user. Generic incident dates cannot substitute for delivery or notice. Only supported events have an input field. The scheduled job gets the opaque case ID, reloads the encrypted case and rechecks the rule, work ID, version and date before posting a generic notice. The intended reminder time is 09:00 in Athens three calendar days earlier. [WorkManager can delay execution](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work). The app suppresses late notices on or after the due date. Test [notification permission](https://developer.android.com/develop/ui/views/notifications/notification-permission), revoked access, reboot and time-zone changes before production. Synthetic unit tests do not establish device delivery.

### Catalog review

The records in `data/` are the editable sources. Rebuild the packaged assets with `python tools/catalog_build/build_catalog.py` after a version increment. The first three fields of the catalog version set the reproducible UTC issue date. An undated web reference can have a null effective date. Retrieval dates record source work, never statutory commencement. A reference-only identifier is not a digest of a remote page.

Check each linked source and each actual contact before review. Resolve old broad homepage links, document differences between official information, competent recipients and channels, and retain qualified sign-off outside public source control. The system must abstain on unsupported facts. A link or operator launch never proves delivery.

## Verification

```powershell
python tools/catalog_build/build_catalog.py --verify-only
python tools/ingest/check_sources.py
python tests/golden/generate_seed_cases.py --check
python tools/benchmark/run_bench.py
python tools/compliance/generate_sbom.py --check
python tools/compliance/check_all.py
python tools/catalog_build/test_signing.py
python tools/catalog_build/test_review_policy.py
python tools/catalog_build/test_review_reader.py
python tools/compliance/test_release_bundle.py
python tools/compliance/test_languages.py
python tools/ingest/test_archive.py

# Gradle (set JAVA_HOME to JDK 17 and ANDROID_HOME to Android SDK)
./gradlew :packages:domain:test :packages:rules:test :packages:retrieval:test :packages:adapters:test :packages:inference:test :apps:android:app:testDebugUnitTest :apps:android:app:assembleDebug :apps:android:app:assembleDebugAndroidTest --no-daemon
```

For a release rehearsal run the following in a clean checkout. Use a verified local [bundletool](https://developer.android.com/tools/bundletool) jar. On a busy workstation add `--max-workers=1 --no-parallel` to Gradle and run one disposable emulator at a time.

```powershell
./gradlew :apps:android:app:lintDebug :apps:android:app:lintRelease :apps:android:app:assembleAssistant :apps:android:app:lintAssistant :apps:android:app:bundleRelease
python tools/compliance/check_release_bundle.py --bundletool "$env:BUNDLETOOL_JAR"
```

Record the source revision, AAB digest, checks and review status locally. This command checks the bundle and its embedded assets. It cannot authorize distribution, validate legal approvals or prove the origin of arbitrary compiled code.
