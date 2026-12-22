package org.jobsite.matching.infrastructure.persistence;

import static org.jobsite.matching.infrastructure.persistence.Sql.T;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.application.command.BehaviorSignalInboxPurger;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * P07 of P3-BC11-DEFAULTS: the inbox keeps the payloads of #37 (behavior signals) and #6
 * (preferences) of a seeker; the purge deletes them in every status, in the purge transaction. It
 * never touches the row of the #8 being processed and never the outbox.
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
                + "inbox WHERE aggregate_id = :id AND event_type IN"
                + " ('BehaviorSignalRecorded', 'JobPreferencesChanged')")
        .param("id", seeker.value().toString())
        .update();
  }
}
