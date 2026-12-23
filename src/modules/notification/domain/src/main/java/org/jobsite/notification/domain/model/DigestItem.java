package org.jobsite.notification.domain.model;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** One notification waiting for the recipient's next digest email. */
public final class DigestItem {

  private final UUID id;
  private final UserAccountId recipientId;
  private final NotificationType type;
  private final Map<String, String> params;
  private final UUID sourceEventId;
  private final Instant createdAt;
  private Instant digestedAt;
  private DeliveryId digestDeliveryId;

  private DigestItem(
      UUID id,
      UserAccountId recipientId,
      NotificationType type,
      Map<String, String> params,
      UUID sourceEventId,
      Instant createdAt,
      Instant digestedAt,
      DeliveryId digestDeliveryId) {
    this.id = Objects.requireNonNull(id, "id");
    this.recipientId = Objects.requireNonNull(recipientId, "recipientId");
    this.type = Objects.requireNonNull(type, "type");
    this.params = Map.copyOf(params);
    this.sourceEventId = Objects.requireNonNull(sourceEventId, "sourceEventId");
    this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    this.digestedAt = digestedAt;
    this.digestDeliveryId = digestDeliveryId;
  }

  /** A new item that is not digested yet. */
  public static DigestItem create(
      UUID id,
      UserAccountId recipientId,
      NotificationType type,
      Map<String, String> params,
      UUID sourceEventId,
      Instant now) {
    return new DigestItem(id, recipientId, type, params, sourceEventId, now, null, null);
  }

  /** Rebuilds a stored item. */
  public static DigestItem restore(
      UUID id,
      UserAccountId recipientId,
      NotificationType type,
      Map<String, String> params,
      UUID sourceEventId,
      Instant createdAt,
      Instant digestedAt,
      DeliveryId digestDeliveryId) {
    return new DigestItem(
        id, recipientId, type, params, sourceEventId, createdAt, digestedAt, digestDeliveryId);
  }

  /** The item went into the digest delivery. */
  public void markDigested(DeliveryId delivery, Instant now) {
    this.digestDeliveryId = Objects.requireNonNull(delivery, "delivery");
    this.digestedAt = now;
  }

  public UUID id() {
    return id;
  }

  public UserAccountId recipientId() {
    return recipientId;
  }

  public NotificationType type() {
    return type;
  }

  public Map<String, String> params() {
    return params;
  }

  public UUID sourceEventId() {
    return sourceEventId;
  }

  public Instant createdAt() {
    return createdAt;
  }

  public Instant digestedAt() {
    return digestedAt;
  }

  public DeliveryId digestDeliveryId() {
    return digestDeliveryId;
  }
}
