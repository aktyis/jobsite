package org.jobsite.jobseekerprofile.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.TypedId;

/** Typed local id (package §5.1). */
public record SkillEntryId(UUID value) implements TypedId {

  public SkillEntryId {
    Objects.requireNonNull(value, "value");
  }

  public static SkillEntryId newId(IdGenerator ids) {
    return new SkillEntryId(ids.newUuid());
  }
}
