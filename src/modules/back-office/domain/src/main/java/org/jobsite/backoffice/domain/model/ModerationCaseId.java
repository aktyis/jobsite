package org.jobsite.backoffice.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.TypedId;

/** Identity of a {@link ModerationCase}. */
public record ModerationCaseId(UUID value) implements TypedId {

  public ModerationCaseId {
    Objects.requireNonNull(value, "value");
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
