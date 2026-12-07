package org.jobsite.identityaccess.infrastructure.persistence;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Creates the monthly {@code access_log_entry} partitions of the current and the next two months
 * (V1 creates the first ones; rows outside them land in the DEFAULT partition).
 */
public class AccessLogPartitionMaintainer {

  private static final DateTimeFormatter SUFFIX = DateTimeFormatter.ofPattern("yyyyMM");

  private final JdbcClient jdbc;
  private final Clock clock;

  public AccessLogPartitionMaintainer(JdbcClient jdbc, Clock clock) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /** Ensures the partitions exist; returns how many months were checked. */
  public int ensurePartitions() {
    LocalDate first = LocalDate.now(clock.withZone(ZoneOffset.UTC)).withDayOfMonth(1);
    int months = 3;
    for (int i = 0; i < months; i++) {
      LocalDate from = first.plusMonths(i);
      LocalDate to = from.plusMonths(1);
      String name = "access_log_entry_" + from.format(SUFFIX);
      Boolean exists =
          jdbc.sql(
                  "SELECT EXISTS (SELECT 1 FROM pg_class c JOIN pg_namespace n"
                      + " ON n.oid = c.relnamespace WHERE n.nspname = 'identity_access'"
                      + " AND c.relname = :name)")
              .param("name", name)
              .query(Boolean.class)
              .single();
      if (!Boolean.TRUE.equals(exists)) {
        try {
          jdbc.sql(
                  "CREATE TABLE IF NOT EXISTS identity_access."
                      + name
                      + " PARTITION OF identity_access.access_log_entry FOR VALUES FROM ('"
                      + from
                      + " 00:00:00+00') TO ('"
                      + to
                      + " 00:00:00+00')")
              .update();
        } catch (RuntimeException e) {
          // rows for that month already sit in the DEFAULT partition: keep them there
        }
      }
    }
    return months;
  }
}
