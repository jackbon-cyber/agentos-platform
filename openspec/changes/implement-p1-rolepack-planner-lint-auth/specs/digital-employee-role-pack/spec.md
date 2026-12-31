# Spec: Digital Employee Role Pack

## ADDED Requirements
### Requirement: Role Pack Completeness
A role pack SHALL declare responsibilities, knowledge topics, skills, tools, permitted actions, workflow steps, autonomy level (L1/L2/L3), five-list coverage and at least one KPI target.

#### Scenario: Incomplete pack rejected
- **WHEN** a pack has an empty KPI list or blank role code
- **THEN** construction fails with `IllegalArgumentException`

### Requirement: Autonomy Gate
L1 packs SHALL require approval for every action; packs SHALL deny actions outside their permission list.

#### Scenario: L1 approval gate
- **WHEN** an L1 role pack executes an action without approval
- **THEN** the runtime pauses at the approval gate
