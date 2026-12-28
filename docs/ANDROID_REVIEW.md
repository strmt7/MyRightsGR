# Android design and verification record

28 December 2026 · Development preview · Seven interface languages

The palette combines deep teal, sea glass and soft white. The speech mark uses local vector paths, the first-run and empty-state illustrations use Compose drawing, and the launcher includes a themed mask. The app relies on platform font scaling. Search and case text stay in memory until a person creates or saves a case. No screenshots, external recordings or workstation details belong in the repository.

## Focused review passes

These checks span design iterations. They are separate from physical accessibility certification and real Play testing. All app cases and descriptions used in the review were synthetic. Screenshots were enabled through Settings on a disposable emulator for visual inspection. The foreground capture preference persists through recreation. In the background the activity always requests protection. Restore the secure default after collecting synthetic test evidence.

| Pass | Surface or action | Observation or change |
| --- | --- | --- |
| 01 | Original home | Replaced the wide category strip and empty-input diagnosis with an explicit category grid. |
| 02 | Greek home | Shortened the prompt to fit at normal scale. Kept an example in the description box. |
| 03 | English home | Checked the wordmark, language switch, privacy hint and four destinations. |
| 04 | Dark background | A black heading on teal was unreadable. Supplied the foreground at theme scope and verified light headings. |
| 05 | Dark category tiles | Checked icon and label contrast against the three tonal fills. |
| 06 | Dark empty cases | Checked illustration, quota and action. Rechecked the heading after the theme correction. |
| 07 | Settings | Switched screenshot protection from an isolated empty test installation. Confirmed the preference against the activity window in instrumentation. |
| 08 | Offline Pro page | Removed fallback pricing and replaced disabled low-contrast purchase copy with availability text when price is absent. |
| 09 | Emergency directory | Opened from onboarding and the main header. Verified the return path without dialing. |
| 10 | Urgent input | An English emergency keyword replaced the category grid with a 112 prompt and phone action. |
| 11 | Greek directory | Checked authority names, domains and wrapping on a small portrait display. |
| 12 | Expanded directory entry | Checked that expanding a row reveals a separate website action. No external site launched in this test. |
| 13 | Empty directory search | Entered a synthetic unmatched string and checked the zero count and recovery instructions. |
| 14 | Keyword ranking | A damaged parcel description moved Parcels to the first position without confirming it. |
| 15 | 140% text | The category grid changed to a single column. The description survived the change. |
| 16 | Wide window | Verified side navigation in a landscape-sized window with enlarged text. |
| 17 | Language change | Confirmed a Greek case title could be displayed in English for the same catalog revision. |
| 18 | Shopping questions | Added previously missing business, channel and issue questions. Default answers remain unknown. |
| 19 | Energy results | Checked source and procedure IDs and the draft warning. |
| 20 | Evidence and limits | Expanded the route details and inspected evidence and exclusions. |
| 21 | Case detail | Opened a synthetic case in a full-screen window. Fixed the contrast of system controls above light dialogs. |
| 22 | Notes editor | Added explicit unsaved-change handling and removed the unreviewed route summary as a default personal statement. |
| 23 | Saved cases | Verified one case appears against the two-case free quota. |
| 24 | System motion off | Searched for a ferry, confirmed a cancellation, opened a case and exercised the save prompt. |
| 25 | 200% text at 320 dp | Found split category heading. Rechecked after letting the expand action move below the title. |
| 26 | Ferry detail | Changed ragged long choices to equal-width rows and rechecked the Greek layout. |
| 27 | Incomplete ferry information | Kept the unknown answer and verified that no route appeared. The question and edit action remained available. |
| 28 | First run | Checked the illustration, local storage notice, legal boundary, 112 and acknowledgement control on the phone. |
| 29 | Evidence masking | Dragged across a synthetic 2:1 image, verified normalized coordinates and checked original pixels separately from the copy. |
| 30 | Journal entry | Exercised an isolated Compose journal with a synthetic record. Checked the saved title through the callback without writing to the vault. |
| 31 | Rendering | Measured tab transitions with and without overlapping page layers. Limited top-level motion to the selected destination control. |
| 32 | Platform range | Exercised the app and storage components at API 26, 36 and 37.2 with separate disposable AVDs. |
| 33 | Energy follow-up | Confirmed prior written contact. The follow-up appeared before the earlier contact step. |
| 34 | Saved preparation | Created a synthetic case, set a private label, selected two of three items, stopped the app and reopened it. The label and progress remained. |
| 35 | Closed-case filter | Selected the closed filter with only an active case. Verified the empty result and returned to all cases. |
| 36 | English at 200% | Switched to English, reopened the list and resized to 320 dp. Both checks survived and the save action remained reachable by scrolling. Shortened the version label after spotting an awkward wrap. |
| 37 | Failed checklist save | Kept editing after Back, simulated a failed write and retried. The callback received the selection and no attachments. |
| 38 | Non-drag masking | Added a mask with buttons, covered the image, undid the action, cancelled clearing and saved the original selection. |
| 39 | Copy selection | Opened the ZIP review with an original and a masked copy. Verified zero preselected images and one selected ID passed to the file picker callback. |
| 40 | Staged attachments | Rejected a staged attachment and retried. Checked that failed edits did not delete an existing encrypted copy. |
| 41 | Competing edits | Saved an edit from another snapshot, rejected stale changes, then checked deletion and restoration for unintended overwrites. |
| 42 | Seller selection | Replaced the longest lists with scrollable selection dialogs. Dismissed the picker without answering, chose Norway and cleared it again with the Greek “Δεν ξέρω” action. |
| 43 | Fractional mask boundaries | Checked synthetic pixels where a mask touches part of a pixel. Every intersecting pixel was black and the adjacent untouched pixel retained its colour. |
| 44 | Starting a question | Rewrote the first screen around what happened. Used everyday examples in each language and checked that a person can start with a topic or their own words. |
| 45 | Topic labels | Typing “Τράπεζες” used to favour oversight over everyday banking after the copy edit. Added a round trip for all 52 visible labels. Selecting a topic supplies no case facts. |
| 46 | Case list | At 320 dp and 200% text the Greek heading and case count now have room to wrap. Decorative icons yield space to text. |
| 47 | Settings | At the same scale checked that the screenshot control stays visible beside its Greek label. The narrow app bar keeps language and emergency actions accessible. |
| 48 | Backup actions | Replaced long pill labels splitting Greek words with two shorter actions. Checked both buttons and the password explanation at 320 dp and 200% text on API 36. |
| 49 | Dates and case history | Accept day-first dates in new entries. Keep calendar dates stable across time zones and show timestamps on the local day. Older ISO dates remain readable. |
| 50 | Switching languages after a restart | On the optimized APK, created a Greek energy case, entered a synthetic name, marked two of three items, saved and stopped the process. Reopened in English and checked the same name, progress and two selections with English labels. |
| 51 | Back with the keyboard open | On API 26, the first system Back dismissed the keyboard. The next Back offered to discard changes. The repeatable test uses the toolbar arrow and checks the selection before leaving and again after choosing Keep editing. |
| 52 | Temporary screen capture | After an abrupt emulator shutdown, a saved preference disagreed with the last observed window flag. The current implementation saves the foreground choice independently of background protection. Check the switch and window before, during and after pausing the activity. |
| 53 | Payment in progress | Show one pending-payment message when no price can be offered. Verified the presentation policy on the JVM. A real Google Play test is still required. |
| 54 | Rotating during image editing | Recreate the activity with two completed masks, decode a fresh image, undo the last mask and compare the remaining coordinates with the original selection. |
| 55 | Switching cases and images | Checked that starting another edit, changing case or replacing an image cannot carry the previous masks across. A late dismissal cannot clear the new selection. |
| 56 | No matching procedure | Opened the category browser from the results screen for every category, expanded each ordinary guide, checked the summary and the actions on its sources. The vault stayed empty. |
| 57 | Missing details | A date or region used to appear as a question with no editor in the result. Entered an invalid February date for a parcel, corrected it and confirmed. Checked the date stayed out of the facts until confirmation and the legal link remained available after expanding the evidence. |
| 58 | Finding a law | Found the tax appeal by law and year, opened the time limit notes, switched to guides, tried a mismatched year and cleared the query. |
| 59 | Correcting a message | Checked editing, cancellation, confirmation before clearing and interruption of a generated reply in the conversation. |

