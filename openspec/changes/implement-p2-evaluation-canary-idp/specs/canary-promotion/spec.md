# Spec: Canary Promotion

## ADDED Requirements
### Requirement: Guarded Promotion
Promotion SHALL raise the canary percent of the currently effective version only, through the existing append-only release path with audit.

#### Scenario: Promote increases percent
- **WHEN** current percent is 10 and target is 50
- **THEN** a new release record for the same version at 50% is appended and routing uses 50%

#### Scenario: Non-increasing target rejected
- **WHEN** target percent is ≤ current percent or > 100
- **THEN** promotion fails with `INVALID_REQUEST` and history is unchanged
