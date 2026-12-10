-- Catalog module (docs/specs/F2-catalog.md §3-§4, PLAN §6.2): categories, products, variants, images and their
-- translations (ADR-0007), plus the search infrastructure (Turkish full text, trigram, accent insensitivity).
-- Every table has RLS enabled and no policy (ADR-0002).

-- pg_trgm (typo tolerance) and unaccent (cicek -> çiçek), chosen like citext in V2: an installed extension is reused in
-- whatever schema it lives; otherwise it goes to "extensions" (Supabase) if that schema exists, else to "public"
-- (compose, Testcontainers). Runtime queries need the pg_trgm operators on the search_path, so neither goes to "shop".
--
-- unaccent() is only STABLE (its dictionary can change), so it cannot be used in a generated column or an index
-- expression. shop.immutable_unaccent wraps it with the dictionary named explicitly and is declared IMMUTABLE. Its
-- SQL-standard body is parsed when the function is created: every name in it is resolved to an object then, so the
-- function does not depend on the caller's search_path, and the extension cannot be dropped from under it.
-- Search queries normalise the user's input the same way: shop.immutable_unaccent(lower(q)).
--
-- The trigram index needs the gin_trgm_ops operator class, which lives in the pg_trgm schema; the index is created
-- below with that schema written out, for the same reason.
DO $$
DECLARE
    fallback_schema name;
    unaccent_schema name;
    trgm_schema     name;
BEGIN
    IF EXISTS (SELECT 1 FROM pg_namespace WHERE nspname = 'extensions') THEN
        fallback_schema := 'extensions';
    ELSE
        fallback_schema := 'public';
    END IF;

    SELECT n.nspname INTO unaccent_schema
    FROM pg_extension e JOIN pg_namespace n ON n.oid = e.extnamespace
    WHERE e.extname = 'unaccent';
    IF unaccent_schema IS NULL THEN
        unaccent_schema := fallback_schema;
        EXECUTE format('CREATE EXTENSION unaccent WITH SCHEMA %I', unaccent_schema);
    END IF;

    SELECT n.nspname INTO trgm_schema
    FROM pg_extension e JOIN pg_namespace n ON n.oid = e.extnamespace
    WHERE e.extname = 'pg_trgm';
    IF trgm_schema IS NULL THEN
        trgm_schema := fallback_schema;
        EXECUTE format('CREATE EXTENSION pg_trgm WITH SCHEMA %I', trgm_schema);
    END IF;

    EXECUTE format(
        $fn$
        CREATE FUNCTION shop.immutable_unaccent(text) RETURNS text
            LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
            RETURN %1$I.unaccent(%2$L::regdictionary, $1)
        $fn$,
        unaccent_schema, quote_ident(unaccent_schema) || '.unaccent');
END
$$;

COMMENT ON FUNCTION shop.immutable_unaccent(text) IS
    'unaccent() with a fixed dictionary, declared IMMUTABLE for generated columns and index expressions.';

-- MVP: one level, parent_id is always NULL (spec §2).
CREATE TABLE shop.categories (
    id         uuid        NOT NULL DEFAULT gen_random_uuid(),
    parent_id  uuid,
    sort_order integer     NOT NULL DEFAULT 0,
    is_active  boolean     NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    version    bigint      NOT NULL DEFAULT 0,
    CONSTRAINT categories_pk PRIMARY KEY (id),
    CONSTRAINT categories_parent_fk FOREIGN KEY (parent_id) REFERENCES shop.categories (id)
);
CREATE INDEX categories_parent_id_idx ON shop.categories (parent_id);
ALTER TABLE shop.categories ENABLE ROW LEVEL SECURITY;

CREATE TABLE shop.category_translations (
    category_id uuid         NOT NULL,
    locale      varchar(2)   NOT NULL,
    slug        varchar(120) NOT NULL,
    name        varchar(100) NOT NULL,
    description varchar(500),
    -- category_id is covered by the primary key.
    CONSTRAINT category_translations_pk PRIMARY KEY (category_id, locale),
    CONSTRAINT category_translations_locale_slug_uk UNIQUE (locale, slug),
    CONSTRAINT category_translations_locale_ck CHECK (locale ~ '^[a-z]{2}$'),
    CONSTRAINT category_translations_slug_ck CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    CONSTRAINT category_translations_name_ck CHECK (char_length(name) >= 1),
    CONSTRAINT category_translations_category_fk
        FOREIGN KEY (category_id) REFERENCES shop.categories (id) ON DELETE CASCADE
);
ALTER TABLE shop.category_translations ENABLE ROW LEVEL SECURITY;

