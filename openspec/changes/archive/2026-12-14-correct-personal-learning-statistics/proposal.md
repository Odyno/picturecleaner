# Proposal

## Why

Reference photos from `DCIM/Camera` currently contribute to the label count used to weight and activate the personal classifier, even though they are not decisions made by the user. This can make the classifier appear more trained than it is; deterministic synthetic tests can cover the correction without requiring a private image dataset.

## What Changes

- Count only explicit user decisions when determining personal-model weight and whether it has enough examples to activate; reference photos may remain training examples but must not inflate that count.
- Default document classification to off for users without an existing preference, while preserving preferences users have already set.
- Add focused deterministic unit tests using synthetic embeddings for the personal-label counts and activation behavior; no real-image benchmark is included.
- Keep the current image model unchanged. Model replacement and dataset-based model comparisons are out of scope.

## Capabilities

### New Capabilities

- `personal-classification`: Define how user decisions and reference examples contribute to personal classification, and the default treatment of document scores.

### Modified Capabilities

None.

## Impact

Expected code and test impact: `Ranker`, `Scoring`, label provenance and its Room migration, the document-classification preference, and focused synthetic unit and migration tests. No model assets or image datasets are required; any added test support is test-only. The existing quarantine review and bulk-delete confirmation remain unchanged.
