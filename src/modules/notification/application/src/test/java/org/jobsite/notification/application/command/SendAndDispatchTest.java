package org.jobsite.notification.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.ChannelMode;
import org.jobsite.notification.domain.model.ChannelRow;
import org.jobsite.notification.domain.model.ContactSource;
import org.jobsite.notification.domain.model.DeletionConfirmation;
import org.jobsite.notification.domain.model.Delivery;
import org.jobsite.notification.domain.model.DeliveryId;
import org.jobsite.notification.domain.model.DeliveryReceipt;
import org.jobsite.notification.domain.model.DeliveryStatus;
import org.jobsite.notification.domain.model.DispatchSummary;
import org.jobsite.notification.domain.model.EmailFrequency;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.model.NotificationTemplate;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.ReceiptStatus;
import org.jobsite.notification.domain.model.RecipientContact;
import org.jobsite.notification.domain.model.TemplateId;
import org.jobsite.notification.domain.model.TemplateKey;
import org.junit.jupiter.api.Test;

/** SendDelivery outcomes and attempt boundaries, RecordDeliveryFailure, and dispatch rules. */
class SendAndDispatchTest {

  private static final UserAccountId USER = new UserAccountId(UUID.randomUUID());
  private static final TemplateKey KEY = new TemplateKey("new-match");

  private static Delivery delivery(
      int attempts, ContactSource source, NotificationType type, Channel channel) {
    return Delivery.restore(
        new DeliveryId(UUID.randomUUID()),
        USER,
        type,
        channel,
        KEY,
        Map.of("jobTitle", "Dev", "matchScore", "90"),
        UUID.randomUUID(),
        source,
        DeliveryStatus.PENDING,
        attempts,
        TestDeps.NOW,
        null,
        null,
        null,
        TestDeps.NOW,
        null,
        null,
        0);
  }

  private static Delivery email(int attempts) {
    return delivery(attempts, ContactSource.LOOKUP, NotificationType.NEW_MATCH, Channel.EMAIL);
  }

  private static NotificationTemplate template(Channel channel) {
    return NotificationTemplate.create(
            new TemplateId(UUID.randomUUID()),
            KEY,
            channel,
            Language.EN,
            channel == Channel.SMS ? null : "S {{jobTitle}}",
            "B {{jobTitle}} {{matchScore}}",
            Set.of("jobTitle", "matchScore"),
            USER,
            Instant.EPOCH)
        .value();
  }

  private static TestDeps ready(Delivery d, Channel channel) {
    TestDeps t = new TestDeps();
    when(t.deliveries.findById(d.id())).thenReturn(Optional.of(d));
    when(t.contacts.find(USER))
        .thenReturn(
            Result.success(
                Optional.of(
                    new RecipientContact(
                        USER, "a@b.com", true, "+966500000000", true, Language.EN))));
    when(t.templates.find(any(), any(), any())).thenReturn(Optional.of(template(channel)));
    when(t.gateway.send(any()))
        .thenReturn(Result.success(new DeliveryReceipt("p-1", ReceiptStatus.DELIVERED)));
    return t;
  }

  private static Result<DeliveryStatus> send(TestDeps t, Delivery d) {
    return new SendDeliveryHandler(t.deps, new DeletionSnapshots(t.deps))
        .handle(new SendDelivery(d.id()));
  }

  @Test
  void deliveredAndSentReceipts() {
    Delivery d = email(0);
    TestDeps t = ready(d, Channel.EMAIL);
    assertThat(send(t, d).value()).isEqualTo(DeliveryStatus.DELIVERED);
    assertThat(d.maskedAddress()).isEqualTo("a***@b***.com");
    assertThat(d.providerMessageId()).isEqualTo("p-1");
    verify(t.deliveries).save(d);
    verify(t.gateway)
        .send(argThat(m -> m.body().equals("B Dev 90") && m.subject().equals("S Dev")));

    Delivery d2 = email(0);
    TestDeps t2 = ready(d2, Channel.EMAIL);
    when(t2.gateway.send(any()))
        .thenReturn(Result.success(new DeliveryReceipt("p", ReceiptStatus.SENT)));
    assertThat(send(t2, d2).value()).isEqualTo(DeliveryStatus.SENT);
  }