-- Products are never deleted, only deactivated (spec §3). A category with products cannot be deleted (no cascade).
CREATE TABLE shop.products (
    id                  uuid         NOT NULL DEFAULT gen_random_uuid(),
    category_id         uuid         NOT NULL,
    product_type        varchar(30)  NOT NULL,
    origin_region       varchar(100),
    harvest_year        smallint,
    -- VAT percentage, prices include it (spec §3).
    tax_rate            smallint     NOT NULL,
    is_active           boolean      NOT NULL DEFAULT false,
    is_featured         boolean      NOT NULL DEFAULT false,
    -- Reserved for the analysis report (PDF); unused in F2 (spec §2).
    analysis_report_key varchar(255),
    created_at          timestamptz  NOT NULL,
    updated_at          timestamptz  NOT NULL,
    version             bigint       NOT NULL DEFAULT 0,
    CONSTRAINT products_pk PRIMARY KEY (id),
    CONSTRAINT products_product_type_ck
        CHECK (product_type IN ('HONEY', 'POLLEN', 'PROPOLIS', 'ROYAL_JELLY', 'BEESWAX', 'OTHER')),
    CONSTRAINT products_harvest_year_ck CHECK (harvest_year BETWEEN 1900 AND 2100),
    CONSTRAINT products_tax_rate_ck CHECK (tax_rate IN (0, 1, 10, 20)),
    CONSTRAINT products_category_fk FOREIGN KEY (category_id) REFERENCES shop.categories (id)
);
-- Also serves the FK on category_id.
CREATE INDEX products_category_id_is_active_idx ON shop.products (category_id, is_active);
-- "newest" sort, and the tie-breaker of "featured" (spec §5.1).
CREATE INDEX products_newest_idx ON shop.products (created_at DESC, id) WHERE is_active;
-- "featured" sort: featured first, then newest, then id (spec §5.1).
CREATE INDEX products_featured_idx ON shop.products (is_featured DESC, created_at DESC, id) WHERE is_active;
CREATE INDEX products_product_type_idx ON shop.products (product_type);
ALTER TABLE shop.products ENABLE ROW LEVEL SECURITY;

CREATE TABLE shop.product_translations (
    product_id        uuid          NOT NULL,
    locale            varchar(2)    NOT NULL,
    slug              varchar(120)  NOT NULL,
    name              varchar(200)  NOT NULL,
    short_description varchar(300),
    -- Markdown, stored as plain text; rendered without raw HTML by the frontend (spec §6.1).
    description       text,
    usage_warnings    varchar(1000),
    storage_info      varchar(1000),
    -- Turkish full text over the accent-free text: name A, short description B, description C (spec §4).
    -- Not mapped by JPA; read by the search queries only.
    search_vector     tsvector      GENERATED ALWAYS AS (
        setweight(to_tsvector('turkish', shop.immutable_unaccent(name)), 'A')
        || setweight(to_tsvector('turkish', shop.immutable_unaccent(coalesce(short_description, ''))), 'B')
        || setweight(to_tsvector('turkish', shop.immutable_unaccent(coalesce(description, ''))), 'C')
    ) STORED,
    -- product_id is covered by the primary key.
    CONSTRAINT product_translations_pk PRIMARY KEY (product_id, locale),
    CONSTRAINT product_translations_locale_slug_uk UNIQUE (locale, slug),
    CONSTRAINT product_translations_locale_ck CHECK (locale ~ '^[a-z]{2}$'),
    CONSTRAINT product_translations_slug_ck CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    CONSTRAINT product_translations_name_ck CHECK (char_length(name) >= 1),
    CONSTRAINT product_translations_description_ck CHECK (char_length(description) <= 10000),
    CONSTRAINT product_translations_product_fk
        FOREIGN KEY (product_id) REFERENCES shop.products (id) ON DELETE CASCADE
);
CREATE INDEX product_translations_search_vector_idx ON shop.product_translations USING gin (search_vector);
-- Typo tolerance on the name: word_similarity / <% against shop.immutable_unaccent(lower(name)) (spec §5.1).
DO $$
DECLARE
    trgm_schema name;
