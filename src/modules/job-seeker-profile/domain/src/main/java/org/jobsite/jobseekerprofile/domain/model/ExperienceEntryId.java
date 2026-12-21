package org.jobsite.jobseekerprofile.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.TypedId;

/** Typed local id (package §5.1). */
public record ExperienceEntryId(UUID value) implements TypedId {

  public ExperienceEntryId {
    Objects.requireNonNull(value, "value");
  }

  public static ExperienceEntryId newId(IdGenerator ids) {
    return new ExperienceEntryId(ids.newUuid());
  }
}
