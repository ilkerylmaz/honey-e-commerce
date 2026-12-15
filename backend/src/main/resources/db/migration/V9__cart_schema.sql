-- Cart module (docs/specs/F3-cart.md §4, PLAN §6.3): carts, favorites and the store settings with the shipping fee.
-- Every table has RLS enabled and no policy (ADR-0002).

-- One cart per user. Prices are never stored: a cart is always priced from the catalog (spec §3).
CREATE TABLE shop.carts (
    id            uuid        NOT NULL DEFAULT gen_random_uuid(),
    user_id       uuid        NOT NULL,
    -- The guest cart merged last; the same merge sent twice must not add its quantities twice (spec §5.2).
    last_merge_id uuid,
    created_at    timestamptz NOT NULL,
    updated_at    timestamptz NOT NULL,
    CONSTRAINT carts_pk PRIMARY KEY (id),
    CONSTRAINT carts_user_id_uk UNIQUE (user_id),
    -- Accounts are anonymised, not deleted: the cart goes with the UserDeleted event, the cascade is only a backstop.
    CONSTRAINT carts_user_fk FOREIGN KEY (user_id) REFERENCES shop.users (id) ON DELETE CASCADE
);
ALTER TABLE shop.carts ENABLE ROW LEVEL SECURITY;

CREATE TABLE shop.cart_items (
    cart_id    uuid        NOT NULL,
    variant_id uuid        NOT NULL,
    -- Wide on purpose: the business limit (app.cart.max-quantity-per-line) can change without a migration.
    quantity   integer     NOT NULL,
    -- Distinct within a cart: it is the order of the lines (spec §4).
    added_at   timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT cart_items_pk PRIMARY KEY (cart_id, variant_id),
    CONSTRAINT cart_items_quantity_ck CHECK (quantity BETWEEN 1 AND 99),
    CONSTRAINT cart_items_cart_fk FOREIGN KEY (cart_id) REFERENCES shop.carts (id) ON DELETE CASCADE,
    CONSTRAINT cart_items_variant_fk FOREIGN KEY (variant_id) REFERENCES shop.product_variants (id)
);
CREATE INDEX cart_items_variant_id_idx ON shop.cart_items (variant_id);
ALTER TABLE shop.cart_items ENABLE ROW LEVEL SECURITY;

CREATE TABLE shop.favorites (
    user_id    uuid        NOT NULL,
    product_id uuid        NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT favorites_pk PRIMARY KEY (user_id, product_id),
    CONSTRAINT favorites_user_fk FOREIGN KEY (user_id) REFERENCES shop.users (id) ON DELETE CASCADE,
    CONSTRAINT favorites_product_fk FOREIGN KEY (product_id) REFERENCES shop.products (id)
);
CREATE INDEX favorites_user_id_created_at_idx ON shop.favorites (user_id, created_at DESC);
CREATE INDEX favorites_product_id_idx ON shop.favorites (product_id);
ALTER TABLE shop.favorites ENABLE ROW LEVEL SECURITY;

-- Settings an admin may change (PLAN §6.4; the admin page comes in phase 5.5). Amounts are JSON strings (ADR-0006).
CREATE TABLE shop.store_settings (
    key        text        NOT NULL,
    value      jsonb       NOT NULL,
    updated_by uuid,
    updated_at timestamptz NOT NULL,
    CONSTRAINT store_settings_pk PRIMARY KEY (key),
    CONSTRAINT store_settings_updated_by_fk FOREIGN KEY (updated_by) REFERENCES shop.users (id)
);
CREATE INDEX store_settings_updated_by_idx ON shop.store_settings (updated_by);
ALTER TABLE shop.store_settings ENABLE ROW LEVEL SECURITY;

INSERT INTO shop.store_settings (key, value, updated_at)
VALUES ('shipping.flat_fee', '"49.00"', now()),
       ('shipping.free_threshold', '"750.00"', now());
