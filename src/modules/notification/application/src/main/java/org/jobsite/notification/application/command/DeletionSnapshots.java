package org.jobsite.notification.application.command;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.ContactSource;
import org.jobsite.notification.domain.model.DeletionConfirmation;
import org.jobsite.notification.domain.model.Delivery;
import org.jobsite.notification.domain.model.DeliveryStatus;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.RecipientContact;
import org.jobsite.notification.domain.policy.NotificationCatalog;

/**
 * The account deletion saga of BC-15 (G-EV-06, XR-36): contact snapshot on #8, purge of the
 * seeker's rows, final confirmation on #53 and erasure of the snapshot.
 */
public final class DeletionSnapshots {

  private static final System.Logger LOG = System.getLogger(DeletionSnapshots.class.getName());

  private final CommandDependencies d;

  public DeletionSnapshots(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  /** #8: snapshot once, send "request received" once, purge the user's rows. */
  public Result<Void> onRequested(JobSeekerId seeker, Instant requestedAt, UUID sourceEventId) {
    UserAccountId user = new UserAccountId(seeker.value());
    d.lock().lock(user);
    if (d.deletions().findById(seeker).isPresent()) {
      purge(user, null);
      return Result.success();
    }
    Result<Optional<RecipientContact>> found = d.contacts().find(user);
    if (found.isFailure()) {
      return Result.failure(NotificationErrors.lookupUnavailable());
    }
    RecipientContact contact = found.value().orElse(null);
    boolean usable =
        contact != null
            && contact.emailVerified()
            && contact.email() != null
            && !contact.email().isBlank();
    Instant now = d.clock().instant();
    DeletionConfirmation snapshot =
        DeletionConfirmation.capture(
            seeker,
            usable ? contact.email() : null,
            usable ? contact.preferredLanguage() : null,
            requestedAt,
            now);
    if (!d.deletions().insertIfAbsent(snapshot)) {
      purge(user, null);
      return Result.success();
    }
    NotificationCatalog.Entry entry =
        NotificationCatalog.of(NotificationType.ACCOUNT_DELETION_CONFIRMATION);
    purge(user, null);
    Delivery request = newDeletionDelivery(entry, user, sourceEventId, now);
    if (d.deliveries().insertIfAbsent(request)) {
      snapshot.attachRequestDelivery(request.id());
      d.deletions().save(snapshot);
    }
    LOG.log(
        System.Logger.Level.INFO,
        "deletion contact snapshot captured, request mail queued: seekerId=" + seeker.value());
    return Result.success();
  }

  /** #53: the final confirmation goes to the snapshot; no snapshot means nothing to send. */
  public Result<Void> onCompleted(JobSeekerId seeker, UUID sourceEventId) {
    UserAccountId user = new UserAccountId(seeker.value());
    d.lock().lock(user);
    Optional<DeletionConfirmation> found = d.deletions().findById(seeker);
    if (found.isEmpty()) {
      LOG.log(
          System.Logger.Level.INFO,
          "account deletion completed without a contact snapshot, nothing to send: seekerId="
              + seeker.value());
      return Result.success();
    }
    DeletionConfirmation snapshot = found.get();
    if (snapshot.isCompleted()) {
      return Result.success();
    }
    Instant now = d.clock().instant();
    NotificationCatalog.Entry entry =
        NotificationCatalog.of(NotificationType.ACCOUNT_DELETION_COMPLETED);
    Delivery last = newDeletionDelivery(entry, user, sourceEventId, now);
    if (d.deliveries().insertIfAbsent(last)) {
      snapshot.complete(last.id(), now);
      d.deletions().save(snapshot);
    }
    LOG.log(
        System.Logger.Level.INFO,
        "account deletion completed, final mail queued: seekerId=" + seeker.value());
    return Result.success();
  }

  /**
   * Erases the snapshot once the final mail exists and no mail that reads the snapshot (request or
   * final) is still PENDING. A pending mail would otherwise be skipped with NO_CONTACT and a
   * mandatory mail would be lost. The caller holds the per-seeker lock.
   */
  public void eraseWhenNoMailNeedsIt(JobSeekerId seeker) {
    UserAccountId user = new UserAccountId(seeker.value());
    d.lock().lock(user);
    Optional<DeletionConfirmation> found = d.deletions().findById(seeker);
    if (found.isEmpty() || !found.get().isCompleted()) {
      return;
    }
    boolean needed =
        d.deliveries().findByRecipient(user).stream()
            .anyMatch(x ->
                x.contactSource() == ContactSource.DELETION_SNAPSHOT
                    && x.status() == DeliveryStatus.PENDING);
    if (!needed) {
      erase(seeker);
    }
  }

  /** Erases the snapshot (idempotent) and anonymises the seeker's delivery log. */
  public void erase(JobSeekerId seeker) {
    UserAccountId user = new UserAccountId(seeker.value());
    d.lock().lock(user);
    Optional<DeletionConfirmation> found = d.deletions().findById(seeker);
    if (found.isEmpty()) {
      return;
    }
    DeletionConfirmation snapshot = found.get();
    if (snapshot.erasedAt() == null) {
      snapshot.erase(d.clock().instant());
      d.deletions().save(snapshot);
    }
    d.deliveries().anonymiseForRecipient(user);
  }

  /**
   * Purge of the user's preferences, in-app items and digest items; PENDING deliveries other than
   * {@code keep} are skipped. Deliveries that read the deletion snapshot (the mandatory "request
   * received" and final mails) are never skipped: a re-published #8 must not drop them.
   */
  void purge(UserAccountId user, Delivery keep) {
    d.preferences().delete(user);
    d.inApp().deleteByRecipient(user);
    d.digestItems().deleteByRecipient(user);
    Instant now = d.clock().instant();
    for (Delivery delivery : d.deliveries().findByRecipient(user)) {
      if (delivery.status() == DeliveryStatus.PENDING
          && delivery.contactSource() != ContactSource.DELETION_SNAPSHOT
          && (keep == null || !delivery.id().equals(keep.id()))) {
        delivery.markSkipped(NotificationErrors.RECIPIENT_PURGED, now);
        d.deliveries().save(delivery);
      }
    }
  }

  private Delivery newDeletionDelivery(
      NotificationCatalog.Entry entry, UserAccountId user, UUID sourceEventId, Instant now) {
    return Delivery.pending(
        new org.jobsite.notification.domain.model.DeliveryId(d.ids().newUuid()),
        user,
        entry.type(),
        Channel.EMAIL,
        entry.templateKey(),
        java.util.Map.of(),
        sourceEventId,
        org.jobsite.notification.domain.policy.ContactSourceRule.source(entry.type()),
        now);
  }
}
