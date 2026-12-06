-- ============================================================
-- V3: Transactional outbox & idempotent consumer deduplication
-- ============================================================

CREATE TABLE event_outbox (
    id             UUID PRIMARY KEY,
    aggregate_type VARCHAR(50)  NOT NULL,
    aggregate_id   UUID         NOT NULL,
    event_type     VARCHAR(80)  NOT NULL,
    topic          VARCHAR(120) NOT NULL,
    partition_key  VARCHAR(100) NOT NULL,
    payload        TEXT         NOT NULL,
    status         VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    retry_count    INTEGER      NOT NULL DEFAULT 0,
    last_error     TEXT,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    published_at   TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_outbox_pending
    ON event_outbox(status, created_at)
    WHERE status = 'PENDING';

CREATE TABLE processed_events (
    event_id       UUID PRIMARY KEY,
    consumer_group VARCHAR(100) NOT NULL,
    event_type     VARCHAR(80)  NOT NULL,
    processed_at   TIMESTAMP WITH TIME ZONE NOT NULL
);
