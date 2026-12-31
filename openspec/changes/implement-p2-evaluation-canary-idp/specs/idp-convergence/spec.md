# Spec: IdP Convergence

## ADDED Requirements
### Requirement: Convergence Status
The identity status SHALL report IdP mode description, credential enforcement, demo account count, a `CONVERGED`/`DEMO_ONLY` verdict and `productionReady` (enforced credentials AND production mode).

#### Scenario: Demo IdP
- **WHEN** the authenticator does not enforce credentials
- **THEN** verdict is `DEMO_ONLY` and `productionReady` is false

#### Scenario: Enforcing IdP in production
- **WHEN** credentials are enforced and production mode is on
- **THEN** verdict is `CONVERGED` and `productionReady` is true
