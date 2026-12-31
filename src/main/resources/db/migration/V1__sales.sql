-- Sales: the copy of the dishes of the catalog, customers, orders and their payments.

-- The copy of the dishes of erre-catalogo (event catalog.dish.changed). "as_of" is when the
-- catalog published that state: an older event never replaces a newer copy.
CREATE TABLE dish_copy (
    id                UUID          PRIMARY KEY,
    name              VARCHAR(80)   NOT NULL,
    search_name       VARCHAR(80)   NOT NULL,
    recipe_id         UUID          NOT NULL,
    mode              VARCHAR(10)   NOT NULL CHECK (mode IN ('BATCH', 'TO_ORDER')),
    produced_item_id  UUID,
    portion_quantity  NUMERIC(19,6) NOT NULL,
    portion_unit      VARCHAR(10)   NOT NULL,
    price             NUMERIC(8,2)  NOT NULL,
    vat_rate          SMALLINT      NOT NULL CHECK (vat_rate IN (0, 15)),
    active            BOOLEAN       NOT NULL,
    available         BOOLEAN       NOT NULL,
    portions_in_stock INTEGER,
    as_of             TIMESTAMPTZ   NOT NULL
);

CREATE INDEX dish_copy_name_idx ON dish_copy (search_name, id) WHERE active;

CREATE TABLE dish_copy_extra (
    dish_id   UUID         NOT NULL REFERENCES dish_copy (id) ON DELETE CASCADE,
    position  SMALLINT     NOT NULL,
    id        UUID         NOT NULL,
    name      VARCHAR(60)  NOT NULL,
    price     NUMERIC(8,2) NOT NULL,
    recipe_id UUID,
    active    BOOLEAN      NOT NULL,
    PRIMARY KEY (dish_id, position)
);

-- Who buys. "search_text" holds the name, the phone and the document, without accents.
CREATE TABLE customer (
    id          UUID         PRIMARY KEY,
    name        VARCHAR(80)  NOT NULL CHECK (length(trim(name)) > 0),
    search_text VARCHAR(140) NOT NULL,
    phone       VARCHAR(16),
    document    VARCHAR(13),
    note        VARCHAR(200),
    active      BOOLEAN      NOT NULL,
    created_by  VARCHAR(100) NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_by  VARCHAR(100),
    updated_at  TIMESTAMPTZ
);

CREATE INDEX customer_name_idx ON customer (search_text, id);

CREATE SEQUENCE sales_order_number_seq;

-- The orders. "total" and "paid" are kept with each change, so the balance of a customer is one
-- sum. "closed_*" is who delivered or cancelled it.
CREATE TABLE sales_order (
    id            UUID          PRIMARY KEY,
    number        BIGINT        NOT NULL UNIQUE,
    status        VARCHAR(10)   NOT NULL CHECK (status IN ('OPEN', 'DELIVERED', 'CANCELLED')),
    customer_id   UUID          REFERENCES customer (id),
    note          VARCHAR(200),
    total         NUMERIC(10,2) NOT NULL CHECK (total >= 0),
    paid          NUMERIC(10,2) NOT NULL CHECK (paid >= 0 AND paid <= total),
    created_by    VARCHAR(100)  NOT NULL,
    created_at    TIMESTAMPTZ   NOT NULL,
    closed_by     VARCHAR(100),
    closed_at     TIMESTAMPTZ,
    cancel_reason VARCHAR(200),
    CHECK ((status = 'OPEN') = (closed_at IS NULL)),
    CHECK ((status = 'CANCELLED') = (cancel_reason IS NOT NULL))
);

CREATE INDEX sales_order_created_idx ON sales_order (created_at DESC, id);
CREATE INDEX sales_order_customer_idx ON sales_order (customer_id) WHERE customer_id IS NOT NULL;

-- Each line keeps the price and how the dish was made when it was taken.
CREATE TABLE order_line (
    order_id         UUID          NOT NULL REFERENCES sales_order (id) ON DELETE CASCADE,
    position         SMALLINT      NOT NULL,
    dish_id          UUID          NOT NULL,
    name             VARCHAR(80)   NOT NULL,
    quantity         INTEGER       NOT NULL CHECK (quantity BETWEEN 1 AND 100),
    unit_price       NUMERIC(8,2)  NOT NULL,
    vat_rate         SMALLINT      NOT NULL CHECK (vat_rate IN (0, 15)),
    recipe_id        UUID          NOT NULL,
    mode             VARCHAR(10)   NOT NULL,
    produced_item_id UUID,
    portion_quantity NUMERIC(19,6) NOT NULL,
    portion_unit     VARCHAR(10)   NOT NULL,
    PRIMARY KEY (order_id, position)
);

CREATE TABLE order_line_extra (
    order_id      UUID         NOT NULL,
    line_position SMALLINT     NOT NULL,
    position      SMALLINT     NOT NULL,
    extra_id      UUID         NOT NULL,
    name          VARCHAR(60)  NOT NULL,
    price         NUMERIC(8,2) NOT NULL,
    recipe_id     UUID,
    PRIMARY KEY (order_id, line_position, position),
    FOREIGN KEY (order_id, line_position) REFERENCES order_line (order_id, position) ON DELETE CASCADE
);

-- Money received for an order. Only recorded: there is no payment gateway.
CREATE TABLE payment (
    id         UUID          PRIMARY KEY,
    order_id   UUID          NOT NULL REFERENCES sales_order (id),
    method     VARCHAR(10)   NOT NULL CHECK (method IN ('CASH', 'TRANSFER', 'CARD')),
    amount     NUMERIC(10,2) NOT NULL CHECK (amount > 0),
    received   NUMERIC(10,2) CHECK (received IS NULL OR (method = 'CASH' AND received >= amount)),
    reference  VARCHAR(60),
    created_by VARCHAR(100)  NOT NULL,
    created_at TIMESTAMPTZ   NOT NULL
);

CREATE INDEX payment_order_idx ON payment (order_id, created_at);
