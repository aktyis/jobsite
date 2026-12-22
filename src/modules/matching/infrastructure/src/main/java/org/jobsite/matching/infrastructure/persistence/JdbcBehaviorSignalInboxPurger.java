package org.jobsite.matching.infrastructure.persistence;

import static org.jobsite.matching.infrastructure.persistence.Sql.T;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.application.command.BehaviorSignalInboxPurger;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * P07 of P3-BC11-DEFAULTS: the inbox keeps the payloads of #37 (behavior signals) and #6
 * (preferences) of a seeker; the purge deletes them in every status, in the purge transaction. It
 * never touches the row of the #8 being processed and never the outbox. A row that another worker
 * holds (claimed, handler running) is skipped with {@code FOR UPDATE SKIP LOCKED}: that worker
 * waits for the seeker lock the purge holds, so waiting for its row would be a deadlock. Its
 * handler then meets the tombstone and does nothing; the payload stays until the kernel inbox
 * retention (known residual, P3-OUTBOX-PII).
 */
public final class JdbcBehaviorSignalInboxPurger implements BehaviorSignalInboxPurger {

  private final JdbcClient jdbc;

  public JdbcBehaviorSignalInboxPurger(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public int deleteSeekerPayloadsOf(JobSeekerId seeker) {
    return jdbc.sql(
            "DELETE FROM "
                + T
                + "inbox WHERE ctid IN (SELECT ctid FROM "
                + T
                + "inbox WHERE aggregate_id = :id AND event_type IN"
                + " ('BehaviorSignalRecorded', 'JobPreferencesChanged') FOR UPDATE SKIP LOCKED)")
        .param("id", seeker.value().toString())
        .update();
  }
}
