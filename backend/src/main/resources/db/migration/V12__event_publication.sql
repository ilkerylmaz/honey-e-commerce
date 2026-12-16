-- Events that wait for their listener (docs/specs/F4-checkout-payment.md §8). Spring Modulith reads and writes this
-- table; columns and indexes are those of its 2.2 schema (spring-modulith-events-jdbc, schemas/v2/schema-postgresql.sql).
-- Its own schema creation is off. RLS enabled and no policy (ADR-0002).

CREATE TABLE shop.event_publication (
    id                     uuid        NOT NULL,
    listener_id            text        NOT NULL,
    event_type             text        NOT NULL,
    -- JSON. Events carry ids, no personal data.
    serialized_event       text        NOT NULL,
    publication_date       timestamptz NOT NULL,
    completion_date        timestamptz,
    -- PUBLISHED, PROCESSING, COMPLETED, FAILED, RESUBMITTED or ABANDONED.
    status                 text,
    completion_attempts    integer,
    last_resubmission_date timestamptz,
    CONSTRAINT event_publication_pk PRIMARY KEY (id)
);
CREATE INDEX event_publication_serialized_event_hash_idx ON shop.event_publication USING hash (serialized_event);
CREATE INDEX event_publication_by_completion_date_idx ON shop.event_publication (completion_date);
ALTER TABLE shop.event_publication ENABLE ROW LEVEL SECURITY;
