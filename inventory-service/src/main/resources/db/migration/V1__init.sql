CREATE TABLE products (
    id      BIGSERIAL PRIMARY KEY,
    name    VARCHAR(200)   NOT NULL,
    price   NUMERIC(12, 2) NOT NULL CHECK (price >= 0),
    stock   INT            NOT NULL CHECK (stock >= 0),
    version BIGINT         NOT NULL DEFAULT 0
);

-- Idempotent consumer tablosu: işlenmiş her siparişin sonucu burada saklanır.
-- Aynı olay tekrar gelirse stok ikinci kez düşülmez, kayıtlı sonuç tekrar yayınlanır.
CREATE TABLE processed_orders (
    order_id     UUID PRIMARY KEY,
    status       VARCHAR(20) NOT NULL,
    total_amount NUMERIC(12, 2),
    reason       VARCHAR(500),
    processed_at TIMESTAMPTZ NOT NULL
);
