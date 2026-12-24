CREATE TABLE duck (
    id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    color     VARCHAR(10)    NOT NULL CHECK (color IN ('RED', 'GREEN', 'YELLOW', 'BLACK')),
    size      VARCHAR(10)    NOT NULL CHECK (size IN ('XLARGE', 'LARGE', 'MEDIUM', 'SMALL', 'XSMALL')),
    price     NUMERIC(12, 2) NOT NULL CHECK (price > 0),
    quantity  INTEGER        NOT NULL CHECK (quantity >= 0),
    deleted   BOOLEAN        NOT NULL DEFAULT FALSE,
    version   BIGINT         NOT NULL DEFAULT 0
);

-- The warehouse merge invariant: at most one ACTIVE duck per color, size and price.
-- Partial, so that a logically deleted duck never blocks creating it again.
-- Its (color, size) prefix also serves the price lookup made when pricing an order.
CREATE UNIQUE INDEX ux_duck_active_identity
    ON duck (color, size, price)
    WHERE deleted = FALSE;

-- Supports the listing: active ducks ordered by quantity, id as the tie-breaker.
CREATE INDEX ix_duck_active_quantity
    ON duck (quantity, id)
    WHERE deleted = FALSE;
