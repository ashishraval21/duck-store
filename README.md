# Duck Store

A warehouse application and an order-pricing API for a rubber-duck shop, built for the Digital
Harbor Duck Store Coding Exercise (v2).

- **Warehouse** (UI + API): list, add, edit and logically delete ducks. Adding a duck with the same
  color, size and price adds to its stock, even when requests arrive at the same time.
- **Store** (API only): price an order, choose package and protection, and itemise the result.

The exercise suggests Node with MySQL or MongoDB and allows any modern stack. This uses **Java 21,
Spring Boot 3.5, PostgreSQL 17, React 19 and TypeScript**. PostgreSQL's partial unique index and
`ON CONFLICT` express the merge rule directly in the database.

## Quick start

Needs JDK 21, Node 22.12 or newer, and PostgreSQL 16 or 17, running. No Docker is needed to run the
application.

**1. Database** (once)

```bash
psql postgres -c "CREATE USER duckstore PASSWORD 'duckstore'"
```

```bash
createdb -O duckstore duckstore
```

Run both as a PostgreSQL administrator. On Linux that usually means prefixing each with
`sudo -u postgres`.

**2. Backend** (from the repository root)

```bash
export DB_URL=jdbc:postgresql://localhost:5432/duckstore DB_PASSWORD=duckstore
```

```bash
cd backend && ./mvnw spring-boot:run
```

The tables are created at start-up; there is no separate migration step. `./mvnw` must run on JDK 21:
set `JAVA_HOME` if your default is a different version.

**3. Frontend** (second terminal, from the repository root)

```bash
cd frontend && npm ci && npm run dev
```

| What | URL |
|------|-----|
| Warehouse UI | http://localhost:5173 |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| OpenAPI JSON | http://localhost:8080/v3/api-docs (snapshot: [docs/api/openapi.json](docs/api/openapi.json)) |
| Readiness | http://localhost:8080/actuator/health/readiness |

The database starts empty. The dev server proxies `/api` to `localhost:8080`; override with
`API_PROXY_TARGET`.

## Or run everything with Docker

Needs only Docker with Compose v2; no local Java, Node or PostgreSQL.

```bash
cp .env.example .env
```

```bash
docker compose up --build --wait
```

The UI is then at http://localhost:3000 and the API at http://localhost:8080. Stop with
`docker compose down`; add `--volumes` to erase the data. If a port is taken, change `UI_PORT`,
`API_PORT` or `DB_PORT` in `.env`.

### Configuration

| Variable | Default | Meaning |
|----------|---------|---------|
| `DB_URL` | `jdbc:postgresql://localhost:5433/duckstore` | JDBC URL |
| `DB_USERNAME` | `duckstore` | |
| `DB_PASSWORD` | none, required | |
| `DB_POOL_SIZE` | `10` | Connections per instance |
| `SERVER_PORT` | `8080` | |
| `DB_STATEMENT_TIMEOUT` | `5s` | Longest a statement may run |
| `DB_LOCK_TIMEOUT` | `3s` | Longest to wait for a locked row |
| `CORS_ALLOWED_ORIGINS` | empty | Comma-separated; only for a UI on another origin |

## Tests

```bash
cd backend && ./mvnw verify
```

Runs unit tests, then integration and concurrency tests on a throwaway PostgreSQL (Testcontainers,
so Docker must be running). `./mvnw test` runs only the unit tests and needs no Docker.

```bash
cd frontend && npm ci && npm run lint && npm run test:coverage
```

| Report | Location |
|--------|----------|
| Backend coverage | `backend/target/site/jacoco/index.html` |
| Backend test results | `backend/target/surefire-reports`, `failsafe-reports` |
| Frontend coverage | `frontend/coverage/index.html` |
| JavaDoc | `./mvnw javadoc:javadoc` → `backend/target/reports/apidocs` |

What the tests prove and the latest results: [docs/testing/test-report.md](docs/testing/test-report.md).

## Architecture

```mermaid
flowchart LR
    user([Warehouse user]) --> ui[React UI<br/>nginx]
    client([API client]) --> api
    ui -- /api --> api
    subgraph api[Spring Boot application]
        warehouse[warehouse module]
        store[store module]
        store -- DuckPriceCatalog --> warehouse
    end
    warehouse --> db[(PostgreSQL)]
```

| Package | Responsibility |
|---------|----------------|
| `warehouse.api` | What other modules may use: `Color`, `Size`, `DuckPriceCatalog` |
| `warehouse.controller` / `service` / `repository` / `entity` / `dto` | Inventory and idempotency keys |
| `store.packaging` | Package by size, protection by shipping mode |
| `store.pricing` | Price adjustments, shipping charges, rounding |
| `store.service` / `controller` / `dto` / `domain` | Order pricing use case |
| `common` | Error format, request size limit, strict JSON, CORS, OpenAPI metadata |

```
backend/    Spring Boot application      docs/      design, decisions, testing
frontend/   React application            postman/   API collection
```

