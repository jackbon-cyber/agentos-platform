# Spec: Wiki Lint

## ADDED Requirements
### Requirement: Document Set Linting
The lint service SHALL evaluate a parsed Markdown document set against independent rules and return findings with severity, rule id, document id and message.

#### Scenario: Broken link reported
- **WHEN** a document links to a non-existent document id
- **THEN** a `BROKEN_LINK` error finding names the source and missing target

#### Scenario: Clean set passes
- **WHEN** all documents have unique ids, topics, non-empty bodies and resolvable links, and navigable documents are linked from the set
- **THEN** the report passes with no error findings

### Requirement: Strategy Extensibility
Rules SHALL be independent strategy implementations aggregated by the lint service; adding a rule SHALL NOT modify existing rules.

#### Scenario: New rule registered
- **WHEN** a new `WikiLintRule` implementation is added to the rule list
- **THEN** its findings appear in the report without changes to existing rules
