CREATE TABLE orders (
    id              uuid PRIMARY KEY,
    customer_id     uuid         NOT NULL,
    currency        varchar(3)   NOT NULL,
    status          varchar(20)  NOT NULL,
    created_at      timestamptz  NOT NULL,
    idempotency_key varchar(100) NOT NULL UNIQUE,
    request_hash    varchar(64)  NOT NULL,
    version         bigint       NOT NULL
);

CREATE TABLE order_items (
    order_id   uuid           NOT NULL REFERENCES orders (id),
    line_no    integer        NOT NULL,
    product_id uuid           NOT NULL,
    quantity   integer        NOT NULL CHECK (quantity > 0),
    unit_price numeric(19, 2) NOT NULL CHECK (unit_price >= 0),
    PRIMARY KEY (order_id, line_no)
);

CREATE TABLE order_saga (
    id       uuid PRIMARY KEY,
    order_id uuid        NOT NULL UNIQUE REFERENCES orders (id),
    status   varchar(20) NOT NULL,
    step     varchar(20) NOT NULL,
    version  bigint      NOT NULL
);

CREATE TABLE outbox_message (
    id            uuid PRIMARY KEY,
    aggregatetype varchar(255) NOT NULL,
    aggregateid   varchar(255) NOT NULL,
    type          varchar(255) NOT NULL,
    destination   varchar(255) NOT NULL,
    payload       jsonb        NOT NULL,
    created_at    timestamptz  NOT NULL
);

CREATE PUBLICATION order_outbox_publication FOR TABLE outbox_message WITH (publish = 'insert');

GRANT USAGE ON SCHEMA public TO ${cdcUser};
GRANT SELECT ON outbox_message TO ${cdcUser};
