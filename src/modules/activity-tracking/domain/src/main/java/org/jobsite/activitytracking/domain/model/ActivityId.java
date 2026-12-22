package org.jobsite.activitytracking.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.TypedId;

/** Identity of an {@link ActivityRecord}. */
public record ActivityId(UUID value) implements TypedId {

  public ActivityId {
    Objects.requireNonNull(value, "value");
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
