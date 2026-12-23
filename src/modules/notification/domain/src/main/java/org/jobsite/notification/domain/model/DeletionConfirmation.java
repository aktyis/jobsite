package org.jobsite.notification.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Entity;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * The contact snapshot taken on the first account deletion request of a seeker (G-EV-06). The only
 * place where a clear email address is stored. After erasure the row stays as an opaque tombstone.
 */
public final class DeletionConfirmation extends Entity<JobSeekerId> {

  private String email;
  private Language preferredLanguage;
  private final Instant requestedAt;
  private final Instant capturedAt;
  private DeliveryId requestDeliveryId;
  private DeliveryId finalDeliveryId;
  private Instant completedAt;
  private Instant erasedAt;
  private final long version;

  private DeletionConfirmation(
      JobSeekerId id,
      String email,
      Language preferredLanguage,
      Instant requestedAt,
      Instant capturedAt,
      DeliveryId requestDeliveryId,
      DeliveryId finalDeliveryId,
      Instant completedAt,
      Instant erasedAt,
      long version) {
    super(id);
    this.email = email;
    this.preferredLanguage = preferredLanguage;
    this.requestedAt = Objects.requireNonNull(requestedAt, "requestedAt");
    this.capturedAt = Objects.requireNonNull(capturedAt, "capturedAt");
    this.requestDeliveryId = requestDeliveryId;
    this.finalDeliveryId = finalDeliveryId;
    this.completedAt = completedAt;
    this.erasedAt = erasedAt;
    this.version = version;
  }

  /** The snapshot; the language is kept only together with an email. */
  public static DeletionConfirmation capture(
      JobSeekerId id,
      String email,
      Language preferredLanguage,
      Instant requestedAt,
      Instant capturedAt) {
    boolean hasEmail = email != null && !email.isBlank();
    return new DeletionConfirmation(
        id,
        hasEmail ? email : null,
        hasEmail ? preferredLanguage : null,
        requestedAt,
        capturedAt,
        null,
        null,
        null,
        null,
        0);
  }

  /** Rebuilds a stored snapshot. */
  public static DeletionConfirmation restore(
      JobSeekerId id,
      String email,
      Language preferredLanguage,
      Instant requestedAt,
      Instant capturedAt,
      DeliveryId requestDeliveryId,
      DeliveryId finalDeliveryId,
      Instant completedAt,
      Instant erasedAt,
      long version) {
    return new DeletionConfirmation(
        id,
        email,
        preferredLanguage,
        requestedAt,
        capturedAt,
        requestDeliveryId,
        finalDeliveryId,
        completedAt,
        erasedAt,
        version);
  }

  /** The "request received" delivery. */
  public void attachRequestDelivery(DeliveryId delivery) {
    this.requestDeliveryId = Objects.requireNonNull(delivery, "delivery");
  }

  /** The final confirmation was dispatched (#53). */
  public void complete(DeliveryId delivery, Instant now) {
    this.finalDeliveryId = Objects.requireNonNull(delivery, "delivery");
    this.completedAt = now;
  }

  /** Nulls the contact data and sets {@code erasedAt}; a second call changes nothing. */
  public void erase(Instant now) {
    if (erasedAt != null) {
      return;
    }
    email = null;
    preferredLanguage = null;
    erasedAt = now;
  }

  public JobSeekerId jobSeekerId() {
    return id();
  }

  public String email() {
    return email;
  }

  public Language preferredLanguage() {
    return preferredLanguage;
  }

  public Instant requestedAt() {
    return requestedAt;
  }

  public Instant capturedAt() {
    return capturedAt;
  }

  public DeliveryId requestDeliveryId() {
    return requestDeliveryId;
  }

  public DeliveryId finalDeliveryId() {
    return finalDeliveryId;
  }

  public Instant completedAt() {
    return completedAt;
  }

  public Instant erasedAt() {
    return erasedAt;
  }

  public boolean isCompleted() {
    return completedAt != null;
  }

  public long version() {
    return version;
  }
}
