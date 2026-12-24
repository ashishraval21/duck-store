# ADR-001: Modular monolith

**Status:** accepted

## Context
Two capabilities (warehouse, order pricing) share one small data set. Pricing needs warehouse prices.

## Decision
One Spring Boot application, one PostgreSQL database, two packages: `warehouse` and `store`.
`store` may use only `warehouse.api` (the `DuckPriceCatalog` interface and the `Color`/`Size`
enums). It never sees the entity or the repository. ArchUnit tests enforce both directions.

## Alternatives
- **Microservices:** adds a network call, partial failure and a second deployment for no scaling or
  team-ownership need.
- **Single layered package:** simpler, but nothing stops pricing from reaching into persistence.

## Consequences
Extracting the store later means implementing `DuckPriceCatalog` over HTTP. Until then both modules
are released together.
