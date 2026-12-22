package org.jobsite.jobposting.domain.model;

import java.util.Objects;

public record GenderRequirement(GenderRequirementType type, String legalJustification) {
  public GenderRequirement {
    Objects.requireNonNull(type, "type");
  }
}
