-- Audit module (docs/specs/F5-admin.md §4.1, PLAN §6.6): what admins changed, who and when. RLS enabled and no policy
-- (ADR-0002).

CREATE TABLE shop.audit_logs (
    id            uuid         NOT NULL DEFAULT gen_random_uuid(),
    actor_user_id uuid         NOT NULL,
    -- No CHECK on the names: a new kind of action must not need a migration.
    action        varchar(60)  NOT NULL,
    entity_type   varchar(40)  NOT NULL,
    -- No foreign key: the entity may be deleted, its log stays.
    entity_id     uuid         NOT NULL,
    -- What the entity was called then: a product's name, an order's number. NULL for users, whose names are personal.
    entity_label  varchar(200),
    -- Only the fields that changed, without personal data; {} if there was no such state (creation, deletion).
    before        jsonb        NOT NULL,
    after         jsonb        NOT NULL,
    -- NULL if it was not done by a request.
    ip            inet,
    created_at    timestamptz  NOT NULL,
    CONSTRAINT audit_logs_pk PRIMARY KEY (id),
    CONSTRAINT audit_logs_actor_user_fk FOREIGN KEY (actor_user_id) REFERENCES shop.users (id),
    CONSTRAINT audit_logs_before_ck CHECK (jsonb_typeof(before) = 'object'),
    CONSTRAINT audit_logs_after_ck CHECK (jsonb_typeof(after) = 'object')
);
CREATE INDEX audit_logs_created_at_id_idx ON shop.audit_logs (created_at DESC, id);
CREATE INDEX audit_logs_entity_idx ON shop.audit_logs (entity_type, entity_id);
CREATE INDEX audit_logs_actor_user_id_idx ON shop.audit_logs (actor_user_id);
ALTER TABLE shop.audit_logs ENABLE ROW LEVEL SECURITY;

-- Rows are only ever added, whatever the code does.
CREATE FUNCTION shop.audit_logs_refuse_change() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION 'shop.audit_logs is append-only: % refused', TG_OP;
END;
$$;

CREATE TRIGGER audit_logs_append_only
    BEFORE UPDATE OR DELETE OR TRUNCATE ON shop.audit_logs
    FOR EACH STATEMENT EXECUTE FUNCTION shop.audit_logs_refuse_change();
