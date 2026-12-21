-- BC-05 verification requests and officer decisions (package §11). No FK to employer: a separate
-- aggregate (one aggregate per transaction, Q-BC05-P02).

CREATE TABLE verification_request (
  id                         uuid        PRIMARY KEY,
  employer_id                uuid        NOT NULL,
  state                      varchar(20) NOT NULL,
  check_registration_number  varchar(12),
  check_vat_number           varchar(12),
  check_mobile               varchar(12),
  checked_at                 timestamptz,
  opened_at                  timestamptz NOT NULL,
  closed_at                  timestamptz,
  version                    bigint      NOT NULL DEFAULT 0
);

-- INV-07: at most one open request per employer.
CREATE UNIQUE INDEX uq_verification_open ON verification_request (employer_id)
  WHERE state IN ('AUTO_CHECK_PENDING', 'MANUAL_REVIEW', 'CONTACTED');
CREATE INDEX ix_verification_state ON verification_request (state, opened_at);
CREATE INDEX ix_verification_employer ON verification_request (employer_id, opened_at DESC);

CREATE TABLE verification_decision (
  id                       uuid        PRIMARY KEY,
  verification_request_id  uuid        NOT NULL REFERENCES verification_request (id) ON DELETE CASCADE,
  position                 int         NOT NULL,
  officer_id               uuid        NOT NULL,
  decision                 varchar(30) NOT NULL,
  reason                   text,
  at                       timestamptz NOT NULL
);

CREATE INDEX ix_decision_request ON verification_decision (verification_request_id, position);
