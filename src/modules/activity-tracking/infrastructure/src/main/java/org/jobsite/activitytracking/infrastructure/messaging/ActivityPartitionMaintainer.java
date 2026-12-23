package org.jobsite.activitytracking.infrastructure.messaging;

import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Objects;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Creates the monthly partitions of {@code activity_record} for the current month and the next
 * {@code partitions-ahead} months (UTC), named {@code activity_record_yYYYYmMM} like V1.
 * Idempotent; checks {@code to_regclass} first. A month whose range the default partition already
 * holds rows for cannot be attached (Q-BC10-P14): logged at ERROR, skipped, retried by the next
 * run. Each statement runs on its own, outside any transaction.
 */
public class ActivityPartitionMaintainer {

  private static final System.Logger LOG =
      System.getLogger(ActivityPartitionMaintainer.class.getName());

  private final JdbcClient jdbc;
  private final Clock clock;
  private final int monthsAhead;

  public ActivityPartitionMaintainer(JdbcClient jdbc, Clock clock, int monthsAhead) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.clock = Objects.requireNonNull(clock, "clock");
    if (monthsAhead < 0) {
      throw new IllegalArgumentException("monthsAhead must be >= 0, was " + monthsAhead);
    }
    this.monthsAhead = monthsAhead;
  }

  /** One maintenance run; never throws for a database error. */
  public void runOnce() {
    YearMonth current = YearMonth.from(clock.instant().atZone(ZoneOffset.UTC));
    for (int i = 0; i <= monthsAhead; i++) {
      create(current.plusMonths(i));
    }
  }

  private void create(YearMonth month) {
    String name =
        String.format(
            Locale.ROOT, "activity_record_y%04dm%02d", month.getYear(), month.getMonthValue());
    if (exists(name)) {
      return;
    }
    String sql =
        "CREATE TABLE IF NOT EXISTS activity_tracking."
            + name
            + " PARTITION OF activity_tracking.activity_record FOR VALUES FROM ('"
            + bound(month)
            + "') TO ('"
            + bound(month.plusMonths(1))
            + "')";
    try {
      jdbc.sql(sql).update();
    } catch (DataAccessException e) {
      // another node may have created it between the check and the statement
      System.Logger.Level level =
          exists(name) ? System.Logger.Level.WARNING : System.Logger.Level.ERROR;
      LOG.log(
          level,
          "partition "
              + name
              + " not created, retried by the next run: "
              + e.getClass().getSimpleName());
    }
  }

  /** A pure read: the daily run takes no lock on the hot parent table when nothing is missing. */
  private boolean exists(String name) {
    try {
      return Boolean.TRUE.equals(
          jdbc.sql("SELECT to_regclass(:name) IS NOT NULL")
              .param("name", "activity_tracking." + name)
              .query(Boolean.class)
              .single());
    } catch (DataAccessException e) {
      return false;
    }
  }

  private static String bound(YearMonth month) {
    return String.format(
        Locale.ROOT, "%04d-%02d-01 00:00:00+00", month.getYear(), month.getMonthValue());
  }
}