## How to repeat

Use an empty dedicated debug installation. The Android test suite checks onboarding, permission state, navigation, an image mask, journal creation, checklist retry, encrypted storage, re-keyed restore, destructive erasure, PDF readback and packet contents. The synthetic journal and mask tests render controls directly. They do not prove purchase entitlement. The vault test erases the **selected debug installation's** data. Never opt in on a real installation.

```powershell
./gradlew :apps:android:app:assembleDebug :apps:android:app:assembleDebugAndroidTest
adb -s $qaSerial install -r apps/android/app/build/outputs/apk/debug/app-debug.apk
adb -s $qaSerial install -r apps/android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s $qaSerial shell am instrument -w -e disposableVault true gr.myrights.app.debug.test/androidx.test.runner.AndroidJUnitRunner
```

The expanded run combines AndroidX Compose UI Test and UI Automator. It contains 28 tests, including first-run report choices, withdrawal of those choices after recreation, synthetic dictation, cancellation in the background, model memory checks, the offline privacy policy, licence navigation, typing after launch, settings, report review, emergency overlay recreation and concurrent updates to the same case. Check instrumentation logs for skipped tests. The UI test expects Greek at startup, a phone-sized portrait window and normal text. Repeat manual reviews with the enlarged font, landscape, all languages, night mode and the animator scale set to zero. Restore device settings after the exercise.

