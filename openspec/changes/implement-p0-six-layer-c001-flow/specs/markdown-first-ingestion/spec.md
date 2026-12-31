# Spec: Markdown-first Ingestion

## ADDED Requirements

### Requirement: Frontmatter Metadata Validation
The markdown-first module SHALL parse YAML frontmatter enclosed by `---` and require `id`, `title`, `type`, and `owner` fields, rejecting malformed or missing metadata with a clear error.

#### Scenario: Valid frontmatter accepted
- **WHEN** a Markdown document contains `id`, `title`, `type`, and `owner` in frontmatter
- **THEN** the parser returns the metadata map and Markdown body

#### Scenario: Missing required metadata rejected
- **WHEN** a Markdown document omits `owner`
- **THEN** ingestion fails with `400 BAD_REQUEST` and does not create a raw source

### Requirement: Navigation and On-Demand Context Loading
The module SHALL produce `AGENTS.md` and `index.md` navigation from ingested documents and load only documents referenced by the requested topic.

#### Scenario: Topic context loading
- **WHEN** a caller requests context for `vip-upgrade`
- **THEN** the module returns only documents tagged or linked under that topic

### Requirement: Additive Wiki Ingestion
Ingestion SHALL delegate to `RawSourceIngestionService` with SHA-256 versioning and remain behind `/api/markdown-first/**` without altering `/api/wiki/**` endpoints or HMAC verification.

#### Scenario: Repeated ingestion is idempotent
- **WHEN** the same Markdown document is ingested twice
- **THEN** only one raw source version exists
