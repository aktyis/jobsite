package org.jobsite.system.support;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;

/** {@code timestamptz} column values as {@link Instant}. */
public final class Times {

  private Times() {}

  public static Instant toInstant(Object value) {
    if (value == null) {
      return null;
    }
    if (value instanceof Timestamp ts) {
      return ts.toInstant();
    }
    if (value instanceof OffsetDateTime odt) {
      return odt.toInstant();
    }
    if (value instanceof Instant i) {
      return i;
    }
    throw new AssertionError("unexpected timestamptz value " + value);
  }
}
