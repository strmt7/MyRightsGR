# Small models on Android

The [private E4B adaptation experiment](../tools/training/README.md) runs separately from Android. Only the original hash-verified mobile candidates are available to the evaluation app. The first candidate was rejected on 29 December after it treated a conditional refund as certain. Always identify which artifact was measured.

Decision record, 29 December 2026. The release build uses local guided conversation. It includes neither generative weights nor the debug LiteRT-LM engine. Keep access to the guides on Android 8 and later even when voice or inference is unavailable.

## On-demand installation

[Play delivery](PLAY_DELIVERY.md) provides the conversation engine as an on-demand feature in a separate build. A compatible user can request a registered model in parts, import a local copy or stay with the guides. In the delivery preview the native implementation is loaded only after Play installs the feature. Both installation paths verify the same complete file and use the same local conversation runtime. The app can read a separate index of the Greek laws cited by the guides. Looking up a publication does not update model weights or establish the current law. Neither the delivery build nor an adapted model is approved for release.

## On-device conversation preview

Build `:apps:android:app:assembleAssistant` with the Android Studio SDK. This minified, non-debuggable evaluation app updates the existing alpha using the same application ID and local test signer. Keep it on test devices. No Google project, account, inference service or paid API is needed. The ordinary release build omits the native engine pending qualification.

