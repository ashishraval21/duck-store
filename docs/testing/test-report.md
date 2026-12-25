# Test report

Run on 25 December 2026 on macOS with Docker 29.4. The backend ran directly on the host with
Amazon Corretto 21; the frontend on Node 26.

| Suite | Tests | Failed |
|-------|-------|--------|
| Backend unit | 68 | 0 |
| Backend integration and concurrency (PostgreSQL 17) | 59 | 0 |
| Frontend (Vitest, React Testing Library) | 12 | 0 |

| Coverage | Lines | Branches |
|----------|-------|----------|
| Backend (JaCoCo, unit + integration) | 95.8% | 77.1% |
| Frontend (V8) | 94% | 85% |

## Critical scenarios

| Claim | Proof |
|-------|-------|
| Simultaneous identical adds make one record holding every unit | `ConcurrencyIT`: 50 at once, repeated 5 times |
| It holds across application instances | Two Spring contexts against one database |
| The second writer waits for the first | Two hand-driven JDBC transactions, commit and rollback |
| An edit never erases concurrent stock | Edit racing 20 adds, repeated 5 times |
| Add racing delete leaves at most one active record and loses no row | Repeated 5 times |
| Pricing is exact | Hand-worked cases, plus 5,000 random orders compared with an independent restatement of the formula |
| Boundaries | 99/100/101 and 1000/1001 units, all packages, destinations and modes, full protection matrix |
| Bad input is rejected and changes nothing | Malformed, mistyped, out-of-range, unknown-field and repeated-key requests |
| Module boundaries | `ArchitectureTest` |

## Do the concurrency tests detect the bug?

The upsert was temporarily replaced by a check-then-insert statement and the unique index made
non-unique, in a throwaway copy. The simultaneous-add test then failed in all 5 repetitions, and the
different-price, two-instance and add/delete tests failed too.

## Manual checks

Run on 24 December:

- Compose start from a fresh clone; the manual path with `./mvnw` and the Vite dev server.
- The Postman collection's requests replayed by script (not imported into Postman itself).
- Add, edit and delete clicked through in a browser; table checked at 375 px width.
- 100 parallel `curl` adds against the running stack: one record, 300 units.
- Database stopped: `503`, readiness down, liveness up, recovery after restart.

## Not covered

- The GitHub Actions workflow has never run.
- No automated browser end-to-end test; UI tests replace `fetch`.
- No load, soak or security scan of the Java dependencies. `npm audit` reported no vulnerabilities.
