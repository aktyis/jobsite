package org.jobsite.identityaccess.domain.model;

import java.util.Objects;

/**
 * A one-time code (6 digits); {@code toString()} is {@code "***"} (INV-BC01-14).
 *
 * @param value the code
 */
public record OtpCode(String value) {

  public OtpCode {
    Objects.requireNonNull(value, "value");
  }

  @Override
  public String toString() {
    return "***";
  }
}
