# High-level design

```mermaid
flowchart LR
    browser([Browser]) -->|HTTP :3000| nginx[nginx<br/>static React build]
    nginx -->|/api| app
    client([API client]) -->|HTTP :8080| app
    subgraph app[Spring Boot modular monolith]
        direction TB
        warehouse[Warehouse<br/>inventory rules]
        store[Store<br/>packaging and pricing]
        common[Common<br/>errors and configuration]
        store -->|DuckPriceCatalog| warehouse
    end
    warehouse -->|JDBC, Hikari| db[(PostgreSQL 17)]
```

Warehouse users manage inventory in the browser; other applications or developers price orders over
REST. There are no other external systems: no payment, shipping carrier or identity provider.

- One deployable and one database ([ADR-001](../decisions/ADR-001-modular-monolith.md)).
- The store reads inventory only through `DuckPriceCatalog` and writes nothing.
- The database, not the application, guarantees the merge rule
  ([ADR-002](../decisions/ADR-002-concurrency-strategy.md)).

## Evolving it

| Pressure | First response |
|----------|----------------|
| More request load | More application instances; size `DB_POOL_SIZE` × instances below the database limit |
| Database failure | Managed PostgreSQL with a standby and automatic failover |
| Heavy price lookups | Read replica for the catalog, accepting slightly stale prices |
| One duck updated constantly | Append stock movements and aggregate, instead of updating one row |
| Store needs its own team or scale | Implement `DuckPriceCatalog` over HTTP and deploy it separately |

None of these is built; there is no requirement for them yet.

## Failure behaviour

If the database is unreachable, requests get `503 SERVICE_UNAVAILABLE` (waiting at most the 5-second
connection timeout; a request whose connection dies is answered the same way), readiness reports
`DOWN`, and liveness stays `UP` so instances are not restarted for a database fault.
Shutdown is graceful: in-flight requests finish.
