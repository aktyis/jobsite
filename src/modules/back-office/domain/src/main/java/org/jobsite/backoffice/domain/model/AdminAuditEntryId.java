package org.jobsite.backoffice.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.TypedId;

/** Identity of an {@link AdminAuditEntry}. */
public record AdminAuditEntryId(UUID value) implements TypedId {

  public AdminAuditEntryId {
    Objects.requireNonNull(value, "value");
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
