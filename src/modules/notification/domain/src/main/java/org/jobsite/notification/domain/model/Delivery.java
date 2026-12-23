package org.jobsite.notification.domain.model;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Entity;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * One email or SMS to one recipient and its delivery log (package section 5.3). PENDING moves to
 * SENT, DELIVERED, FAILED or SKIPPED, or stays PENDING for a retry; SENT may become DELIVERED;
 * FAILED, SKIPPED and DELIVERED are terminal. Params hold ids and display values only, never
 * contact data.
 */
public final class Delivery extends Entity<DeliveryId> {

  private final UserAccountId recipientId;
  private final NotificationType type;
  private final Channel channel;
  private final TemplateKey templateKey;
  private Map<String, String> params;
  private final UUID sourceEventId;
  private final ContactSource contactSource;
  private DeliveryStatus status;
  private int attempts;
  private Instant nextAttemptAt;
  private String maskedAddress;
  private String lastErrorCode;
  private String providerMessageId;
  private final Instant createdAt;
  private Instant sentAt;
  private Instant finalAt;
  private final long version;

  private Delivery(
      DeliveryId id,
      UserAccountId recipientId,
      NotificationType type,
      Channel channel,
      TemplateKey templateKey,
      Map<String, String> params,
      UUID sourceEventId,
      ContactSource contactSource,
      DeliveryStatus status,
      int attempts,
      Instant nextAttemptAt,
      String maskedAddress,
      String lastErrorCode,
      String providerMessageId,
      Instant createdAt,
      Instant sentAt,
      Instant finalAt,
      long version) {
    super(id);
    this.recipientId = Objects.requireNonNull(recipientId, "recipientId");
    this.type = Objects.requireNonNull(type, "type");
    this.channel = Objects.requireNonNull(channel, "channel");
    this.templateKey = Objects.requireNonNull(templateKey, "templateKey");
    this.params = Map.copyOf(params);
    this.sourceEventId = sourceEventId;
    this.contactSource = Objects.requireNonNull(contactSource, "contactSource");
    this.status = Objects.requireNonNull(status, "status");
    this.attempts = attempts;
    this.nextAttemptAt = nextAttemptAt;
    this.maskedAddress = maskedAddress;
    this.lastErrorCode = lastErrorCode;
    this.providerMessageId = providerMessageId;
    this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    this.sentAt = sentAt;
    this.finalAt = finalAt;
    this.version = version;
  }

  /** A new delivery, due at once. */
  public static Delivery pending(
      DeliveryId id,
      UserAccountId recipientId,
      NotificationType type,
      Channel channel,
      TemplateKey templateKey,
      Map<String, String> params,
      UUID sourceEventId,
      ContactSource contactSource,
      Instant now) {
    if (channel == Channel.IN_APP) {
      throw new IllegalArgumentException("a delivery is an email or an SMS");
    }
    return new Delivery(
        id,
        recipientId,
        type,
        channel,
        templateKey,
        params,
        sourceEventId,
        contactSource,
        DeliveryStatus.PENDING,
        0,
        now,
        null,
        null,
        null,
        now,
        null,
        null,
        0);
  }

  /** Rebuilds a stored delivery. */
  public static Delivery restore(
      DeliveryId id,
      UserAccountId recipientId,
      NotificationType type,
      Channel channel,
      TemplateKey templateKey,
      Map<String, String> params,
      UUID sourceEventId,
      ContactSource contactSource,
      DeliveryStatus status,
      int attempts,
      Instant nextAttemptAt,
      String maskedAddress,
      String lastErrorCode,
      String providerMessageId,
      Instant createdAt,
      Instant sentAt,
      Instant finalAt,
      long version) {
    return new Delivery(
        id,
        recipientId,
        type,
        channel,
        templateKey,
        params,
        sourceEventId,
        contactSource,
        status,
        attempts,
        nextAttemptAt,
        maskedAddress,
        lastErrorCode,
        providerMessageId,
        createdAt,
        sentAt,
        finalAt,
        version);
  }