## Voice and reports

Use synthetic prompts and no personal accounts. Opening voice input must never start recording. On an unsupported device check that typing remains usable. On a supported physical device check denial, revocation, granting without recording, deliberate start, interruption, stop, timeout, disposal, unsupported language, airplane mode and a full phrase that exceeds the limit. Confirm that only the reviewed text is added and the user still needs to send it. Repeat for the home description and conversation. Test speech packs separately for each language. An injected recognizer cannot verify the microphone or a device vendor's implementation.

On first use check the policy and report choices before continuing. Enable each option individually, restart the process, inspect the saved defaults, reset the counters, decline everything and verify the exported preview. Use an offline local picker for synthetic exports. Compare [privacy decisions](PRIVACY_AND_STORE_REVIEW.md) and [model trial evidence](MOBILE_MODEL_REVIEW.md).

## Visual regression runs

Use a dedicated Android Studio virtual device whose name begins with `MyRightsQA`. Install only the debug fixture and test APK above. Start with an empty synthetic vault, complete onboarding in Greek, leave the display preferences at their defaults, allow screenshots temporarily and return to Home. Keep personal accounts, notifications and files off this emulator. Never use a real phone for this script.

```powershell
python tests/device/visual_matrix.py --disposable-empty-debug-app --serial $qaSerial --avd $qaAvd --output $newLocalDirectory
```

The runner checks the dropdown and the parcel guide in all seven languages, restarts in Turkish and opens the source browser in Turkish and Greek. The display pass uses nine window and font configurations with a compact phone, landscape, large windows and text scaling up to 200%. It restores the previous size, density and text scale in a finally block. Restore screenshot protection after use. Optional `--suite windows` and `--suite languages` selections limit a rerun.

Review the PNGs locally for missing text, overlaps, contrast and focus visibility. A passing control check cannot evaluate aesthetics, natural wording or all clipped text. Tests do not make real purchases, send complaints, call emergency services or cover every OEM. For frame timing use Android Studio System Trace on physical devices. Inspect a frame during navigation with Layout Inspector separately from timing measurements.

## Motion measurements

One Android 16 AVD used a 720 × 1600 window at 280 dpi. After starting the application, reset `dumpsys gfxinfo`, visit Cases, Directory, Settings and Home twice with a 530 ms delay after each tap, then capture frame statistics. Do not compare different renderers as a controlled speedup.