  @Test
  void smsGetsSenderIdAndOptOutLine() {
    Delivery d = delivery(0, ContactSource.LOOKUP, NotificationType.NEW_MATCH, Channel.SMS);
    TestDeps t = ready(d, Channel.SMS);
    send(t, d);
    verify(t.gateway)
        .send(
            argThat(m ->
                m.senderId().equals("JobSite")
                    && m.subject() == null
                    && m.body().contains("STOP")
                    && m.address().equals("+966500000000")));
  }

  @Test
  void unknownAndFinalDeliveries() {
    TestDeps t = new TestDeps();
    DeliveryId id = new DeliveryId(UUID.randomUUID());
    when(t.deliveries.findById(id)).thenReturn(Optional.empty());
    assertThat(
            new SendDeliveryHandler(t.deps, new DeletionSnapshots(t.deps))
                .handle(new SendDelivery(id))
                .isFailure())
        .isTrue();
    Delivery done = email(0);
    done.markSkipped("X", TestDeps.NOW);
    when(t.deliveries.findById(done.id())).thenReturn(Optional.of(done));
    assertThat(send(t, done).value()).isEqualTo(DeliveryStatus.SKIPPED);
    verify(t.gateway, never()).send(any());
    verify(t.deliveries, never()).save(any());
  }

  @Test
  void missingOrUnverifiedContactsAreSkipped() {
    Delivery d = email(0);
    TestDeps t = ready(d, Channel.EMAIL);
    when(t.contacts.find(USER)).thenReturn(Result.success(Optional.empty()));
    assertThat(send(t, d).value()).isEqualTo(DeliveryStatus.SKIPPED);
    assertThat(d.lastErrorCode()).isEqualTo(NotificationErrors.NO_CONTACT);

    Delivery d2 = email(0);
    TestDeps t2 = ready(d2, Channel.EMAIL);
    when(t2.contacts.find(USER))
        .thenReturn(
            Result.success(
                Optional.of(
                    new RecipientContact(USER, "a@b.com", false, null, false, Language.EN))));
    send(t2, d2);
    assertThat(d2.lastErrorCode()).isEqualTo(NotificationErrors.EMAIL_NOT_VERIFIED);

    Delivery d3 = email(0);
    TestDeps t3 = ready(d3, Channel.EMAIL);
    when(t3.contacts.find(USER))
        .thenReturn(
            Result.success(
                Optional.of(new RecipientContact(USER, " ", true, null, false, Language.EN))));
    send(t3, d3);
    assertThat(d3.lastErrorCode()).isEqualTo(NotificationErrors.NO_CONTACT);

    Delivery sms = delivery(0, ContactSource.LOOKUP, NotificationType.NEW_MATCH, Channel.SMS);
    TestDeps t4 = ready(sms, Channel.SMS);
    when(t4.contacts.find(USER))
        .thenReturn(
            Result.success(
                Optional.of(
                    new RecipientContact(USER, "a@b.com", true, "+9665", false, Language.EN))));
    send(t4, sms);
    assertThat(sms.lastErrorCode()).isEqualTo(NotificationErrors.MOBILE_NOT_VERIFIED);

    Delivery sms2 = delivery(0, ContactSource.LOOKUP, NotificationType.NEW_MATCH, Channel.SMS);
    TestDeps t5 = ready(sms2, Channel.SMS);
    when(t5.contacts.find(USER))
        .thenReturn(
            Result.success(
                Optional.of(
                    new RecipientContact(USER, "a@b.com", true, null, false, Language.EN))));
    send(t5, sms2);
    assertThat(sms2.lastErrorCode()).isEqualTo(NotificationErrors.NO_CONTACT);
  }

  @Test
  void attemptsAreBoundedAtFive() {
    for (int attempts = 0; attempts < 5; attempts++) {
      Delivery d = email(attempts);
      TestDeps t = ready(d, Channel.EMAIL);
      when(t.gateway.send(any())).thenReturn(Result.failure(Error.unavailable("UP_DOWN", "down")));
      send(t, d);
      if (attempts < 4) {
        assertThat(d.status()).as("attempt %d", attempts + 1).isEqualTo(DeliveryStatus.PENDING);
        assertThat(d.attempts()).isEqualTo(attempts + 1);
        assertThat(d.lastErrorCode()).isEqualTo(NotificationErrors.GATEWAY_UNAVAILABLE);
        assertThat(d.nextAttemptAt()).isAfter(TestDeps.NOW);
        verify(t.events, never()).publish(any());
      } else {
        assertThat(d.status()).isEqualTo(DeliveryStatus.FAILED);
        verify(t.events).publish(any());
      }
    }
  }

