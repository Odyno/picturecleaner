# media-classification Specification

## Purpose

Classify supported media locally for review while preserving existing media and allowing the application and its model to be redistributed.

## Requirements

### Requirement: Redistributable classification model
The application SHALL distribute model weights with verified provenance and an MIT or Apache 2.0 license permitting commercial use and redistribution. It SHALL include the applicable license and notices, and SHALL NOT distribute the research-restricted model in the current release.

#### Scenario: Release model licensing is verified
- **WHEN** a release is prepared with a replacement model
- **THEN** the exact model weights, source, license and required notices are documented
- **AND** the release does not include the previous research-restricted weights

#### Scenario: Candidate weight license cannot be established
- **WHEN** the license or provenance of a candidate's actual weights cannot be verified
- **THEN** the candidate is not distributed as the release model

### Requirement: Offline model within the APK size budget
The application SHALL include the selected model in the APK and classify supported media without downloading model weights to the device after installation. The complete debug and distributable APK files SHALL each be no larger than 105,183,020 bytes, 120% of the pre-change 87,652,517-byte debug APK.

#### Scenario: Model is available without a network connection
- **GIVEN** the application is installed and the device has no network connection
- **WHEN** supported media is classified
- **THEN** the packaged model is used without downloading model weights

#### Scenario: APK exceeds the agreed size
- **WHEN** the complete debug or distributable APK is larger than 105,183,020 bytes
- **THEN** the size requirement is not met and the candidate is not accepted for release

### Requirement: Compatible image and video scoring
The system SHALL classify supported images and videos locally using preprocessing, text representations and scoring compatible with the selected model. Video scoring SHALL continue to use representative frames, and document classification SHALL continue to respect the user's saved preference.

#### Scenario: Supported image is classified
- **WHEN** a readable supported image is scanned
- **THEN** it receives a score produced by the selected model and compatible text representations

#### Scenario: Supported video is classified
- **WHEN** a readable supported video is scanned
- **THEN** its score is based on representative video frames processed by the selected model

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

### Requirement: Evidence-based model evaluation
The selected model SHALL be compared with the previous model on reproducible public evaluation examples whose usage rights are documented. Results SHALL distinguish false positives on photographs from detection of unwanted images and SHALL state the evaluation's limitations.

#### Scenario: Candidate models are compared
- **WHEN** the same labeled examples are scored by the old and candidate models
- **THEN** the results report false positives on photos and detection of unwanted images at documented thresholds
- **AND** the dataset sources, licenses, selection and evaluation method are recorded

#### Scenario: Evaluation is not representative
- **WHEN** public examples do not represent the user's messenger media or photos
- **THEN** the results disclose that limitation and do not claim equivalent real-world quality

### Requirement: Report performance measurement context
The evaluation SHALL record model size and the environment used for performance measurements. Emulator measurements SHALL NOT be represented as real-phone performance.

#### Scenario: Evaluation runs on an emulator
- **WHEN** performance is measured on the containerized emulator
- **THEN** the results identify the emulator and state that real-phone performance remains unverified
