package org.jobsite.jobposting.domain.model;

import java.util.Objects;

/** The partner's own reference of a job (non-blank, at most 255 characters). */
public record ExternalJobRef(String value) {
  public ExternalJobRef {
    Objects.requireNonNull(value, "value");
    if (value.isBlank() || value.length() > 255) {
      throw new IllegalArgumentException("externalJobRef must be 1..255 characters");
    }
  }

  @Override
  public String toString() {
    return value;
  }
}
