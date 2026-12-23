package org.jobsite.jobposting.domain.model;

import java.util.Objects;

public record PostingVisibility(VisibilityType type, String audience) {
  public PostingVisibility {
    Objects.requireNonNull(type, "type");
  }
}
