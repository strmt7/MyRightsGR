# Small models on Android

Decision record, 27 December 2026. The release build uses local guided conversation. It includes neither generative weights nor the debug LiteRT-LM engine. Keep access to the guides on Android 8 and later even when voice or inference is unavailable.

## Evidence and shortlist

The [independent comparison](https://artificialanalysis.ai/articles/nanbeige4-3-3b-is-the-highest-scoring-open-weights-model-under-20b-total-parameters) and [tiny model table](https://artificialanalysis.ai/models/open-source/tiny) measure general tasks. Their indices have different scales. Compare the same evaluation edition. The language and licence tags below come from model cards and need a new distribution review for any actual converted files.

| Candidate | Intelligence Index | Progress Index | Assessment |
| --- | ---: | ---: | --- |
| [Nanbeige4.3-3B](https://huggingface.co/Nanbeige/Nanbeige4.3-3B) | 15 | 281 | Strongest general candidate in this comparison. 4.17B total parameters, English and Chinese listed, Apache 2.0. Text only. Approximately 121k output tokens per index task raises a latency concern. No verified Greek legal, Android conversion or phone result here. |
| [K2 Horizon 3.7B](https://huggingface.co/IFM/K2-Horizon-3.7B) | 8 | 239 | English listed, Apache 2.0. High generation cost also needs testing. |
| [LFM3-1.7B](https://huggingface.co/LiquidAI/LFM3-1.7B) | — | 229 | Publisher marks the licence as other. Excluded under the dependency policy. |
| [MiniCPM5-2B](https://huggingface.co/openbmb/MiniCPM5-2B) | — | — | English and Chinese listed, Apache 2.0. Distinguish it from the 15B mixture model scoring 11. All resident weights and working memory matter on a phone. |

[Google's LiteRT-LM benchmark](https://developers.googleblog.com/en/blazing-fast-on-device-genai-with-litert-lm/) reports 52 decoded tokens per second for Gemma 4 E2B on a Galaxy S26 Ultra GPU without multi-token prediction. This vendor configuration differs from the CPU tests below. It offers no estimate of Greek speech quality. Use [GreekMMLU](https://arxiv.org/abs/2602.05150) as background when designing language evaluation. No GreekMMLU score was produced here.

## Local trials

Inputs are the six synthetic examples in [ModelDeviceTest](../apps/android/app/src/androidTest/java/gr/myrights/app/ModelDeviceTest.kt). They cover two Greek, two Greeklish and two English queries. Results below measure a proposed topic before any guided routing checks. They say nothing about legal accuracy, complete conversations or real-device speed. A null result is an abstention.

- [Qwen3.5-0.8B mixed48](https://huggingface.co/litert-community/Qwen3.5-0.8B/tree/c35e1d1b0a855f085b3ddd970061b0a409293c47), 486,539,264 bytes. The first format returned one correct topic, two wrong and three abstentions. A lost parcel was wrongly treated as fraud. Neither a numbered format nor a bare label produced a correct topic in the repeats. Excluded from the adapter.
- [Qwen3-0.6B dynamic INT4](https://huggingface.co/litert-community/Qwen3-0.6B/tree/8d42ab5f1db14cad987fac57aeb17d070f9e180d), 343,490,560 bytes. Two preliminary formats produced no usable labels. With the final parser, both English queries matched, both Greek and both Greeklish queries abstained. No wrong labels in this tiny run. Elapsed time ranged from 2.64 to 3.54 seconds per query including verification and initialization on an x86-64 API 36 emulator with about 2.6 GB of memory. Debug trial only.
- [Gemma 4 E2B](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm) remains a separate high-memory debug option. A previous Greeklish misclassification prevents treating it as reliable. The adapter handles text only.

The [debug adapter](../apps/android/app/src/debug/java/gr/myrights/app/ui/PhoneModel.kt) considers only 64-bit ARM or x86, checks Android memory pressure and the exact local file, serializes inference and permits one exact topic. It requires 7 GB total and 3 GB spare above the OS threshold for Gemma, or 2.3 GB and 950 MB spare for Qwen. These are experimental floors, not guarantees. Android low-RAM mode, absent weights, unsupported hardware or an unrecognized response leave the guided fallback available. No app download is attempted.

For a repeat, use an isolated debug installation with an empty vault and synthetic data. Provision one verified file in the debug app's no-backup directory under the exact filename in the adapter. Use the Android Studio runner with the class above and instrumentation argument `syntheticModelTrial=true`. Inspect the six indexed `SyntheticTopics` entries. A successful test means the format checks ran. Read the match and abstention counts separately. Ordinary instrumentation never opts into that trial. Require blinded held-out Greek, English and Greeklish review, safe refusal tests, peak memory, battery, thermal, time-to-first-token and sustained latency on real 3–12 GB devices before enabling any model.

## Speech is a separate decision

Use the [on-device Android recognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer#createOnDeviceSpeechRecognizer(android.content.Context)) on API 31 and above where installed. Never use an offline preference alone to select a provider. The [ML Kit speech option](https://developers.google.com/ml-kit/genai/speech-recognition/android) also has hardware and language constraints. Neither a text index nor a single successful transcript establishes recognition quality. Compare consented synthetic recordings with near and far speech, noise, accents, amounts, dates and negation. Measure word and critical-field error rates, test offline, and retain the user's review step.
