package org.jobsite.notification.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.TypedId;

/** Id of a {@link Delivery} (equals the notificationId of event #44). */
public record DeliveryId(UUID value) implements TypedId {

  public DeliveryId {
    Objects.requireNonNull(value, "value");
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
