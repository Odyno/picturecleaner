# Proposal

## Why

The current image-text model is restricted to research and is unsuitable for a redistributable product. Replace it with a commercially usable, permissively licensed model while protecting existing media and evaluating the tradeoff between classification quality and mobile efficiency.

## What Changes

- Select a vision-language model whose actual weights are distributable for commercial use under MIT or Apache 2.0, with verified provenance and required notices.
- Keep the model bundled for offline use and limit the complete APK to 105,183,020 bytes, 20% above the current 87,652,517-byte debug APK; do not download model weights to the device after installation.
- Compare candidates against the current model using reproducible, legally usable public images and document limitations; do not claim equivalent quality without evidence.
- Integrate the selected model for image and video classification, including its matching preprocessing, text embeddings, scoring and threshold.
- **BREAKING**: Reset personal learning on migration because embeddings from different models are incompatible. Preserve media, quarantine and restored-file states.
- Recompute scores safely for available media without treating stale scores or embeddings as current; handle interruption and unavailable files explicitly.
- Verify model integration using the existing containerized tests and emulator; record that real-phone performance remains unverified until separately measured.

## Capabilities

### New Capabilities

- `media-classification`: Redistributable model selection, media scoring, safe model transition and reproducible evaluation.

### Modified Capabilities

- `personal-classification`: Reset incompatible learning on a model change and relearn from subsequent decisions.

## Impact

- Android image/video inference, scoring, database migration, scan and quarantine flows.
- Model and text assets, export and calibration scripts, model license and README.
- Public benchmark inputs and reproducible evaluation tooling, container-based tests and emulator validation.
- Existing model weights and embeddings cannot be carried forward as active data; deleting old git history is not part of this change.
