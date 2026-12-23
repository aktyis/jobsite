-- Kernel migration: retention of event payloads (questions.md P3-OUTBOX-PII, decided at G-W2).
-- Unqualified names: ModuleFlywayMigrator runs this once per module schema (search_path = schema).
-- V0_2 is lower than every module migration (V1+): the migrator applies kernel migrations in their
-- own lane (out of order) before the module ones, so existing schemas pick it up too.

-- MessageRetentionJob deletes PUBLISHED outbox rows published before the cutoff, in batches.
CREATE INDEX outbox_published_idx ON outbox (published_at) WHERE status = 'PUBLISHED';

-- MessageRetentionJob scrubs the payload of final inbox rows (PROCESSED, REJECTED) handled before
-- the cutoff; the row (dedupe key, metadata) stays. NULL = payload still present.
ALTER TABLE inbox ADD COLUMN payload_scrubbed_at timestamptz;

CREATE INDEX inbox_unscrubbed_idx ON inbox (processed_at)
  WHERE status IN ('PROCESSED', 'REJECTED') AND payload_scrubbed_at IS NULL;
