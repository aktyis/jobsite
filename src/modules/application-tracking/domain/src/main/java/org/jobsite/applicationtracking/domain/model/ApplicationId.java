package org.jobsite.applicationtracking.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.TypedId;

/** Identity of an {@link Application}. */
public record ApplicationId(UUID value) implements TypedId {

  public ApplicationId {
    Objects.requireNonNull(value, "value");
  }

  /** A new id from the generator. */
  public static ApplicationId newId(IdGenerator ids) {
    return new ApplicationId(Objects.requireNonNull(ids, "ids").newUuid());
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
