package org.jobsite.jobseekerprofile.infrastructure.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.UUID;

/** JDBC value helpers (timestamps in UTC). */
final class Sql {

  private Sql() {}

  static OffsetDateTime ts(Instant i) {
    return i == null ? null : OffsetDateTime.ofInstant(i, ZoneOffset.UTC);
  }

  static Instant instant(ResultSet rs, String col) throws SQLException {
    OffsetDateTime t = rs.getObject(col, OffsetDateTime.class);
    return t == null ? null : t.toInstant();
  }

  static LocalDate date(ResultSet rs, String col) throws SQLException {
    return rs.getObject(col, LocalDate.class);
  }

  static LocalDate month(YearMonth m) {
    return m == null ? null : m.atDay(1);
  }

  static YearMonth yearMonth(ResultSet rs, String col) throws SQLException {
    LocalDate d = date(rs, col);
    return d == null ? null : YearMonth.from(d);
  }

  static UUID uuid(ResultSet rs, String col) throws SQLException {
    return rs.getObject(col, UUID.class);
  }

  static Boolean bool(ResultSet rs, String col) throws SQLException {
    boolean v = rs.getBoolean(col);
    return rs.wasNull() ? null : v;
  }
}
