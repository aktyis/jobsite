package org.jobsite.cvjobanalysis.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.TypedId;

/** Local typed id of BC-09. */
public record ParsedResumeId(UUID value) implements TypedId {

  public ParsedResumeId {
    Objects.requireNonNull(value, "value");
  }

  public static ParsedResumeId newId(IdGenerator ids) {
    return new ParsedResumeId(Objects.requireNonNull(ids, "ids").newUuid());
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
