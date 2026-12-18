-- Cancelling and returning paid orders (docs/specs/F5-admin.md §4.3). An order is CANCELLED or REFUNDED only when its
-- money is surely on its way back. Rows are never deleted. Every table has RLS enabled and no policy (ADR-0002).
-- No paid order was ever cancelled or refunded before this migration, because nothing could do that.

ALTER TABLE shop.orders
    -- Set while a refund is open: the order can not be moved on (spec §5.3).
    ADD COLUMN refund_started_at timestamptz,
    ADD COLUMN refunded_at       timestamptz,
    ADD CONSTRAINT orders_refund_started_at_ck CHECK (
        refund_started_at IS NULL OR status IN ('PAID', 'PREPARING', 'DELIVERED')),
    -- A paid order is never cancelled without its money going back.
    ADD CONSTRAINT orders_refunded_at_ck CHECK (
        (refunded_at IS NOT NULL) = (status = 'REFUNDED' OR (status = 'CANCELLED' AND paid_at IS NOT NULL)));

-- The open refunds, of which there are few.
CREATE INDEX orders_refund_started_at_idx ON shop.orders (refund_started_at) WHERE refund_started_at IS NOT NULL;

-- Attempts to give the money of a payment back, always all of it.
CREATE TABLE shop.refunds (
    id                  uuid          NOT NULL DEFAULT gen_random_uuid(),
    payment_id          uuid          NOT NULL,
    -- 1, 2, ... within the payment.
    refund_no           integer       NOT NULL,
    -- CANCELLATION before the parcel left, RETURN after it arrived.
    purpose             varchar(20)   NOT NULL,
    -- How the provider is asked: to CANCEL the whole payment, or to REFUND it item by item (refund_items).
    method              varchar(20)   NOT NULL,
    amount              numeric(12,2) NOT NULL,
    status              varchar(20)   NOT NULL,
    -- Whether the ordered pieces go back into stock.
    restock             boolean       NOT NULL,
    -- For the admins only.
    reason              varchar(500)  NOT NULL,
    -- Our code (spec §5.3), and the provider's last one next to it.
    failure_code        varchar(40),
    provider_error_code varchar(20),
    -- The provider's reference of a CANCEL; a REFUND has one per item.
    provider_ref        varchar(64),
    created_by          uuid          NOT NULL,
    -- The admin who said how it ended, if the provider's answers did not.
    resolved_by         uuid,
    created_at          timestamptz   NOT NULL,
    -- Set right before the provider is asked.
    last_request_at     timestamptz   NOT NULL,
    completed_at        timestamptz,
    version             bigint        NOT NULL DEFAULT 0,
    CONSTRAINT refunds_pk PRIMARY KEY (id),
    -- Also serves the FK on payment_id.
    CONSTRAINT refunds_payment_id_refund_no_uk UNIQUE (payment_id, refund_no),
    CONSTRAINT refunds_payment_fk FOREIGN KEY (payment_id) REFERENCES shop.payments (id),
    CONSTRAINT refunds_created_by_fk FOREIGN KEY (created_by) REFERENCES shop.users (id),
    CONSTRAINT refunds_resolved_by_fk FOREIGN KEY (resolved_by) REFERENCES shop.users (id),
    CONSTRAINT refunds_refund_no_ck CHECK (refund_no > 0),
    CONSTRAINT refunds_purpose_ck CHECK (purpose IN ('CANCELLATION', 'RETURN')),
    CONSTRAINT refunds_method_ck CHECK (method IN ('CANCEL', 'REFUND')),
    CONSTRAINT refunds_amount_ck CHECK (amount > 0),
    CONSTRAINT refunds_status_ck CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED')),
    CONSTRAINT refunds_restock_ck CHECK (restock OR purpose = 'RETURN'),
    CONSTRAINT refunds_failure_code_ck CHECK ((failure_code IS NOT NULL) = (status = 'FAILED')),
    CONSTRAINT refunds_completed_at_ck CHECK ((completed_at IS NOT NULL) = (status <> 'PENDING')),
    CONSTRAINT refunds_resolved_by_ck CHECK (resolved_by IS NULL OR status <> 'PENDING')
);
-- The last line of defence against giving the same money back twice (spec §4.3).
CREATE UNIQUE INDEX refunds_active_payment_id_uk ON shop.refunds (payment_id)
    WHERE status IN ('PENDING', 'SUCCEEDED');
CREATE INDEX refunds_created_by_idx ON shop.refunds (created_by);
CREATE INDEX refunds_resolved_by_idx ON shop.refunds (resolved_by);
ALTER TABLE shop.refunds ENABLE ROW LEVEL SECURITY;

-- What the provider said about each charged item of a refund with method REFUND.
CREATE TABLE shop.refund_items (
    id                     uuid          NOT NULL DEFAULT gen_random_uuid(),
    refund_id              uuid          NOT NULL,
    payment_transaction_id uuid          NOT NULL,
    amount                 numeric(12,2) NOT NULL,
    -- UNCLEAR: the provider was or is being asked, and nobody knows whether the money went back.
    status                 varchar(20)   NOT NULL,
    provider_ref           varchar(64),
    provider_error_code    varchar(20),
    CONSTRAINT refund_items_pk PRIMARY KEY (id),
    -- Also serves the FK on refund_id.
    CONSTRAINT refund_items_refund_id_payment_transaction_id_uk UNIQUE (refund_id, payment_transaction_id),
    CONSTRAINT refund_items_refund_fk FOREIGN KEY (refund_id) REFERENCES shop.refunds (id),
    CONSTRAINT refund_items_payment_transaction_fk FOREIGN KEY (payment_transaction_id)
        REFERENCES shop.payment_transactions (id),
    CONSTRAINT refund_items_amount_ck CHECK (amount > 0),
    CONSTRAINT refund_items_status_ck CHECK (status IN ('PENDING', 'UNCLEAR', 'SUCCEEDED', 'FAILED'))
);
CREATE INDEX refund_items_payment_transaction_id_idx ON shop.refund_items (payment_transaction_id);
ALTER TABLE shop.refund_items ENABLE ROW LEVEL SECURITY;
