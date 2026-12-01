-- Kernel migration (Foundations §6.2 item 3, §6.3 item 1, §7.4 item 2).
-- Unqualified names: ModuleFlywayMigrator runs this once per module schema (search_path = schema),
-- so every schema gets its own outbox and inbox.

CREATE TABLE outbox (
  position        bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  event_id        uuid         NOT NULL UNIQUE,
  event_type      varchar(100) NOT NULL,
  event_version   int          NOT NULL,
  aggregate_type  varchar(100) NOT NULL,
  aggregate_id    varchar(200) NOT NULL,
  occurred_at     timestamptz  NOT NULL,
  correlation_id  uuid         NOT NULL,
  causation_id    uuid,
  payload         jsonb        NOT NULL,
  status          varchar(20)  NOT NULL DEFAULT 'PENDING',  -- PENDING | PUBLISHED
  attempts        int          NOT NULL DEFAULT 0,
  next_attempt_at timestamptz,
  last_error      text,
  published_at    timestamptz
);
CREATE INDEX outbox_pending_idx ON outbox (status, position) WHERE status = 'PENDING';

CREATE TABLE inbox (
  event_id        uuid         NOT NULL,
  handler_name    varchar(200) NOT NULL,
  source_module   varchar(50)  NOT NULL,
  source_position bigint       NOT NULL,
  event_type      varchar(100) NOT NULL,
  event_version   int          NOT NULL,
  aggregate_type  varchar(100) NOT NULL,
  aggregate_id    varchar(200) NOT NULL,
  occurred_at     timestamptz  NOT NULL,
  correlation_id  uuid         NOT NULL,
  causation_id    uuid,
  payload         jsonb        NOT NULL,
  status          varchar(20)  NOT NULL DEFAULT 'RECEIVED', -- RECEIVED | PROCESSED | REJECTED | FAILED | DEAD
  attempts        int          NOT NULL DEFAULT 0,
  next_attempt_at timestamptz,
  last_error      text,
  received_at     timestamptz  NOT NULL,
  processed_at    timestamptz,
  PRIMARY KEY (event_id, handler_name)
);
CREATE INDEX inbox_ready_idx ON inbox (status, next_attempt_at, source_position);
CREATE INDEX inbox_order_idx ON inbox (handler_name, source_module, aggregate_type, aggregate_id, source_position);
