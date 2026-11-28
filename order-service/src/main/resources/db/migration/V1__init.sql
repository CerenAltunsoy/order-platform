CREATE TABLE orders (
    id               UUID PRIMARY KEY,
    customer_id      VARCHAR(100) NOT NULL,
    status           VARCHAR(20)  NOT NULL,
    total_amount     NUMERIC(12, 2),
    rejection_reason VARCHAR(500),
    created_at       TIMESTAMPTZ  NOT NULL,
    updated_at       TIMESTAMPTZ,
    version          BIGINT       NOT NULL DEFAULT 0
);

CREATE TABLE order_items (
    id         BIGSERIAL PRIMARY KEY,
    order_id   UUID   NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    product_id BIGINT NOT NULL,
    quantity   INT    NOT NULL CHECK (quantity > 0)
);

CREATE INDEX idx_order_items_order_id ON order_items (order_id);
CREATE INDEX idx_orders_created_at ON orders (created_at DESC);

-- Transactional Outbox tablosu: olay, siparişle AYNI transaction içinde buraya yazılır.
-- Ayrı bir zamanlanmış görev (OutboxPublisher) bu satırları okuyup Kafka'ya gönderir.
CREATE TABLE outbox_events (
    id             UUID PRIMARY KEY,
    aggregate_type VARCHAR(50)  NOT NULL,
    aggregate_id   VARCHAR(100) NOT NULL,
    event_type     VARCHAR(100) NOT NULL,
    topic          VARCHAR(100) NOT NULL,
    payload        TEXT         NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL,
    published_at   TIMESTAMPTZ
);

-- Partial index: sadece henüz yayınlanmamış satırları indeksler, tablo büyüse de küçük kalır.
CREATE INDEX idx_outbox_unpublished ON outbox_events (created_at) WHERE published_at IS NULL;
