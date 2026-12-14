# Design

## Context

The current checkout already contains PE-Core-T, its license, notice and export
tooling, but these changes have not replaced the older model on the public
default branch. See the proposal for the intended publication scope.

## Goals / Non-Goals

**Goals:**

- Make the current source tree and documentation internally consistent.
- Distinguish documented evidence from unverified quality and release claims.
- Preserve existing user work while preparing an inspectable source change.

**Non-Goals:**

- Changing classification or quarantine behavior, replacing the model, creating
  an evaluation dataset, building a signed APK, or rewriting Git history.
- Committing or pushing changes as an implicit consequence of planning or checks.

## Decisions

### Current information versus history

Document PE-Core-T as the only current model, its exact origin, licensing and
export procedure. Keep migration guidance where it is useful and retain archived
OpenSpec artifacts as historical records. Avoid editing history to make older
documents read as if they were written for the current model.

### State the quarantine exception

Update the current specification to describe the behavior already chosen and
implemented: synchronization drops a quarantined entry if neither path exists,
including during temporary storage unavailability. This is a documentation and
specification correction, not a change to deletion or recovery behavior. The
alternative of changing the implementation would reverse an existing decision.

### Treat publication as a source-tree review

Review current documentation, tracked and untracked intended source files,
model assets, notices and ignore rules together. Verify the planned changes
without exposing private media or including build outputs. The remote branch
continues to contain the old model until the user separately publishes the new
source; the old model will still be present in reachable Git history afterward.

### Be explicit about missing evidence

The public evaluation was limited and the previously generated evaluation
materials are not present in the current tree. Do not promise reproducibility
of absent materials, recreate a dataset, invent metrics, or claim real-world
model parity. Flag any remaining mismatch between specifications and available
evidence rather than silently marking it resolved. Verify export parity and
model provenance using the existing tooling and existing assets where practical.

## Risks / Trade-offs

- [Old weights remain publicly reachable in history] -> Disclose this separately;
  handling history is deferred and requires a separate decision.
- [Unavailable storage causes a missing quarantine entry to be removed] ->
  Document the existing limitation in both the user-facing and normative text.
- [Evaluation and signed-release evidence is incomplete] -> State the limits;
  source readiness does not establish real-phone quality or release APK readiness.
- [A dirty checkout may contain user work or personal files] -> Inspect the
  intended file list and ignore rules without deleting or staging unrelated data.

## Migration Plan

No application or data migration is planned. Prepare and validate the source
changes locally; publication and any history operation require separate user
authorization. Revert documentation changes selectively if needed without
discarding unrelated checkout changes.
