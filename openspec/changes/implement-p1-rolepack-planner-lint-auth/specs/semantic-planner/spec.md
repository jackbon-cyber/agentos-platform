# Spec: Semantic Planner

## ADDED Requirements
### Requirement: Goal-Driven Planning
The planner SHALL implement the agent-platform `Planner` port and map recognised goals to ordered steps; unrecognised goals SHALL fall back to the template planner.

#### Scenario: C001 VIP goal
- **WHEN** the goal mentions a customer/VIP upgrade for a customer code
- **THEN** the plan contains knowledge, eligibility, approval, ChangeLevel, CRM sync and readback steps in order

#### Scenario: Unknown goal
- **WHEN** no semantic mapping matches
- **THEN** a single-step template plan is returned (never an empty plan)
