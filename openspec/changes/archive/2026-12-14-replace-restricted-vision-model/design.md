# Design

## Context

See the proposal for motivation. The app persists image embeddings and decision labels, including labels for files already deleted. MobileCLIP2-S0 currently uses a 256-pixel RGB input, a 512-dimensional embedding, cached text vectors and a fixed scoring formula. The selected model may require different preprocessing, dimensions and score calibration. The app runs inference locally; an emulator is available but a real-device performance test is deferred.

## Goals / Non-Goals

**Goals:**
- Replace restricted weights without mixing model versions or changing existing media review states.
- Make candidate selection and public-data evaluation reproducible, while reporting uncertainty.
- Keep compatibility with the current personal-learning thresholds and document preference.
- Bundle the model for offline use and keep the complete APK within the agreed size budget.

**Non-Goals:**
- Rewrite Git history or assert that existing published history no longer contains Apple weights.
- Claim real-device speed or equivalence on personal media from emulator or public data alone.
- Add a hosted inference service, send private media to third parties, or train a new foundation model.

## Decisions

### Select and validate an actual checkpoint

The evaluation of SigLIP 2 Base and OpenCLIP ViT-B/16 DataComp is retained as historical evidence, but their measured full-precision visual encoders exceed the agreed APK budget. The user's prior provisional SigLIP selection is withdrawn. Identify and evaluate smaller checkpoints without assuming that quantization preserves quality: the initial SigLIP int8 experiment changed six of twenty decisions at the provisional threshold. Verify each exact checkpoint's owner, revision, license, permitted redistribution and mandatory notices; exclude weights with unclear provenance or restricted terms. MIT and Apache 2.0 are acceptable. Respect model-card deployment cautions separately from license terms. Benchmark the visual encoder that would actually ship, and record its size and compatibility with Android ONNX Runtime. Keep only the selected distributable assets in the release; no downloaded model is assumed to inherit its code repository's license.

The complete APK must be at most 105,183,020 bytes, calculated as 120% of the existing 87,652,517-byte debug APK measured before this model change. Measure the actual built debug and distributable APK files in bytes, rather than estimating from model size, and do not accept either over the cap. The model must be packaged in the APK and usable offline; downloading model weights to the device after installation is not an alternative. Build-time model acquisition inside the development container is distinct from device downloads and must not be assumed without resolving repository distribution separately.

### Compare the task, not only generic benchmarks

Use the same documented, reproducibly selected public examples and label policy for each candidate and the baseline. Include real photographs and unwanted content representative where feasible, and report false positives on photographs, unwanted-image recall, counts, thresholds and per-category results. Document selection, source, versions, rights and attribution per item; avoid committing dataset images unless their redistribution rights are verified. CIFAKE can be an auxiliary check only: its tiny images and real-versus-synthetic labels do not model the app's review task. Gaps such as family photos and greeting cards must be explicit. Evaluate the existing Apple model only within its applicable license and do not redistribute it with the replacement.

Compare model size, export compatibility, and emulator inference timing with the same configuration. Record preprocessing, prompt set, aggregation and any calibration procedure; compare thresholds using the same evaluation protocol rather than transferring `0.8` uncritically. Present results for a selection decision; do not declare equal quality or phone performance without representative evidence. If quality or resource tradeoffs cannot be evaluated or accepted, stop selection and report the gap rather than silently choose.

### Export a matched model package

Export the chosen image encoder and matching text embeddings together, pinned to a model revision and prompt set. Carry the model's required input dimensions, pixel normalization and text similarity semantics through export, Android inference and evaluation. A SigLIP-style model may not use the current CLIP softmax semantics; validate its score mapping rather than assuming it. Check export parity against the source framework and ensure video frame aggregation, image preprocessing and stored embedding dimensions agree. Replace the Apple license and assets in the current release and document all applicable notices.

### Reset personal learning and invalidate previous scores

Use an explicit model generation/version in persisted state. Atomically initialize the new generation, clear prior personal training labels and reference examples, and invalidate previous scores and embeddings while preserving image rows, original/current paths, `KEPT` and `QUARANTINED` states, files, and user settings. Never infer compatibility from embedding length. Prevent scanning, shared-image decisions and rescoring from racing the transition or reading stale-generation values. A newly shared or decided item must be embedded with the active model.

Recompute embeddings and scores for available media with bounded, resumable work. Pending, unavailable or failed items must not qualify for threshold-based movement on old scores; surface failures and allow retry. Quarantine remains reviewable throughout and kept files stay protected. Keep references eligible to be repopulated according to existing rules, but do not count them as user decisions. Rebuilding the personal model uses only new-generation examples. Compared with retaining two encoders or trying to map incompatible embeddings, this honors the requested reset and avoids retaining restricted Apple assets.

## Risks / Trade-offs

- [False positives or missed junk] -> Compare category-level results and review thresholds; public samples are not a substitute for personal-device evaluation.
- [Larger/slower model] -> Reject APKs above the fixed byte limit, measure exported size and emulator timings, report environment and defer real-phone conclusions.
- [Interrupted migration or inaccessible media] -> Persist generation and pending state, preserve files, make retries safe, and test interrupted/repeated upgrades.
- [Lost historical learning] -> The user chose a fresh start; deleted files cannot produce new embeddings. Do not silently restore old examples.
- [Prior Apple weights remain in repository history] -> Remove them from the current release and report that history is outside this change; redistribution of historical commits requires separate license review.

## Migration Plan

1. Select the checkpoint and complete evaluation before integrating it; obtain user review if the balance cannot be established.
2. Introduce a database migration with an atomic generation switch, personal-learning reset and score invalidation. Do not move or delete media.
3. Resume current-model scoring for eligible available media; keep missing and failed entries out of automatic candidate selection and expose retry.
4. Verify upgrades, interruption, sharing, quarantine, kept files and new decisions on the emulator. Update model notices and document benchmark limitations.

An application downgrade must not interpret new-generation embeddings as old ones: require a compatible database backup or a fresh rescan rather than claiming automatic rollback. A backup may contain personal data and is managed locally.
