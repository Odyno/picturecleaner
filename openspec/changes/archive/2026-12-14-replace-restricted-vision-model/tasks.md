# Tasks

## 1. Candidate and evaluation

- [x] 1.1 Identify compact candidates that can satisfy the offline APK size budget; verify their provenance, exact revisions, weight licenses and required notices, retaining the existing SigLIP and DataComp review as historical evidence.
- [x] 1.2 Assemble a reproducible public evaluation manifest with photo and unwanted-media categories, labels, source versions, per-item rights and attribution; document missing representative categories and verify all selected inputs can be used as intended.
- [x] 1.3 Run the same documented scoring protocol on compact eligible candidates and the baseline where licensed; report photo false positives, unwanted-media recall, per-category counts, threshold tradeoffs, exported size and emulator timing, including limitations.
- [x] 1.4 Select a model and threshold after reviewing quality, resource tradeoffs and the offline APK budget; if evidence is inadequate, stop and obtain a decision rather than claim parity.

## 2. Compatible model integration

- [x] 2.1 Export the newly chosen pinned visual encoder and matching text embeddings; verify source-framework versus ONNX output parity and document the reproducible export.
- [x] 2.2 Integrate the model's preprocessing, embedding dimensions and scoring semantics for images and video frames; verify focused tests and emulator inference with the actual exported model.
- [x] 2.3 Replace restricted assets in the current release and update README and model-license notices; verify the packaged release contains the chosen offline model and required licenses, not Apple weights.

## 3. Safe model transition and learning reset

- [x] 3.1 Implement an atomic, versioned database transition that resets old labels, references, scores and embeddings while preserving paths, files, quarantine, kept states and settings; verify migration and fresh-install tests.
- [x] 3.2 Implement bounded, resumable rescoring with explicit pending and failure handling; verify interrupted, repeated and unavailable-file cases cannot select stale scores or lose review state.
- [x] 3.3 Coordinate scan, sharing and scoring with the active model generation; verify concurrent transitions and new user decisions never mix incompatible embeddings and that learning restarts under existing thresholds.

## 4. Integration verification

- [ ] 4.1 Run the existing Docker JVM tests, lint, debug build and emulator instrumentation, including upgrade, sharing, quarantine, kept-file, offline classification and retry scenarios; verify complete debug and distributable APK files are each at most 105,183,020 bytes, and record results and real-phone limitations.
- [x] 4.2 Verify the documented model selection, data rights, threshold and evaluation results match the shipped assets and do not claim unmeasured quality or real-phone performance.
