package org.jobsite.notification.domain.model;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Search criteria of the delivery log; every field is optional. */
public record DeliveryFilter(
    UserAccountId recipient,
    NotificationType type,
    Channel channel,
    DeliveryStatus status,
    Instant from,
    Instant to) {}
