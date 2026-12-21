CREATE TABLE IF NOT EXISTS orders (
    id UUID PRIMARY KEY,
    buyer VARCHAR(80) NOT NULL,
    request_key UUID NOT NULL,
    payload TEXT NOT NULL,
    stage VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ,
    UNIQUE (buyer, request_key)
);

CREATE INDEX IF NOT EXISTS orders_history ON orders (buyer, created_at DESC);
CREATE INDEX IF NOT EXISTS orders_pending ON orders (created_at) WHERE published_at IS NULL;

CREATE TABLE IF NOT EXISTS order_history (
    order_id UUID NOT NULL REFERENCES orders(id),
    stage VARCHAR(16) NOT NULL,
    sequence BIGSERIAL UNIQUE,
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (order_id, stage)
);
