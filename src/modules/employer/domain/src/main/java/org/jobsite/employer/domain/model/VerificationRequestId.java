package org.jobsite.employer.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.TypedId;

/** Identity of a verification request. */
public record VerificationRequestId(UUID value) implements TypedId {

  public VerificationRequestId {
    Objects.requireNonNull(value, "value");
  }

  public static VerificationRequestId newId(IdGenerator ids) {
    return new VerificationRequestId(Objects.requireNonNull(ids.newUuid(), "uuid"));
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
