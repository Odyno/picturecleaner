# Design

## Context

`Label` currently stores an embedding and a junk/keep value keyed by original path, but does not distinguish camera reference examples from user decisions. `Scoring.buildRanker()` passes every label to `Ranker.build()`, which uses the full set both to decide whether there are enough examples per class and to calculate the personal blend weight. `ShareActivity` can accept a camera image as an explicit user decision, so path alone is not a reliable provenance marker. The model statistics UI also identifies references by path. Document classification currently defaults to enabled when no preference has been stored.

The quarantine screen already presents its items and requires a confirmation dialog before bulk deletion; that behavior is unchanged.

## Goals / Non-Goals

**Goals:**
- Keep reference embeddings available as training examples while excluding them from user-decision thresholds and blend weight.
- Preserve existing user labels and stored document-classification preferences.
- Make the personal-label counts and default scoring behavior testable without image files or model assets.

**Non-Goals:**
- Replace or benchmark the image model, reset embeddings, or require a real-image dataset.
- Change quarantine review or deletion behavior.

## Decisions

### Persist label provenance

Add an `isReference` field to `Label`. Camera examples inserted by the scan flow set it to `true`; labels created from a user action (share as junk or restore as keep) set it to `false`. This is explicit and remains correct when a user shares a file from `DCIM/Camera`, unlike deriving provenance from the path alone.

For the Room v2-to-v3 migration, add the non-null field with a default of `false`, then backfill legacy reference labels: mark a camera-path label as a reference only when it is a keep label and there is no matching `images.originalPath` row. Legacy junk labels and camera-path labels with an image entry are user decisions. Existing reference entries were not scanned as candidates, while sharing a camera image creates an image entry; this lets the migration distinguish the known legacy cases without discarding labels.

Alternative considered: infer references from the camera path at ranking time. Rejected because the share entry point accepts camera images and would misclassify explicit decisions.

### Separate training samples from decision statistics

Continue fitting the personal logistic regression with all labeled embeddings, including reference keeps. Pass user-decision junk/keep counts separately to `Ranker`; activate only when each user-decision class reaches 10, and compute `n / (n + 100)` from user decisions only. Update the displayed reference count to use `isReference`, so camera decisions are not subtracted from the user's keep count.

Alternative considered: remove reference samples from training. Rejected because camera examples remain useful as keep examples; only their contribution to the personal decision count is incorrect.

### Default document classification off without overwriting user choice

Read the preference with `false` as the missing-key default. SharedPreferences continues to return any explicitly stored `true` or `false`, so no preference migration or reset is needed.

### Verify with synthetic tests and a database migration test

Use deterministic embedding arrays to test personal activation and weight independently of image data. Add a Room migration regression test for legacy camera references, camera-path user decisions, and ordinary user labels; this protects the backfill rule without needing a media dataset.

## Risks / Trade-offs

- [Legacy camera labels have no stored provenance] -> Backfill using both the old path/class convention and the presence of a matching image entry; cover these cases in a migration test.
- [A future reference source is not under `DCIM/Camera`] -> Set provenance at reference-label creation rather than relying on path parsing in the ranking code.
- [Room schema changes require a valid forward migration] -> Register v2-to-v3 alongside the existing v1-to-v2 migration and verify migration behavior with the old schema.

## Migration Plan

1. Add the `isReference` label field and register the Room v2-to-v3 migration with the legacy backfill.
2. Mark newly created reference labels at insertion; leave user-action labels classified as user decisions.
3. Use provenance for Ranker counts and model statistics, and change only the missing preference default.
4. Keep existing embeddings, labels, and saved preferences; no classifier reset is required.

## Open Questions

None.
