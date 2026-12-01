package org.jobsite.notification.contracts.events;

import java.util.UUID;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;

/**
 * Event Map #44 NotificationDeliveryFailed.
 *
 * <p>Published by BC-15 when a delivery reaches its final failure ({@code SendDelivery}).
 *
 * @param notificationId the failed delivery ({@code = deliveryId})
 * @param channel delivery channel
 * @param reason error code; never contact data
 */
@IntegrationEventType(name = "NotificationDeliveryFailed", version = 1, aggregateType = "Delivery")
public record NotificationDeliveryFailed(UUID notificationId, String channel, String reason)
    implements IntegrationEvent {

  @Override
  public String aggregateId() {
    return notificationId.toString();
  }
}
