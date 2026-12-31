# Spec: Full-Stack Composition Deployment

## ADDED Requirements

### Requirement: Single-Stack Full Composition
`agentos-platform/deploy/docker-compose.yml` SHALL define PostgreSQL, Redis, agentos-app, ontology-platform, wiki-service, and agent-platform with service-name addressing and a shared `.env.example`.

#### Scenario: Stack definition complete
- **WHEN** the compose file is parsed
- **THEN** all four core services and required infrastructure are declared with matching environment keys

### Requirement: Cross-Repo Release Manifest
`agentos-platform/deploy/release-manifest.yaml` SHALL pin the tested commit/ref of each included repository and the Dockerfile path for each service, including `wiki-service/Dockerfile`.

#### Scenario: Manifest covers included repos
- **WHEN** the release manifest is read
- **THEN** it lists `agentos-platform`, `wiki-service`, `ontology-platform`, and `agent-platform` with explicit refs and build contexts
