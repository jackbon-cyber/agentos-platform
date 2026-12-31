# Spec: Unified Auth Surface

## ADDED Requirements
### Requirement: Single Decision Point
User-track requests SHALL be authenticated via `IdpAuthenticator` and authorised via action checkers; the service SHALL return one allow/deny decision with reason.

#### Scenario: Authorised OIDC user
- **WHEN** OIDC authentication succeeds and an action checker authorises the action
- **THEN** the decision allows execution and carries the mapped identity

#### Scenario: Unknown track fails closed
- **WHEN** the requested auth track is not OIDC_USER or HMAC_SERVICE
- **THEN** the decision denies execution

### Requirement: Production Enforcement
In production mode a non-enforcing (demo) IdP SHALL NOT authorise user-track requests.

#### Scenario: Demo IdP in production
- **WHEN** production mode is required but the IdP authenticator does not enforce credentials
- **THEN** the decision denies execution with reason `DEMO_IDP_NOT_ALLOWED_IN_PRODUCTION`
