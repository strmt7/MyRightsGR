# Implementation and release plan

## Deployment decision on 30 December 2026

**Keep the product in internal testing.** The most consequential gap for someone using the app is an unexplained end to a guide. The production bundle also lacks generative conversation. Both must be resolved for the requested product. The outstanding legal reviews, distribution rights, physical device trials and publisher work cannot be replaced by a green build.

The [reference revision](https://github.com/strmt7/MyRightsGR/commit/9262ee965a4a67c6ece0cc7b116aa8c95a1deca57d72e071ffe007d7685cffbb) is the baseline for this audit. Preserve this baseline when changing the catalogue. Record subsequent changes against a new revision and keep test results with the artifact that produced them.

| Scope | Evidence at the baseline | What it establishes |
| --- | --- | --- |
| Repository | Inventory of 297 tracked files, including 128 Kotlin, 27 Python, 59 XML, 24 JSON and eight Gradle Kotlin scripts. Also inspect the Java upload checker, wrapper, manifests, variant overlays, policies, locks and CI workflow. | File coverage and a map of the implementation. A file inventory alone cannot decide correctness. |
| Android | `gr.myrights.app` version `1.0.0-alpha.8`, code 8, minimum API 26, target 37. [Play target requirements](https://developer.android.com/google/play/requirements/target-sdk) need another check before submission. | The candidate must be signed and installed through its intended distribution path. |
| Optimized previews | Test-signed assistant APK with importable models, 19 native libraries. Unsigned ordinary AAB with no generator, eight native libraries. Both matched the source revision, passed the 16 KiB package checks and excluded the private Gazette. | Only a reviewed and separately qualified variant can become the release. |
| Catalogue `2026.12.29.10` | 191 sources, 76 procedures, 52 templates, 29 edges and 43 directory entries under 31 headings. No independent review recorded for any of the 319 sources, procedures and templates. | Publication and reviewed handoff remain blocked. Review 190 sources and 75 procedures by 24 January 2027. Do not rely on the later package expiry of 29 March. |
| Time limits | 27 notes covering eight day, thirteen month and six year intervals. All are unverified. Some describe variable periods or exceptions. | No automatic legal deadline, expiry finding or reminder can be inferred from these counts. Check the actor, triggering event and legal effect separately. |
| Procedural help | 47 of 76 procedures have 276 sourced instructions. 80 pinned publication references matched 63 distinct originals in the local archive. Five additional language packs have 1,868 entries each, alongside Greek and English. | Structural checks leave 29 walkthroughs, individual eligibility, native-language review and live completion to be addressed. |
| Tests | 233 JVM tests, 367 synthetic cases covering 149 distinct sets of confirmed facts, 15 local Python checks and Ruff. 71 Android tests on a headless Android 17 emulator with 16 KiB pages finished in 545.888 seconds, zero failures or skips. Layout checks covered 1,932 localized instructions. | These suites exercise different layers. No estimate of real-world legal accuracy follows. |
| Production | The ordinary bundle passed the offline package checks and failed the production check with 15 findings. These cover the prerelease version, missing upload fingerprint, draft status and reviews, signature and trust material, and six publisher documents. | Separate from consumer rights review, model rights, AI policy, Play Console, commercial terms and actual usage outcomes. |

**Scope stays unchanged.** Deliver an offline, conversational assistant on supported phones, graceful use on smaller devices, and a maintained multilingual legal collection through **27 December 2026**. Keep the guided mode usable without a model, a connection, an account, Pro or diagnostics. A guide-only launch would be a different product decision.

### Evidence for this review

* The optimized assistant APK SHA-256 is `2ad5bb6cb455e39180d86455e5d1c98c566b4c93106cf0b8585c73f2e365cdec`. The ordinary unsigned AAB SHA-256 is `4f2d55e485a3873d253b1771cd958d19cde34e29126760a4d130ba2fafed15ee`. Keep both files and detailed logs outside Git. Changing any input creates a new candidate.
* The reader generated 391 entries for the exact revision, covering authorities, sources, procedures, relationships and templates. The seven-language preview contains 532 procedure variants and 364 distinct letter variants. These are drafts.
* The [model registry](../data/model_registry.json) approves only the deterministic fallback. The evaluation build can use specific local files on eligible devices. Candidate status, an upstream licence or a fast response is insufficient to distribute a model. Lock and review the inference-only components, their bundled native code and transitive notices. Verify the licence of the exact converted weights and a no-fee distribution path before packaging.
* The [model evaluation](MOBILE_MODEL_REVIEW.md#summaries-corrected-drafts-and-translations) used development prompts. Across 180 timed E4B turns on one emulator, the median was 1,858 ms and the 90th percentile was 3,175 ms. Recheck the new catalogue, generation time, initial loading and interruption independently. The stored benchmark is unsuitable for a performance guarantee.
* The private archive passed 42,000 distinct PDFs while this revision was under review. Many are undated, outside the verified law register or pending reconciliation. The register spans 3,093 consecutive numbers. The 3,001-entry index used for device tests is smaller. It is not in either optimized package. No completeness, OCR accuracy, reuse or training claim follows.
* For each failed route use the [service suitability guidance](https://design-system.service.gov.uk/patterns/check-a-service-is-suitable/), [Greek content guidance](https://guide.services.gov.gr/docs/library) and [Compose semantics](https://developer.android.com/develop/ui/compose/accessibility/semantics). Show a reason as information about the process. Reserve field errors for inputs the user can correct. Never invite someone to change a truthful answer to qualify.

### What changed the priorities

* [Rules](../packages/rules/src/main/kotlin/gr/myrights/rules/RightsGraphEngine.kt) can identify a failed predicate. At the baseline the first failure is retained, [results](../apps/android/app/src/main/java/gr/myrights/app/ui/Questions.kt) and [chat](../apps/android/app/src/main/java/gr/myrights/app/ui/Conversation.kt) can still fall back to an unexplained empty result, and some first-contact paths remain visible after a failed escalation. The app must distinguish an unknown answer, an excluded route and an unresolved entitlement. A denied route never by itself rules out compensation.
* [Local generation](../apps/android/app/src/localAi/java/gr/myrights/app/ui/AssistantProvider.kt) and [ordinary release](../apps/android/app/src/release/java/gr/myrights/app/ui/AssistantProvider.kt) have different providers. The local model can conduct a conversation in evaluation. The ordinary AAB cannot. The [runtime inventory](../tools/compliance/generate_sbom.py) and [notice extraction](../apps/android/app/build.gradle.kts) cover the normal distribution graph. The additional inference libraries need their own locked evidence.
* [Publication lookup](../apps/android/app/src/main/java/gr/myrights/app/ui/Gazette.kt) is a private numerical index pointing to official documents. The archive, the checked law-number sequence, the app catalogue and model weights have separate coverage. A successful lookup proves neither consolidated current law nor full-text retrieval. No training on private conversations or cases.
* The [CI workflow](../.github/workflows/ci.yml) uploads Android Lint, Ruff and actionlint diagnostics. All three local Lint variants completed with the same Kotlin extension suggestion. The hosted check on the preceding revision also reported two dependency updates. Publisher metadata lists [the runtime](https://dl.google.com/dl/android/maven2/com/google/android/datatransport/transport-runtime/maven-metadata.xml) and [CCT backend](https://dl.google.com/dl/android/maven2/com/google/android/datatransport/transport-backend-cct/maven-metadata.xml) at 5.0.1, with [the API](https://dl.google.com/dl/android/maven2/com/google/android/datatransport/transport-api/maven-metadata.xml) still at 5.0.0. No open Dependabot alerts were returned at that check. The default CodeQL setup was unconfigured. Public visibility alone does not meet the [CodeQL CLI licence](https://github.com/github/codeql-cli-binaries/blob/main/LICENSE.md) condition for an open source codebase. Keep the no-fee and proprietary constraints in effect.

### Conversation and package checks on 30 December

The preview distinguishes drafting, a request to send something and a question about delivery. It interrupts likely account secrets before a new or edited turn can reach inference. It also checks proposed model replies. Use the [limitations and test cases](THREAT_MODEL_AND_GDPR_DPIA.md#conversation-boundaries) to test missing and overly broad matches. The prior E4B adapter remains excluded. These controls do not establish model accuracy.

Verify the [actual packages](GUIDE_REVIEW.md#private-law-index) before running tests with a private law index. The standard CI builds must all exclude that index. Keep testing Play packs separately.

### Progress since the baseline on 29 December

* [Reading and display](https://github.com/strmt7/MyRightsGR/commit/80a028d8ec3fc1dc312c0bfec3ce6a3bcea5d4038b6145d0fb52825e996935d0) now use three text sizes and Android font scaling. We compared Greek settings, titles and navigation on a 360 × 800 dp Android emulator with installed Android apps at the same density. The settings title went from 30 to 22 sp. At the default scale it occupied the same measured ink height as the corresponding title in Google Contacts. Other screens, fonts and real hardware need their own checks. The display test spans seven languages, three reading sizes and three Android scales.
* Catalogue `2026.12.29.11` adds 41 explanations across 15 of the 76 procedures. Each identifies a particular answer, explains its effect on that procedure and offers a next step with a source. The user can correct the answer in either the guide or the conversation. A missing fact remains a question. An unavailable procedure does not settle a separate claim.
* The first pass covers purchases, receipts, telecoms, post, finance, insurance and personal data. It separates, for instance, a receipt never issued from a lost receipt and an insurer's rejection from a reply still pending. There are now 196 sources. The remaining 29 walkthroughs in the table below still need individual work.
* The guide traversal checks all 23,336 reachable combinations of the current primary choices using one valid date and region. It detects a screen with no action, explanation or answerable question. Further tests must vary dates, jurisdiction, corrections, overlapping claims and unusual exceptions. The 408 seed cases and 41 explanation checks are regression tests. None of these checks evaluates legal correctness or counts as independent review.

* Catalogue `2026.12.29.12` adds both [flight guides](FLIGHT_REVIEW.md), bringing the total to 49 of 76 procedures with 286 steps and 211 sources. The remaining 27 need individual walkthroughs. There are now 51 explanations of unavailable routes and 18 conditional explanations of particular remedies. Keeping them separate lets a passenger still ask for assistance even when a compensation condition fails.
* Across the current primary choices, the traversal reaches 24,075 combinations with one representative date and region. There are 439 synthetic examples, 204 distinct fact sets, 51 checks of blocked procedures and 21 checks of conditional advice, including answers that should produce no advice. The catalogue and independent review remain separate.

* [Optional Play delivery](https://github.com/strmt7/MyRightsGR/commit/0c90ae3acefa9258e27c1eabbeb68ccf71ada938ebfbf4bb6e14f7fa050af76b) passed the hosted engine-only build and local split and pack exercises. The local E4B scenarios used the original mobile model. No real store test, upload, distribution permission or model training follows from those results. At this revision Android Lint reported no issues on the three local variants, and the GitHub checks returned no open code scanning or Dependabot alerts. Repeat these checks on the final revision.
* **Reject the first [E4B adaptation](../tools/training/README.md#first-candidate-29-december-2026).** After 140 examples, the model lost uncertainty about a conditional refund. Both checkpoints also confused who received a draft. Protect action and delivery status in the client. Require a broader provision-based comparison and independent evaluation before mobile packaging.
* Catalogue `2026.12.29.13` separates repair, replacement, price reduction, withdrawal and claim periods in the faulty goods guide. It adds links to the commencement provision and the rules on later discovery. There are 213 sources and 289 steps in 49 walkthroughs. The archive register now distinguishes two law titles beginning on the same PDF page. On 30 December, checks of the originals extended the consecutive range to 1920/1991 through 5371/2026. All 3,452 numbers map to 3,351 issues. Gazette A 116/1991 and A 72/2001 remain unresolved. Keep coverage of other acts separate from continuity of statute numbers.
* The [private E4B experiment](../tools/training/README.md) binds 96 reading examples to 48 direct references across 33 laws. Another 44 synthetic examples address conversation. Keep 18 development probes outside the training pass. A law reference proves neither the meaning of the whole act nor the validity of any proposed answer. The next steps are provision-level coverage, independent review and evaluation of the actual mobile artifact.

### Workplace guides and archive progress on 30 December

Catalogue `2026.12.30.1` separates [workplace inspections and disputes](GUIDE_REVIEW.md#work-inspection-and-dispute-resolution), with a distinct form for dispute resolution and a choice of identified or anonymous reporting. Of 77 procedures, 52 have 318 instructions and 25 still need individual walkthroughs. There are 225 sources, 52 explanations of unavailable options and 21 conditional notes. The traversal checked 24,083 combinations and 73 explanations with the representative inputs used by the test. The regression set now includes 455 synthetic examples and 218 distinct confirmed fact sets.

Numbered laws from 1871/1990 through 5371/2026 map to 3,392 separate issues in the private register. That accounts for 3,501 statute numbers. A 1990 issue with two titles starting on page 5 illustrates why page number alone cannot identify an act. Continue checking earlier originals, missing issues and corrections. The private phone index contains 34 laws cited by the guides. The new reference for the 2026 amendment to the Labour Code is in the training inputs. It did not take part in the earlier adapter experiment.

### Second E4B development set

The [private experiment](../tools/training/README.md) now checks 49 source locations across 34 Greek laws. It also uses 19 explanations of provisions from five publications, including articles of the Labour Code. The input check matched 11 source records with the original PDFs. The tokenizer accepted 220 training examples and 40 held-out development questions, including eight new questions about provisions. The legal text itself stays outside Git. Keep this scope distinct from coverage of every relevant law or procedure.

Check decisions and their conditions across follow-ups, especially after a correction. Read both answers to each question, including lexical passes. Confirm that a saved adapter and measurements agree on the exact weights. Evaluate a separate unseen set and the actual phone package before considering a replacement. No adapter has been approved for the device.

### Reading a provision in conversation

Catalogue `2026.12.30.2` adds [19 short article summaries](GUIDE_REVIEW.md#reading-individual-articles) under 11 source records. The same text is available through the library, the guide references and a precise citation in chat. Ask for an article, identify the act in the next message and try a correction. With multiple plausible texts, ask the reader to separate the references. For a known document with no summary, provide the original and make the gap explicit. Expand coverage only after checking the relevant pages, changes and localised wording. The generator must never fill in missing law from memory.

The second message in chat exposed a fault when using Android key events. A semantic text replacement had passed. Keep the same input state connected to the keyboard, clear undo and redo with the field, and retest after sending, declining sensitive input and clearing the conversation. Include physical keyboards and more than one soft keyboard in device testing.

Another 43 numbered laws in 39 Gazette issues extend the local register to 1828/1989. There are now 3,544 consecutive numbers through 5371/2026 across 3,431 files. The app selection is unchanged. Register continuity cannot establish coverage of circulars, republications or other series.

### Cross-border complaints, food safety and personal data

Catalogue `2026.12.30.3` covers 54 of 77 procedures with 330 individual steps. The remaining 23 cover public bodies, transport, package travel, rented housing, healthcare and contract terms. Check each outcome and the wording of its alternatives in every language. New [review scenarios](GUIDE_REVIEW.md#personal-data-and-versions-of-eu-acts) cover the Greek and cross-border routes together, named and anonymous food reports and finding a particular edition of an EU act. There are now 33 article summaries. Twelve address data protection and two address official controls. Neither an abbreviation in a message nor a general subject match determines which edition applies.

Keep the general register separate. The 34 national laws selected for the app are unchanged in this revision. The additional EU questions extend the private evaluation set. An older training run cannot count as coverage of these additions.

### Public services and the next guide review

Catalogue `2026.12.30.4` contains 250 sources, 81 procedures and 53 templates. There are 60 walkthroughs with 372 steps, 65 explanations for unavailable routes, 23 notes about conditions and 45 short article summaries. All remain drafts. The [public service review](GUIDE_REVIEW.md#public-services-and-complaints) covers initial contact, delay, mediation, possible discrimination, oversight and workplace harassment. Review the clock for each separate remedy and confirm the wording of the official forms before distribution.

The preceding Android build passed 255 JVM tests and 85 tests on the 16 KiB emulator. Rerun on each new candidate, including a change from a cross-border to a domestic dispute, a correction to the time already elapsed, and a switch to an internal harassment report. Test the named request, notification, verification and tracking stages separately. Do not submit a real complaint.

The remaining work at that point covered 21 procedures for ferry, rail, coach, package travel, rented housing, healthcare and contract terms. Check each exception as well as a positive outcome. In conversation, bind related guides to the precise article. Make it possible to choose between the original and a consolidation without typing a document identifier.

The earlier private E4B set contained 288 training examples and 74 development questions. It covers the 57 selected statute references, 45 provision notes and authored conversations. Keep the 74 questions out of fitting. Audit failures on natural follow-ups, adverse facts, corrections and unsupported assurances. The previous adapters remain excluded. New material still needs training and a separate evaluation on the proposed mobile artifact.

### Selecting a version and reading withdrawal rules

Catalogue `2026.12.30.5` retains 81 procedures, 60 walkthroughs and 53 templates. It brings the total to 374 steps and 61 article explanations from 17 publications. Each explanation names its own guides. Verify the [original and consolidated versions, exceptions and delayed notice](GUIDE_REVIEW.md#reading-individual-articles). Do not compute a withdrawal date from a delivery date alone. The 21 unfinished walkthroughs still require source, language and device review.

The private E4B inputs for this catalogue include 320 training examples and 87 development probes. The training has 114 examples locating 57 references, 122 examples explaining the 61 selected provisions, and 84 dialogue examples. Test edition changes, missing notices, partial refunds and ambiguous answers in addition to the earlier cases. Separate model changes from prompt changes and measure the same questions on the base model. The last two adapters remain excluded.

At this stage the local register linked law numbers 1680 of 1987 through 5371 of 2026. A repeated issue in 1988 and the 1985 publication of a [later revoked decree](https://api.et.gr/apiLAW/2/1986/258/pdf#page=79) remain under investigation. Continue comparing individual publications and independent holdings. Keep the phone lookup restricted to the 38 directly cited statutes. Coverage of statute numbers cannot establish coverage of decrees, circulars, individual issues, amendments or local decisions.

### Ferries and document links on 30 December

Catalogue `2026.12.30.6` has 86 procedures and 255 sources. Its 68 walkthroughs contain 446 steps. There are 72 reasons for unavailable routes and 66 notes tied to optional answers. [Eight ferry guides](GUIDE_REVIEW.md#travelling-by-ferry) cover cancellation, departure delay, late arrival, connections, ticket changes, interrupted journeys, boarding and complaints. The 18 still outstanding at that stage covered rail, coach, package travel, rented housing, healthcare and contract terms. Check each positive, negative, uncertain and corrected answer.

An individual step can open a cited article at its PDF page. Require the exact publication, digest, article, guide association and bundled note. Keep the form and the legal reference separate. That catalogue required app version code 5. Older compatible catalogues remain readable without inventing article links. Check updates, restarts and recovery with a signed test catalogue before distribution.

The expanded E4B material has 364 training examples (116 for statute lookup, 164 for provisions and 84 for conversation), 32 validation questions and 97 development probes. It covers 82 selected article explanations from 19 publications. Test the four arrival bands, a correction mid-conversation, and distinct clocks for a complaint, a response and a payment claim. Keep the earlier experiment frozen for comparison. No untested adapter enters a mobile build.

Local title checks linked law numbers 1662 of 1986 through 5371 of 2026 to 3,580 issues. The available copy of issue A 186/1986 is incomplete. Keep the missing pages on the acquisition list. Of 173,637 pages in those 3,580 issues, 36,443 yielded no embedded text. A text search can locate possible cross-references but cannot establish that an earlier rule has never changed.

### Rail travel and conversation links on 30 December

Catalogue `2026.12.30.7` requires app version code 6. It has 92 procedures, 270 sources and 53 letter templates. The 77 walkthroughs contain 543 steps. There are 72 reasons for unavailable routes and 140 notes for optional answers. [Nine rail guides](GUIDE_REVIEW.md#travelling-by-train) distinguish arrival delay, cancellation, missed connections, voluntary ticket changes, travel passes, assistance, stations, complaints and metro journeys. The remaining 15 at that stage covered coaches, package travel, rented housing, healthcare and contract terms. Check the source, authority, exception, deadline and next action for each. Require a walkthrough for each non-emergency procedure in new catalogues once coverage is complete.

The synthetic check covers 645 cases including 179 expected abstentions. A separate exploration of the Android question tree checked 25,020 terminal combinations and 212 distinct explanations. Recheck all seven languages on Android and confirm the exact document page from both an active step and a previous message. Reject a preview APK with a different Git revision, catalogue, manifest or language file. Check newly assembled APK and AAB files from a clean checkout after the commit.

The expanded training input has 390 examples (116 lookups, 190 provision questions and 84 dialogue examples), 32 validation questions and 112 development probes. It links 95 explanations to 21 distinct publications. Test qualifying and disqualifying facts, refusal dates, conditional language and mid-conversation corrections. A checked input file does not establish the performance of a trained model.

### Bus and coach travel on 30 December

Catalogue `2026.12.30.8` requires app version code 7. There are 98 procedures, 279 sources and 53 templates. The 86 walkthroughs contain 635 steps. The app explains 72 reasons a route may be unavailable and gives 222 notes based on optional answers. [Nine bus and coach guides](GUIDE_REVIEW.md#travelling-by-bus-or-coach) cover cancellation, departure delay, early departure, overbooking, breakdown, reservation changes, complaints, accessibility and luggage. At that point the remaining 12 procedures concerned package travel, rented housing, healthcare and contract terms. Check the conditional instructions against the known facts, especially when readers change an earlier answer.

The synthetic check covers 725 cases including 179 expected abstentions. The training input contains 436 examples (120 lookups, 232 provision questions and 84 dialogue examples), 32 separate validation questions and 130 development probes. The provision questions use 116 notes drawn from 25 publications. Verify both the answers to follow-up questions and the reasons for any refusal. Preserve the previous experiment’s input and results separately. Recheck the selected model on the target device before enabling it in a release.

### Package holidays on 30 December

Catalogue `2026.12.30.9` requires app version code 8. The 106 procedures draw on 292 sources and 53 templates. There are 97 walkthroughs with 738 steps, including 111 direct links to article pages. The [eleven travel guides](GUIDE_REVIEW.md#package-holidays) add 103 steps and 80 conditional explanations. Across the app, 72 explanations address unavailable options and 302 address optional answers. Nine procedures still need walkthroughs for rented housing, healthcare and contract terms. Check whether each step applies after an answer changes, including in the assistant.

The synthetic check now has 808 cases with 179 expected abstentions. The training input contains 480 examples (120 lookups, 276 provision questions and 84 dialogue examples), 32 separate validation questions and 153 development probes. The provision questions use 138 notes from 27 publications. These are preparation counts. Review the exact model and questions used in each experiment separately.

### Optional downloads through Google Play

The [delivery evaluation](PLAY_DELIVERY.md) keeps the seven languages, core guides and manual controls in the base app. It separates executable code into an on-demand feature and private data into asset packs. The CI path carries only the engine. A separate local build exercises the index and a registered E4B model split into three parts. The offline release excludes all three. Check the [size limits](https://support.google.com/googleplay/android-developer/answer/9859372?hl=en) for each final pack and for the complete app.

* **Scope the law collection.** Keep the general archive outside the app. At this stage the app can index 41 original Greek laws from 60 direct source references used by 65 of the 106 procedures. Retain the other supporting links, including EU texts and ministerial decisions, in their guides. Extend the mapping as each remaining procedure is checked. Verify amendments, dates of effect, repeals and coverage of EU and secondary measures before authoring translations or training records. Reject mismatched indexes. Rebuild whenever the source list changes.
* **Qualify installation.** Exercise explicit requests, interrupted installation, incompatible devices, corrupt or missing parts, storage pressure, restart, update and removal. Use disposable devices and the local split test first. Recheck signed ARM devices, real store prompts, version changes and delivery disclosures on an authorised Play track. Separately establish the right to redistribute each model, native component and publication index. Keep private evaluation files and test signing material off GitHub and Google Play.
* **Test transfer beyond the examples.** Keep the [E4B trial](../tools/training/README.md) with 320 training examples, 32 validation questions and 87 development probes separate from the expanded inputs. Evaluate up to three passes on the four equally weighted task and language groups. Select weights without looking at the development responses. Compare actual answers before and after the change, including the handling of exceptions, negation, corrections and altered speakers. Record generation time and truncations separately. A smaller loss alone cannot qualify a model.
* **Evaluate adaptation separately.** Pin the original E4B revision and isolate any candidate adapter. Use only reviewed-for-use project material with source identifiers and dated references. Do not train on user content. Separate development tasks from independent evaluations. Compare unsupported claims, corrections, abstentions, Greek and Greeklish, multilingual transfer, turn latency and memory against the unmodified checkpoint. Qualify the exact mobile export before offering it to anyone. A local index and a successful download establish neither model adaptation nor accuracy.

### Work sequence and acceptance criteria

1. **Explain the outcome in every channel.** Derive explanations from the same confirmed facts and procedure conditions that determine the result. Name the affected process, the decisive answer, the specific condition, what to do next and the supporting provision or service page. Handle more than one failed condition. Ignore unrelated branches. Keep earlier stages distinct from the current task. An omitted answer offers the exact outstanding question. A restriction on mediation must never become a blanket denial of money or rights. Show this alongside any remaining options, including when a lower-priority alternative still matches. Correcting a fact must remove obsolete explanations, actions and chat context. Test missing, unknown, contradictory, corrected and stale inputs on both surfaces in all languages.
2. **Finish and reconcile all guides.** Use the [backlog below](#remaining-walkthroughs-at-the-baseline). Verify the direct task destination, legal basis in force, exceptions, responsible party, evidence, external steps, authentication, likely confirmation and alternatives after refusal, silence or expiry. A form landing on a general homepage, an unclear office, a script error or a help page with no actionable directions is a failed check. Record a precise offline route if electronic filing is unavailable. Test every handoff without sending a real complaint. Require these checks for new packaged guides and rerun them before any content update.
3. **Make legal material usable across products.** Continue official collection and reconcile missing publications, attachments, amendments and circulars before exhausting resources on OCR. Tie every extract to a dated original, page range and digest. Verify reuse separately. Build the retrieval, version comparison and translation path against approved documents. Test wrong dates, repeals, conflicting versions and missing pages. Require abstention on insufficient evidence.
4. **Qualify full local conversation.** Do the assistant, device and rights work in [section 2](#2-qualify-the-assistant-and-the-legal-collection). Resolve the inference runtime inventory and conditional reporting path before selecting the final packaging strategy. Measure the same tasks on strong and constrained devices. Preserve a safe fallback at every failure boundary.
5. **Maintain the app as a whole.** Use the [cross-module checks](#cross-module-release-checks) and [language review](#writing-and-testing-each-language) for each affected build. Update dependencies from publisher metadata, retest both offline and optional reporting graphs and compare the hosted checks with local findings.
6. **Require independent evidence and a publisher decision.** Start review of complete sections now. Sign only the final reviewed materials, qualify the exact build, verify the store configuration, then seek the release decision. A schedule needs evidence from all these tracks. The 33 open entries in the [checklist](RELEASE_CHECKLIST.md) overlap and include conditional checks.

### Remaining walkthroughs at the baseline

| Group | Count | Required distinctions before sign-off |
| --- | ---: | --- |
| Air travel | 2 | Flight eligibility, departure and operating carrier, cancellation notice, rebooking, cause, care, refund and compensation. Route first to the carrier, then the competent enforcement body. Separate individual payment from supervision. |
| Employment | 2 | Named labour dispute versus anonymous inspection, location, employment relationship, evidence, appointment and possible time-sensitive court action. |
| Public bodies and SOLVIT | 3 | Greek administration, integrity report and cross-border EU rights. Distinguish private parties, prior contact, courts and time limits. |
| Food | 1 | Urgent risks, preserving packaging and batch details, food safety report versus refund. |
| Ferry, rail and coach | 9 | One guide per disruption. Check mode, service scope, time and distance thresholds, exceptions, assistance, ticket choices, deadlines and follow-up. Include missed connections and early departures. |
| Package travel | 3 | Package versus separate bookings, pre-contract information, significant change before departure and failure during travel. Name the organiser and available remedy. |
| Rental housing | 3 | Defect, return and deposit. Identify private-law limits, proof, written notice, lawful referral and urgent hazards. |
| Health | 3 | Complaint, information and access without insurance. Distinguish urgency, provider type, patient rights office and personal health data. |
| Contract terms | 3 | Automatic renewal, penalty and unilateral change. Check scope, incorporation and the effect on this contract. A disputed term requires individual assessment. |

### Cross-module release checks

| Implementation | Next check and evidence |
| --- | --- |
| Catalogue builder, schemas, review digest, signed import and reader | Bind every new translated reason and destination to the same decision. Try corrupt and older downloads, interruption and rollback. Ensure expiry or missing evidence cannot enable a filing. Use the [review reader](LAUNCH_EVIDENCE.md) and retain exact hashes outside public history. |
| Domain, routing, retrieval, adapters and inference | Replay explicit answers through the real questionnaire order. Search suggestions must never supply a fact. Verify typed references, refusals, emergency precedence and unknown delivery. Test saved drafts after an update and a language switch. |
| Home, guide, library, chat and directory | Exercise all topics and the full set of organisation links in seven languages. Read every explanation through TalkBack, a narrow display with large text, split landscape and tablet layouts. Test theme, tile order, motion, first launch, voice denial and re-entry. |
| Case storage, attachments, redaction, PDF and encrypted backup | Test interrupted writes, stale edits, insufficient storage, rotation, process loss, wrong passphrase and clean restore. Reopen redacted exports and inspect included pages and metadata. No disclosure of other contacts or hidden files. Repeat reset and screenshot protection on real devices. |
| Deadlines and notifications | Audit unsupported triggers including dispatch, sailing, incident and scheduled service dates. Require an explicit confirmed trigger, a reviewed method, the relevant calendar and a current rule before reminders. Check withdrawal of notification permission, rescheduling and stale records. |
| Billing and entitlements | Test offline cache, reconnection, pending purchases, stale offer, consent, acknowledgement, refund, restore and revocation with Play test accounts. Reconcile all Pro gates with the [sales model](MONETIZATION_AND_PLAY_BILLING.md). No paid infrastructure beyond the approved Play exceptions. |
| Diagnostics and AI reporting | Ordinary package stays offline. A voluntary local support export cannot prove that a [Play AI flag](https://support.google.com/googleplay/android-developer/answer/13985936) reaches the developer inside the app. Resolve that channel and applicable [output marking](https://digital-strategy.ec.europa.eu/en/faqs/transparency-obligations-under-article-50-ai-act) separately. Keep the optional Crashlytics project deferred until supplied by the publisher. |
| Gradle, native code, CI and release artifacts | Resolve all three lint notices, compare dependencies and embedded notices per variant, rerun unit, emulator and optimized builds. Check native page alignment, bundle splits, permissions, model and archive absence, source revision and signing identity on the installed candidate. |

### Engineering progress since the initial audit

On 29 December, the assistant gained a step-by-step view of sourced instructions. It supports follow-up questions about the next or previous step, a numbered step and a return to the whole guide. A change of procedure or confirmed facts invalidates the bookmark. A typed answer to a visible guide question needs confirmation. An impossible date stays editable. Qualify these flows both with and without the language model. This work does not enable generation in the production bundle.

The review workflow now binds decisions to the reviewed catalog and localized legal wording. Settings migration and a full data reset were exercised at both ends of the supported Android range. The release checker inspects the native libraries and Android bundle configuration for 16 KiB compatibility. An earlier preview opened on Android 17 with 16 KiB pages. The new library journey also passed on a narrow phone with 200% text, in landscape and at tablet width on the emulator. These checks cover separate artifacts. Repeat the necessary journeys on a signed candidate and physical phones.

The [assistant trials](MOBILE_MODEL_REVIEW.md) exposed false statements about contacting a recipient. Test the direct explanation for send requests, visible unsent status, first-person contact and corrections, including declined or missed actions, in the next independent language review. The generative Play build and its in-app report channel are still open decisions.

The screenshot setting now covers windows already on screen when the choice changes. Capture checks with synthetic content passed on Android 8 and Android 17 emulators. Verify compositor timing during app switching on physical devices, including vendor launchers and screen recorders. The assistant now handles corrections to whole-item delivery counts. Review its assumptions about partial deliveries, corrections and changes of subject with independent examples.

A [private Gazette evaluation](GUIDE_REVIEW.md#private-law-index) links the library and chat to original Greek issues by number, date and title page. The first checked snapshot spans 2,919 consecutive law numbers from 2453/1997 to 5371/2026 across 2,915 distinct PDFs. This does not measure overall coverage. Keep the index out of the release until the source, reuse rights and review requirements are resolved. No OCR, consolidated law, translated legislation or model training follows from a successful lookup.

## Detailed verification work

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

Then check the 29 information-only guides that have templates. Demonstrate where the user takes each document and how the app handles an unknown recipient. For the manual cybercrime route, confirm the official next step and evidence-preservation instructions. For all 29 relationships, test both directions where relevant and ensure an alternative is never described as a required escalation.

#### Progress on 29 December

The first eight [walkthroughs](GUIDE_REVIEW.md#following-a-guide) include both the provider and escalation stages for telecommunications and postal services. A written complaint alone could previously cause an escalation suggestion. The guide and chat now ask for the remaining facts. Check unresolved problems, negative answers, missing references, the postal committee step and later corrections. The 15 positive EETT examples in the synthetic seed now supply those confirmations. A separate test checks all 108 combinations of true, false and unknown for these two paths. Compare results only against the corresponding revision.

Three more walkthroughs distinguish first contact, energy complaint follow-up, mediation and the alternatives for a water bill. The supplier and portal answers have nine combinations including omissions. A change to an earlier answer clears a hidden portal answer. A different domain used by the same authority requires the exact service address and a supporting link in the procedure. Keep these records in the independent legal review.

The emergency screen now offers a blank text message to 112 and a fallback for devices without a compatible app. Seven shopping guides distinguish requests to traders, withdrawal, remedies for goods and digital services, domestic mediation, market supervision and cross-border complaints. Data protection and online services now distinguish first requests, kinds of complaints, four information systems and the respective responsibilities of platforms and public authorities. Geo-blocking guides distinguish an information request when no purchase could be made from mediation after a transaction. Financial guides now separate bank and payment complaints, financial mediation, private insurance, loan records and calls about arrears. The running total is **47 of 76 guides with 276 sourced steps**. Review the remaining 29 in the same way, including exits that depend on answers the app cannot establish. Require a walkthrough on every new packaged guide once all 76 have one.

In 19 letters, twelve distinct fields replace the shared reference prompt. Loan record requests also have separate postal and email fields. The insurance form has a policy field. Exercise all 364 template and language combinations. Keep testing the actual editor after an upgrade and language change. A successful render cannot authorise a letter or delivery.

The private publication register now covers 3093 consecutive law numbers, 2279/1995 through 5371/2026, across 3074 distinct PDFs. The separate Android test index starts in 1996. A continuous range of numbered laws does not establish coverage of circulars, decrees, amendments or all official publications. Continue independent source discovery, readback and reconciliation before OCR. Keep the public package independent of the private files.

### 2. Qualify the assistant and the legal collection

The [29 December assistant changes](MOBILE_MODEL_REVIEW.md#following-a-changing-account) passed fourteen synthetic dialogue groups and three UI journeys on an emulator in the [later trial](MOBILE_MODEL_REVIEW.md#summaries-corrected-drafts-and-translations). Maintain separate trials for the first answer and subsequent turns. Verify changes in user intent, unanswered questions and the cost of loading on real hardware. Independent evaluation of unseen examples remains open.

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

The offline catalog includes 106 procedures, 53 templates and 292 sources. Review the five additional languages in each flow, including emergency text, conditions and placeholders. Recheck the [consumer complaint portal](https://kataggelies.mindev.gov.gr/), [air passenger complaint procedure](https://hcaa.gov.gr/el/diadikasia-ypobolis-kataggelias) and [cybercrime directorate](https://www.astynomia.gr/elliniki-astynomia/eidikes-ypiresies/diefthynsi-dioxis-kyvernoegklimatos/) when routes change. Stable internal identifiers may predate the current service name. Neither a source check nor a copy edit approves a legal rule.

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

All deadline records at the audit baseline are unverified. Keep the candidate amounts and notes for independent assessment only. A number of calendar days cannot represent statutory months, years, holidays or extensions. The calculator abstains on working-day rules until an appropriate calendar and reviewed method exist.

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
