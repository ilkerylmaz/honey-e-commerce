-- Ordering module (docs/specs/F4-checkout-payment.md §4.1, PLAN §6.4): orders with their lines, status history and the
-- legal texts the customer accepted. Rows are never deleted. Every table has RLS enabled and no policy (ADR-0002).

-- The number part of orders.order_number. Never restarts; a rolled back checkout leaves a gap.
CREATE SEQUENCE shop.order_number_seq;

CREATE TABLE shop.orders (
    id                    uuid          NOT NULL DEFAULT gen_random_uuid(),
    -- KV-<year in Europe/Istanbul>-<at least 6 digits>
    order_number          varchar(20)   NOT NULL,
    user_id               uuid          NOT NULL,
    status                varchar(20)   NOT NULL,
    currency              varchar(3)    NOT NULL,
    -- VAT included, like every amount except the VAT itself.
    subtotal              numeric(12,2) NOT NULL,
    shipping_fee          numeric(12,2) NOT NULL,
    -- The VAT inside grand_total: that of the lines and of shipping.
    tax_total             numeric(12,2) NOT NULL,
    grand_total           numeric(12,2) NOT NULL,
    shipping_tax_rate     smallint      NOT NULL,
    -- Copies: fullName, phone, cityName, districtName, addressLine, postalCode. Later changes of the address or the
    -- account do not touch them.
    shipping_address      jsonb         NOT NULL,
    billing_address       jsonb         NOT NULL,
    customer_note         varchar(500),
    -- The Idempotency-Key of the checkout and the SHA-256 of its body (spec §5.1 step 3).
    checkout_key          uuid          NOT NULL,
    checkout_request_hash varchar(64)   NOT NULL,
    placed_at             timestamptz   NOT NULL,
    -- Until then the order can be paid; afterwards it expires and gives its stock back (spec §5.6).
    reserved_until        timestamptz   NOT NULL,
    -- Set while the result of a payment is open: the order neither expires nor can be cancelled (spec §5.3).
    capture_started_at    timestamptz,
    paid_at               timestamptz,
    cancelled_at          timestamptz,
    -- Why the last payment attempt failed (spec §7.2).
    last_payment_failure  varchar(40),
    paid_card_last4       varchar(4),
    paid_card_association varchar(40),
    version               bigint        NOT NULL DEFAULT 0,
    CONSTRAINT orders_pk PRIMARY KEY (id),
    CONSTRAINT orders_order_number_uk UNIQUE (order_number),
    CONSTRAINT orders_user_id_checkout_key_uk UNIQUE (user_id, checkout_key),
    CONSTRAINT orders_user_fk FOREIGN KEY (user_id) REFERENCES shop.users (id),
    CONSTRAINT orders_order_number_ck CHECK (order_number ~ '^KV-[0-9]{4}-[0-9]{6,}$'),
    CONSTRAINT orders_status_ck CHECK (status IN (
        'PENDING_PAYMENT', 'PAID', 'PREPARING', 'SHIPPED', 'DELIVERED', 'CANCELLED', 'EXPIRED', 'REFUNDED')),
    CONSTRAINT orders_currency_ck CHECK (currency = 'TRY'),
    CONSTRAINT orders_amounts_ck CHECK (subtotal >= 0 AND shipping_fee >= 0 AND tax_total >= 0 AND grand_total > 0),
    CONSTRAINT orders_grand_total_ck CHECK (grand_total = subtotal + shipping_fee),
    CONSTRAINT orders_shipping_tax_rate_ck CHECK (shipping_tax_rate IN (0, 1, 10, 20)),
    CONSTRAINT orders_checkout_request_hash_ck CHECK (checkout_request_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT orders_reserved_until_ck CHECK (reserved_until > placed_at),
    -- A cancelled order may or may not have been paid; the other states leave no choice.
    CONSTRAINT orders_paid_at_ck CHECK (
        status = 'CANCELLED' OR (paid_at IS NOT NULL) = (status NOT IN ('PENDING_PAYMENT', 'EXPIRED'))),
    CONSTRAINT orders_cancelled_at_ck CHECK ((status = 'CANCELLED') = (cancelled_at IS NOT NULL)),
    -- The last line of defence against giving away stock that is being paid for.
    CONSTRAINT orders_expired_ck CHECK (status <> 'EXPIRED' OR capture_started_at IS NULL),
    CONSTRAINT orders_paid_card_last4_ck CHECK (paid_card_last4 ~ '^[0-9]{4}$')
);
-- One unpaid order per customer: a new checkout replaces it (spec §3).
CREATE UNIQUE INDEX orders_pending_user_id_uk ON shop.orders (user_id) WHERE status = 'PENDING_PAYMENT';
-- The customer's list, and the FK on user_id.
CREATE INDEX orders_user_id_placed_at_idx ON shop.orders (user_id, placed_at DESC);
CREATE INDEX orders_status_placed_at_idx ON shop.orders (status, placed_at DESC);
-- The expiry job.
CREATE INDEX orders_pending_reserved_until_idx ON shop.orders (reserved_until) WHERE status = 'PENDING_PAYMENT';
ALTER TABLE shop.orders ENABLE ROW LEVEL SECURITY;

-- What was bought, as it was at that moment: later changes in the catalog do not touch it. variant_id only serves the
-- stock and the current picture.
CREATE TABLE shop.order_items (
    id            uuid          NOT NULL DEFAULT gen_random_uuid(),
    order_id      uuid          NOT NULL,
    variant_id    uuid          NOT NULL,
    line_no       smallint      NOT NULL,
    sku           varchar(64)   NOT NULL,
    product_name  varchar(200)  NOT NULL,
    product_slug  varchar(120)  NOT NULL,
    weight_grams  integer,
    volume_ml     integer,
    packaging     varchar(20),
    origin_region varchar(100),
    unit_price    numeric(12,2) NOT NULL,
    tax_rate      smallint      NOT NULL,
    quantity      integer       NOT NULL,
    line_total    numeric(12,2) NOT NULL,
    -- The VAT inside line_total.
    tax_amount    numeric(12,2) NOT NULL,
    CONSTRAINT order_items_pk PRIMARY KEY (id),
    -- Also serves the FK on order_id.
    CONSTRAINT order_items_order_id_variant_id_uk UNIQUE (order_id, variant_id),
    CONSTRAINT order_items_order_id_line_no_uk UNIQUE (order_id, line_no),
    CONSTRAINT order_items_order_fk FOREIGN KEY (order_id) REFERENCES shop.orders (id),
    CONSTRAINT order_items_variant_fk FOREIGN KEY (variant_id) REFERENCES shop.product_variants (id),
    CONSTRAINT order_items_tax_rate_ck CHECK (tax_rate IN (0, 1, 10, 20)),
    CONSTRAINT order_items_quantity_ck CHECK (quantity > 0),
    CONSTRAINT order_items_line_total_ck CHECK (line_total = unit_price * quantity),
    CONSTRAINT order_items_tax_amount_ck CHECK (tax_amount BETWEEN 0 AND line_total)
);
CREATE INDEX order_items_variant_id_idx ON shop.order_items (variant_id);
ALTER TABLE shop.order_items ENABLE ROW LEVEL SECURITY;

-- Every state an order has been in (spec §6).
CREATE TABLE shop.order_status_history (
    id          uuid        NOT NULL DEFAULT gen_random_uuid(),
    order_id    uuid        NOT NULL,
    -- NULL for the first state.
    from_status varchar(20),
    to_status   varchar(20) NOT NULL,
    -- NULL if the system did it.
    changed_by  uuid,
    reason      varchar(40),
    created_at  timestamptz NOT NULL,
    CONSTRAINT order_status_history_pk PRIMARY KEY (id),
    CONSTRAINT order_status_history_order_fk FOREIGN KEY (order_id) REFERENCES shop.orders (id),
    CONSTRAINT order_status_history_changed_by_fk FOREIGN KEY (changed_by) REFERENCES shop.users (id)
);
CREATE INDEX order_status_history_order_id_created_at_idx ON shop.order_status_history (order_id, created_at);
CREATE INDEX order_status_history_changed_by_idx ON shop.order_status_history (changed_by);
ALTER TABLE shop.order_status_history ENABLE ROW LEVEL SECURITY;

-- Legal evidence: which version of which text was accepted, when and from where.
CREATE TABLE shop.legal_acceptances (
    id               uuid        NOT NULL DEFAULT gen_random_uuid(),
    order_id         uuid        NOT NULL,
    document_type    varchar(30) NOT NULL,
    document_version varchar(20) NOT NULL,
    accepted_at      timestamptz NOT NULL,
    ip               inet        NOT NULL,
    CONSTRAINT legal_acceptances_pk PRIMARY KEY (id),
    -- Also serves the FK on order_id.
    CONSTRAINT legal_acceptances_order_id_document_type_uk UNIQUE (order_id, document_type),
    CONSTRAINT legal_acceptances_order_fk FOREIGN KEY (order_id) REFERENCES shop.orders (id),
    CONSTRAINT legal_acceptances_document_type_ck CHECK (document_type IN ('PRE_INFO_FORM', 'DISTANCE_SALES'))
);
ALTER TABLE shop.legal_acceptances ENABLE ROW LEVEL SECURITY;
