package org.jobsite.buildingblocks.infrastructure.messaging;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/** JDBC helpers shared by the outbox and inbox stores. */
final class Rows {

  private Rows() {}

  static OffsetDateTime utc(Instant instant) {
    return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
  }

  static Instant instant(ResultSet rs, String column) throws SQLException {
    OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
    return value == null ? null : value.toInstant();
  }

  static UUID uuid(ResultSet rs, String column) throws SQLException {
    return rs.getObject(column, UUID.class);
  }

  /** Error text for {@code last_error}: bounded, never null. */
  static String errorText(String error) {
    String text = error == null || error.isBlank() ? "unknown error" : error;
    return text.length() > 2000 ? text.substring(0, 2000) : text;
  }

  /** Summary of an exception chain for {@code last_error} (class names and messages only). */
  static String describe(Throwable t) {
    StringBuilder text = new StringBuilder();
    for (Throwable c = t; c != null && text.length() < 1500; c = c.getCause()) {
      if (!text.isEmpty()) {
        text.append(" <- ");
      }
      text.append(c.getClass().getName());
      if (c.getMessage() != null) {
        text.append(": ").append(c.getMessage());
      }
    }
    return errorText(text.toString());
  }
}
