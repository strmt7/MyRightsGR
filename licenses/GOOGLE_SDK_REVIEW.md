# Google components in MyRightsGR Pro

Reviewed 27 December 2026 for a proprietary Android app with a free download and one permanent in-app purchase through Google Play. Scope covers the original seven artifacts and the smaller release graph. This is a technical and commercial-use assessment. It does not accept a contract for the publisher or provide a legal opinion.

## Decision for this sales model

Proceed with development and Play testing. Google documents the [integration of Billing](https://developer.android.com/google/play/billing/integrate) and [Play services clients](https://developers.google.com/android/guides/setup) into Android applications. Its [payments policy](https://support.google.com/googleplay/android-developer/answer/9858738) expressly addresses selling digital features this way. None of the seven publisher declarations sets a separate per-device, recurring, API or royalty fee for this use. No licence examined requires the app's original source to be published for this integration.

All seven POMs identify the [Android SDK agreement](https://developer.android.com/studio/terms). Sections 2, 3 and 4 matter. The grant covers development for compatible Android, is royalty-free and leaves the publisher's rights in its app intact. Google retains its own rights. The grant limits copying, alteration, sublicensing and redistribution of the SDK itself, and separate open source terms can apply. Retain the published clients as dependencies of the intended Android app. Do not distribute standalone SDK archives, sell Google code, claim ownership of dependencies or assume a grant for another platform. The agreement alone does not give a blanket distribution licence. The publisher must accept the applicable [distribution agreement](https://play.google.com/about/developer-distribution-agreement.html) and confirm the embedded use before launch.

## Component decisions

The links go to the publisher declarations. All seven original AARs matched the bytes fetched separately from Google Maven. The [runtime inventory](runtime-metadata.json) binds active POMs. The [notice inventory](embedded-notices.json) pins archive and notice digests. The [release lock](../apps/android/app/gradle.lockfile) binds selected versions, including indirect requests.

| Component | Purpose and disposition | Separate fee found for this use |
| --- | --- | --- |
| [billing-ktx 9.2.1](https://dl.google.com/dl/android/maven2/com/android/billingclient/billing-ktx/9.2.1/billing-ktx-9.2.1.pom) | Kotlin conveniences unused by this app. Removed from the graph. The same attribution text ships via Billing. | None |
| [billing 9.2.1](https://dl.google.com/dl/android/maven2/com/android/billingclient/billing/9.2.1/billing-9.2.1.pom) | Direct dependency for product details, checkout, inventory, restore and acknowledgement. No subscription, rental, preorder or cross-sell. | Only applicable Play transaction charges |
| [play-services-base 18.5.0](https://dl.google.com/dl/android/maven2/com/google/android/gms/play-services-base/18.5.0/play-services-base-18.5.0.pom) | Billing client support, also requested by Location. No separately configured API. | None |
| [play-services-basement 18.9.0](https://dl.google.com/dl/android/maven2/com/google/android/gms/play-services-basement/18.9.0/play-services-basement-18.9.0.pom) | Shared infrastructure resolved across Billing and Play clients. | None |
| [play-services-location 19.0.0](https://dl.google.com/dl/android/maven2/com/google/android/gms/play-services-location/19.0.0/play-services-location-19.0.0.pom) | Billing dependency. App code does not query location. The merged manifest grants no location access. | None |
| [play-services-places-placereport 17.0.0](https://dl.google.com/dl/android/maven2/com/google/android/gms/play-services-places-placereport/17.0.0/play-services-places-placereport-17.0.0.pom) | Indirect dependency via Location. No [Places SDK](https://developers.google.com/maps/documentation/places/android-sdk/usage-and-billing), Maps API key, location lookup or Places request is configured. | None |
| [play-services-tasks 18.2.0](https://dl.google.com/dl/android/maven2/com/google/android/gms/play-services-tasks/18.2.0/play-services-tasks-18.2.0.pom) | Task and completion helpers requested by Billing, Base and Location. No cloud task service. | None |

Removed extension SHA-256 values for the previous inventory are `91040c7ffda41888ec60952951763353888e2a2832de5459d1d3cc928bd58745` (POM) and `41ab0c7eec68ef32ed64b3094b5adf1a0761f2ca8a308ced6ff4e576b6195d4f` (AAR).

## Costs and privacy

* One [Play Console registration](https://support.google.com/googleplay/android-developer/answer/6112435) at USD 25. No second registration, recurring infrastructure, hosted inference or alternative checkout is planned.
* Google lists a [regional change on 30 June 2026 for the EEA](https://support.google.com/googleplay/android-developer/answer/16954621). For ordinary new installs in Greece the published standard one-time in-app purchase rate is 20% service plus 5% Play Billing. Both are transaction charges. [Effective fees](https://support.google.com/googleplay/android-developer/answer/112622) can differ by market, programme and installation history. Confirm the actual account schedule at launch. Taxes, refunds and adjustments can affect proceeds. No guaranteed net amount is used in the app.
* Play can check purchases on launch and resume. Billing communicates with the Play Store even though the app lacks direct internet permission. No case text or attachments are sent to Billing by app code. The graph includes DataTransport and its encoders. Confirm the actual SDK behaviour and Data Safety answers in a Play test track. A manifest check cannot establish what the separate Play Store process transmits.

## Notices and residual obligations

Google asks publishers to [display notices](https://developers.google.com/android/guides/opensource). The build extracts unedited third-party text from the six remaining Google SDK archives and DataTransport Runtime. Identical texts are stored once. The publisher's notices remain in their original languages. The release checker verifies every document and menu entry. The app also carries the [Apache licence](https://www.apache.org/licenses/LICENSE-2.0.html) and a list of the release graph.

An archive's attribution collection may describe tooling and several components at once. The J2ObjC material includes references to both commercial and non-commercial uses. The Kotlin collection mentions compiler tools including trove4j. The STL material describes an exception. These strings do not classify the consuming app's licence. They also do not establish which individual upstream files were linked. The release lock contains no separate J2ObjC, trove4j or compiler distribution. Retain the notices, respect independent third-party grants, and review any disputed component provenance with the publisher before distributing. No owner approval is inferred.

Repeat the dependency report for `releaseRuntimeClasspath`, regenerate SPDX after a reviewed lock change, build the release AAB, and run the [bundle checker](../tools/compliance/check_release_bundle.py). On a clean install open Settings, then Software licenses. Check Play purchase, cancellation, refund, restore and pending states on a real device with a licence tester. Revisit this decision if SDK terms, billing channels, dependency versions, data flows or fee schedules change.