  @Test
  void lookupOutageAndGatewayExceptionsAreRetried() {
    Delivery d = email(0);
    TestDeps t = ready(d, Channel.EMAIL);
    when(t.contacts.find(USER)).thenReturn(Result.failure(NotificationErrors.lookupUnavailable()));
    send(t, d);
    assertThat(d.status()).isEqualTo(DeliveryStatus.PENDING);
    assertThat(d.lastErrorCode()).isEqualTo(NotificationErrors.RECIPIENT_LOOKUP_UNAVAILABLE);
    verify(t.gateway, never()).send(any());

    Delivery d2 = email(0);
    TestDeps t2 = ready(d2, Channel.EMAIL);
    when(t2.gateway.send(any())).thenThrow(new IllegalStateException("boom"));
    send(t2, d2);
    assertThat(d2.status()).isEqualTo(DeliveryStatus.PENDING);
    assertThat(d2.lastErrorCode()).isEqualTo(NotificationErrors.GATEWAY_UNAVAILABLE);
  }

  @Test
  void rejectedAddressAndBrokenTemplatesFailAtOnce() {
    Delivery d = email(0);
    TestDeps t = ready(d, Channel.EMAIL);
    when(t.gateway.send(any())).thenReturn(Result.failure(Error.validation("ADDR_BAD", "bad")));
    send(t, d);
    assertThat(d.status()).isEqualTo(DeliveryStatus.FAILED);
    assertThat(d.lastErrorCode()).isEqualTo(NotificationErrors.ADDRESS_REJECTED);
    verify(t.events).publish(any());

    Delivery d2 = email(0);
    TestDeps t2 = ready(d2, Channel.EMAIL);
    when(t2.templates.find(any(), any(), any())).thenReturn(Optional.empty());
    send(t2, d2);
    assertThat(d2.status()).isEqualTo(DeliveryStatus.FAILED);
    assertThat(d2.lastErrorCode()).isEqualTo(NotificationErrors.TEMPLATE_NOT_FOUND);
    verify(t2.gateway, never()).send(any());

    Delivery d3 =
        Delivery.restore(
            d.id(),
            USER,
            NotificationType.NEW_MATCH,
            Channel.EMAIL,
            KEY,
            Map.of(),
            UUID.randomUUID(),
            ContactSource.LOOKUP,
            DeliveryStatus.PENDING,
            0,
            TestDeps.NOW,
            null,
            null,
            null,
            TestDeps.NOW,
            null,
            null,
            0);
    TestDeps t3 = ready(d3, Channel.EMAIL);
    send(t3, d3);
    assertThat(d3.status()).isEqualTo(DeliveryStatus.FAILED);
    assertThat(d3.lastErrorCode()).isEqualTo(NotificationErrors.TEMPLATE_PARAM_MISSING);
  }

  @Test
  void templateFallsBackToTheOtherLanguage() {
    Delivery d = email(0);
    TestDeps t = ready(d, Channel.EMAIL);
    when(t.templates.find(any(), any(), org.mockito.ArgumentMatchers.eq(Language.EN)))
        .thenReturn(Optional.empty());
    when(t.templates.find(any(), any(), org.mockito.ArgumentMatchers.eq(Language.AR)))
        .thenReturn(Optional.of(template(Channel.EMAIL)));
    assertThat(send(t, d).value()).isEqualTo(DeliveryStatus.DELIVERED);
  }