BEGIN
    SELECT n.nspname INTO STRICT trgm_schema
    FROM pg_extension e JOIN pg_namespace n ON n.oid = e.extnamespace
    WHERE e.extname = 'pg_trgm';

    EXECUTE format(
        'CREATE INDEX product_translations_name_trgm_idx ON shop.product_translations '
            || 'USING gin (shop.immutable_unaccent(lower(name)) %I.gin_trgm_ops)',
        trgm_schema);
END
$$;
ALTER TABLE shop.product_translations ENABLE ROW LEVEL SECURITY;

-- Size: weight, volume or both; the label ("250 g · Cam") is built by the frontend (spec §3, deviations).
-- Variants are never deleted (orders will reference them), so no cascade from products.
CREATE TABLE shop.product_variants (
    id                  uuid          NOT NULL DEFAULT gen_random_uuid(),
    product_id          uuid          NOT NULL,
    sku                 varchar(64)   NOT NULL,
    weight_grams        integer,
    volume_ml           integer,
    packaging           varchar(20),
    -- VAT included (spec §3).
    price               numeric(12,2) NOT NULL,
    compare_at_price    numeric(12,2),
    stock_quantity      integer       NOT NULL DEFAULT 0,
    low_stock_threshold integer       NOT NULL DEFAULT 5,
    is_active           boolean       NOT NULL DEFAULT true,
    sort_order          integer       NOT NULL DEFAULT 0,
    created_at          timestamptz   NOT NULL,
    updated_at          timestamptz   NOT NULL,
    version             bigint        NOT NULL DEFAULT 0,
    CONSTRAINT product_variants_pk PRIMARY KEY (id),
    CONSTRAINT product_variants_sku_uk UNIQUE (sku),
    -- One variant per size and packaging of a product (VARIANT_DUPLICATE). NULLs count as equal, so two variants
    -- with only "250 g" and no packaging collide too. Also serves the FK on product_id.
    CONSTRAINT product_variants_size_uk
        UNIQUE NULLS NOT DISTINCT (product_id, weight_grams, volume_ml, packaging),
    CONSTRAINT product_variants_sku_ck CHECK (sku ~ '^[A-Z0-9][A-Z0-9-]*$'),
    CONSTRAINT product_variants_weight_grams_ck CHECK (weight_grams > 0),
    CONSTRAINT product_variants_volume_ml_ck CHECK (volume_ml > 0),
    CONSTRAINT product_variants_size_ck CHECK (weight_grams IS NOT NULL OR volume_ml IS NOT NULL),
    CONSTRAINT product_variants_packaging_ck CHECK (packaging IN ('GLASS', 'TIN', 'PLASTIC', 'COMB', 'OTHER')),
    CONSTRAINT product_variants_price_ck CHECK (price > 0),
    CONSTRAINT product_variants_compare_at_price_ck CHECK (compare_at_price > price),
    CONSTRAINT product_variants_stock_quantity_ck CHECK (stock_quantity >= 0),
    CONSTRAINT product_variants_low_stock_threshold_ck CHECK (low_stock_threshold >= 0),
    CONSTRAINT product_variants_product_fk FOREIGN KEY (product_id) REFERENCES shop.products (id)
);
ALTER TABLE shop.product_variants ENABLE ROW LEVEL SECURITY;

-- At most 8 images per product, sort_order 0..7 kept dense from 0 by the application; 0 is the cover (spec §3, §4).
-- storage_key is "products/{productId}/{uuid}.{ext}"; the uploaded file name never goes into it.
CREATE TABLE shop.product_images (
    id          uuid         NOT NULL DEFAULT gen_random_uuid(),
    product_id  uuid         NOT NULL,
    storage_key varchar(255) NOT NULL,
    alt_text    varchar(200),
    sort_order  smallint     NOT NULL,
    created_at  timestamptz  NOT NULL,
    CONSTRAINT product_images_pk PRIMARY KEY (id),
    CONSTRAINT product_images_storage_key_uk UNIQUE (storage_key),
    -- Deferred to commit, so that reordering can swap positions inside one transaction. Also serves the FK on
    -- product_id. Being deferrable, it cannot be an ON CONFLICT arbiter.
    CONSTRAINT product_images_product_id_sort_order_uk
        UNIQUE (product_id, sort_order) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT product_images_sort_order_ck CHECK (sort_order BETWEEN 0 AND 7),
    CONSTRAINT product_images_product_fk FOREIGN KEY (product_id) REFERENCES shop.products (id)
);
ALTER TABLE shop.product_images ENABLE ROW LEVEL SECURITY;
