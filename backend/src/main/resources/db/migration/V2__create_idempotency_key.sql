-- Remembers the outcome of an add that carried an Idempotency-Key, so a retry is answered without
-- adding the stock again. The row is written in the same transaction as the stock. The primary key
-- makes a simultaneous retry wait for the first request to finish.
CREATE TABLE idempotency_key (
    idempotency_key VARCHAR(100) PRIMARY KEY,
    request_hash    CHAR(64)     NOT NULL,
    created         BOOLEAN,
    response_body   TEXT,
    recorded_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);
