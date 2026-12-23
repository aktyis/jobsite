package org.jobsite.notification.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.TypedId;

/** Id of a {@link NotificationTemplate}. */
public record TemplateId(UUID value) implements TypedId {

  public TemplateId {
    Objects.requireNonNull(value, "value");
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