  @Test
  void deletionSnapshotMailsReadTheSnapshotAndTheFinalOneErasesIt() {
    Delivery d =
        delivery(
            0,
            ContactSource.DELETION_SNAPSHOT,
            NotificationType.ACCOUNT_DELETION_COMPLETED,
            Channel.EMAIL);
    TestDeps t = ready(d, Channel.EMAIL);
    JobSeekerId seeker = new JobSeekerId(USER.value());
    DeletionConfirmation snap = completedSnapshot(seeker);
    when(t.deletions.findById(seeker)).thenReturn(Optional.of(snap));
    assertThat(send(t, d).value()).isEqualTo(DeliveryStatus.DELIVERED);
    verify(t.gateway).send(argThat(m -> m.address().equals("gone@b.com")));
    verify(t.contacts, never()).find(any());
    assertThat(snap.erasedAt()).isNotNull();
    verify(t.deliveries).anonymiseForRecipient(USER);

    Delivery request =
        delivery(
            0,
            ContactSource.DELETION_SNAPSHOT,
            NotificationType.ACCOUNT_DELETION_CONFIRMATION,
            Channel.EMAIL);
    TestDeps t2 = ready(request, Channel.EMAIL);
    when(t2.deletions.findById(seeker))
        .thenReturn(
            Optional.of(
                DeletionConfirmation.capture(
                    seeker, "gone@b.com", Language.EN, TestDeps.NOW, TestDeps.NOW)));
    send(t2, request);
    verify(t2.deliveries, never()).anonymiseForRecipient(any());

    Delivery noSnap =
        delivery(
            0,
            ContactSource.DELETION_SNAPSHOT,
            NotificationType.ACCOUNT_DELETION_CONFIRMATION,
            Channel.EMAIL);
    TestDeps t3 = ready(noSnap, Channel.EMAIL);
    send(t3, noSnap);
    assertThat(noSnap.lastErrorCode()).isEqualTo(NotificationErrors.NO_CONTACT);
  }

  private static DeletionConfirmation completedSnapshot(JobSeekerId seeker) {
    DeletionConfirmation snap =
        DeletionConfirmation.capture(seeker, "gone@b.com", Language.EN, TestDeps.NOW, TestDeps.NOW);
    snap.complete(new DeliveryId(UUID.randomUUID()), TestDeps.NOW);
    return snap;
  }

  @Test
  void finalMailDeliveredWhileTheRequestMailIsPendingDoesNotEraseTheSnapshot() {
    JobSeekerId seeker = new JobSeekerId(USER.value());
    Delivery last =
        delivery(
            0,
            ContactSource.DELETION_SNAPSHOT,
            NotificationType.ACCOUNT_DELETION_COMPLETED,
            Channel.EMAIL);
    Delivery request =
        delivery(
            0,
            ContactSource.DELETION_SNAPSHOT,
            NotificationType.ACCOUNT_DELETION_CONFIRMATION,
            Channel.EMAIL);
    TestDeps t = ready(last, Channel.EMAIL);
    DeletionConfirmation snap = completedSnapshot(seeker);
    when(t.deletions.findById(seeker)).thenReturn(Optional.of(snap));
    when(t.deliveries.findByRecipient(USER)).thenReturn(List.of(last, request));

    assertThat(send(t, last).value()).isEqualTo(DeliveryStatus.DELIVERED);

    assertThat(snap.erasedAt()).isNull();
    verify(t.deliveries, never()).anonymiseForRecipient(any());
    assertThat(request.status()).isEqualTo(DeliveryStatus.PENDING);
  }

  @Test
  void requestMailDeliveredAfterTheFinalMailErasesTheSnapshot() {
    JobSeekerId seeker = new JobSeekerId(USER.value());
    Delivery last =
        delivery(
            0,
            ContactSource.DELETION_SNAPSHOT,
            NotificationType.ACCOUNT_DELETION_COMPLETED,
            Channel.EMAIL);
    last.markDelivered(TestDeps.NOW, "m", "p");
    Delivery request =
        delivery(
            0,
            ContactSource.DELETION_SNAPSHOT,
            NotificationType.ACCOUNT_DELETION_CONFIRMATION,
            Channel.EMAIL);
    TestDeps t = ready(request, Channel.EMAIL);
    DeletionConfirmation snap = completedSnapshot(seeker);
    when(t.deletions.findById(seeker)).thenReturn(Optional.of(snap));
    when(t.deliveries.findByRecipient(USER)).thenReturn(List.of(last, request));

    assertThat(send(t, request).value()).isEqualTo(DeliveryStatus.DELIVERED);

    assertThat(snap.erasedAt()).isNotNull();
    verify(t.deliveries).anonymiseForRecipient(USER);
    verify(t.lock, org.mockito.Mockito.atLeastOnce()).lock(USER);
  }

