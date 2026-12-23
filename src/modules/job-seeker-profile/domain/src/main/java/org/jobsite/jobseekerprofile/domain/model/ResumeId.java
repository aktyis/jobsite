package org.jobsite.jobseekerprofile.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.TypedId;

/** Typed local id (package §5.1). */
public record ResumeId(UUID value) implements TypedId {

  public ResumeId {
    Objects.requireNonNull(value, "value");
  }

  public static ResumeId newId(IdGenerator ids) {
    return new ResumeId(ids.newUuid());
  }
}
