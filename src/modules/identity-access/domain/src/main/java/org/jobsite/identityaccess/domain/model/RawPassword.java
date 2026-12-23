package org.jobsite.identityaccess.domain.model;

import java.util.Arrays;

/**
 * A plain password; never logged, {@code toString()} is {@code "***"} (INV-BC01-14).
 *
 * @param value the characters (the caller may clear them after use)
 */
// char[] as prescribed by package §5.3, so the secret can be cleared.
@SuppressWarnings("ArrayRecordComponent")
public record RawPassword(char[] value) {

  /** Length in characters (0 for null). */
  public int length() {
    return value == null ? 0 : value.length;
  }

  @Override
  public boolean equals(Object o) {
    return o instanceof RawPassword other && Arrays.equals(value, other.value);
  }

  @Override
  public int hashCode() {
    return Arrays.hashCode(value);
  }

  @Override
  public String toString() {
    return "***";
  }
}