  @Test
  void requestMailFinishingBeforeTheFinalMailExistsKeepsTheSnapshot() {
    JobSeekerId seeker = new JobSeekerId(USER.value());
    Delivery request =
        delivery(
            0,
            ContactSource.DELETION_SNAPSHOT,
            NotificationType.ACCOUNT_DELETION_CONFIRMATION,
            Channel.EMAIL);
    TestDeps t = ready(request, Channel.EMAIL);
    DeletionConfirmation snap =
        DeletionConfirmation.capture(seeker, "gone@b.com", Language.EN, TestDeps.NOW, TestDeps.NOW);
    when(t.deletions.findById(seeker)).thenReturn(Optional.of(snap));
    when(t.deliveries.findByRecipient(USER)).thenReturn(List.of(request));
    send(t, request);
    assertThat(snap.erasedAt()).isNull();
    verify(t.deliveries, never()).anonymiseForRecipient(any());
  }

  @Test
  void aRetriedFinalMailKeepsTheSnapshot() {
    JobSeekerId seeker = new JobSeekerId(USER.value());
    Delivery last =
        delivery(
            0,
            ContactSource.DELETION_SNAPSHOT,
            NotificationType.ACCOUNT_DELETION_COMPLETED,
            Channel.EMAIL);
    TestDeps t = ready(last, Channel.EMAIL);
    DeletionConfirmation snap = completedSnapshot(seeker);
    when(t.deletions.findById(seeker)).thenReturn(Optional.of(snap));
    when(t.deliveries.findByRecipient(USER)).thenReturn(List.of(last));
    when(t.gateway.send(any())).thenReturn(Result.failure(Error.unavailable("UP_DOWN", "down")));
    send(t, last);
    assertThat(last.status()).isEqualTo(DeliveryStatus.PENDING);
    assertThat(snap.erasedAt()).isNull();
  }

  @Test
  void recordedFailureCountsAnAttemptAndFailsTheLastOne() {
    Delivery d = email(0);
    TestDeps t = ready(d, Channel.EMAIL);
    var handler = new RecordDeliveryFailureHandler(t.deps);
    assertThat(handler.handle(new RecordDeliveryFailure(d.id())).value())
        .isEqualTo(DeliveryStatus.PENDING);
    assertThat(d.attempts()).isEqualTo(1);
    assertThat(d.lastErrorCode()).isEqualTo(NotificationErrors.PROCESSING_ERROR);
    verify(t.deliveries).save(d);

    Delivery last = email(4);
    TestDeps t2 = ready(last, Channel.EMAIL);
    assertThat(
            new RecordDeliveryFailureHandler(t2.deps)
                .handle(new RecordDeliveryFailure(last.id()))
                .value())
        .isEqualTo(DeliveryStatus.FAILED);
    verify(t2.events).publish(any());

    Delivery done = email(0);
    done.markSkipped("X", TestDeps.NOW);
    TestDeps t3 = ready(done, Channel.EMAIL);
    assertThat(
            new RecordDeliveryFailureHandler(t3.deps)
                .handle(new RecordDeliveryFailure(done.id()))
                .value())
        .isEqualTo(DeliveryStatus.SKIPPED);
    verify(t3.deliveries, never()).save(any());

    TestDeps t4 = new TestDeps();
    when(t4.deliveries.findById(any())).thenReturn(Optional.empty());
    assertThat(
            new RecordDeliveryFailureHandler(t4.deps)
                .handle(new RecordDeliveryFailure(done.id()))
                .isFailure())
        .isTrue();
  }

  // ------------------------------------------------------------------ dispatcher

  private static EventFacts seekerFacts() {
    return EventFacts.forSeeker(
        new JobSeekerId(USER.value()), Map.of("jobTitle", "Dev", "matchScore", "90"));
  }

  @Test
  void dispatchCreatesInAppAndEmailDelivery() {
    TestDeps t = new TestDeps();
    var r =
        new NotificationDispatcher(t.deps)
            .dispatch(NotificationType.NEW_MATCH, seekerFacts(), UUID.randomUUID());
    assertThat(r.value()).isEqualTo(new DispatchSummary(1, 1, 0, 0));
    verify(t.lock).lock(USER);
  }

  @Test
  void dailyLimitDivertsToTheDigestAtTwenty() {
    for (int sent : new int[] {19, 20}) {
      TestDeps t = new TestDeps();
      List<Delivery> today = new java.util.ArrayList<>();
      for (int i = 0; i < sent; i++) {
        today.add(email(0));
      }
      when(t.deliveries.findByRecipientSince(any(), any())).thenReturn(today);
      var r =
          new NotificationDispatcher(t.deps)
              .dispatch(NotificationType.NEW_MATCH, seekerFacts(), UUID.randomUUID());
      assertThat(r.value().deliveries()).as("sent=%d", sent).isEqualTo(sent == 19 ? 1 : 0);
      assertThat(r.value().digestItems()).isEqualTo(sent == 19 ? 0 : 1);
    }
  }

