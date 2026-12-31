# Spec: Customer VIP Ontology

## ADDED Requirements

### Requirement: Customer VIP Domain Pack
The ontology-platform SHALL ship an independent `customer-vip` domain pack defining Customer, Order, Contract, and Product objects, VIP eligibility function, and `ChangeLevel` action.

#### Scenario: Domain pack loads strictly
- **WHEN** `OntologyLoader` loads `ontology/customer-vip`
- **THEN** `ChangeLevel` and `assessVipEligibility` are present and object types include Customer, Order, Contract, Product

### Requirement: Domain Switch Preserves Default
`ontology.active-domain` SHALL default to `order-exception` so existing production path and tests keep the original ontology.

#### Scenario: Default unchanged
- **WHEN** no `ontology.active-domain` is configured
- **THEN** the `order-exception` ontology directory is loaded

### Requirement: CRM Sync Stub and Readback
`ChangeLevel` execution SHALL synchronize the customer level to a deterministic CRM stub whose state is readable for postcondition verification.

#### Scenario: Level changed and readable
- **WHEN** `ChangeLevel` succeeds for `C001`
- **THEN** the CRM stub reports the new level and the action audit records the sync
