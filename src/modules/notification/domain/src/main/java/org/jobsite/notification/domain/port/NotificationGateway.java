package org.jobsite.notification.domain.port;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.domain.model.DeliveryReceipt;
import org.jobsite.notification.domain.model.OutboundMessage;

/**
 * Pure transport to the provider: the content is rendered and the address resolved. An outage is a
 * {@code Failure} of kind UNAVAILABLE (retry); a VALIDATION failure is a final address rejection.
 * Never throws.
 */
public interface NotificationGateway {

  Result<DeliveryReceipt> send(OutboundMessage message);
}
