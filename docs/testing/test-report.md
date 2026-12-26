# Test report

Run on 26 December 2026 on macOS with Docker 29.4. The backend ran directly on the host with
Amazon Corretto 21; the frontend on Node 26.

| Suite | Tests | Failed |
|-------|-------|--------|
| Backend unit | 68 | 0 |
| Backend integration and concurrency (PostgreSQL 17) | 121 | 0 |
| Frontend (Vitest, React Testing Library) | 15 | 0 |

| Coverage | Lines | Branches |
|----------|-------|----------|
| Backend (JaCoCo, unit + integration) | 94.4% | 79.6% |
| Frontend (V8) | 95% | 88% |

## Critical scenarios

| Claim | Proof |
|-------|-------|
| Simultaneous identical adds make one record holding every unit | `ConcurrencyIT`: 50 at once, repeated 5 times |
| It holds across application instances | Two Spring contexts against one database |
| The second writer waits for the first | Two hand-driven JDBC transactions, commit and rollback |
| An edit never erases concurrent stock | Edit racing 20 adds, repeated 5 times |
| A delete never removes unseen stock | Delete racing 20 adds (5 times) and racing an edit (10 times) |
| A retried or simultaneous keyed add counts once | `IdempotencyIT`: 20 at once, repeated 5 times |
| No request is unbounded | `RequestLimitsIT`: body size (also chunked), form body never read, held lock, killed connection |
| A price above the column maximum is refused in any notation | `DuckApiIT`: add, keyed add and edit, including exponents that overflow a digit count |
| Pricing is exact | Hand-worked cases, plus 5,000 random orders compared with an independent restatement of the formula |
| Boundaries | 99/100/101 and 1000/1001 units, all packages, destinations and modes, full protection matrix |
| Bad input is rejected and changes nothing | Malformed, mistyped, out-of-range, unknown-field, repeated-key, wrong-type and trailing-text requests |
| Module boundaries | `ArchitectureTest` |

## Do the concurrency tests detect the bug?

The upsert was temporarily replaced by a check-then-insert statement and the unique index made
non-unique, in a throwaway copy. The simultaneous-add test then failed in all 5 repetitions, and the
different-price, two-instance and add/delete tests failed too.

## Manual checks

Run on 26 December, from a fresh clone of the compose stack:

- Upgrade of an existing database from the previous commit: data kept, migration V2 applied.
- Database stopped: `503`, readiness `503`, liveness `200`, recovery after restart.
- A delete of a duck changed behind the open dialog is refused in the browser; no policy violations.

Run on 24 December, before these changes:

- Compose start from a fresh clone; the manual path with `./mvnw` and the Vite dev server.
- The Postman collection's requests replayed by script (not imported into Postman itself).
- Add, edit and delete clicked through in a browser; table checked at 375 px width.
- 100 parallel `curl` adds against the running stack: one record, 300 units.

## Not covered

- The GitHub Actions workflow has never run.
- No automated browser end-to-end test; UI tests replace `fetch`.
- No load or soak test, and no container image scan. `npm audit` reported no vulnerabilities; an OSV
  check of 86 Java runtime dependencies listed 8 advisory entries, all Spring (see the README).
