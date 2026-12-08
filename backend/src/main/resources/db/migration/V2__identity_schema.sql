-- Identity module (docs/specs/F1-auth.md §4, PLAN §6.1): users, roles and permissions, refresh and one-time tokens,
-- consents, addresses, and the fixed province/district tables that addresses reference.
-- Every table has RLS enabled and no policy (ADR-0002).

-- citext for the case-insensitive unique e-mail.
-- Flyway runs this migration with search_path = shop, so the extension schema is chosen explicitly:
--   - Supabase keeps extensions in the "extensions" schema (which is on its roles' default search_path);
--   - plain Postgres (compose, Testcontainers) has no such schema, so citext goes to "public", which is on the default
--     search_path. Runtime queries need the citext operators on the search_path; installing into "shop" would hide them.
-- If citext is already installed (in any schema) it is reused. Its schema is then appended to the search_path for the
-- rest of this transaction only, so that the type name resolves below.
DO $$
DECLARE
    ext_schema name;
BEGIN
    SELECT n.nspname INTO ext_schema
    FROM pg_extension e JOIN pg_namespace n ON n.oid = e.extnamespace
    WHERE e.extname = 'citext';

    IF ext_schema IS NULL THEN
        IF EXISTS (SELECT 1 FROM pg_namespace WHERE nspname = 'extensions') THEN
            ext_schema := 'extensions';
        ELSE
            ext_schema := 'public';
        END IF;
        EXECUTE format('CREATE EXTENSION citext WITH SCHEMA %I', ext_schema);
    END IF;

    PERFORM set_config('search_path', current_setting('search_path') || ', ' || quote_ident(ext_schema), true);
END
$$;

CREATE TABLE shop.users (
    id                 uuid         NOT NULL DEFAULT gen_random_uuid(),
    email              citext       NOT NULL,
    password_hash      varchar(255) NOT NULL,
    -- Nullable: cleared when the account is deleted (anonymisation, spec §6.1).
    first_name         varchar(50),
    last_name          varchar(50),
    -- E.164 Türkiye number: +90 and 10 digits (spec §6.2).
    phone              varchar(13),
    status             varchar(30)  NOT NULL,
    email_verified_at  timestamptz,
    failed_login_count integer      NOT NULL DEFAULT 0,
    locked_until       timestamptz,
    deleted_at         timestamptz,
    created_at         timestamptz  NOT NULL,
    updated_at         timestamptz  NOT NULL,
    version            bigint       NOT NULL DEFAULT 0,
    CONSTRAINT users_pk PRIMARY KEY (id),
    CONSTRAINT users_email_uk UNIQUE (email),
    CONSTRAINT users_email_length_ck CHECK (char_length(email) BETWEEN 3 AND 254),
    CONSTRAINT users_phone_ck CHECK (phone ~ '^\+90[0-9]{10}$'),
    CONSTRAINT users_status_ck CHECK (status IN ('PENDING_VERIFICATION', 'ACTIVE', 'BANNED', 'DELETED')),
    CONSTRAINT users_failed_login_count_ck CHECK (failed_login_count >= 0),
    CONSTRAINT users_deleted_at_ck CHECK ((status = 'DELETED') = (deleted_at IS NOT NULL))
);
ALTER TABLE shop.users ENABLE ROW LEVEL SECURITY;

CREATE TABLE shop.roles (
    id   uuid         NOT NULL DEFAULT gen_random_uuid(),
    code varchar(50)  NOT NULL,
    name varchar(100) NOT NULL,
    CONSTRAINT roles_pk PRIMARY KEY (id),
    CONSTRAINT roles_code_uk UNIQUE (code),
    CONSTRAINT roles_code_ck CHECK (code ~ '^[A-Z][A-Z_]*$')
);
ALTER TABLE shop.roles ENABLE ROW LEVEL SECURITY;

CREATE TABLE shop.permissions (
    id   uuid        NOT NULL DEFAULT gen_random_uuid(),
    -- "<area>:<action>", e.g. catalog:write. Used verbatim as the Spring Security authority.
    code varchar(50) NOT NULL,
    CONSTRAINT permissions_pk PRIMARY KEY (id),
    CONSTRAINT permissions_code_uk UNIQUE (code),
    CONSTRAINT permissions_code_ck CHECK (code ~ '^[a-z]+:[a-z]+$')
);
ALTER TABLE shop.permissions ENABLE ROW LEVEL SECURITY;

CREATE TABLE shop.role_permissions (
    role_id       uuid NOT NULL,
    permission_id uuid NOT NULL,
    CONSTRAINT role_permissions_pk PRIMARY KEY (role_id, permission_id),
    CONSTRAINT role_permissions_role_fk FOREIGN KEY (role_id) REFERENCES shop.roles (id) ON DELETE CASCADE,
    CONSTRAINT role_permissions_permission_fk
        FOREIGN KEY (permission_id) REFERENCES shop.permissions (id) ON DELETE CASCADE
);
-- role_id is covered by the primary key.
CREATE INDEX role_permissions_permission_id_idx ON shop.role_permissions (permission_id);
ALTER TABLE shop.role_permissions ENABLE ROW LEVEL SECURITY;

CREATE TABLE shop.user_roles (
    user_id uuid NOT NULL,
    role_id uuid NOT NULL,
    CONSTRAINT user_roles_pk PRIMARY KEY (user_id, role_id),
    CONSTRAINT user_roles_user_fk FOREIGN KEY (user_id) REFERENCES shop.users (id) ON DELETE CASCADE,
    CONSTRAINT user_roles_role_fk FOREIGN KEY (role_id) REFERENCES shop.roles (id)
);
-- user_id is covered by the primary key.
CREATE INDEX user_roles_role_id_idx ON shop.user_roles (role_id);
ALTER TABLE shop.user_roles ENABLE ROW LEVEL SECURITY;

-- One row per issued refresh token. A family (family_id) is one session; it is the "sid" claim (spec §5).
CREATE TABLE shop.refresh_tokens (
    id             uuid         NOT NULL DEFAULT gen_random_uuid(),
    user_id        uuid         NOT NULL,
    -- SHA-256 of the token, lower-case hex. The token itself is never stored.
    token_hash     varchar(64)  NOT NULL,
    family_id      uuid         NOT NULL,
    expires_at     timestamptz  NOT NULL,
    revoked_at     timestamptz,
    replaced_by_id uuid,
    created_ip     varchar(45),
    user_agent     varchar(512),
    created_at     timestamptz  NOT NULL,
    last_used_at   timestamptz,
    CONSTRAINT refresh_tokens_pk PRIMARY KEY (id),
    CONSTRAINT refresh_tokens_token_hash_uk UNIQUE (token_hash),
    CONSTRAINT refresh_tokens_token_hash_ck CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT refresh_tokens_user_fk FOREIGN KEY (user_id) REFERENCES shop.users (id) ON DELETE CASCADE,
    CONSTRAINT refresh_tokens_replaced_by_fk
        FOREIGN KEY (replaced_by_id) REFERENCES shop.refresh_tokens (id) ON DELETE SET NULL
);
CREATE INDEX refresh_tokens_user_id_idx ON shop.refresh_tokens (user_id);
CREATE INDEX refresh_tokens_family_id_idx ON shop.refresh_tokens (family_id);
CREATE INDEX refresh_tokens_replaced_by_id_idx ON shop.refresh_tokens (replaced_by_id);
ALTER TABLE shop.refresh_tokens ENABLE ROW LEVEL SECURITY;

-- Single-use e-mail verification and password reset tokens (spec §6.1).
CREATE TABLE shop.user_tokens (
    id         uuid        NOT NULL DEFAULT gen_random_uuid(),
    user_id    uuid        NOT NULL,
    type       varchar(30) NOT NULL,
    -- SHA-256 of the token, lower-case hex.
    token_hash varchar(64) NOT NULL,
    expires_at timestamptz NOT NULL,
    used_at    timestamptz,
    created_at timestamptz NOT NULL,
    CONSTRAINT user_tokens_pk PRIMARY KEY (id),
    CONSTRAINT user_tokens_token_hash_uk UNIQUE (token_hash),
    CONSTRAINT user_tokens_token_hash_ck CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT user_tokens_type_ck CHECK (type IN ('EMAIL_VERIFY', 'PASSWORD_RESET')),
    CONSTRAINT user_tokens_user_fk FOREIGN KEY (user_id) REFERENCES shop.users (id) ON DELETE CASCADE
);
-- Also serves the FK on user_id ("invalidate the unused tokens of this type").
CREATE INDEX user_tokens_user_id_type_idx ON shop.user_tokens (user_id, type);
ALTER TABLE shop.user_tokens ENABLE ROW LEVEL SECURITY;

-- Legal evidence of consents. Kept when the account is deleted, so no cascade.
CREATE TABLE shop.user_consents (
    id               uuid        NOT NULL DEFAULT gen_random_uuid(),
    user_id          uuid        NOT NULL,
    type             varchar(30) NOT NULL,
    document_version varchar(20) NOT NULL,
    granted_at       timestamptz NOT NULL,
    revoked_at       timestamptz,
    ip               varchar(45) NOT NULL,
    CONSTRAINT user_consents_pk PRIMARY KEY (id),
    CONSTRAINT user_consents_type_ck
        CHECK (type IN ('MEMBERSHIP_AGREEMENT', 'PRIVACY_NOTICE', 'COMMERCIAL_MESSAGE')),
    CONSTRAINT user_consents_revoked_at_ck CHECK (revoked_at IS NULL OR revoked_at >= granted_at),
    CONSTRAINT user_consents_user_fk FOREIGN KEY (user_id) REFERENCES shop.users (id)
);
-- Also serves the FK on user_id.
CREATE INDEX user_consents_user_id_type_idx ON shop.user_consents (user_id, type);
-- At most one active consent of each type per user; changing it revokes the old row and inserts a new one.
CREATE UNIQUE INDEX user_consents_active_uk ON shop.user_consents (user_id, type) WHERE revoked_at IS NULL;
ALTER TABLE shop.user_consents ENABLE ROW LEVEL SECURITY;

-- Fixed data, loaded by a later migration. id = licence plate code.
CREATE TABLE shop.cities (
    id   smallint    NOT NULL,
    name varchar(50) NOT NULL,
    CONSTRAINT cities_pk PRIMARY KEY (id),
    CONSTRAINT cities_name_uk UNIQUE (name),
    CONSTRAINT cities_id_ck CHECK (id > 0)
);
ALTER TABLE shop.cities ENABLE ROW LEVEL SECURITY;

-- Fixed data. id = plate code * 100 + sequence within the province (see the data migration).
CREATE TABLE shop.districts (
    id      smallint    NOT NULL,
    city_id smallint    NOT NULL,
    name    varchar(50) NOT NULL,
    CONSTRAINT districts_pk PRIMARY KEY (id),
    -- Also serves the FK on city_id.
    CONSTRAINT districts_city_id_name_uk UNIQUE (city_id, name),
    CONSTRAINT districts_city_fk FOREIGN KEY (city_id) REFERENCES shop.cities (id)
);
ALTER TABLE shop.districts ENABLE ROW LEVEL SECURITY;

CREATE TABLE shop.addresses (
    id           uuid         NOT NULL DEFAULT gen_random_uuid(),
    user_id      uuid         NOT NULL,
    title        varchar(30)  NOT NULL,
    full_name    varchar(100) NOT NULL,
    phone        varchar(13)  NOT NULL,
    district_id  smallint     NOT NULL,
    address_line varchar(250) NOT NULL,
    postal_code  varchar(5),
    is_default   boolean      NOT NULL DEFAULT false,
    created_at   timestamptz  NOT NULL,
    updated_at   timestamptz  NOT NULL,
    CONSTRAINT addresses_pk PRIMARY KEY (id),
    CONSTRAINT addresses_phone_ck CHECK (phone ~ '^\+90[0-9]{10}$'),
    CONSTRAINT addresses_postal_code_ck CHECK (postal_code ~ '^[0-9]{5}$'),
    CONSTRAINT addresses_user_fk FOREIGN KEY (user_id) REFERENCES shop.users (id) ON DELETE CASCADE,
    CONSTRAINT addresses_district_fk FOREIGN KEY (district_id) REFERENCES shop.districts (id)
);
CREATE INDEX addresses_user_id_idx ON shop.addresses (user_id);
CREATE INDEX addresses_district_id_idx ON shop.addresses (district_id);
-- At most one default address per user.
CREATE UNIQUE INDEX addresses_one_default_per_user_uk ON shop.addresses (user_id) WHERE is_default;
ALTER TABLE shop.addresses ENABLE ROW LEVEL SECURITY;
