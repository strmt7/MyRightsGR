# Trying on-demand downloads on Android

The offline build and the Play evaluation are separate configurations. The production variant rejects a Play evaluation and its private inputs. Testing does not authorise distributing model weights, publications or modified Google SDKs. The ordinary app still opens guides without a model, a network connection or a Play account.

## What a user can download

Open **Settings → Downloads** in the Play build. Read the size and device requirements before confirming. Declining a prompt leaves existing content in place.

| Item | How it arrives | What stays on the device |
| --- | --- | --- |
| Conversation engine | [Play Feature Delivery](https://developer.android.com/guide/playcore/feature-delivery/on-demand), installed on request | Code and native libraries in a feature split. SplitCompat restores the feature after a restart. The app loads LiteRT before its JNI client. |
| Compatible Gemma model | [Play Asset Delivery](https://developer.android.com/guide/playcore/asset-delivery/integrate-java), on demand | The importer checks the parts and the complete registered model, syncs a private temporary file and commits only a verified copy to no-backup storage. Manage the active copy from the assistant. Leftover download parts can be discarded separately. |
| Laws cited by guides | One on-demand asset pack | The app reads an index from the current pack location. Removing the pack takes it out of search and chat. Original Greek PDFs open separately on request. |

The base carries a manifest for the selected content. It has no model or Gazette data. The asset packs contain no executable code. Every part is at most 1,250,000,000 bytes before compression. Compare final downloads against [Play's size limits](https://support.google.com/googleplay/android-developer/answer/9859372?hl=en) for each build. Plan for both the raw parts and the final private copy during import. Play manages its own caches. Install size, temporary storage and network traffic can differ.

The app uses one transfer at a time. It checks support and free space, observes Play status during a request, offers the system confirmation flow if required and rechecks installed content on return. A model download is separate from permission to use a microphone or share a report. Play processes device and app version information for delivery. See the [privacy checklist](PRIVACY_AND_STORE_REVIEW.md) and [component review](../licenses/GOOGLE_SDK_REVIEW.md).

## Build and inspect

Use the repository's JDK and Android SDK. Set `BUNDLETOOL` to the verified standalone jar pinned in CI. Start with the engine alone. This is the only selection CI uses. In an offline environment, populate the approved dependency cache first.

```sh
FLAG=-PmyrightsPlayDelivery=true
./gradlew --max-workers=1 "$FLAG" :apps:android:app:testDebugUnitTest :apps:android:app:assembleDebugAndroidTest :apps:android:app:bundleAssistant
python tools/play/check_delivery.py --bundle apps/android/app/build/outputs/bundle/assistant/app-assistant.aab --profile assistant --selection "${FLAG#*=}" --bundletool "$BUNDLETOOL"
```

For a private evaluation, use authorised originals outside the checkout. The [law export steps](GUIDE_REVIEW.md#private-law-index) produce the index. Omit a flag to skip that content. Supply `--model` once per registered model. Staging refuses an unknown weight file or a law selection inconsistent with the current procedures. The selection names an immutable set under the ignored build directory. Keep it, the resulting bundles, split APKs and logs off shared systems. Do not mix the embedded index, reporting credentials or a release task into this build.

```sh
FLAG=$(python tools/play/stage_delivery.py --model "$MODEL" --gazette "$INDEX") || exit 1
./gradlew --max-workers=1 "$FLAG" :apps:android:app:testDebugUnitTest :apps:android:app:assembleDebugAndroidTest :apps:android:app:bundleDebug
BUNDLE=apps/android/app/build/outputs/bundle/debug/app-debug.aab
python tools/play/check_delivery.py --bundle "$BUNDLE" --profile debug --selection "${FLAG#*=}" --bundletool "$BUNDLETOOL"
java -jar "$BUNDLETOOL" validate --bundle="$BUNDLE"
```

## Local device exercise

Use an empty disposable test device with a supported ABI and enough memory and disk for the selected items. Confirm its serial and identity before installation. Use a fresh private path for `APKS`. Keep the test APK from the same build. The following actions install code, create private files and remove test data on that device.

```sh
java -jar "$BUNDLETOOL" build-apks --max-threads=1 --local-testing --connected-device --device-id="$SERIAL" --bundle="$BUNDLE" --output="$APKS"
java -jar "$BUNDLETOOL" install-apks --apks="$APKS" --device-id="$SERIAL"
adb -s "$SERIAL" shell pm path gr.myrights.app.debug
adb -s "$SERIAL" install -r -t apps/android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
run_delivery_test() {
  test_name="$1"
  shift
  adb -s "$SERIAL" shell am instrument -w -r -e disposableVault true -e localPlay true "$@" -e class "gr.myrights.app.PlayDeliveryTest#$test_name" gr.myrights.app.debug.test/androidx.test.runner.AndroidJUnitRunner
}
run_delivery_test downloadFindAndRemoveLawIndexWithoutEnablingAssistant
run_delivery_test featureLoadsOnlyAfterConfirmation
run_delivery_test installRealModelThroughPlay -e modelDelivery true
run_delivery_test anInterruptedModelCanBeCleanedUpWithoutReplacingTheActiveOne -e modelDelivery true
```

Verify the initial install has only the base and device configuration splits. Check each test for an actual pass, including the absence of assumption failures. The law test requires the private index. The engine test requires a compatible device with no engine installed. The last two tests require the registered E4B selection. Start a fresh process, run the [conversation exercises](MOBILE_MODEL_REVIEW.md), check the installed size and verify that the downloaded parts have gone. Only to remove the disposable E4B copy, run `run_delivery_test manageAndRemoveTheDisposableTestModel -e removeTestModel true`.

[Local testing](https://developer.android.com/guide/playcore/asset-delivery/test) puts split files on the test device. It cannot measure a Play network download, validate account eligibility, reproduce every store prompt or qualify updates from the store. A publisher-authorised Play test must still cover interrupted transfers, mobile data confirmation, insufficient space, failed upgrades, cancellation, reinstallation, unsupported devices, signed ARM builds, data disclosures and the final download sizes. The Play evaluation covers ARMv7, ARM64 and x86-64. The offline release retains 32-bit x86 support.
