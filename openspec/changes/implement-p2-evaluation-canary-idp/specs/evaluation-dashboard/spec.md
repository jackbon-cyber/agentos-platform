# Spec: Evaluation Dashboard

## ADDED Requirements
### Requirement: Unified Read Model
The dashboard SHALL aggregate, for the authenticated tenant only: eval run count, sample totals, passed count and pass rate, telemetry counts by type, and (when artifact+environment given) current release version and canary percent.

#### Scenario: Tenant with data
- **WHEN** the tenant has eval runs and telemetry and a current release exists
- **THEN** all sections are populated with tenant-local numbers

#### Scenario: Empty tenant
- **WHEN** the tenant has no runs, telemetry or releases
- **THEN** counts are zero, pass rate is 0, current version is null — no error
