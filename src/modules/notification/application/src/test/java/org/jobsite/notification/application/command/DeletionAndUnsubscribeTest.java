package org.jobsite.notification.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.ContactSource;
import org.jobsite.notification.domain.model.DeletionConfirmation;
import org.jobsite.notification.domain.model.Delivery;
import org.jobsite.notification.domain.model.DeliveryId;
import org.jobsite.notification.domain.model.DeliveryStatus;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.RecipientContact;
import org.jobsite.notification.domain.model.TemplateKey;
import org.jobsite.notification.domain.model.UnsubscribeClaim;
import org.junit.jupiter.api.Test;

/** B2 (a re-published #8 must keep the snapshot mails) and S2 (tombstone on the guest link). */
class DeletionAndUnsubscribeTest {

  private static final UUID SEEKER_ID = UUID.randomUUID();
  private static final JobSeekerId SEEKER = new JobSeekerId(SEEKER_ID);
  private static final UserAccountId USER = new UserAccountId(SEEKER_ID);

  private static Delivery pending(ContactSource source, NotificationType type) {
    return Delivery.pending(
        new DeliveryId(UUID.randomUUID()),
        USER,
        type,
        Channel.EMAIL,
        new TemplateKey("x"),
        Map.of(),
        UUID.randomUUID(),
        source,
        TestDeps.NOW);
  }

  private static DeletionConfirmation snapshot() {
    return DeletionConfirmation.capture(SEEKER, "a@b.com", Language.EN, TestDeps.NOW, TestDeps.NOW);
  }

  @Test
  void republishedRequestKeepsSnapshotDeliveriesButSkipsTheOthers() {
    TestDeps t = new TestDeps();
    Delivery request =
        pending(ContactSource.DELETION_SNAPSHOT, NotificationType.ACCOUNT_DELETION_CONFIRMATION);
    Delivery other = pending(ContactSource.LOOKUP, NotificationType.NEW_MATCH);
    when(t.deletions.findById(SEEKER)).thenReturn(Optional.of(snapshot()));
    when(t.deliveries.findByRecipient(USER)).thenReturn(List.of(request, other));

    Result<Void> result =
        new DeletionSnapshots(t.deps).onRequested(SEEKER, TestDeps.NOW, UUID.randomUUID());

    assertThat(result.isSuccess()).isTrue();
    assertThat(request.status()).isEqualTo(DeliveryStatus.PENDING);
    assertThat(other.status()).isEqualTo(DeliveryStatus.SKIPPED);
    assertThat(other.lastErrorCode()).isEqualTo(NotificationErrors.RECIPIENT_PURGED);
    verify(t.deliveries, never()).save(request);
    verify(t.deliveries).save(other);
    verify(t.preferences).delete(USER);
    verify(t.inApp).deleteByRecipient(USER);
    verify(t.digestItems).deleteByRecipient(USER);
  }

  @Test
  void lostRaceOnTheSnapshotAlsoKeepsTheRequestMail() {
    TestDeps t = new TestDeps();
    Delivery request =
        pending(ContactSource.DELETION_SNAPSHOT, NotificationType.ACCOUNT_DELETION_CONFIRMATION);
    when(t.contacts.find(USER))
        .thenReturn(
            Result.success(
                Optional.of(
                    new RecipientContact(USER, "a@b.com", true, null, false, Language.EN))));
    when(t.deletions.insertIfAbsent(any())).thenReturn(false);
    when(t.deliveries.findByRecipient(USER)).thenReturn(List.of(request));

    assertThat(
            new DeletionSnapshots(t.deps)
                .onRequested(SEEKER, TestDeps.NOW, UUID.randomUUID())
                .isSuccess())
        .isTrue();

    assertThat(request.status()).isEqualTo(DeliveryStatus.PENDING);
    verify(t.deliveries, never()).insertIfAbsent(any());
  }

  @Test
  void firstRequestSnapshotsAndQueuesTheRequestMail() {
    TestDeps t = new TestDeps();
    when(t.contacts.find(USER))
        .thenReturn(
            Result.success(
                Optional.of(
                    new RecipientContact(USER, "a@b.com", true, null, false, Language.EN))));
    when(t.deliveries.findByRecipient(USER)).thenReturn(List.of());

    new DeletionSnapshots(t.deps).onRequested(SEEKER, TestDeps.NOW, UUID.randomUUID());

    verify(t.deletions).insertIfAbsent(any());
    verify(t.deliveries).insertIfAbsent(any());
    verify(t.deletions).save(any());
  }

  @Test
  void lookupOutageOnFirstRequestIsRetriable() {
    TestDeps t = new TestDeps();
    when(t.contacts.find(USER)).thenReturn(Result.failure(NotificationErrors.lookupUnavailable()));
    Result<Void> r =
        new DeletionSnapshots(t.deps).onRequested(SEEKER, TestDeps.NOW, UUID.randomUUID());
    assertThat(r.isFailure()).isTrue();
    verify(t.deletions, never()).insertIfAbsent(any());
  }

  @Test
  void unsubscribeOfADeletedSeekerWritesNothing() {
    TestDeps t = new TestDeps();
    when(t.tokens.verify("tok"))
        .thenReturn(Optional.of(new UnsubscribeClaim(USER, NotificationType.NEW_MATCH)));
    when(t.deletions.findById(SEEKER)).thenReturn(Optional.of(snapshot()));

    Result<Void> r = new UnsubscribeHandler(t.deps).handle(new Unsubscribe("tok"));

    assertThat(r.isSuccess()).isTrue();
    verify(t.preferences, never()).save(any());
  }

  @Test
  void unsubscribeOfALiveSeekerStoresThePreference() {
    TestDeps t = new TestDeps();
    when(t.tokens.verify("tok"))
        .thenReturn(Optional.of(new UnsubscribeClaim(USER, NotificationType.NEW_MATCH)));
    assertThat(new UnsubscribeHandler(t.deps).handle(new Unsubscribe("tok")).isSuccess()).isTrue();
    verify(t.preferences).save(any());
    when(t.tokens.verify("bad")).thenReturn(Optional.empty());
    assertThat(new UnsubscribeHandler(t.deps).handle(new Unsubscribe("bad")).isFailure()).isTrue();
  }

  @SuppressWarnings("unused")
  private static final Instant UNUSED = TestDeps.NOW;
}