Details: [high-level design](docs/architecture/high-level-design.md) ·
[low-level design and diagrams](docs/architecture/low-level-design.md) ·
[deployment](docs/architecture/deployment-architecture.md) ·
[decision records](docs/decisions) ·
[requirements analysis and assumptions](docs/requirements-analysis.md)

## Database

Two tables, created by Flyway: `duck(id, color, size, price NUMERIC(12,2), quantity INTEGER, deleted, version)`
and `idempotency_key(idempotency_key, request, created, response_body, recorded_at)`.

| Constraint or index | Purpose |
|---------------------|---------|
| `UNIQUE (color, size, price) WHERE deleted = false` | The merge rule; also serves price lookup |
| `(quantity, id) WHERE deleted = false` | The sorted listing |
| `CHECK` on color, size, `price > 0`, `quantity >= 0` | Invalid rows are impossible even outside the app |

## Concurrency and transactions

Adding is a single statement:

```sql
INSERT INTO duck (color, size, price, quantity) VALUES (?, ?, ?, ?)
ON CONFLICT (color, size, price) WHERE deleted = FALSE
DO UPDATE SET quantity = duck.quantity + EXCLUDED.quantity, version = duck.version + 1
RETURNING *
```

PostgreSQL makes competing inserts wait on each other, so there is no gap between "check" and
"write". `synchronized` would protect only one JVM; two instances would each insert.

- **Edit** is optimistic: send back the `version` you read. Additions increment it too, so a stale
  form gets `409 STALE_VERSION` instead of erasing new stock.
- **Delete** is one conditional `UPDATE` that also needs the `version`, so stock the caller never
  saw cannot disappear.
- Each service method is one transaction at READ COMMITTED; any failure rolls it back.
- A statement that waits too long for a lock is cancelled and answered with `503`.

### Retrying an add safely

Send an `Idempotency-Key` header (1 to 100 visible ASCII characters, unique per intended add):

```bash
curl -i localhost:8080/api/v1/ducks -H 'Content-Type: application/json' -H 'Idempotency-Key: 7f9c2ba4e88f827d' -d '{"color":"Red","size":"XLarge","price":10,"quantity":500}'
```

A repeat with the same key and request gets the first response (same status and body) and adds
nothing, also when both arrive at once. The same key with a different request gets
`422 IDEMPOTENCY_KEY_REUSED`. A failed request does not use up its key. The header is optional:
**without it, a repeat adds again**. The UI sends one with every add. Keys are kept for ever.

More in [ADR-002](docs/decisions/ADR-002-concurrency-strategy.md).

## API

| Method | Path | Success | Errors |
|--------|------|---------|--------|
| GET | `/api/v1/ducks?page=0&size=20&direction=asc` | 200 | 400 |
| POST | `/api/v1/ducks` | 201 created, 200 merged | 400, 409 `QUANTITY_LIMIT_EXCEEDED`, 422 `IDEMPOTENCY_KEY_REUSED` |
| PUT | `/api/v1/ducks/{id}` | 200 | 400, 404, 409 `STALE_VERSION` / `DUPLICATE_DUCK` |
| DELETE | `/api/v1/ducks/{id}?version=0` | 204 | 400, 404, 409 `STALE_VERSION` |
| POST | `/api/v1/store/orders/price` | 200 | 400, 404 `PRICE_NOT_FOUND`, 409 `AMBIGUOUS_PRICE` |

`size` is 1 to 100. Colors, sizes and shipping modes are case-insensitive on input. Unknown JSON
fields are rejected, and so are numbers sent as text, a numeric country and text after the JSON.
A [Postman collection](postman/duck-store-api.postman_collection.json) walks
through every endpoint; import it and run it top to bottom on an empty database.

Any endpoint can also answer `413` (body over 16 KB), `415` (not JSON), `500` (unexpected) and
`503 SERVICE_UNAVAILABLE` (database unreachable or too slow; safe to retry reads, and keyed adds).
Every error has a `code`: one named in this section, or `VALIDATION_FAILED`, `MALFORMED_REQUEST`,
`DUCK_NOT_FOUND`, `PAYLOAD_TOO_LARGE` or `INTERNAL_ERROR`. An error raised by the framework itself, such
as an unknown path, has the name of its HTTP status, for example `NOT_FOUND`.

### Add and edit

```bash
curl -i localhost:8080/api/v1/ducks -H 'Content-Type: application/json' -d '{"color":"Red","size":"XLarge","price":10.00,"quantity":500}'
```

```json
{"id":1,"color":"Red","size":"XLarge","price":10.00,"quantity":500,"version":0}
```

`PUT /api/v1/ducks/1` takes `{"price":10.00,"quantity":600,"version":0}`.

### Price an order

```bash
curl -s localhost:8080/api/v1/store/orders/price -H 'Content-Type: application/json' -d '{"color":"Red","size":"XLarge","quantity":101,"destinationCountry":"India","shippingMode":"Air"}'
```

