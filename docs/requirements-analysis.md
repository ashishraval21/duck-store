# Requirements analysis

Source of truth: *Digital Harbor — Duck Store Coding Exercise, v2 (August 2026)*.

## Functional requirements

| ID | PDF | Requirement |
|----|-----|-------------|
| W1 | 2a | Duck: id, color (Red/Green/Yellow/Black), size (XLarge…XSmall), price (USD), quantity, deleted |
| W2 | 2b | List Id, Color, Size, Price, Quantity with Edit/Delete per row, sorted by quantity; "Add duck" above the table |
| W3 | 2c | Add; same color + size + price adds quantity to the existing record |
| W4 | 2c | The merge rule holds under simultaneous requests |
| W5 | 2d | Edit price and quantity only, with the same form as add |
| W6 | 2e | Delete from the listing behind a confirmation; logical only; never listed again |
| S1 | 3a | One REST endpoint: color, size, quantity, country, shipping mode. No price in the request. No UI |
| S2 | 3b | Package by size; protection by shipping mode and package |
| S3 | 3c | Total from quantity, unit price, package, destination and shipping mode |
| S4 | 3d | Response: package, protection(s), total, itemised breakdown |

## Non-functional requirements

| Requirement | How it is addressed |
|-------------|---------------------|
| Runs from the README on a clean machine | Docker Compose, and a manual path with the Maven wrapper |
| Separation of concerns, extensibility | Modular monolith with an enforced module boundary (ArchUnit) |
| Correct to the cent | `BigDecimal`, `NUMERIC`, one documented rounding rule |
| Correct under concurrency | Database constraint plus atomic statements |
| Validation and error handling | Bean Validation, strict JSON, RFC 7807 errors |
| Tests that prove business rules | Unit, PostgreSQL integration, concurrency and UI tests |
| Real Git history, no secrets or editor state | `.gitignore`, incremental commits |

## Ambiguities and decisions

| # | Ambiguity | Decision | Why |
|---|-----------|----------|-----|
| A1 | PDF lists price as `Double` | `BigDecimal` / `NUMERIC(12,2)` | Binary floating point cannot represent cents |
| A2 | Several active prices for one color + size | `409 AMBIGUOUS_PRICE`, listing the prices | Any automatic choice silently over- or under-charges |
| A3 | Records with quantity 0 | Ignored when resolving a price | A sold-out batch should not block or price an order |
| A4 | Order quantity larger than stock | Priced anyway; stock is neither checked nor reserved | The exercise asks for a price, not order fulfilment |
| A5 | "X% of the total cost" | Every percentage applies to quantity × price; no compounding | §3c.1 defines "total cost" as quantity × price |
| A6 | Do percentages apply to shipping? | No | Shipping is added as a separate charge |
| A7 | Rounding | Exact arithmetic; total rounded once, HALF_UP to cents; lines rounded for display with an explicit rounding line if they do not add up | Matches exact math and the breakdown still reconciles |
| A8 | "More than 100" / "exceeds 1000" | Strictly greater (101, 1001) | Literal reading |
| A9 | Country spelling | Case-insensitive; common and official names and ISO codes of USA, Bolivia and India; anything else is "other" | "United States" must not silently get the 15% rate |
| A10 | Price with more than 2 decimals | Rejected | Rounding could silently merge two different prices |
| A11 | Zero values | Price must be > 0; add quantity ≥ 1; edited quantity ≥ 0 | Selling out is valid; adding nothing is not |
| A12 | Edit makes a duck identical to another | `409 DUPLICATE_DUCK` | An edit must not break the merge rule or silently delete a record |
| A13 | Two people edit the same duck | Optimistic lock: `version` is required on update | Prevents a stale form overwriting newer stock |
| A14 | Re-adding a deleted duck | A new record is created | Deleted rows are history and are not revived |
| A15 | Deleting twice | Second call returns `404` | A deleted duck does not exist for the API |
| A16 | Default sort direction | Ascending; the UI can reverse it | Puts low stock first |
| A17 | Delete of a duck that changed since it was listed | `409 STALE_VERSION`; `version` is required | Nobody should delete stock they have not seen |
| A18 | A retried add | Optional `Idempotency-Key`; without it each request adds | Safe retries without breaking plain clients |
| A19 | `3.000` as a price | Accepted as `3` | Trailing zeros add no precision |

## Operating assumptions

- A trusted network and trusted users; no authentication.
- One currency (USD), one warehouse.
- Inventory is small to moderate; offset pagination is adequate.

## Edge cases

Quantity 100/101 and 1000/1001; `10` and `10.00` being the same price; add racing delete; add racing
edit; delete racing edit; repeated and simultaneous keyed adds; quantity overflow; `1.5` as a quantity; a number where an enum name is expected; unknown JSON
fields such as `color` in an update.

## Technical risks

| Risk | Mitigation |
|------|------------|
| Check-then-insert race | Partial unique index + `INSERT … ON CONFLICT` |
| Stale edit overwriting a concurrent add | Upsert increments `version` |
| Retried `POST` counts stock twice | Optional `Idempotency-Key`, stored with the stock |
| Spring Boot 3.5 open-source support has ended | Stay on the requested 3.x line; upgrade to 4.x is listed as future work |

## Out of scope

Store UI, order persistence, stock reservation, authentication, currencies other than USD, and any
infrastructure beyond one application, one database and a static web server.
