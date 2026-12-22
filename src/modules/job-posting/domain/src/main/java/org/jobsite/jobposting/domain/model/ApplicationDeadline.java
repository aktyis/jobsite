package org.jobsite.jobposting.domain.model;

import java.time.LocalDate;
import java.util.Objects;

public record ApplicationDeadline(LocalDate date, boolean autoClose) {
  public ApplicationDeadline {
    Objects.requireNonNull(date, "date");
  }
}
