-- tests/system only: stand-in for BC-04 job-seeker-profile (not built in wave 1), see
-- org.jobsite.system.support.UpstreamStandIns. Kernel outbox/inbox come from db/kernel; this table
-- records every SeekerDataPurged (#46) the real relay delivers to the BC-04 inbox.
CREATE TABLE purge_ack (
  event_id       uuid        NOT NULL PRIMARY KEY,
  job_seeker_id  uuid        NOT NULL,
  purge_context  varchar(10) NOT NULL,
  correlation_id uuid        NOT NULL,
  causation_id   uuid
);
