# personal-classification Specification

## Purpose

Personal classification combines the app's initial scores with examples from a user's decisions while using camera references only as supporting training data.

## Requirements

### Requirement: Personal model activation and weight use user decisions only
The system SHALL calculate the personal model's activation thresholds and blend weight from explicit user decisions only. It MAY use reference examples when fitting the model, but reference examples MUST NOT count toward either class threshold or the decision count `n`; activation requires at least 10 user decisions in each class, and the personal blend weight SHALL be `n / (n + 100)`.

#### Scenario: Reference examples alone do not activate the personal model
- **GIVEN** 300 reference keep examples and no user decisions
- **WHEN** the personal model is rebuilt
- **THEN** the personal model remains inactive and its blend weight is zero

#### Scenario: Reference examples cannot satisfy a class threshold
- **GIVEN** 10 user junk decisions, 1 user keep decision, and 300 reference keep examples
- **WHEN** the personal model is rebuilt
- **THEN** the personal model remains inactive because there are fewer than 10 user keep decisions

#### Scenario: Reference examples do not increase the personal blend weight
- **GIVEN** 10 user junk decisions, 10 user keep decisions, and 300 reference keep examples
- **WHEN** the personal model is rebuilt
- **THEN** it is active and its blend weight is `20 / (20 + 100)`

#### Scenario: A user decision on a camera image counts as a decision
- **GIVEN** the user explicitly shares a camera image and marks it as junk
- **WHEN** the personal model is rebuilt
- **THEN** the image counts as a user junk decision and not as a reference example

### Requirement: Document classification is disabled by default
The system SHALL exclude the document score group from the initial junk score when the user has not set a document-classification preference, and SHALL honor an explicitly saved preference.

#### Scenario: No saved preference
- **GIVEN** the user has never set the document-classification preference
- **WHEN** the system calculates the initial junk score
- **THEN** the document score group is excluded

#### Scenario: Existing preference is preserved
- **GIVEN** the user has explicitly enabled document classification
- **WHEN** the system calculates the initial junk score
- **THEN** the document score group is included

### Requirement: Restart learning when the classification model changes
When transitioning to an incompatible classification model, the system SHALL reset prior personal learning and SHALL NOT use old-model embeddings or decisions to train, activate or weight the new personal model. New decisions and reference examples SHALL build learning again under the existing activation rules.

#### Scenario: Existing decisions are reset on upgrade
- **GIVEN** personal decisions and reference examples created with the previous model
- **WHEN** the application transitions to the replacement model
- **THEN** the personal model starts inactive with zero decision count and weight
- **AND** old examples do not contribute to its training or activation

#### Scenario: New decisions rebuild personal learning
- **GIVEN** learning was reset for the replacement model
- **WHEN** the user makes new decisions and the activation thresholds are met
- **THEN** the personal model is trained and weighted using only compatible examples and new user decisions

#### Scenario: Reset does not change media review state
- **WHEN** the application resets previous personal learning
- **THEN** existing media, quarantined files and kept-file states are preserved
