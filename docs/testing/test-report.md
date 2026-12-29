# Test report

Run on 30 December 2026 on macOS. The backend ran directly on the host with Amazon Corretto 21; the
frontend on Node 26. Docker was unavailable that day, so the integration tests ran against a local
PostgreSQL 16.13 in place of the Testcontainers PostgreSQL 17 they normally use. The last full run
with Testcontainers was on 26 December, before the latest changes.

| Suite | Tests | Failed |
|-------|-------|--------|
| Backend unit | 80 | 0 |
| Backend integration and concurrency (PostgreSQL) | 139 | 0 |
| Frontend (Vitest, React Testing Library) | 25 | 0 |
| Browser, end to end (Playwright, Chrome) | 2, run 3 times each | 0 |

| Coverage | Lines | Branches |
|----------|-------|----------|
| Backend (JaCoCo, unit + integration) | 97.3% | 81.6% |
| Frontend (V8) | 98% | 91% |

The browser tests ran against the real API and PostgreSQL 16.13, with the UI served by Vite instead
of nginx.

## Critical scenarios

| Claim | Proof |
|-------|-------|
| Simultaneous identical adds make one record holding every unit | `ConcurrencyIT`: 50 at once, repeated 5 times |
| It holds across application instances | Two Spring contexts against one database |
| The second writer waits for the first | Two hand-driven JDBC transactions, commit and rollback |
| An edit never erases concurrent stock | Edit racing 20 adds, 40 rounds with a varying head start; both outcomes must occur |
| A delete never removes unseen stock | Delete racing 20 adds (40 rounds, both outcomes must occur) and racing an edit (10 times) |
| Two edits swapping prices never give a `500` | Simultaneous swaps, repeated 20 times, and one forced deadlock |
| A retried or simultaneous keyed add counts once | `IdempotencyIT`: 20 at once, repeated 5 times |
| No request is unbounded | `RequestLimitsIT`: body size (also chunked), form body never read, held lock, killed connection |
| A price above the column maximum is refused in any notation | `DuckApiIT`: add, keyed add and edit, including exponents that overflow a digit count |
| The UI never hides a failure | A non-JSON answer or a stalled body is reported; a refused delete stays on screen until closed |
| Every description states the rate charged | `PricingEngineTest`; the text is built from the rate |
| Pricing is exact | Hand-worked cases, plus 5,000 random orders compared with an independent restatement of the formula |
| Boundaries | 99/100/101 and 1000/1001 units, all packages, destinations and modes, full protection matrix |
| Bad input is rejected and changes nothing | Malformed, mistyped, out-of-range, unknown-field, repeated-key, wrong-type and trailing-text requests |
| Module boundaries | `ArchitectureTest` |

## Do the concurrency tests detect the bug?

The upsert was temporarily replaced by a check-then-insert statement and the unique index made
non-unique, in a throwaway copy. The simultaneous-add test then failed in all 5 repetitions, and the
different-price, two-instance and add/delete tests failed too.

## Load

Measured on 30 December on an Apple M2 Pro with 100,000 ducks, 20 parallel clients and everything on
the same machine. Each figure is the range of three 4-second rounds after a warm-up.

| Request | Per second | Median | 99th percentile |
|---------|------------|--------|-----------------|
| List the first page | 1,020 to 1,167 | 17 to 19 ms | 29 to 33 ms |
| Price an order | 16,394 to 18,936 | 1 ms | 3 to 4 ms |
| Add to one single duck | 5,787 to 6,332 | 3 ms | 10 ms |

No request failed, and the duck held exactly the 90,826 units expected. This is a short check on one
machine, not a capacity figure for production.

## Manual checks

Run on 30 December, without Docker:

- Upgrade of a database at migration V2: V3 applied, stock kept, new keys replayed. A key recorded
  before the upgrade was refused with `422`, and nothing was added twice.
- `npm run lint`: no findings.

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
- The compression settings in `nginx.conf` have not been run in the container yet.
- The browser tests have not run against the nginx container yet; CI is set up to do that.
- No long-running soak test, and no container image scan. `npm audit` reported no vulnerabilities; an OSV
  check of 86 Java runtime dependencies listed 8 advisory entries, all Spring (see the README).
