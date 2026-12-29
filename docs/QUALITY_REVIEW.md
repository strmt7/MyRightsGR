# Android release review

## Test order

Start with the latest stable Android image. For this revision that is Android 17, API 37.2. Confirm the full SDK value with `getprop ro.build.version.sdk_full`. Run the acceptance suite on a disposable device, separate from Play accounts. Run the same journeys on the minimum supported API 26 for compatibility. Keep prerelease Android testing separate from the stable release decision.

## What changed and how to check it

| Area | Finding | Check |
| --- | --- | --- |
| Packaging and privacy | Disabling automatic reporting left reporting classes and manifest registrations in the offline package. Only configured release builds now compile the reporting client. | Compare both lockfiles and notices with the generated inventories. Check both the assistant APK manifest and release bundle manifest. On a disposable device confirm that offline startup has no reporting classes or active consent. |
| Conversation and guides | A missing date could leave a conversation without a next step. The guide and chat now use the same confirmation field. Changing answers opens the questions. | Reject an impossible date, enter a valid one, and confirm the facts change only on continuation. Follow the postal source link to its action and open the guide. Check that the guide receives confirmed answers without a transcript and no case is saved. |
| Timing and language | A description of an earlier call could be mistaken for a request about time limits. Some filing questions were sent to generation. | Test historical statements, follow-ups and filing questions in the supported languages and Greeklish. Recognized timing requests take the guide path before the model can run. Test urgent messages separately. |

## Evidence boundaries

The catalog builder checks 163 source records, 42 authority records, 72 procedures, 27 edges and 50 templates. The deterministic benchmark uses 348 synthetic cases. The benchmark cannot establish the correctness of a legal interpretation or the fluency of generated replies. A clickable source action does not establish that the external service is available.

The production check must remain blocked until the publisher, signing and qualified review requirements are met. Follow [the privacy review](PRIVACY_AND_STORE_REVIEW.md) before testing a configured reporting build. Use [the release checklist](RELEASE_CHECKLIST.md) for the actual distribution artifact.
