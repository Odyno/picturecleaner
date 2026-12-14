# Spec Delta

## ADDED Requirements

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