  /** Claim: the delivery is not due again before {@code until}. */
  public void leaseUntil(Instant until) {
    requirePending();
    this.nextAttemptAt = until;
  }

  /** The provider accepted the message (receipt SENT). */
  public void markSent(Instant now, String masked, String providerId) {
    requirePending();
    attempts++;
    status = DeliveryStatus.SENT;
    sentAt = sentAt == null ? now : sentAt;
    nextAttemptAt = null;
    maskedAddress = masked;
    providerMessageId = providerId;
    lastErrorCode = null;
  }

  /** The provider delivered the message (receipt DELIVERED, or a later receipt for SENT). */
  public void markDelivered(Instant now, String masked, String providerId) {
    requireOpen();
    if (status == DeliveryStatus.PENDING) {
      attempts++;
    }
    status = DeliveryStatus.DELIVERED;
    sentAt = sentAt == null ? now : sentAt;
    finalAt = now;
    nextAttemptAt = null;
    maskedAddress = masked == null ? maskedAddress : masked;
    providerMessageId = providerId == null ? providerMessageId : providerId;
    lastErrorCode = null;
  }

  /** A retryable failure: one more attempt, due again at {@code nextAttempt}. */
  public void retryLater(String errorCode, Instant nextAttempt, String masked) {
    requirePending();
    attempts++;
    lastErrorCode = errorCode;
    nextAttemptAt = Objects.requireNonNull(nextAttempt, "nextAttempt");
    maskedAddress = masked == null ? maskedAddress : masked;
  }

  /** Final failure (last attempt, rejected address, bad template). */
  public void markFailed(String errorCode, Instant now, String masked) {
    requirePending();
    attempts++;
    status = DeliveryStatus.FAILED;
    lastErrorCode = errorCode;
    finalAt = now;
    nextAttemptAt = null;
    maskedAddress = masked == null ? maskedAddress : masked;
  }

  /** Nothing to send to (no contact, unverified address, purged recipient). */
  public void markSkipped(String errorCode, Instant now) {
    requirePending();
    status = DeliveryStatus.SKIPPED;
    lastErrorCode = errorCode;
    finalAt = now;
    nextAttemptAt = null;
  }

  /** Drops the masked address and the params (the snapshot of the recipient was erased). */
  public void anonymise() {
    maskedAddress = null;
    params = Map.of();
  }

  private void requirePending() {
    if (status != DeliveryStatus.PENDING) {
      throw new IllegalStateException("delivery " + id() + " is " + status + ", not PENDING");
    }
  }

  private void requireOpen() {
    if (status != DeliveryStatus.PENDING && status != DeliveryStatus.SENT) {
      throw new IllegalStateException("delivery " + id() + " is " + status + " and final");
    }
  }

  public UserAccountId recipientId() {
    return recipientId;
  }

  public NotificationType type() {
    return type;
  }

  public Channel channel() {
    return channel;
  }

  public TemplateKey templateKey() {
    return templateKey;
  }

  public Map<String, String> params() {
    return params;
  }

  public UUID sourceEventId() {
    return sourceEventId;
  }

  public ContactSource contactSource() {
    return contactSource;
  }

  public DeliveryStatus status() {
    return status;
  }

  public int attempts() {
    return attempts;
  }

  public Instant nextAttemptAt() {
    return nextAttemptAt;
  }

  public String maskedAddress() {
    return maskedAddress;
  }

  public String lastErrorCode() {
    return lastErrorCode;
  }

  public String providerMessageId() {
    return providerMessageId;
  }

  public Instant createdAt() {
    return createdAt;
  }

  public Instant sentAt() {
    return sentAt;
  }

  public Instant finalAt() {
    return finalAt;
  }

  /** Whether the delivery will not be sent any more. */
  public boolean isFinal() {
    return status != DeliveryStatus.PENDING;
  }

  public long version() {
    return version;
  }
}
