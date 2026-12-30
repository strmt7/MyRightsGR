# Private E4B experiment

This is an offline development experiment with the text backbone of [Gemma 4 E4B IT](https://huggingface.co/google/gemma-4-E4B-it/tree/4ecc2ba63bcac23ba4a767fc87025b1450f84c9c). The ordinary build and tests require no model, ML installation, archive or external service. The adapter is ineligible for distribution. Its output never sets a legal fact, deadline, claim or destination.

## Scope of the examples

* [Reading questions](reading.json) cover each Greek statute reference selected by [the same scope as the phone index](../ingest/gazette_scope.py). Each pair of original Greek and English examples is bound to the source ID, year, statute number and PDF location. Some questions are written in Greeklish. The prompt includes the related guide titles, a reference, a short project-authored note and checked publication details. Several references can point to different articles of one law.
* [Article questions](provisions.json) use a project-authored explanation of one provision and a question it helps answer about sales, withdrawal, work, tax, data protection, food controls, public services or equal treatment. Each example must match the cited document, article, PDF page, digest and guide. Require each explicitly assigned guide to cite the provision and all its companion sources, for example when a second provision limits application to newer sales contracts. The training run reads the local originals to check the publication references. A matching digest does not establish that an explanation is correct or current.
* [Conversations](dialogues.json) and [follow-ups](followups.json) are invented examples of drafting, correction, role changes, promises, uncertainty and language switching. No imported cases, transcripts, device data, feedback or raw OCR are accepted. Do not copy real complaints into fixtures. Adding a newly cited law without its corresponding example fails the scope check.
* [Development probes](evaluation.json) and [additional questions](challenge.json) are held out of the training loop. Probes include incomplete evidence, competing citations, invented facts and follow-ups. They share subject areas with training. The authors can read them. They are unsuitable for independent qualification.
* The scope excludes uncited laws, copyrighted commentary and third-party web copy. Broader material, including other provisions of EU instruments, circulars, unrepresented provisions of presidential decrees, repeals and subsequent changes, still needs a separate mapping by provision, date, procedure and permitted use. Only the cited metadata and written examples enter this experiment. **It does not train on the complete text of the laws.**

## Run privately

Use a private working directory outside the repository. Run the lightweight tests with `python tools/training/test_training.py`. In the optional pinned environment, `python tools/training/verify_updates.py` compares gradients against a single combined target and simulates interruption and exact recovery on a tiny synthetic model. Do not put an output directory inside the model or archive. Use only a vetted local environment. The tested host profile uses Python 3.15.3 and the official CPU-only PyTorch wheel, without GPU access. Direct package versions and the seven required file digests are in [train.py](train.py). They are experiment inputs, never Android dependencies. Check the provenance, license, third-party notices and compatibility again before changing a version. No model or package is installed by these commands.

1. Run `python tools/training/test_training.py` from the repository root. This checks fixtures and metadata with just the standard library. The source-only path cannot run the trainer.
2. Keep the original tokenizer, chat template, processor and model configuration, generation settings and weights from the pinned revision together. A local `PROVENANCE.json` receipt is optional. The trainer checks the actual bytes even when a receipt exists.
3. Supply the separate local archive. Its dated register, page observations and original PDF hashes must match the selected sources. The archive is opened read-only. No export of the general archive is needed.
4. Choose a new private output folder. For example, with local path variables in PowerShell, run

   ```powershell
   & $python tools/training/train.py --model $source --archive $archive --output $experiment
   ```

5. The process uses one CPU thread at reduced priority and checks available RAM before loading, before generation and per example. Exit 75 indicates resource pressure. Allow the host to recover and repeat with the same arguments plus `--resume`. Reuse only output produced locally by this experiment. The resume manifest binds model, scripts, direct package versions, prompts, reference responses, publication evidence, index digest, seed and optimisation settings. Each assessment also records the exact weight file digest. State files are local safetensors. No pickle checkpoint is loaded.
6. Read each answer in the private `before.json` and `after.json` next to the corresponding dialogue and reference. Check language quality, who did what, omissions, reversals, ungrounded claims, numerical changes and unnecessary advice. Keep responses and generated assets off GitHub.

## What the comparison measures

The [chat template](https://huggingface.co/docs/transformers/chat_templating) uses thinking off. Each training target is the final assistant reply including its end-of-turn token. Prompt tokens, previous turns and the trailing newline do not contribute to the loss. Only query and output projections in two late attention layers receive [LoRA](https://huggingface.co/docs/peft/developer_guides/lora) updates. The base and token embeddings remain frozen. The trainer reloads the saved adapter tensors and checks them against the candidate.

The current trainer makes one pass over the shuffled examples. It groups up to 16 examples per update while holding the graph of one example at a time. Weighting each gradient by the share of supervised tokens recovers the [combined target mean](https://huggingface.co/docs/transformers/grad_accumulation). The peak learning rate is 0.0001, with 5% warmup rounded up to a whole update, then cosine decay. See [Gemma tuning guidance](https://gemma.ai/tuning/best-practices/). The last short group does not get a separate high-weight update. Checkpoints commit only completed groups. A mid-group interruption replays that group.

The same unquantised text backbone, greedy decoding and prompts are used for both measurements. The reference answer is used separately for average negative log likelihood per target token. Lower values mean a greater likelihood for that particular wording. The screen checks required strings, excluded strings and unsupported digits. A response can pass while reversing the speaker or repeating a question. It can fail for a correct paraphrase. Inspect all responses, including passes. Neither measure establishes legal validity, accuracy in free conversation or phone performance.

A [PEFT checkpoint](https://huggingface.co/docs/peft/developer_guides/checkpoint) is separate from the model used by Android. Do not rename it to a phone model or bypass the mobile allowlist. Before any deployment, repeat the comparison on unseen material after independent language and legal review. Qualify an actual exported mobile artifact with the same tokenizer and prompt policy used on-device. Verify architecture, supported operators, quantisation drift, safety filters, response quality, throughput, memory, battery, cancellation, packaging, notices and distribution rights. Keep the existing mobile candidate until these checks have an explicit outcome.

## First candidate, 29 December 2026

**Rejected.** Run `4e8c03746ef392168d18d76c5ec3d932c3c3bacecfee93a14b1a1c2719b8029a` used 140 examples in one pass on the unquantised text model. The adapter stayed off the phone. The 18 development prompts were decoded greedily on the same host with the same prompt format before and after the update.

| Measurement | Original | With adapter |
| --- | ---: | ---: |
| Mean negative log likelihood per target token, lower is better | 1.8535 | 1.0793 |
| Responses passing the lexical screen | 14/18 | 12/18 |
| Responses with an unsupported number detected | 0/18 | 0/18 |

Reading all 36 responses exposed a serious regression. The original model acknowledged that the offer might not apply. Its adapted answer treated a conditional refund as established. Both models confused receiving a letter with sending it, omitted the law number in one citation and failed to explicitly discourage password sharing. The adapted model answered a corrected meeting location more directly. Improved likelihood on reference text did not establish better judgment. The lexical screen also missed changes of speaker and rejected valid paraphrases.

Handle actions, delivery status and credentials at the application boundary. Require evidence for each case fact and keep missing conditions visible. Revisit the training mix and evaluate new candidates on broader scenarios before mobile conversion. These prompts are now known regression examples. Keep a separate, unseen evaluation set for qualification.

## Second candidate, 30 December 2026

**Rejected.** Run `f70de79e2d38951340b14995e865f1f7dabd9bd9c2ba59b6a017cb4b80e8cede` at revision `6e89e05` used 220 examples and 14 updates. The inputs included questions on 19 provisions, 49 publication references for 34 national laws and 84 dialogue examples. This was an offline CPU experiment. No adapter was added to the app.

| Development measure | Original | With adapter |
| --- | ---: | ---: |
| Mean negative log likelihood per target token | 2.0893 | 2.0692 |
| Dialogue answers passing the word checks | 20/32 | 20/32 |
| Answers with a supplied provision passing the word checks | 2/8 | 2/8 |
| Answers cut off during generation | 2/40 | 2/40 |

Of 40 greedy responses, 39 matched the original text exactly. In the one changed answer the model lost a detail about a key. The responses still switched who had sent a shipment, assumed what a public body had received and omitted the need for service of a claim when explaining a period for severance. A correct refusal to guarantee a loan item failed a word check. One answer on dismissal and another on the timing of a tax appeal ran out of space. The screen misses meaning in both directions. The first and second experiments have different development sets.

Test the cost and quality of concise prompts and adequate answer length separately from the effect of training. Preserve role, negation, time, conditions and the requested action in evaluation. Compare a frozen base before tuning, keep new examples apart from the assessment, and check performance on the intended mobile runtime. Expanding the current data with questions about EU instruments does not change the results of this experiment.
