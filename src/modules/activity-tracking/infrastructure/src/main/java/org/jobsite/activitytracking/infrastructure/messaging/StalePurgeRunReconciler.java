package org.jobsite.activitytracking.infrastructure.messaging;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import org.jobsite.activitytracking.domain.model.ActivityTrackingErrors;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Marks purge runs that stayed {@code RUNNING} longer than a threshold (the JVM died mid-run) as
 * {@code FAILED}, so the compliance log never shows a run that is running forever.
 */
public class StalePurgeRunReconciler {

  private final JdbcClient jdbc;
  private final Clock clock;
  private final Duration staleAfter;

  public StalePurgeRunReconciler(JdbcClient jdbc, Clock clock, Duration staleAfter) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.staleAfter = Objects.requireNonNull(staleAfter, "staleAfter");
  }

  /**
   * @return how many runs were marked failed
   */
  public int failStaleRuns() {
    var now = clock.instant();
    return jdbc.sql(
            "UPDATE activity_tracking.purge_run SET status = 'FAILED', finished_at = :now, error ="
                + " :error WHERE status = 'RUNNING' AND started_at < :limit")
        .param("now", Timestamp.from(now))
        .param("error", ActivityTrackingErrors.PURGE_FAILED + ": run interrupted")
        .param("limit", Timestamp.from(now.minus(staleAfter)))
        .update();
  }
}
