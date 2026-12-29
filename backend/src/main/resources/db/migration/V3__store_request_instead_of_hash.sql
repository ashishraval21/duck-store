-- The request is shorter than its SHA-256 hash and readable, so it is stored as it is. Keys recorded
-- before this change still hold a hash: repeating one is refused as reused, never added twice.
ALTER TABLE idempotency_key ALTER COLUMN request_hash TYPE VARCHAR(100);
ALTER TABLE idempotency_key RENAME COLUMN request_hash TO request;
