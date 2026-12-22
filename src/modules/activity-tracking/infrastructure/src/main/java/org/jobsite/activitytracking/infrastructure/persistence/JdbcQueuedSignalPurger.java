package org.jobsite.activitytracking.infrastructure.persistence;

import java.util.Objects;
import org.jobsite.activitytracking.application.command.QueuedSignalPurger;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Deletes the seeker's {@code BehaviorSignalRecorded} rows (pending and published) from this
 * module's own outbox ({@code activity_tracking.outbox}, created by the kernel migration). The only
 * class that touches the outbox table (architecture review S1/S2); runs in the purge transaction.
 */
public final class JdbcQueuedSignalPurger implements QueuedSignalPurger {

  private final JdbcClient jdbc;

  public JdbcQueuedSignalPurger(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public int deleteQueuedSignalsOf(JobSeekerId seeker) {
    return jdbc.sql(
            "DELETE FROM activity_tracking.outbox WHERE event_type = 'BehaviorSignalRecorded' AND"
                + " aggregate_id = :s")
        .param("s", seeker.value().toString())
        .update();
  }
}
