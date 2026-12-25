# Assumptions and trade-offs

Behavioural assumptions (A1–A19) are in the [requirements analysis](requirements-analysis.md).

## Operating assumptions

- A trusted network and trusted users; no authentication.
- One currency (USD), one warehouse.
- Inventory is small to moderate; offset pagination is adequate.

## Trade-offs

| Choice | Gained | Given up |
|--------|--------|----------|
| Native `ON CONFLICT` SQL | Merge rule is atomic, no retry code | Tied to PostgreSQL |
| Required `version` on edit | No lost updates | Clients must send it back |
| Required `version` on delete | No unseen stock is deleted | A plain `DELETE` is refused |
| Optional `Idempotency-Key` | Safe retries, old clients still work | Unkeyed retries double-count; keys accumulate |
| 5 s statement and 3 s lock timeouts | No request waits for ever | A very contended duck can answer `503` |
| `409` on several prices | No silent mis-charging | Such a duck cannot be quoted until resolved |
| Exact total plus `ROUNDING` line | Correct to the cent and reconciles | Occasional extra line |
| Rates in code | Simple, reviewed, tested | Changing a rate needs a release |
| Modular monolith | One thing to run and reason about | Modules release together |
| No stock check when pricing | Stays within the requirement | A quote does not promise availability |
| Flyway at start-up | Zero manual setup | The application user needs DDL rights |
