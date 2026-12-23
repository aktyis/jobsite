package org.jobsite.partnerintegration.domain.model;

import java.util.Objects;

/**
 * Outcome of a row step: a value, or a {@link RowRejection}. A row refusal is an expected result of
 * processing a file, so it carries the field the error report needs (Q-BC08-P07).
 */
public record Attempt<T>(T value, RowRejection rejection) {

  public Attempt {
    if ((value == null) == (rejection == null)) {
      throw new IllegalArgumentException("exactly one of value and rejection is set");
    }
  }

  public static <T> Attempt<T> ok(T value) {
    return new Attempt<>(Objects.requireNonNull(value, "value"), null);
  }

  public static <T> Attempt<T> rejected(String code, String field, String message) {
    return new Attempt<>(null, new RowRejection(code, field, message));
  }

  public boolean isOk() {
    return rejection == null;
  }
}
