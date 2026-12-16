-- Payment module (docs/specs/F4-checkout-payment.md §4.2, PLAN §6.5): attempts to pay an order and what the provider
-- charged. Rows are never deleted. Every table has RLS enabled and no policy (ADR-0002).
--
-- No column holds a card number, a CVC, an expiry date, a hash of one of them, or the 3D Secure page.

CREATE TABLE shop.payments (
    id                  uuid          NOT NULL DEFAULT gen_random_uuid(),
    order_id            uuid          NOT NULL,
    -- 1, 2, ... within the order.
    attempt_no          integer       NOT NULL,
    provider            varchar(20)   NOT NULL,
    status              varchar(20)   NOT NULL,
    amount              numeric(12,2) NOT NULL,
    currency            varchar(3)    NOT NULL,
    -- The Idempotency-Key of the request that started the attempt.
    idempotency_key     uuid          NOT NULL,
    -- <order number>-<attempt_no>; the provider sends it back with every answer.
    conversation_id     varchar(40)   NOT NULL,
    -- The provider's number of the payment, known once the 3D Secure step is prepared.
    provider_payment_id varchar(64),
    card_last4          varchar(4),
    card_association    varchar(40),
    card_family         varchar(40),
    -- Our code (spec §7.2), and the provider's own one next to it.
    failure_code        varchar(40),
    provider_error_code varchar(20),
    -- Set right before the provider is told to charge the card.
    authorizing_at      timestamptz,
    completed_at        timestamptz,
    created_at          timestamptz   NOT NULL,
    updated_at          timestamptz   NOT NULL,
    version             bigint        NOT NULL DEFAULT 0,
    CONSTRAINT payments_pk PRIMARY KEY (id),
    -- Also serves the FK on order_id.
    CONSTRAINT payments_order_id_attempt_no_uk UNIQUE (order_id, attempt_no),
    CONSTRAINT payments_order_id_idempotency_key_uk UNIQUE (order_id, idempotency_key),
    CONSTRAINT payments_conversation_id_uk UNIQUE (conversation_id),
    CONSTRAINT payments_order_fk FOREIGN KEY (order_id) REFERENCES shop.orders (id),
    CONSTRAINT payments_attempt_no_ck CHECK (attempt_no > 0),
    CONSTRAINT payments_provider_ck CHECK (provider IN ('IYZICO', 'MOCK')),
    CONSTRAINT payments_status_ck CHECK (status IN (
        'INITIATED', 'THREEDS_PENDING', 'AUTHORIZING', 'SUCCEEDED', 'FAILED')),
    CONSTRAINT payments_amount_ck CHECK (amount > 0),
    CONSTRAINT payments_currency_ck CHECK (currency = 'TRY'),
    CONSTRAINT payments_card_last4_ck CHECK (card_last4 ~ '^[0-9]{4}$'),
    CONSTRAINT payments_provider_payment_id_ck CHECK (
        provider_payment_id IS NOT NULL OR status IN ('INITIATED', 'FAILED')),
    CONSTRAINT payments_authorizing_at_ck CHECK (
        status = 'FAILED' OR (authorizing_at IS NOT NULL) = (status IN ('AUTHORIZING', 'SUCCEEDED'))),
    CONSTRAINT payments_completed_at_ck CHECK (
        (completed_at IS NOT NULL) = (status IN ('SUCCEEDED', 'FAILED'))),
    CONSTRAINT payments_failure_code_ck CHECK ((failure_code IS NOT NULL) = (status = 'FAILED'))
);
-- The last line of defence against charging twice for one order (spec §4.2).
CREATE UNIQUE INDEX payments_charging_order_id_uk ON shop.payments (order_id)
    WHERE status IN ('AUTHORIZING', 'SUCCEEDED');
-- The reconciliation job.
CREATE INDEX payments_authorizing_at_idx ON shop.payments (authorizing_at) WHERE status = 'AUTHORIZING';
ALTER TABLE shop.payments ENABLE ROW LEVEL SECURITY;

-- What was charged for each basket item. The provider refunds by these numbers (phase 5).
CREATE TABLE shop.payment_transactions (
    id                      uuid          NOT NULL DEFAULT gen_random_uuid(),
    payment_id              uuid          NOT NULL,
    -- NULL for shipping.
    order_item_id           uuid,
    provider_transaction_id varchar(64)   NOT NULL,
    paid_price              numeric(12,2) NOT NULL,
    CONSTRAINT payment_transactions_pk PRIMARY KEY (id),
    CONSTRAINT payment_transactions_payment_fk FOREIGN KEY (payment_id) REFERENCES shop.payments (id),
    CONSTRAINT payment_transactions_order_item_fk FOREIGN KEY (order_item_id) REFERENCES shop.order_items (id),
    CONSTRAINT payment_transactions_paid_price_ck CHECK (paid_price >= 0)
);
CREATE INDEX payment_transactions_payment_id_idx ON shop.payment_transactions (payment_id);
CREATE INDEX payment_transactions_order_item_id_idx ON shop.payment_transactions (order_item_id);
ALTER TABLE shop.payment_transactions ENABLE ROW LEVEL SECURITY;
