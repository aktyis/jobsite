package org.jobsite.jobseekerprofile.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.TypedId;

/** Typed local id (package §5.1). */
public record TrainingEntryId(UUID value) implements TypedId {

  public TrainingEntryId {
    Objects.requireNonNull(value, "value");
  }

  public static TrainingEntryId newId(IdGenerator ids) {
    return new TrainingEntryId(ids.newUuid());
  }
}
