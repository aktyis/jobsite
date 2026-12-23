-- BC-14 read models fed by #21a, #21b and #8 (package section 11).
CREATE TABLE back_office.verification_queue_entry (
  employer_id     uuid         NOT NULL,
  reason          varchar(500),
  state           varchar(16)  NOT NULL,
  enqueued_at     timestamptz  NOT NULL,
  last_officer_id uuid,
  last_action_at  timestamptz,
  CONSTRAINT pk_verification_queue_entry PRIMARY KEY (employer_id)
);

CREATE INDEX ix_vq_state_enqueued
  ON back_office.verification_queue_entry (state, enqueued_at);

CREATE TABLE back_office.onboarded_partner (
  partner_id        uuid         NOT NULL,
  organization_name varchar(200) NOT NULL,
  onboarded_at      timestamptz  NOT NULL,
  CONSTRAINT pk_onboarded_partner PRIMARY KEY (partner_id)
);
