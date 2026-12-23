-- BC-15 Notification: contact snapshot of the account deletion saga (package section 11, V5).
-- The only column that holds a clear contact value; erased after the final mail (INV-BC15-07).
CREATE TABLE pending_deletion_confirmation (
    job_seeker_id       uuid         PRIMARY KEY,
    email               varchar(254),
    preferred_language  varchar(2),
    requested_at        timestamptz  NOT NULL,
    captured_at         timestamptz  NOT NULL,
    request_delivery_id uuid,
    final_delivery_id   uuid,
    completed_at        timestamptz,
    erased_at           timestamptz,
    version             bigint       NOT NULL
);

CREATE INDEX ix_pdc_sweep
    ON pending_deletion_confirmation (captured_at)
    WHERE erased_at IS NULL;
