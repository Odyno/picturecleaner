# Tasks

## 1. Current model and source documentation

- [x] 1.1 Audit `README.md`, `CLAUDE.md` and model notices against the current PE-Core-T assets, export tooling and implementation; update mismatches and verify current instructions and license references resolve.
- [x] 1.2 Remove guarantees that real photos cannot be selected, and document the existing missing-quarantine-entry behavior; verify both descriptions against the implemented scan and synchronization paths.
- [x] 1.3 Review references to the original model and evaluation evidence; retain useful migration and historical context, preserve archived artifacts, and verify no current documentation claims absent results or unmeasured quality.

## 2. Specification alignment

- [x] 2.1 Check the `media-classification` delta against synchronization and retry behavior, including temporarily unavailable storage; verify the matching existing tests or report any missing evidence.
- [x] 2.2 Sync the approved delta into the main specification without altering unrelated requirements, then run `openspec validate --specs`.

## 3. Source publication readiness

- [x] 3.1 Inspect tracked and untracked intended source changes, licenses, notices, model assets and ignore rules; produce an explicit publication file list and verify it excludes personal media, generated outputs and obsolete current-model artifacts.
- [x] 3.2 Run the relevant existing Docker-based source checks and model export tests, or document specific blockers; verify model provenance and prompt compatibility without reconstructing a dataset or overwriting production assets.
- [x] 3.3 Review the final source diff and validation results, including the deferred old Git-history exposure and unsigned-release limitation; confirm no commit, push or history rewrite was performed.
