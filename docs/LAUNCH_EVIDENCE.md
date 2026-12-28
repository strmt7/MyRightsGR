# Evidence for a Google Play launch

The current build is a preview. A successful CI run verifies the build, selected tests, package contents and policy checks. Only the publisher can authorize distribution. Keep review notes, contact details, account identifiers, signing material and Play receipts outside the repository.

## Review the exact draft

See the [guide and consumer review](GUIDE_REVIEW.md) for what changed, the legal references and the checks still needed.

Run `python tools/catalog_build/review_reader.py --out <new-local-file.html>` on main. The reader uses committed data only and refuses to replace an existing file. It links procedures to their evidence, institutions and templates, includes every graph connection and shows each record in full. Compare the language panels, particularly warnings, eligibility, exclusions, dates and terms in draft letters. An official link opens a separate site on request. The reader itself makes no requests.

Record decisions privately against the revision and catalog digest shown in the reader. A qualified Greek reviewer must check each procedure, cited source and template, including the correct destination and legal effect. For each deadline confirm the trigger, exceptions, suspensions, unit and counting method. Month and year intervals are preserved as such. The app deliberately leaves them uncalculated. Check the original [1994 publication](https://api.et.gr/apiFEK/1/1994/191/pdf) against later amendments, including the [2022 law](https://api.et.gr/apiLAW/1/2022/4967/pdf) and [online withdrawal amendment](https://api.et.gr/apiLAW/1/2026/5317/pdf#page=63). No single publication is a current consolidation. Recheck the [postal regulator's complaint process](https://www.eett.gr/katanalotes/tachydromikes-ypiresies/diacheirisi-kataggelion/) before relying on any time limit.

## Reproduce the reviewed input

The current [revision record](../data/catalog_revision.json) keeps the catalog in draft. A signature alone cannot grant legal approval. The builder reads the version from the record. Use a newer version and current dates for any new submission to review.

1. Prepare the five source sections, including template review fields and time limits. Only a qualified reviewer can approve individual legal records. Rebuild the draft and run the offline reader on the committed revision.
2. Compare the reader's combined SHA-256 with the output of `python tools/catalog_build/build_catalog.py --verify-only`. It covers the catalog, including individual review flags, and the legal text displayed from the five additional language packs. It excludes unrelated interface labels and the final top-level status. The separate catalog SHA-256 covers the exact packaged bytes.
3. Obtain the final decision for that combined digest and retain the evidence privately. Only after independent sign-off should the publisher supply a revision record with exactly `catalog_version`, `status` set to `reviewed`, and `review_sha256` set to the agreed combined digest. Do not include an identity, notes or private credentials. An altered field, missing record approval or overdue review blocks the reviewed build. The digest checks consistency and cannot establish the reviewer's identity or professional judgment.
4. Sign in a fresh external staging directory on the offline workstation. Install the existing validator dependencies there in advance. Use the independent public key check below. Only then transfer the catalog, manifest and approved public pin to the app assets, rebuild and rerun `--verify-only`. The production check repeats source verification and requires an independent public key.

```powershell
python tools/catalog_build/build_catalog.py --sign-key "$offlineKey" --key-id "$approvedKeyId" --out-dir "$assets"
```

## Offline trust and bundle verification

1. Keep the two signing systems separate. The catalog signer stays offline. Android upload credentials and the Play app signing key have distinct roles, described in [Android app signing](https://developer.android.com/studio/publish/app-signing).
2. On the offline signing workstation use the existing catalog builder with its offline signing option. Transfer only the signed catalog, manifest and approved **public** verification material. Independently confirm the expected public key with the publisher.
3. Run the verifier below before packaging. The write option creates a canonical public pin beside the catalog only after successful verification. It refuses to overwrite an existing pin. For a known pin, use only `--require-pin`. An unprovisioned preview cannot import updates. Key rotation needs an approved app update.
4. Commit only release-safe assets. Build from a clean main revision. Use the approved upload key to sign the AAB outside the repository. Obtain the expected SHA-256 upload certificate fingerprint independently from Play Console or the owner's records.
5. Check the signed AAB with the production option. Ordinary alpha checks omit the last three options. The signed candidate must match the checkout, version, certificate and packaged pin. The check rejects missing legal metadata, stale records, an unsigned catalog, draft versions and unresolved publisher placeholders. It cannot assess legal reasoning, the completeness of translations, contractual acceptance or actual Play account state.

```powershell
python tools/catalog_build/verify_signature.py --catalog "$assets/catalog.json" --manifest "$assets/catalog_manifest.json" --public-key "$publicPem" --write-pin --require-pin
python tools/compliance/check_release_bundle.py --bundletool "$bundletool" --bundle "$signedBundle" --production --catalog-public-key "$publicPem" --upload-certificate-sha256 "$uploadFingerprint"
```

The variables represent the catalog assets directory, independently retained public PEM, verified bundletool JAR, signed AAB and public certificate digest. The checks never request a private key or an account password.

## Store and privacy review

Compare the [report controls, Vitals workflow and legal questions](PRIVACY_AND_STORE_REVIEW.md) with the actual Play account before distribution.

| Flow | Evidence to compare with the production app | Still requires confirmation |
| --- | --- | --- |
| Cases, attachments, search and chat | Local storage and memory, no app account | Verify deletion and OS backup exclusions on physical devices |
| Crash diagnostics | No network permission in the preview. Only an explicit reporting build may offer opt-in Crashlytics | Check consent scope, refused and revoked states, retention and [Play disclosures](PRIVACY_AND_STORE_REVIEW.md) |
| Pro entitlement | Google Play refresh after Welcome and on return, purchase and restore through Play | Verify the actual Play SDK disclosures and Play Console answers for this version |
| Dictation | Optional Android on-device speech on supported devices. Review before insertion | Check physical provider, language support and permission withdrawal |
| Reports and exports | The user previews information and chooses a destination. Text reports, PDF and ZIP exports can leave the app | Check saved content, optional details, redaction and destination warnings. A user-selected provider may sync files |
| Public services | External links and explicit handoff. No automatic filing or automatic retry | Check each recipient and official link. Show the independent-app disclaimer and source links in the listing |
| Privacy policy | Welcome and Settings include offline text in seven languages | Add approved contact details, make the final policy publicly accessible and enter the URL in Play Console |

Google's [core SDK disclosure](https://developers.google.com/android/guides/play-data-disclosure) covers Base, Basement and Tasks. Do not extrapolate it to all versions, Billing, Location, Places or DataTransport. Check [Data safety](https://support.google.com/googleplay/android-developer/answer/10787469), [User Data](https://support.google.com/googleplay/android-developer/answer/10144311), [government information policy](https://support.google.com/googleplay/android-developer/answer/9514050) and the [commercial audit](../licenses/GOOGLE_SDK_REVIEW.md). Do not declare the entire app free of collection solely from the merged permissions.

Use [Play licence testers and test instruments](https://developer.android.com/google/play/billing/test). A test track alone can incur real charges. Stop if checkout does not identify a test purchase. Exercise cancellation, failure, delayed approval and decline, acknowledgement, restart, reinstall, offline return, restore, refund and revocation. Verify that only the correct permanent product unlocks Pro and that existing cases remain readable. Record pass or fail without receipts or account details.

## No-cost CI conditions

The public workflow uses [standard GitHub-hosted runners](https://docs.github.com/en/billing/concepts/product-billing/github-actions). Recheck usage, storage, permissions, [private repository feature charges](https://docs.github.com/en/get-started/learning-about-github/about-github-advanced-security) and spending limits before any visibility change. The workflow does not request larger runners or a paid AI analysis. Keep the same checks available locally. Never enable paid services in response to a failed check.