The first minified test build crashed in nativeCreateConversation after R8 removed methods invoked by name. See [Android's JNI rules](https://developer.android.com/topic/performance/app-optimization/keep-rule-examples) and [the upstream report](https://github.com/google-ai-edge/LiteRT-LM/issues/3739). Keep the LiteRT bridge in the assistant variant and check the compiled getter and callback signatures in CI. For each candidate, also upgrade the signed installation in place, import a verified model through the picker, ask a new question, correct a detail and inspect the next answer. Debug instrumentation alone cannot exercise the optimized bridge.

Open **Chat → On-device assistant → Choose file**. On a Greek device use **Βοηθός → Ρυθμίσεις βοηθού → Επιλογή αρχείου**. Pick the CPU file listed below via the [system picker](https://developer.android.com/training/data-storage/shared/documents-files). The app makes a private copy. It checks size and SHA-256 against the [registry](../data/model_registry.json) before replacement and again on first use in a new process. A successful import enables the assistant. The chip switches between AI and guides. Use the controls beside the chip to replace or remove the model. The original file stays wherever you put it.

| Pinned file | Minimum total / spare RAM in decimal GB | File size | Intended use |
| --- | --- | --- | --- |
| [gemma-4-E4B-it.litertlm](https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/tree/b36a48015f01c40eb6f973fc4dd3b7e67d1f734e) | 11 / 6 | 3,486,040,064 bytes | Large devices |
| [gemma-4-E2B-it.litertlm](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/tree/c6a1202a829ddd234650c1adaebfa7215c935c8b) | 7 / 3 | 2,481,831,936 bytes | Smaller experimental option |

Use 64-bit ARM or x86. Spare RAM excludes Android's low-memory threshold. Keep free storage for the original, the private copy and native cache. The loader reserves an additional 1.5 times the model size plus 768 MiB before a cold start. These are conservative screening thresholds. On an 8 GB emulator with a 6 GB data partition, E4B filled the disk while prepacking. Disabling caching instead led to a low-memory kill. Both configurations are excluded. Never silently substitute a different model. Qwen3 0.6B repeated a prompt example and lost a correction. The picker excludes it.

Each request rebuilds a conversation from up to six complete recent pairs within a byte budget. For common Greek follow-up questions the model is prompted to use the conversation only when a complete exchange fits. This reminder never changes the transcript. The display retains at most 48 turns. The runtime keeps only the engine warm between requests and releases it after 45 seconds idle, on leaving the page or when the app stops. No model tools, case access, automatic sending or model-written facts. The model and local quantity parser can read a Greeklish message in Greek. The transcript stays as entered. Selecting a topic is a user action. A confirmed matching guide can provide background. Detected emergencies bypass generation. Recognized legal questions go to the guides. Generated prose is labelled separately and screened before display. Screening cannot establish truth, authorship of every statement or legal reliability.

### Delivery, drafts and statements about contact

Chat has no delivery service or access to a recipient's records. An instruction to send or a question about delivery can receive a direct explanation in either mode. A reference can still open its publication. Emergency detection takes priority. A model-created draft carries both model attribution and an unsent label. First-person contact in a draft needs an affirmative statement from a retained user message. A previous generated reply, canceled message, selection or guide instruction cannot supply it.

The screen checks selected forms and will miss paraphrases or withhold legitimate text. Test pronouns, changes of mind, quoted instructions to the recipient, past and future verbs and the difference between asking for a replacement and claiming one was sent. Include unfamiliar wordings in all seven languages. Neither this screen nor the local model can verify that the user or a merchant performed any action.

### Response time and file verification

By default, the enabled assistant can begin checking its private file after 600 ms with a nonempty draft in the foreground. In **Settings → On-device assistant**, users can start this check when they open chat. The early check is off by default. Android battery saver or a reported thermal status of moderate or higher suppresses speculative reads. The temperature check uses the [Android thermal status API](https://developer.android.com/reference/android/os/PowerManager#getCurrentThermalStatus()) on Android 10 or later. Choosing guides only persists across restarts and appearance resets. The same choice is available beside the composer.

During a request the file percentage counts bytes read. Verification still requires the final SHA-256 comparison. Model loading, reading and writing use distinct labels. No partial reply is exposed, including when a request is interrupted.

The file check reads no conversation text and leaves the inference engine closed. Verification and generation share a mutex. On API 27 and later, an unchanged file can reuse that process's successful SHA-256 check for up to ten minutes, even if the native engine was released. The file must have the same owner, device, inode, size, modification time and change time, including nanoseconds. See [Android file metadata](https://developer.android.com/reference/android/system/StructStat). Replacing or removing the model clears the record. Android 8.0 rechecks the full file on each engine load. No hash result is saved to disk. The identity check assumes Android's private app storage and does not prove that the underlying storage is free of silent corruption.

For a controlled comparison, run only `DialogueDeviceTest#timeColdWarmAndReopenedAssistant` with `syntheticTiming=true` on an isolated debug installation. Use a fresh process for each trial, the same verified file, the same prompt and the same CPU backend. The test releases the engine before the third request. Time markers are cumulative milliseconds from entering the call. The first chunk is internal. The UI displays only the finished, screened answer. Use `syntheticPrepare=true` in a separate run to measure sending after verification. This deliberately excludes preparation time.

Three development trials with E4B on an Android 16 x86-64 emulator measured 7.42, 3.90 and 3.75 seconds for the request after releasing the engine. With process-local verification reuse the same request took 2.42, 2.02 and 2.34 seconds. The initial trial built the native cache. Cold and warm file caches and host load can change these times considerably. These measurements do not establish physical phone performance or a reduction in first launch time.

### UI clock and sequential read experiment

The request has a 120-second budget on the I/O dispatcher, including waiting for the engine. A check already running when the user taps Send can finish without starting over. The clock credits time spent advancing through the file after Send. A newly initialized engine also has up to 60 additional seconds for its first inference, when packed weights can still be loading. Both adjustments share a single 180-second cap. This does not give a warm answer a longer deadline. An earlier shared-disk run lost two requests after 120 and 188 seconds. Logging indicated the same file was read again after the first timeout. A test with a simulated clock now exercises an advancing read, a stall, the cap and cancellation. With file credit alone, one request still failed at 134 seconds. A separate timing run measured 8.06 seconds for verification, 19.62 seconds to initialize, 24.08 seconds to the first token and 24.78 seconds for the complete response, all from the start. The next answer took 1.92 seconds. The new policy does not speed up the disk. Cancellation is [cooperative](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines/with-timeout-or-null.html), so a blocking native call may still delay cleanup. Do not equate the budget with a hard wall-clock guarantee. The instrumented conversation journey records the wall clock and the [Compose test clock](https://developer.android.com/develop/ui/compose/testing/synchronization) separately. An earlier run canceled the first draft after roughly 88 seconds. In a subsequent successful run, the first reply's measured wait was 14.9 seconds while the test clock advanced 19.5 seconds. The discrepancy makes the original timing suspect. It does not prove a single cause or a speedup.

Four Android 17 emulator reboots used the same E4B file and a short synthetic question. Ordinary loading took 11.19 and 12.57 seconds to complete the first reply. Reading the packed weights sequentially before engine creation took 13.30 and 12.30 seconds in the intervening trials, counting verification and the extra read. The guest reboot does not flush the host disk cache. Both approaches were much faster than the separate cold-host observations. There was no consistent saving. Keep the extra read confined to the timing test, available with `syntheticReadAhead=true` on a disposable device with an existing engine cache.

### Android 17 emulator checks

In a cold run after restarting a six-core x86-64 API 37.2 emulator with 12 GB configured RAM, E4B took 103.70 seconds to finish a short answer. File verification finished at 51.39 seconds and native initialization at 52.63 seconds. The first generated chunk arrived at 102.93 seconds. The next answer took 1.85 seconds. Reopening the engine with the same verified file took 2.80 seconds including the answer. These are individual observations on a shared host. They show why initialization time alone is a poor measure of the wait. Keep cancellation available throughout.

Use `DialogueDeviceTest#compareCpuConfigurations` with `syntheticCpu=true` to investigate CPU scaling on an isolated debug installation. The same three prompts run at each thread count, with three changes of order and a warm-up after reopening the engine. A development trial on the same emulator gave these median times in milliseconds. Each cell shows **first chunk / finished answer**.

| Threads | Greek recall | English recall | Greek draft |
| --- | --- | --- | --- |
| 2 | 1090 / 2344 | 1069 / 1406 | 1170 / 4503 |
| 3 | 860 / 2018 | 827 / 1175 | 885 / 3870 |
| 4 | 713 / 1859 | 735 / 1074 | 717 / 3864 |

The draft took about as long on three threads as on four. Host load, instruction wording and response length affect timings. Retest on physical ARM devices with memory, thermal and power observations before changing the two-thread default. This trial preceded the later wording changes.

### Following a changing account

When a user explicitly starts a different case, the earlier conversation remains visible but no longer supplies facts, quantities or guide choices. Editing an unanswered message can restore the earlier context. In the same case, a user can correct one detail, ask about earlier information, switch languages or ask to turn the account into a message. The draft uses reported events and corrections without treating the assistant’s guesses or earlier questions as statements of fact. The reading of Greeklish shown to the model is separate from the broader vocabulary used to locate a guide.

The December 29 development run added 54 timed turns in three groups. They cover pending work, alternative explanations, direct questions, corrections, changes of subject, and follow-ups to drafts in Greek, Greeklish and English. Examples include a visit that did not fix the streetlight, an unconfirmed replacement and a seat request that changed after a correction. Read the actual text as well as the assertions. An early answer mentioned a cancellation but also said it was unclear whether the charge remained. Another response used the right verb with an extra pronoun. A shortened message could still depend on the recipient knowing the earlier request.

All 12 groups passed together in 327.04 seconds. For 141 timed replies, the median was 1,879 ms and the nearest-rank 90th percentile was 3,326 ms. The initial request took 12,016 ms. This includes the 87 earlier turns and 54 new ones. Four guide-to-draft requests and six order drafts have no per-turn timings and are excluded from these percentiles. Two separate screen tests passed, including correction, interruption, clearing and emergency handling. In the interactive chat test the first wait was 51.30 seconds. The next three waits were 3.57, 5.66 and 3.41 seconds.

These are synthetic development cases on a shared x86-64 API 37.2 emulator with 12 GB configured RAM, six virtual cores and the two-thread E4B CPU backend. They were used to adjust prompts, vocabulary and checks. They are not independent validation, do not measure performance on physical phones, and do not establish fluency across all seven languages. No model weights changed.

### Summaries, corrected drafts and translations

A recap uses the reader’s own reports. It omits earlier generated answers, standalone drafting instructions and separate questions. An explicit retraction with punctuation such as “Scratch that,” withdraws the last report in this view. It leaves the visible transcript intact. A translation request immediately after a draft retains the draft and, where available, up to two recent reports to help distinguish meanings. Neither operation records a fact or sends the text. If the assembled input exceeds the byte budget the runtime declines it instead of discarding the end of the user’s message.

A later run on the same development emulator passed all 14 opt-in model groups in 396.42 seconds. Of 180 timed turns, including 39 new ones, none was withheld or unavailable. The median was 1,858 ms, the nearest-rank 90th percentile 3,175 ms and the first call 9,949 ms. The same ten guide and order requests were excluded from the timing distribution. Storage was already in use for earlier runs. This was not a cold-storage startup measurement.

In earlier iterations the model repeated a withdrawn address in a draft and translated a restaurant table as a data table. The new checks cover both. They verify selected content and omissions. They cannot rule out other errors. The model still sometimes includes a resolved detail, omits part of the background or uses stiff wording. Independent testing with unseen conversations and native speakers is outstanding.

Three separate on-screen tests passed in 47.09 seconds, including replacing a translation request, checking that its superseded answer leaves the visible history, and verifying that a draft does not change the confirmed case facts.

### Matched conversation trials on Android 17

On 28 December 2026 the [conversation tests](../apps/android/app/src/androidTest/java/gr/myrights/app/DialogueDeviceTest.kt) and prompts recorded in [31c64d4](https://github.com/strmt7/MyRightsGR/tree/31c64d48adfa0cdacaadf6ed61dfeb9030129118bb0c251422967c58fbc2f1c4) were used with five local files. The Qwen3.5 files were enabled only in an isolated debug experiment using their exact sizes and SHA-256 digests. The [registry](../data/model_registry.json) records the source revisions. No Qwen3.5 file is selectable in a distributed build.

The emulator had six x86-64 cores and 12 GB configured RAM. Each trial used two CPU inference threads, LiteRT-LM 0.21.0, a 2,048-token context and at most 192 output tokens. Thinking was disabled. The eight groups comprise 87 timed turns plus four additional draft requests after guide questions. A single wrong or withheld response can fail a group. The timing columns include the 87 attempts even when the answer was withheld. They exclude the four additional requests, screen tests and the separate startup trial. P90 uses the nearest rank.

| Model file | Groups passed | Withheld or unavailable in 87 | Median ms | P90 ms | Maximum ms |
| --- | ---: | ---: | ---: | ---: | ---: |
| Gemma 4 E4B | 8/8 | 0 | 1,948 | 3,143 | 11,950 |
| Gemma 4 E2B | 2/8 | 1 | 699 | 1,194 | 3,116 |
| Qwen3.5 0.8B mixed48 | 0/8 | 12 | 988 | 2,129 | 4,559 |
| Qwen3.5 2B INT8 | 2/8 | 4 | 2,536 | 7,254 | 15,887 |
| Qwen3.5 4B mixed INT4 | 1/8 | 2 | 4,739 | 7,902 | 30,852 |

The 2B model claimed to have written to a shop and obtained a reply. The chat has no way to do either. It also answered three for three ordered and two received. The 4B model changed the sender from one person to several and missed a correction. Shorter instructions for E2B failed all eight groups in a separate experiment. Keep these cases in regression testing. Do not select a model by speed alone.

The E4B prompts were developed with these examples. The result favours that model and is unsuitable for an accuracy claim or a general ranking. Host activity, response length and filesystem caches varied. Independent examples, natural-language review and repeated tests on phones remain essential. Keep the guided route available on every device. No candidate has production approval.

### Quantities in conversation

A small model can know that only part of an order arrived and still subtract the wrong numbers. One development trial even restored an earlier count when asked to draft a note after a correction. For a clear question about missing items, the chat now subtracts the two quantities the user provided on the device. It shows the calculation and can ask for one missing operand. This works without an installed model. Deleting the conversation also clears this context.

[OrderCountsTest](../apps/android/app/src/test/java/gr/myrights/app/ui/OrderCountsTest.kt) covers whole numbers, a limited vocabulary in seven languages and Greeklish, later corrections, a change of speaker and incompatible units. The parser handles a subset of everyday phrasing. It avoids adding deliveries or inferring facts from model output. Unclear questions can need another turn. Unrecognized phrases may take the ordinary chat path. Keep these calculations out of the case, compensation and legal deadlines.

For a supported Greek or English draft after a calculation, the first sentence uses the latest counts from the person writing. The model supplies the request to the shop. Only typed details may support a claim. Screen both parts and withhold contradictory amounts or an unsupported remedy. The checks cannot establish meaning in every formulation. Review the complete draft for omitted requests, changed nouns, tone and agreement.

Run `countsUseCorrectionsAndRequireBothQuantities` to test the generator directly, independently of the calculator. Exercise `orderArithmeticAsksForMissingFactsAndKeepsThemOutOfTheCase` in the UI with and without a model. Add `draftsAfterCalculationsReflectTheLatestQuantities` and `anOrderCorrectionCarriesIntoTheNextDraft` on a disposable device with the matching model. Keep these checks separate from the timing comparisons above.

### Repeatable evaluation

Use an isolated Android Studio emulator, debug application and an empty vault. Import the verified model. Select `DialogueDeviceTest` and `SettingsJourneyTest#conversationRunsOnDeviceAndCanBeInterruptedAndCleared` with runner arguments `syntheticDialogue=true` and `disposableVault=true`. These opt-in tests exercise actual generation and the screen. The default CI suite needs no model file. The fixture prints only its own synthetic answers to instrumentation output. Do not feed real cases to it.

On an API 36 x86-64 emulator with 12 GB configured RAM and two CPU cores, the E4B trial retained corrections, distinguished objects, used follow-up context in Greek and Greeklish and reconstructed a two-event sequence. Twenty-four generated messages across eleven short scripts and the separate screen test passed their assertions. The screen test checked sending, a follow-up, cancellation, clearing and the emergency path. This is a small development suite. Earlier runs informed the prompts and spelling vocabulary. It is not a blind benchmark. Greek agreement, stress and politeness still varied. One draft for a dry cleaner had a grammatical error even though it retained the missing items. In one upgrade test the model mistook a follow-up about a purchase for a request to check an external account. The revised test now checks recall across three additional scenarios. The first cold request can take more than a minute, so test stopping and leaving the page during initialization. Other instruction variants passed the original checks despite dropping an item from a draft or proposing a remedy without being asked. Compare the draft itself with the prompt and the corrected request. New checks look for the described object and requested change. These checks cannot judge naturalness or fidelity on their own. E2B lost details on Greeklish in early trials. Require independent multilingual grading and physical tests before production.

[Artificial Analysis](https://artificialanalysis.ai/articles/gemma-4-everything-you-need-to-know/) reported launch Intelligence Index scores of 19 for E4B and 15 for E2B. Those are general model results, separate from these exact quantizations and the phone tests. The [Greeklish research](https://aclanthology.org/2024.lrec-main.1330/) motivates checking variant spelling and mixed-language input. No external dictionary or dataset from the paper ships in the app.

The Android 17 (API 37.2) E4B development check adds 87 turns in seven scripted tests and four drafts after guide questions. Use `syntheticDialogue=true` on a disposable debug installation with the matching file. Run the dialogue methods individually or together. Exclude the timing and CPU experiments. Also exercise the three settings journeys for mode persistence, reading sources without generation, interruption and clearing. The complete eleven-test run passed the automated checks. The chat tracks whether the previous reply was a draft for the next turn. A draft can use the incident described to a guide without treating the guide's text as testimony.

Review the output separately from the assertion results. In one accepted Greek draft the assistant repeated that a vase arrived broken. Earlier trials conflated pending decisions with refusals, reversed the speaker, copied a question to a merchant or introduced characters from several alphabets within a word. New checks cover corrections, uncertainty and inserted text in unexpected scripts. Independent evaluation on unseen prompts and real devices remains open. Use fictional cases only. The instrumentation stream includes synthetic output and must never be enabled with a user's data.

## Evidence and shortlist

The [independent comparison](https://artificialanalysis.ai/articles/nanbeige4-3-3b-is-the-highest-scoring-open-weights-model-under-20b-total-parameters) and [tiny model table](https://artificialanalysis.ai/models/open-source/tiny) measure general tasks. Their indices have different scales. Compare the same evaluation edition. The language and licence tags below come from model cards and need a new distribution review for any actual converted files.

| Candidate | Intelligence Index | Progress Index | Assessment |
| --- | ---: | ---: | --- |
| [Nanbeige4.3-3B](https://huggingface.co/Nanbeige/Nanbeige4.3-3B) | 15 | 281 | Strongest general candidate in this comparison. 4.17B total parameters, English and Chinese listed, Apache 2.0. Text only. Approximately 121k output tokens per index task raises a latency concern. No verified Greek legal, Android conversion or phone result here. |
| [K2 Horizon 3.7B](https://huggingface.co/IFM/K2-Horizon-3.7B) | 8 | 239 | English listed, Apache 2.0. High generation cost also needs testing. |
| [LFM3-1.7B](https://huggingface.co/LiquidAI/LFM3-1.7B) | — | 229 | Publisher marks the licence as other. Excluded under the dependency policy. |
| [MiniCPM5-2B](https://huggingface.co/openbmb/MiniCPM5-2B) | — | — | English and Chinese listed, Apache 2.0. Distinguish it from the 15B mixture model scoring 11. All resident weights and working memory matter on a phone. |

[Google's LiteRT-LM benchmark](https://developers.googleblog.com/en/blazing-fast-on-device-genai-with-litert-lm/) reports 52 decoded tokens per second for Gemma 4 E2B on a Galaxy S26 Ultra GPU without multi-token prediction. This vendor configuration differs from the CPU tests below. It offers no estimate of Greek speech quality. Use [GreekMMLU](https://arxiv.org/abs/2602.05150) as background when designing language evaluation. No GreekMMLU score was produced here.

## Historical category trials

Inputs are the six synthetic examples in [ModelDeviceTest](../apps/android/app/src/androidTest/java/gr/myrights/app/ModelDeviceTest.kt). They cover two Greek, two Greeklish and two English queries. Results below measure a proposed topic before any guided routing checks. They say nothing about legal accuracy, complete conversations or real-device speed. A null result is an abstention.

- [Qwen3.5-0.8B mixed48](https://huggingface.co/litert-community/Qwen3.5-0.8B/tree/c35e1d1b0a855f085b3ddd970061b0a409293c47), 486,539,264 bytes. The first format returned one correct topic, two wrong and three abstentions. A lost parcel was wrongly treated as fraud. Neither a numbered format nor a bare label produced a correct topic in the repeats. Excluded from the adapter.
- [Qwen3-0.6B dynamic INT4](https://huggingface.co/litert-community/Qwen3-0.6B/tree/8d42ab5f1db14cad987fac57aeb17d070f9e180d), 343,490,560 bytes. Two preliminary formats produced no usable labels. With the final parser, both English queries matched, both Greek and both Greeklish queries abstained. No wrong labels in this tiny run. Elapsed time ranged from 2.64 to 3.54 seconds per query including verification and initialization on an x86-64 API 36 emulator with about 2.6 GB of memory. Debug trial only.
- [Gemma 4 E2B](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm) was evaluated as a high-memory topic option. A previous Greeklish misclassification prevents treating it as reliable. The adapter handles text only.

The [debug adapter](../apps/android/app/src/androidTest/java/gr/myrights/app/ui/PhoneModel.kt) considers only 64-bit ARM or x86, checks Android memory pressure and the exact local file, serializes inference and permits one exact topic. It requires 7 GB total and 3 GB spare above the OS threshold for Gemma, or 2.3 GB and 950 MB spare for Qwen. These are experimental floors, not guarantees. Android low-RAM mode, absent weights, unsupported hardware or an unrecognized response leave the guided fallback available. No app download is attempted.

## Comparing mobile topic suggestions

The debug-only topic comparison now covers all 27 categories, including online platforms. Each of the two sets contains 99 synthetic messages, with 27 in-scope prompts and six unrelated questions per writing system. The lightweight classifier fits 81 profiles from 243 authored phrases. A JVM test checks coverage and rejects normalized overlaps within or between these three sets. Both test sets are developer-authored and have been seen during development. These measurements do not evaluate the conversational assistant.

| Android 17 emulator, API 37.2 | Correct of 27 | Abstained | Wrong topic | False matches among 6 unrelated |
| --- | ---: | ---: | ---: | ---: |
| Development, Greek | 15 | 12 | 0 | 0 |
| Development, Greeklish | 18 | 9 | 0 | 0 |
| Development, English | 22 | 5 | 0 | 0 |
| Second set, Greek | 11 | 16 | 0 | 0 |
| Second set, Greeklish | 15 | 12 | 0 | 0 |
| Second set, English | 12 | 13 | 2 | 0 |

The second set still has two wrong English suggestions and 41 missed topics. A topic suggestion must never confirm a fact, select a remedy or prevent a person from browsing other topics.

### How to repeat the comparison

The model receives one message per conversation. No user text, case material or telemetry was used. Run the normal instrumentation suite for the lightweight classifier. Use an isolated debug installation with an empty vault and one verified file in the debug app's no-backup directory for the optional native trial. In the Android Studio runner select `ModelDeviceTest` with `syntheticModelTrial=true`. Repeat with `secondSet=true`. Only aggregate counts go to `SyntheticTopics`. Read the scores separately from the format tests.

### Earlier comparison with 26 topics

Each set below had 96 messages. The [classifier](../apps/android/app/src/debug/java/gr/myrights/app/ui/TopicClassifier.kt) fitted 78 normalized prototypes to 234 authored phrases, with inverse topic frequency weights for [character n-grams](https://scikit-learn.org/stable/modules/feature_extraction.html). It uses no external ML package. Only training data determines the weights. The initial prototype comparison on the development set produced 61 correct, 13 abstentions and four wrong suggestions. Including three-letter words and requiring a wider lead over the second topic changed this to 53 correct, 25 abstentions and no wrong suggestions on the same set. The thresholds were frozen before the second set. Both sets were written for this project, without independent review.

| Second set, API 36 x86-64 | Correct of 26 | Abstained | Wrong topic | False matches among 6 unrelated |
| --- | ---: | ---: | ---: | ---: |
| Qwen3-0.6B, Greek | 2 | 21 | 3 | 0 |
| Qwen3-0.6B, Greeklish | 0 | 26 | 0 | 0 |
| Qwen3-0.6B, English | 7 | 10 | 9 | 1 |
| Trained classifier, Greek | 11 | 15 | 0 | 0 |
| Trained classifier, Greeklish | 15 | 11 | 0 | 0 |
| Trained classifier, English | 12 | 12 | 2 | 0 |

Qwen's first set had 10 correct, 56 abstentions, 12 wrong topics and no unrelated hits. Its two 96-message batches took 37.313 and 33.532 seconds using one CPU thread and one verified engine per set, with a new conversation for each prompt. This is a label test on an emulator. It cannot establish real-device latency, transcription quality, legal accuracy or conversational intelligence. Qwen weights were unchanged. Qwen remains confined to the isolated benchmark. The earlier debug chat used the smaller classifier for topic suggestions. It has since been replaced by the conversation preview. It never writes facts or decides legal outcomes. Release builds exclude the training data, models and native inference runtime.

Require independent Greek, English and Greeklish review, safe refusal tests, peak memory, battery, thermal, time-to-first-token and sustained latency on real 3–12 GB devices before enabling any model for distribution.

A further Gemma 4 E2B trial on a larger Android 16 emulator used a verified local model and two CPU threads. It produced 51 correct, 19 abstentions and eight wrong suggestions on the development prompts, with five unrelated hits. On the second set it had 43 correct, 18 abstentions and 17 wrong suggestions, plus three unrelated hits. For Greek, Greeklish and English respectively, correct counts were 16, 4 and 23 on this set. A general benchmark cannot substitute for these language-specific checks. Gemma was not fine-tuned. Neither model qualified for distribution.

## Checking generalization

Training records explicitly identify a topic and writing system followed by one or more sample phrases. The trained model does not depend on the order of records or a fixed number of languages or examples. Missing or invalid data leaves the guided conversation available. All training is isolated from device input. Avoid using the two published evaluation sets for further threshold selection or as independent evidence for a new model.

JVM tests generate temporary classes and vary sample counts, writing systems, record order, duplication, punctuation, missing input and equally strong competing topics. Device tests exercise a changed menu order and measure changes after adding a polite introduction, removing a character and omitting a word. An omission can change the meaning, so these checks report changes separately from accuracy. Check both false matches and abstentions. Retain the original results even if a later version performs worse. Use newly collected, independently labelled material before a deployment decision. See [evaluation and leakage](https://scikit-learn.org/stable/modules/cross_validation.html) and [decision thresholds](https://scikit-learn.org/stable/modules/classification_threshold.html).

On the Android 8 emulator, 576 wording variations changed 71 predictions. The model withdrew 62 suggestions, made eight new ones and switched topics once. Seven suggested labels differed from the label of the original unmodified input. Capitalization, whitespace, punctuation and reversing the menu did not change results on the 192 original prompts. This does not establish robustness to every paraphrase, missing fact or dialect.

## Speech is a separate decision

Use the [on-device Android recognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer#createOnDeviceSpeechRecognizer(android.content.Context)) on API 31 and above where installed. Never use an offline preference alone to select a provider. The [ML Kit speech option](https://developers.google.com/ml-kit/genai/speech-recognition/android) also has hardware and language constraints. Neither a text index nor a single successful transcript establishes recognition quality. Compare consented synthetic recordings with near and far speech, noise, accents, amounts, dates and negation. Measure word and critical-field error rates, test offline, and retain the user's review step.

## Conversation and guide handoff

The Android 16 emulator exercises use an opt-in, hash-verified E4B model. They cover 46 synthetic messages in Greek, Greeklish and English. The chat exercise separately checks interruption, deletion, emergency handling and a correction after a rights question goes to a guide. Typed descriptions routed while the model was enabled can rejoin the dialogue as user text. Guide choices and publication cards never become model replies. The chat retrieves numbered publications from catalog titles independently of generation.

For Greek, a direct answer addresses the user, a requested draft speaks for the user and a shortening request edits the previous draft. A new requested outcome takes precedence over shortening. A description on its own should elicit a question. The sender and the recipient can use different grammatical numbers. An explicit switch of sender can add inflection cues for verbs in both the last user account and its draft. The display keeps the original text. Check the articles, stress and verb agreement by reading the whole reply. An early trial changed the possessive pronoun and left a plural verb behind. The text checks reject echoes, some unsupported claims of submission and legal conclusions even when capitals omit Greek accents. These checks do not prove factual accuracy.

Trial outputs included repeated questions, speaker reversals, invented remedies and failure to distinguish an explicit negative from a missing fact. The tests now check several of these failures, including whether the model preserves a correction, avoids selecting a remedy for a customer and actually shortens a requested edit. Review the full responses for agreement, accents, tone, added facts, lost qualifiers and unsupported assurances. The scripted examples were used during development and are unsuitable for measuring accuracy on unseen scenarios. Keep model delivery outside the store build pending independent review of language, safety, device suitability and commercial terms.
