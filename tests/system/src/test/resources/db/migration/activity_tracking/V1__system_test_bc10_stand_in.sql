-- tests/system only: stand-in for BC-10 activity-tracking (not built yet), see
-- org.jobsite.system.support.UpstreamStandIns. It only consumes #8 and publishes #46, so it needs the
-- kernel outbox/inbox (db/kernel) and nothing else; this marker keeps the migration non-empty.
CREATE TABLE stand_in_marker (id int PRIMARY KEY);
