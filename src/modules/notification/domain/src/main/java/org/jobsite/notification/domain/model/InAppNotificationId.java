package org.jobsite.notification.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.TypedId;

/** Id of an {@link InAppNotification}. */
public record InAppNotificationId(UUID value) implements TypedId {

  public InAppNotificationId {
    Objects.requireNonNull(value, "value");
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
