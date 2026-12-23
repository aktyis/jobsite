package org.jobsite.identityaccess.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.TypedId;

/**
 * Identity of a {@code AccessLogEntry}.
 *
 * @param value the UUID
 */
public record AccessLogEntryId(UUID value) implements TypedId {

  public AccessLogEntryId {
    Objects.requireNonNull(value, "value");
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