  @Test
  void onlyEventDrivenEmailAndSmsOfNonMandatoryTypesCountForTheLimit() {
    TestDeps t =
        new TestDeps(
            NotificationSettings.DEFAULT,
            TestDeps.policy(
                Map.of(
                    NotificationType.ACCOUNT_LOCKED_ALERT,
                    new ChannelRow(
                        NotificationType.ACCOUNT_LOCKED_ALERT,
                        ChannelMode.ALLOWED_ON,
                        ChannelMode.NOT_ALLOWED,
                        ChannelMode.ALLOWED_ON,
                        EmailFrequency.IMMEDIATE,
                        false,
                        true))));
    List<Delivery> today = new java.util.ArrayList<>();
    for (int i = 0; i < 25; i++) {
      today.add(
          delivery(0, ContactSource.LOOKUP, NotificationType.ACCOUNT_LOCKED_ALERT, Channel.EMAIL));
    }
    when(t.deliveries.findByRecipientSince(any(), any())).thenReturn(today);
    var r =
        new NotificationDispatcher(t.deps)
            .dispatch(NotificationType.NEW_MATCH, seekerFacts(), UUID.randomUUID());
    assertThat(r.value().deliveries()).isEqualTo(1);
    verify(t.deliveries)
        .findByRecipientSince(
            any(), argThat(since -> since.equals(Instant.parse("2026-12-10T00:00:00Z"))));
  }

  @Test
  void tombstonedSeekersAndDuplicatesAreCountedAsSkippedOrNothing() {
    TestDeps t = new TestDeps();
    when(t.deletions.findById(new JobSeekerId(USER.value())))
        .thenReturn(
            Optional.of(
                DeletionConfirmation.capture(
                    new JobSeekerId(USER.value()), null, null, TestDeps.NOW, TestDeps.NOW)));
    var r =
        new NotificationDispatcher(t.deps)
            .dispatch(NotificationType.NEW_MATCH, seekerFacts(), UUID.randomUUID());
    assertThat(r.value()).isEqualTo(new DispatchSummary(0, 0, 0, 1));
    verify(t.inApp, never()).insertIfAbsent(any());

    TestDeps t2 = new TestDeps();
    when(t2.inApp.insertIfAbsent(any())).thenReturn(false);
    when(t2.deliveries.insertIfAbsent(any())).thenReturn(false);
    var r2 =
        new NotificationDispatcher(t2.deps)
            .dispatch(NotificationType.NEW_MATCH, seekerFacts(), UUID.randomUUID());
    assertThat(r2.value()).isEqualTo(DispatchSummary.NONE);
  }

  @Test
  void employerAudienceIsResolvedAndDeduplicatedWithoutLock() {
    TestDeps t = new TestDeps();
    EmployerId employer = new EmployerId(UUID.randomUUID());
    UserAccountId other = new UserAccountId(UUID.randomUUID());
    when(t.employers.memberAccounts(employer))
        .thenReturn(Result.success(List.of(USER, other, USER)));
    NotificationType type = NotificationType.EMPLOYER_VERIFICATION_REJECTED;
    var r =
        new NotificationDispatcher(t.deps)
            .dispatch(type, EventFacts.forEmployer(employer, Map.of()), UUID.randomUUID());
    assertThat(r.value().inApp()).isEqualTo(2);
    verify(t.lock, never()).lock(any());

    TestDeps t2 = new TestDeps();
    when(t2.employers.memberAccounts(employer))
        .thenReturn(Result.failure(Error.unavailable("UP_DOWN", "down")));
    var failed =
        new NotificationDispatcher(t2.deps)
            .dispatch(type, EventFacts.forEmployer(employer, Map.of()), UUID.randomUUID());
    assertThat(failed.error().code()).isEqualTo(NotificationErrors.lookupUnavailable().code());

    TestDeps t3 = new TestDeps();
    when(t3.employers.memberAccounts(employer))
        .thenReturn(Result.failure(Error.validation("V_X", "v")));
    assertThat(
            new NotificationDispatcher(t3.deps)
                .dispatch(type, EventFacts.forEmployer(employer, Map.of()), UUID.randomUUID())
                .error()
                .code())
        .isEqualTo("V_X");
  }
}
