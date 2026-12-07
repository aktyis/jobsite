package org.jobsite.documentlanguage.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * The seeker or employer a document belongs to (package §2): IDs only.
 *
 * @param type owner kind
 * @param ownerId value of the {@code JobSeekerId} / {@code EmployerId}
 */
public record OwnerRef(OwnerType type, UUID ownerId) implements ValueObject {

  public OwnerRef {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(ownerId, "ownerId");
  }
}
