# Spec Delta

## MODIFIED Requirements

### Requirement: Safe transition between model versions
The system SHALL prevent scores and embeddings from a previous model from being used as current classification results. It SHALL preserve media files, original and current paths, quarantine state and kept state while rebuilding current-model scores for available media, except that quarantine synchronization removes an entry when neither its original nor quarantine path exists.

#### Scenario: Existing media is available after upgrade
- **GIVEN** media scored by the previous model remains available
- **WHEN** the application transitions to the new model
- **THEN** its old score and embedding are not used as current
- **AND** it can be rescored without changing its file or review state

#### Scenario: A previously kept file is present
- **WHEN** the application transitions to the new model
- **THEN** the file remains kept and is not made a scan candidate

#### Scenario: Media cannot be read or migration is interrupted
- **WHEN** rescoring cannot complete or is interrupted and the media entry is retained
- **THEN** the affected media is not selected using a stale score
- **AND** the application exposes the failure or pending state and permits a retry

#### Scenario: Both paths of a quarantined entry are absent
- **GIVEN** a quarantined entry has neither an existing quarantine file nor an existing original file
- **WHEN** quarantine synchronization runs
- **THEN** the entry is removed, including when a storage location is temporarily unavailable
- **AND** its prior review state is no longer available for retry through that entry
