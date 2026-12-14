# Proposal

## Why

The public default branch still contains the original model while the replacement
and its documentation are local changes. The source repository needs a coherent,
honest description of the current application and its remaining limitations.

## What Changes

- Align current documentation and publication checks with PE-Core-T, its
  licensing, export tooling and actual application behavior.
- Correct the current specification for quarantined entries whose original and
  quarantine paths are both absent, including temporary storage unavailability.
- Retain references to the original model as historical context, not as the
  current model, and preserve archived change artifacts as history.
- Check the intended source changes and their tests before publication; report
  evidence gaps without inventing results or reconstructing a dataset.
- Prepare source publication only. Do not rewrite Git history, push changes or
  produce a signed release APK as part of this change.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `media-classification`: clarify the existing missing-quarantine-entry
  synchronization behavior and its limits on review-state preservation.

## Impact

- `README.md`, `CLAUDE.md`, model provenance and export documentation.
- `openspec/specs/media-classification/spec.md`, through this change's delta.
- Publication review of source, tests, licenses and tracked model assets.
- No application behavior, Git history or remote repository changes are intended.
