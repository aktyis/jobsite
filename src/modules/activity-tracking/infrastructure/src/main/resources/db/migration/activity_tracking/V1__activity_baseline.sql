-- BC-10 Activity & Behavior Tracking baseline (package §11). Unqualified names: ModuleFlywayMigrator
-- sets search_path = activity_tracking. Kernel outbox/inbox come from the kernel migration
-- (Q-BC10-P03: no outbox/inbox here).

CREATE TABLE activity_record (
  id                uuid         NOT NULL,
  actor_type        varchar(16)  NOT NULL,
  actor_id          uuid,
  guest_session_id  varchar(64),
  subject_seeker_id uuid,
  activity_type     varchar(48)  NOT NULL,
  target_type       varchar(24),
  target_id         varchar(64),
  details           jsonb        NOT NULL DEFAULT '{}',
  occurred_at       timestamptz  NOT NULL,
  source_event_id   uuid         NOT NULL,
  recorded_at       timestamptz  NOT NULL,
  anonymized        boolean      NOT NULL DEFAULT false,
  PRIMARY KEY (id, occurred_at)
) PARTITION BY RANGE (occurred_at);

CREATE TABLE activity_record_default PARTITION OF activity_record DEFAULT;

-- INV-BC10-05: one record per source event.
CREATE UNIQUE INDEX uq_activity_source ON activity_record (source_event_id, occurred_at);
CREATE INDEX ix_activity_actor ON activity_record (actor_id) WHERE actor_id IS NOT NULL;
CREATE INDEX ix_activity_subject ON activity_record (subject_seeker_id) WHERE subject_seeker_id IS NOT NULL;
CREATE INDEX ix_activity_type_time ON activity_record (activity_type, occurred_at);
CREATE INDEX ix_activity_target ON activity_record (target_type, target_id, activity_type);

-- Monthly partitions for the current and the next two months (UTC). The names follow
-- activity_record_yYYYYmMM, the same as ActivityPartitionMaintainer, which creates later months.
DO $$
DECLARE
  first_of_month date;
  i integer;
  m date;
BEGIN
  first_of_month := date_trunc('month', now() AT TIME ZONE 'UTC')::date;
  FOR i IN 0..2 LOOP
    m := (first_of_month + make_interval(months => i))::date;
    EXECUTE format(
      'CREATE TABLE IF NOT EXISTS %I PARTITION OF activity_record FOR VALUES FROM (%L) TO (%L)',
      'activity_record_y' || to_char(m, 'YYYY') || 'm' || to_char(m, 'MM'),
      (m::timestamp AT TIME ZONE 'UTC'),
      ((m + interval '1 month')::timestamp AT TIME ZONE 'UTC'));
  END LOOP;
END $$;
