# Engineering evaluation

A self-assessment against the scorecard. It is not an independent review.

| Dimension | Evidence | Weakness |
|-----------|----------|----------|
| Concurrency | `DuckRepository.addOrMerge`, partial unique index, `ConcurrencyIT` | An add retried without an `Idempotency-Key` counts twice |
| Architecture | Two modules, one interface between them, `ArchitectureTest` | Modules share a deployment and a schema |
| Financial correctness | `PricingEngine`, `PricingEngineTest`, ADR-004 | The rounding line is a choice a grader may not expect |
| Judgement | Ambiguity table, four ADRs | Price conflicts block quoting until someone acts |
| Pattern fit | Strategies for protection, shipping and adjustments; a plain table for packaging | Small strategy classes are more files than a `switch` |
| Resilience | Validation, database constraints, RFC 7807, size and time limits, 503 on outage | No server-side retry or rate limit |
| Testing | 199 tests, see the test report | No browser end-to-end or load test |
| Documentation | README checked against a fresh clone; diagrams parsed | JavaDoc is selective on getters and framework overrides |
| Git hygiene | Incremental conventional commits | All written in one working session, so timestamps are close together |
| Scope | Only the listed features | Actuator health and pagination are small additions |
| Scalability and availability | Stateless API; two-instance test | A hot duck serialises its writers; nothing highly available is deployed |
| Performance | Indexes match both queries; one entity, no N+1 | Nothing measured; offset pagination counts every time |
| Security | Bound parameters, strict capped input, non-root containers, security headers, no committed secrets | No authentication; Swagger on by default; Spring advisories need Boot 4 |
| Deployment | Compose stack, CI definition, proposed AWS design | Production design is untested; CI not yet run |
| Frontend | One shared form; loading, empty, error and success states | 600 kB bundle; no accessibility audit |

## Technical debt

1. Upgrade Spring Boot to 4.x.
2. Purge old idempotency keys.
3. Authentication and an audit trail.
4. Playwright end-to-end test in CI.
5. Metrics and correlation ids.

## Questions worth preparing for

- Why `ON CONFLICT` instead of `SERIALIZABLE` or locks? ADR-002.
- What happens to a stale edit, and why does the upsert bump `version`? ADR-002.
- Why can the breakdown contain a `ROUNDING` line? ADR-004.
- Why not choose the cheapest price? ADR-003.
