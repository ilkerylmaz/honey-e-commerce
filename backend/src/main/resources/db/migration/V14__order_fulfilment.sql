-- Ordering module (docs/specs/F5-admin.md §4.2): an admin sends a paid order on its way.
-- No order is beyond PAID before this migration, because nothing could move it there.

ALTER TABLE shop.orders
    -- Both optional, and both may be corrected while the order is SHIPPED.
    ADD COLUMN shipping_carrier varchar(60),
    ADD COLUMN tracking_number  varchar(60),
    ADD COLUMN shipped_at       timestamptz,
    ADD COLUMN delivered_at     timestamptz,
    ADD CONSTRAINT orders_shipment_ck CHECK (
        shipped_at IS NOT NULL OR (shipping_carrier IS NULL AND tracking_number IS NULL)),
    ADD CONSTRAINT orders_shipped_at_ck CHECK (
        (shipped_at IS NOT NULL) = (status IN ('SHIPPED', 'DELIVERED', 'REFUNDED'))),
    ADD CONSTRAINT orders_delivered_at_ck CHECK (
        (delivered_at IS NOT NULL) = (status IN ('DELIVERED', 'REFUNDED')));

-- The admin's list of all orders.
CREATE INDEX orders_placed_at_id_idx ON shop.orders (placed_at DESC, id);
-- The sales figures of the dashboard.
CREATE INDEX orders_paid_at_idx ON shop.orders (paid_at) WHERE paid_at IS NOT NULL;
