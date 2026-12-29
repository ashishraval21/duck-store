# ADR-002: The database enforces the merge rule

**Status:** accepted

## Context
Two simultaneous adds of the same color, size and price must produce one record with the summed
quantity. "Select, then insert or update" lets both requests see "no row" and both insert.

## Decision
1. A partial unique index makes a second active duplicate impossible:
   `UNIQUE (color, size, price) WHERE deleted = false`.
2. Add is one statement: `INSERT … ON CONFLICT … DO UPDATE SET quantity = duck.quantity +
   excluded.quantity, version = duck.version + 1`. PostgreSQL resolves the conflict under a row lock,
   so it is correct at the default READ COMMITTED level with no retry loop.
3. Update and delete require the `version` the caller read. Because the upsert also increments it,
   an edit or delete prepared before a concurrent add is rejected instead of discarding that stock.
4. An add may carry an `Idempotency-Key`. The key is inserted in the same transaction as the stock;
   its primary key makes a simultaneous duplicate wait and then receive the stored response.
5. Statement and lock timeouts bound every wait; they are answered with `503`.

## Why not application locks
`synchronized` or a `ReentrantLock` exists inside one JVM. With two instances, or anything else
writing to the table, each holds its own lock and both insert. The database is the one place all
writers share.

## Alternatives
- **SERIALIZABLE + retry:** correct, but every caller needs retry logic.
- **`SELECT … FOR UPDATE`:** cannot lock a row that does not exist yet.
- **Unique index + catch and retry:** works, but the first failed statement aborts the transaction.

## Consequences
- PostgreSQL-specific SQL (the reason tests run on real PostgreSQL, not H2).
- Deleted rows are outside the index, so a duck can be re-created after deletion.
- Writers of one identity queue on its row lock. Transactions are short: an add is one statement, an
  add with an `Idempotency-Key` three (claim the key, upsert, store the response), an edit a read
  and an `UPDATE`.
- Two simultaneous edits that exchange the prices of two ducks of one color and size can deadlock on
  the unique index. PostgreSQL cancels one after about a second; it is answered with `503` and changes
  nothing. The other is refused with `409 DUPLICATE_DUCK`, as it would be without the race.
- The identity sequence advances on conflicts, so ids can have gaps.