```json
{
  "packageType": "Wood",
  "protectionTypes": ["PolystyreneBalls"],
  "total": 4080.40,
  "currency": "USD",
  "unitPrice": 10.00,
  "destinationCategory": "INDIA",
  "breakdown": [
    {"code": "BASE_COST", "description": "Quantity × unit price", "amount": 1010.00},
    {"code": "QUANTITY_DISCOUNT", "description": "20% discount for more than 100 units", "amount": -202.00},
    {"code": "PACKAGING", "description": "Wood package +5%", "amount": 50.50},
    {"code": "DESTINATION", "description": "Destination INDIA +19%", "amount": 191.90},
    {"code": "SHIPPING", "description": "Air shipping, USD 30 per unit", "amount": 3030.00}
  ]
}
```

### Errors (RFC 7807)

```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "The Red XLarge duck is in stock at several prices; the warehouse must settle on one",
  "instance": "/api/v1/store/orders/price",
  "code": "AMBIGUOUS_PRICE",
  "candidatePrices": [10.00, 12.00]
}
```

## Pricing

`total = base + quantity discount + packaging + destination + shipping`, where
`base = quantity × unit price` and **every percentage applies to the base** (no compounding).

| Rule | Value |
|------|-------|
| Quantity over 100 | −20% |
| Package | Wood +5%, Plastic +10%, Cardboard −1% |
| Destination | USA +18%, Bolivia +13%, India +19%, other +15% |
| Land | USD 10 per unit |
| Sea | USD 400 per order |
| Air | USD 30 per unit; over 1000 units the air charge is −15% |

| Size | Package | Land | Air | Sea |
|------|---------|------|-----|-----|
| XLarge, Large | Wood | Polystyrene balls | Polystyrene balls | Moisture beads + bubble wrap |
| Medium | Cardboard | Polystyrene balls | Polystyrene balls | Moisture beads + bubble wrap |
| Small, XSmall | Plastic | Polystyrene balls | Bubble wrap | Moisture beads + bubble wrap |

### Worked examples

| Order | Calculation | Total |
|-------|-------------|-------|
| 100 XLarge at 10, India, Sea | 1000 + 50 + 190 + 400 | 1640.00 |
| 101 XLarge at 10, India, Air | 1010 − 202 + 50.50 + 191.90 + 3030 | 4080.40 |
| 1001 XLarge at 1, USA, Air | 1001 − 200.20 + 50.05 + 180.18 + 30030 − 4504.50 | 26556.53 |

**Rounding:** amounts are calculated exactly and the total is rounded once, HALF_UP, to cents. If
the rounded lines do not add up to it, a `ROUNDING` line of a cent or so makes the breakdown reconcile
([ADR-004](docs/decisions/ADR-004-financial-precision.md)).

## Decisions on ambiguities

| Question | Decision |
|----------|----------|
| Several prices for one color and size | `409` listing them; never an arbitrary pick |
| Sold-out (quantity 0) and deleted ducks | Not considered when resolving the price |
| Order larger than stock | Still priced; nothing is reserved |
| "Total cost" in the percentage rules | Quantity × price |
| "United States", "US", "U.S.A." | All USA; likewise for Bolivia and India |
| Price with 3+ decimals | Rejected, not rounded |
| Edit that would duplicate another duck | `409 DUPLICATE_DUCK` |
| Add after delete | New record |
| `Price` typed as Double in the handout | `BigDecimal` / `NUMERIC` |

The full list with reasons is in the [requirements analysis](docs/requirements-analysis.md).

## Security

Input is validated and bound as parameters; request bodies are capped; errors carry no internals; no
secrets are committed; both application containers run as non-root users; nginx sends a content
security policy and related headers; compose publishes ports on localhost only; CORS is closed by
default.

Dependencies: `pom.xml` overrides several libraries with security patch releases. An
[OSV](https://osv.dev) check on 26 December 2026 still listed 8 advisory entries against Spring
Framework 6.2.19 and Spring Boot 3.5.16. They name features this application does not use
(server-sent events, XSLT views, Jetty, request-matcher security, form binding of lists), judged
from their titles; clearing them needs Spring Boot 4.

**There is no authentication**, because the exercise does not ask for it. Anyone who can reach the
API can change inventory, so do not expose it to a network as is. In production also disable
Swagger (`SPRINGDOC_API_DOCS_ENABLED=false`) and terminate TLS in front of the application.

## Performance, availability, deployment

The API keeps no session state, so instances can be added behind a load balancer; an integration
test runs two against one database. The likely limit is write contention on a single very popular
duck, since its adds queue on one row. No load testing has been done. The compose file is a local
deployment; a proposed production setup is in
[deployment-architecture.md](docs/architecture/deployment-architecture.md).

## Known limitations and next steps

- An add retried without an `Idempotency-Key` counts twice; stored keys are never purged.
- No authentication, authorisation or audit trail.
- Percentage rates are constants; changing one needs a deployment.
- The UI ships as one JavaScript file of about 600 kB (185 kB gzipped).
- Spring Boot 3.5 is past its open-source support window; move to 4.x before real use.
- The CI workflow has not yet run on GitHub.
