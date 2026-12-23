package org.jobsite.jobseekerprofile.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.TypedId;

/** Typed local id (package §5.1). */
public record EducationEntryId(UUID value) implements TypedId {

  public EducationEntryId {
    Objects.requireNonNull(value, "value");
  }

  public static EducationEntryId newId(IdGenerator ids) {
    return new EducationEntryId(ids.newUuid());
  }
}
