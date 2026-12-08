-- tests/system only: stand-in for BC-14 back-office (not built in wave 1), see
-- org.jobsite.system.support.UpstreamStandIns. It only publishes, so it needs the kernel outbox
-- (db/kernel) and nothing else; this marker keeps the migration non-empty.
CREATE TABLE stand_in_marker (id int PRIMARY KEY);
