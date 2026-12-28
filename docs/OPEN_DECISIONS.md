# Decisions before commercial distribution

See the [implementation and release plan](FUTURE_IMPLEMENTATION_PLAN.md) for the engineering sequence and the [checklist](RELEASE_CHECKLIST.md) for the final review. The publisher retains authority over distribution. Keep review notes, contact information, private keys, payment records and credentials outside public source control.

## Confirm with the publisher

1. **Identity and support.** Supply the approved public business identity, address where required, effective date and dedicated legal and security contacts through the release process. The six affected documents are `LICENSE`, `SECURITY.md`, `licenses/LICENSING.md`, both EULAs and the privacy policy. Confirm publication of the policy at a stable public URL and consistency with the listing and app.
2. **Product and account.** Confirm ownership of `gr.myrights.app` in Play Console, developer verification and any [testing requirement](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en). Confirm the [free and Pro features](MONETIZATION_AND_PLAY_BILLING.md), merchant and tax setup, tester access and price. The proposal is €6.99 for `myrights_pro_lifetime`. Use the price returned by Play.
3. **Terms and privacy.** Confirm the [SDK terms and notices](../licenses/GOOGLE_SDK_REVIEW.md), model rights, privacy disclosures, user support, and a compliant in-app channel for reports about generated replies. A local report file requires manual delivery. Crash reporting must never become a way to upload chat.
4. **Signing and distribution.** Keep catalog signing and Android upload credentials separate and offline. Provide the public verification material independently for [candidate checks](LAUNCH_EVIDENCE.md). Confirm Play App Signing and the actual delivery artifact. Approve a rollout explicitly after review.
5. **Independent review.** Arrange qualified Greek legal review of the catalog, time limits, handoff targets, licensing, consumer terms, privacy, impact assessment and AI obligations. Arrange language review of all seven interfaces and a physical device pilot. Software checks cannot provide these decisions.

## Current direction

- Android uses Kotlin and Compose per [ADR-001](ADR-001-NATIVE-ANDROID-KOTLIN.md). Keep this architecture for ongoing work. Test-only JUnit is outside the runtime inventory.
- The target includes full conversation on supported devices. The current assistant APK is for evaluation. The ordinary release AAB has guided conversation only. A reduced product scope would require a separate decision.
- Continue with local crash-reporting preparation. The owner has reserved Firebase project provisioning. The standard build stays offline, and there is no requirement to enable Firebase to release it.
- Continue development on `main` through the official GitHub CLI. The repository is public. Do not change visibility or publish a release as part of routine development. Review [costs and access](LAUNCH_EVIDENCE.md) before any change.
