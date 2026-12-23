package org.jobsite.notification.domain.model;

import java.time.Instant;
import java.util.UUID;

/** A row of the admin delivery log; the address is masked. */
public record DeliveryLogView(
    UUID deliveryId,
    UUID recipientId,
    String maskedAddress,
    String type,
    String channel,
    String status,
    int attempts,
    Instant createdAt,
    Instant sentAt,
    Instant finalAt,
    String lastErrorCode) {}