| Debug run | Renderer | p50 | p95 | Janky frames |
| --- | --- | ---: | ---: | ---: |
| Earlier UI | Software | 8 ms | 25 ms | 8 / 263 |
| Overlapping animated destinations | Software | 27 ms | 77 ms | 24 / 234 |
| Same design, repeat | Software | 26 ms | 81 ms | 25 / 231 |
| Single translated page | Software | 24 ms | 69 ms | 27 / 226 |
| Dock motion and cached header shading | Software | 23 ms | 53 ms | 29 / 225 |
| Flat background experiment | Software | 23 ms | 48 ms | 26 / 230 |
| Refined layout | Host GPU | 17 ms | 32 ms | 7 / 252 |

Software rendering regressed against the original sample. The flat background trial did not isolate a decisive improvement. Measurements were taken on a shared host with changing load. These debug timings do not qualify physical performance.

## Release build rehearsal

The bundle checker runs against a clean checkout. It compares the Git revision recorded by the Android Gradle Plugin, verifies the complete [merged permission list](https://developer.android.com/build/manage-manifests) and compares the bundled assets with the files in the checkout. The workflow verifies the downloaded bundletool digest before using it. Matching metadata alone cannot prove reproducibility. Retain the SHA-256 digest of the candidate you actually tested.

On Android 8 a soft keyboard could cover the navigation bar when focus moved to the home description field on launch. The description now waits for a tap before opening the keyboard. Test navigation before touching the field, then tap it, type, dismiss the keyboard and return from Settings.


On the API 36 host-GPU emulator a universal APK built from the optimized bundle with a local debug test certificate launched in Greek. Two consecutive runs of the same navigation exercise each rendered 270 frames. Median frame time was 17 ms in both, p95 was 22 ms then 20 ms, and the reported janky frame counts were 4 then 6. These are measurements of an emulator using a local test certificate, without production signing or Play delivery.

The bilingual revision `344c624` used the same API 36 host-GPU device with the optimized test APK. Two runs of the four-destination sequence repeated twice, with a 480 ms delay between taps, yielded the following observations. The change in timing and shared host load preclude a controlled comparison.

| Run | Frames | p50 | p95 | Janky frames |
| --- | ---: | ---: | ---: | ---: |
| 1 | 247 | 17 ms | 21 ms | 3 |
| 2 | 248 | 17 ms | 18 ms | 2 |

## Settings, upgrades and erasure

On API 37.2 an immediate process exit previously lost an acknowledged change.
A normal background and restart preserved it. The app now uses
[DataStore](https://developer.android.com/reference/kotlin/androidx/datastore/core/DataStore)
to commit the acknowledgement, screenshot choice, personalisation and local
report preferences. Migration removes just those four old keys after the new
record is durable. Crash consent and Play ownership remain independent.
A settings file from a newer format must survive a downgrade attempt.

An in-place test upgrade on a disposable Android 17 emulator retained an
encrypted case and attachment, notification permission, an acknowledged
welcome screen, disabled screenshot protection, disabled voice entry and
automatic conversation clearing. The four settings were also checked on
disk. Activity recreation alone cannot establish this result.

On API 26 and 37.2, a synthetic two-colour screen was captured in memory
after each of five settings changes. The pattern was visible with protection
off and absent with it on, including after switching back. The companion
first-run test checks the actual window flags on pause, resume and rotation.
These results cover the two emulator images. They do not establish how
third-party screen recorders or every manufacturer's launcher behave.

The following test **erases the selected debug installation**. Use only a
dedicated, empty emulator with Greek or English selected. Install matching
debug and instrumentation APKs. Pass its serial and exact AVD name, then
run the driver from the project root.

```sh
python tools/benchmark/verify_app_reset.py --serial "$TEST_SERIAL" --avd "$TEST_AVD" --erase-disposable-debug-data
```

Android stops the app during [app-data reset](https://developer.android.com/reference/android/app/ActivityManager#clearApplicationUserData()).
The driver waits for that process to exit and runs fresh checks.
On API 37.2 the upgraded installation and a freshly prepared installation
both passed. API 26 passed the same checks across a process restart and
two launches after reset. The checks cover a synthetic encrypted case, attachment,
Android Keystore alias, preferences, notification permission where applicable,
a model file, partial import, derived cache, two cold starts and a separate
file in Downloads. The model markers are small synthetic files, never weights.
External originals, backups and sent copies are outside the app's control.
Run again with the actual candidate, including pending work and low storage,
and verify OEM behaviour on hardware before release.

## Native libraries and 16 KB devices

The [Android page-size guide](https://developer.android.com/guide/practices/page-sizes)
covers separate requirements for executable segments, library packaging
and device behaviour. Each release build must pass the following checks.

1. Check the actual AAB with the [release verifier](../tools/compliance/check_release_bundle.py).
   It checks the bundletool setting for uncompressed libraries and 16 KB alignment.
2. Run `python tools/compliance/native_layout.py --assistant-apk "$APK"`
   and `zipalign -c -P 16 4 "$APK"` on the optimized local preview. The
   [native file checks](../tools/compliance/native_layout.py) compare the
   packaged ABI and library lists, check load-segment alignment and verify that
   the final page of a read-only relocation segment cannot cover writable data.
   An inventory change requires a fresh review of compatibility and notices.
3. Check `getconf PAGE_SIZE` on a dedicated test emulator before starting the
   device journeys. Confirm the value is 16384, then test the installation,
   cold starts, settings, case storage, reset and fallback without a model.
   Check the model runtime independently, including on physical arm64 devices.

The optimized preview and ordinary AAB built from
[e8b7452](https://github.com/strmt7/MyRightsGR/commit/e8b745246f9ff5797fa0f112637a0bf61644dd22d5f1057dfd611f82b2f5eb85)
passed the file checks across 19 and eight packaged libraries respectively.
On the Android 17 API 37.2 x86-64 image with 16 KB pages the installed preview
matched the build digest and cold-launched to the Greek welcome screen.

## Review still needed

Use [Android accessibility testing](https://developer.android.com/guide/topics/ui/accessibility/testing) for TalkBack, switch navigation, keyboard focus and the image masking interaction. Test actual physical phones and tablets with [release-like benchmarks](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview), especially transitions, first composition, large case histories, evidence imports and low-memory recovery. Complete [Google Play billing tests](https://developer.android.com/google/play/billing/test) in a real test track.

Design references include [window size classes](https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes), [touch target defaults](https://developer.android.com/develop/ui/compose/accessibility/api-defaults), [state-based editing](https://developer.android.com/develop/ui/compose/text/migrate-state-based), [graphics layers](https://developer.android.com/develop/ui/compose/graphics/draw/modifiers) and [animation guidance](https://developer.android.com/develop/ui/compose/animation/quick-guide).

## Customisation and conversation checks

The locale menu uses native language names, flags and a selection indicator.
Screenshot blocking starts enabled and follows the saved foreground choice.
The activity and open dialog windows apply protection when paused and
on a user-initiated departure. A foreground change also updates the
language menu. Changes to layout and colours leave privacy settings and
saved cases alone.

In an Android 8 test an open dialog kept its previous capture setting after
the main window changed. Repeat the three synthetic colour-bar tests in
[VisualControlsTest](../apps/android/app/src/androidTest/java/gr/myrights/app/VisualControlsTest.kt)
on an empty test device. Cover the activity, full-page dialog and alert.
Check the actual window flags on pause and the displayed frames after
presentation, then resume and confirm that the foreground choice survives.
A protected capture can return a masked image or no bitmap on older
systems. The unprotected checks require visible bars. No bitmap is saved.

A capture immediately after pausing on Android 8 once showed the last
frame from the period when the user allowed captures. A changed window
flag does not retract images already presented. Verify timing on physical
devices, including the overview screen, multi-window mode and screen
sharing. See [Android’s guidance on sensitive activities](https://developer.android.com/security/fraud-prevention/activities).

The guided conversation proposes topics, and the user confirms each choice.
The separate [assistant APK](MOBILE_MODEL_REVIEW.md) can generate text on the
device from recent exchanges. The classifier is restricted to tests. Model
text cannot update case facts, start a handoff or change a deadline. Keep
model files outside the checkout. The 48-turn transcript stays in memory and
is excluded from reports and exports. Clear, close, stop, switch modes and
check the emergency path on each supported device. Confirm that a failed
import keeps the previous model available.
