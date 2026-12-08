package org.jobsite.identityaccess.infrastructure.persistence;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Partition DDL of the append-only {@code access_log_entry} (INV-BC01-13, P3-BC01-B2): creates the
 * monthly partitions ahead and drops the monthly partitions wholly older than the retention. The
 * DEFAULT partition is never dropped. Every failure is logged at ERROR (and the remaining months
 * are still handled); nothing is silently swallowed.
 */
public class AccessLogPartitionMaintainer {

  /** Months created ahead of the current one. */
  static final int MONTHS_AHEAD = 2;

  private static final Logger LOG = LoggerFactory.getLogger(AccessLogPartitionMaintainer.class);
  private static final DateTimeFormatter SUFFIX = DateTimeFormatter.ofPattern("yyyyMM");
  private static final String PREFIX = "access_log_entry_";
  private static final Pattern MONTHLY = Pattern.compile("access_log_entry_\\d{6}");

  private final JdbcClient jdbc;
  private final Clock clock;

  public AccessLogPartitionMaintainer(JdbcClient jdbc, Clock clock) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /**
   * Ensures the partitions of the current month and the next {@value #MONTHS_AHEAD} exist.
   *
   * @return the number of months that could not be created (each logged at ERROR)
   */
  public int ensurePartitions() {
    LocalDate first = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC).withDayOfMonth(1);
    int failures = 0;
    for (int i = 0; i <= MONTHS_AHEAD; i++) {
      LocalDate from = first.plusMonths(i);
      String name = PREFIX + from.format(SUFFIX);
      if (exists(name)) {
        continue;
      }
      try {
        jdbc.sql(
                "CREATE TABLE IF NOT EXISTS identity_access."
                    + name
                    + " PARTITION OF identity_access.access_log_entry FOR VALUES FROM ('"
                    + from
                    + " 00:00:00+00') TO ('"
                    + from.plusMonths(1)
                    + " 00:00:00+00')")
            .update();
      } catch (RuntimeException e) {
        if (!exists(name)) { // a concurrent instance creating it is not a failure
          failures++;
          LOG.error(
              "access log partition {} could not be created (rows of that month in DEFAULT?)",
              name,
              e);
        }
      }
    }
    return failures;
  }

  /**
   * Drops every monthly partition whose upper bound is at or before {@code now - retention}.
   *
   * @return the names of the dropped partitions
   */
  public List<String> dropExpired(Duration retention) {
    Objects.requireNonNull(retention, "retention");
    Instant cutoff = clock.instant().minus(retention);
    List<String> dropped = new ArrayList<>();
    for (String name : monthlyPartitions()) {
      LocalDate from =
          LocalDate.parse(name.substring(PREFIX.length()) + "01", DateTimeFormatter.BASIC_ISO_DATE);
      Instant upper = from.plusMonths(1).atStartOfDay(ZoneOffset.UTC).toInstant();
      if (upper.isAfter(cutoff)) {
        continue;
      }
      try {
        jdbc.sql("DROP TABLE IF EXISTS identity_access." + name).update();
        dropped.add(name);
        LOG.info("access log partition {} dropped (retention {})", name, retention);
      } catch (RuntimeException e) {
        LOG.error("access log partition {} could not be dropped", name, e);
      }
    }
    return dropped;
  }

  /** Rows in the DEFAULT partition (rows no monthly partition covered when written). */
  public long defaultPartitionRows() {
    return jdbc.sql("SELECT count(*) FROM identity_access.access_log_entry_default")
        .query(Long.class)
        .single();
  }

  /** Names of the monthly partitions, oldest first. */
  public List<String> monthlyPartitions() {
    return jdbc
        .sql(
            "SELECT c.relname FROM pg_inherits i JOIN pg_class c ON c.oid = i.inhrelid"
                + " JOIN pg_class p ON p.oid = i.inhparent"
                + " JOIN pg_namespace n ON n.oid = p.relnamespace"
                + " WHERE n.nspname = 'identity_access' AND p.relname = 'access_log_entry'"
                + " ORDER BY c.relname")
        .query(String.class)
        .list()
        .stream()
        .filter(n -> MONTHLY.matcher(n).matches())
        .toList();
  }

  private boolean exists(String name) {
    return Boolean.TRUE.equals(
        jdbc.sql(
                "SELECT EXISTS (SELECT 1 FROM pg_class c JOIN pg_namespace n"
                    + " ON n.oid = c.relnamespace WHERE n.nspname = 'identity_access'"
                    + " AND c.relname = :name)")
            .param("name", name)
            .query(Boolean.class)
            .single());
  }
}
