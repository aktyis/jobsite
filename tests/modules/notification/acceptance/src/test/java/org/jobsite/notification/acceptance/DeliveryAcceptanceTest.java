package org.jobsite.notification.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.notification.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jobsite.applicationtracking.contracts.events.JobApplied;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.contracts.events.AccountLocked;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerRegistered;
import org.jobsite.notification.acceptance.support.Codes;
import org.jobsite.notification.acceptance.support.LogCapture;
import org.jobsite.notification.acceptance.support.NotificationHarness;
import org.jobsite.notification.application.command.SendDelivery;
import org.jobsite.notification.contracts.events.NotificationDeliveryFailed;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.Delivery;
import org.jobsite.notification.domain.model.DeliveryStatus;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.OutboundMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S4: the delivery worker and {@code SendDelivery}: rendering in the recipient's language,
 * the verification checks, the retry schedule (1m, 5m, 15m, 1h, then FAILED with five attempts) and
 * the final failure with {@code NotificationDeliveryFailed} #44.
 */
class DeliveryAcceptanceTest {

  private NotificationHarness h;

  @BeforeEach
  void setUp() {
    h = new NotificationHarness();
  }

  /** A seeker with a PENDING welcome EMAIL delivery; the contact is registered by the harness. */
  private Delivery pendingWelcome(JobSeekerId s) {
    h.receiveOk(new JobSeekerRegistered(s, Language.AR, h.clock.instant()));
    return h.onlyDelivery(h.account(s), NotificationType.SEEKER_WELCOME, Channel.EMAIL);
  }

  private List<NotificationDeliveryFailed> failures() {
    return h.events.eventsOfType(NotificationDeliveryFailed.class);
  }

  // ------------------------------------------------------------------ A09

  @Test
  @DisplayName(
      "T-BC15-A09 AC-BC15-17 AC-BC15-20 a PENDING EMAIL delivery of a seeker with a verified email: the gateway gets the AR text rendered with the job title, the status becomes DELIVERED with the masked address, and no log line contains the address")
  void sendsRenderedMessageInRecipientLanguage() {
    JobSeekerId s = h.seeker();
    NotificationHarness.Employer employer = h.employer(0);
    JobPostingId job = h.employerJob(employer, "Electrician");
    UserAccountId user = h.account(s);
    String email = h.emailOf(user);

    try (LogCapture logs = new LogCapture()) {
      h.receiveOk(new JobApplied(UUID.randomUUID(), s, job, employer.id()));
      h.runWorker();

      assertThat(logs.texts()).noneMatch(t -> t.contains(email));
      assertThat(logs.texts()).noneMatch(t -> t.contains(NotificationHarness.MOBILE));
    }

    assertThat(h.gateway.calls()).isEqualTo(1);
    OutboundMessage message = h.gateway.last();
    assertThat(message.address()).isEqualTo(email);
    assertThat(message.language()).isEqualTo(Language.AR);
    assertThat(message.channelHint()).isEqualTo(Channel.EMAIL);
    assertThat(message.recipientId()).isEqualTo(user);
    assertThat(message.templateKey().value()).isEqualTo("application-confirmation");
    assertThat(message.subject()).isEqualTo("[AR] subject:application-confirmation");
    assertThat(message.body()).isEqualTo("[AR] body application-confirmation Electrician");
    Delivery delivery =
        h.refreshed(h.onlyDelivery(user, NotificationType.APPLICATION_CONFIRMATION, Channel.EMAIL));
    assertThat(message.deliveryId()).isEqualTo(delivery.id());
    assertThat(delivery.status()).isEqualTo(DeliveryStatus.DELIVERED);
    assertThat(delivery.attempts()).isEqualTo(1);
    assertThat(delivery.sentAt()).isEqualTo(h.clock.instant());
    assertThat(delivery.maskedAddress()).isEqualTo(NotificationHarness.MASKED_EMAIL);
    assertThat(delivery.params().values()).noneMatch(v -> v.contains(email));
  }

  @Test
  @DisplayName(
      "T-BC15-A09 Q-BC15-P17 the language comes from the contact: EN contact gets the EN text; a contact without a preferred language gets the default AR")
  void languageSelection() {
    JobSeekerId english = h.seeker();
    JobSeekerId none = h.seeker();
    h.contact(
        h.account(english), "en@example.ps", true, NotificationHarness.MOBILE, true, Language.EN);
    h.contact(h.account(none), "none@example.ps", true, NotificationHarness.MOBILE, true, null);
    pendingWelcome(english);
    pendingWelcome(none);

    h.runWorker();

    List<OutboundMessage> sent = h.gateway.messages();
    assertThat(sent).hasSize(2);
    OutboundMessage toEnglish =
        sent.stream()
            .filter(m -> m.recipientId().equals(h.account(english)))
            .findFirst()
            .orElseThrow();
    OutboundMessage toDefault =
        sent.stream()
            .filter(m -> m.recipientId().equals(h.account(none)))
            .findFirst()
            .orElseThrow();
    assertThat(toEnglish.language()).isEqualTo(Language.EN);
    assertThat(toEnglish.body()).startsWith("[EN]");
    assertThat(toDefault.language()).isEqualTo(Language.AR);
    assertThat(toDefault.body()).startsWith("[AR]");
  }

  @Test
  @DisplayName(
      "T-BC15-A09 PENDING --> SENT a provider receipt SENT leaves the delivery SENT (not DELIVERED)")
  void receiptSent() {
    JobSeekerId s = h.seeker();
    Delivery d = pendingWelcome(s);
    h.gateway.receiptSent();

    h.runWorker();

    assertThat(h.refreshed(d).status()).isEqualTo(DeliveryStatus.SENT);
    assertThat(h.refreshed(d).sentAt()).isEqualTo(h.clock.instant());
  }

  @Test
  @DisplayName(
      "T-BC15-U10 a terminal delivery is never sent again: SendDelivery on a DELIVERED delivery answers its status and the gateway is not called")
  void terminalDeliveryIsNotSentAgain() {
    JobSeekerId s = h.seeker();
    Delivery d = pendingWelcome(s);
    h.runWorker();
    assertThat(h.gateway.calls()).isEqualTo(1);

    var again = h.bus.send(new SendDelivery(d.id()));

    assertThat(assertSuccess(again)).isEqualTo(DeliveryStatus.DELIVERED);
    h.runWorker();
    assertThat(h.gateway.calls()).isEqualTo(1);
  }

  @Test
  @DisplayName(
      "T-BC15-A09 package §7 the worker sends a batch of 50 per run: 51 due deliveries need two runs")
  void batchOfFifty() {
    for (int i = 0; i < 51; i++) {
      pendingWelcome(h.seeker());
    }

    h.runWorker();
    assertThat(h.gateway.calls()).isEqualTo(50);

    h.runWorker();
    assertThat(h.gateway.calls()).isEqualTo(51);
    assertThat(h.deliveries.all()).allMatch(d -> d.status() == DeliveryStatus.DELIVERED);
  }

  // ------------------------------------------------------------------ A10

  @Test
  @DisplayName(
      "T-BC15-A10 AC-BC15-20 INV-BC15-06 a delivery whose recipient has no contact is SKIPPED with NOTIFICATION_NO_CONTACT and the gateway is not called; no #44 and no later attempt")
  void skippedWithoutContact() {
    JobSeekerId s = h.seeker();
    Delivery d = pendingWelcome(s);
    h.contacts.erase(h.account(s));

    h.runWorker();
    h.clock.advance(Duration.ofHours(2));
    h.runWorker();

    Delivery after = h.refreshed(d);
    assertThat(after.status()).isEqualTo(DeliveryStatus.SKIPPED);
    assertThat(after.lastErrorCode()).isEqualTo(Codes.NO_CONTACT);
    assertThat(h.gateway.calls()).isZero();
    assertThat(failures()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC15-A10 AC-BC15-20 an email that is not verified: SKIPPED with NOTIFICATION_EMAIL_NOT_VERIFIED, the gateway is not called")
  void skippedWithUnverifiedEmail() {
    JobSeekerId s = h.seeker();
    Delivery d = pendingWelcome(s);
    h.contact(h.account(s), "new@example.ps", false, NotificationHarness.MOBILE, true, Language.AR);

    h.runWorker();

    Delivery after = h.refreshed(d);
    assertThat(after.status()).isEqualTo(DeliveryStatus.SKIPPED);
    assertThat(after.lastErrorCode()).isEqualTo(Codes.EMAIL_NOT_VERIFIED);
    assertThat(h.gateway.calls()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC15-A10 plan S4 a contact lookup outage is a retryable attempt, not a final failure: the delivery stays PENDING with attempts 1 and the next attempt in one minute, and it is sent once the lookup is back")
  void lookupOutageIsRetried() {
    JobSeekerId s = h.seeker();
    Delivery d = pendingWelcome(s);
    h.contacts.unavailable(true);
    Instant failedAt = h.clock.instant();

    h.runWorker();

    Delivery after = h.refreshed(d);
    assertThat(after.status()).isEqualTo(DeliveryStatus.PENDING);
    assertThat(after.attempts()).isEqualTo(1);
    assertThat(after.nextAttemptAt()).isEqualTo(failedAt.plus(Duration.ofMinutes(1)));
    assertThat(h.gateway.calls()).isZero();
    assertThat(failures()).isEmpty();

    h.contacts.unavailable(false);
    h.clock.set(after.nextAttemptAt().plusSeconds(1));
    h.runWorker();

    assertThat(h.refreshed(d).status()).isEqualTo(DeliveryStatus.DELIVERED);
    assertThat(h.refreshed(d).attempts()).isEqualTo(2);
  }

  // ------------------------------------------------------------------ A11

  @Test
  @DisplayName(
      "T-BC15-A11 AC-BC15-19 INV-BC15-09 gateway UNAVAILABLE for good: five attempts with the backoff 1m, 5m, 15m, 1h, a retry is not made before it is due, then FAILED and exactly one NotificationDeliveryFailed(deliveryId, \"EMAIL\", \"NOTIFICATION_GATEWAY_UNAVAILABLE\")")
  void retriesThenFails() {
    JobSeekerId s = h.seeker();
    Delivery d = pendingWelcome(s);
    h.gateway.unavailableForever();
    List<Duration> backoff =
        List.of(
            Duration.ofMinutes(1),
            Duration.ofMinutes(5),
            Duration.ofMinutes(15),
            Duration.ofHours(1));

    for (int attempt = 1; attempt <= 4; attempt++) {
      Instant failedAt = h.clock.instant();
      h.runWorker();

      Delivery now = h.refreshed(d);
      assertThat(now.status()).as("after attempt %d", attempt).isEqualTo(DeliveryStatus.PENDING);
      assertThat(now.attempts()).isEqualTo(attempt);
      assertThat(h.gateway.calls()).isEqualTo(attempt);
      assertThat(now.nextAttemptAt()).isEqualTo(failedAt.plus(backoff.get(attempt - 1)));
      assertThat(failures()).as("no #44 before the last attempt").isEmpty();

      h.clock.set(now.nextAttemptAt().minusSeconds(1));
      h.runWorker();
      assertThat(h.gateway.calls()).as("not due yet after attempt %d", attempt).isEqualTo(attempt);
      h.clock.set(now.nextAttemptAt().plusSeconds(1));
    }

    h.runWorker();

    Delivery last = h.refreshed(d);
    assertThat(last.status()).isEqualTo(DeliveryStatus.FAILED);
    assertThat(last.attempts()).isEqualTo(5);
    assertThat(last.lastErrorCode()).isEqualTo(Codes.GATEWAY_UNAVAILABLE);
    assertThat(h.gateway.calls()).isEqualTo(5);
    assertThat(failures())
        .containsExactly(
            new NotificationDeliveryFailed(d.id().value(), "EMAIL", Codes.GATEWAY_UNAVAILABLE));

    h.clock.advance(Duration.ofDays(1));
    h.runWorker();
    assertThat(h.gateway.calls()).as("a FAILED delivery is final").isEqualTo(5);
    assertThat(failures()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC15-A11 INV-BC15-09 a gateway that recovers: two UNAVAILABLE answers then success gives DELIVERED with attempts 3 and no #44")
  void recoversAfterOutage() {
    JobSeekerId s = h.seeker();
    Delivery d = pendingWelcome(s);
    h.gateway.unavailableFor(2);

    h.runWorkerRounds(3, Duration.ofHours(2));

    Delivery after = h.refreshed(d);
    assertThat(after.status()).isEqualTo(DeliveryStatus.DELIVERED);
    assertThat(after.attempts()).isEqualTo(3);
    assertThat(failures()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC15-A11 package §5.1 a rejected address is a final failure at once: FAILED after one attempt with NOTIFICATION_ADDRESS_REJECTED, and #44 carries that code")
  void rejectedAddressFailsAtOnce() {
    JobSeekerId s = h.seeker();
    Delivery d = pendingWelcome(s);
    h.gateway.rejecting();

    h.runWorker();

    Delivery after = h.refreshed(d);
    assertThat(after.status()).isEqualTo(DeliveryStatus.FAILED);
    assertThat(after.attempts()).isEqualTo(1);
    assertThat(after.lastErrorCode()).isEqualTo(Codes.ADDRESS_REJECTED);
    assertThat(failures())
        .containsExactly(
            new NotificationDeliveryFailed(d.id().value(), "EMAIL", Codes.ADDRESS_REJECTED));
    h.clock.advance(Duration.ofDays(1));
    h.runWorker();
    assertThat(h.gateway.calls()).isEqualTo(1);
  }

  @Test
  @DisplayName(
      "T-BC15-A11 package §7 a template with a placeholder the delivery has no param for fails the delivery at once with NOTIFICATION_TEMPLATE_PARAM_MISSING, no retry, gateway not called, #44 published")
  void missingTemplateParamFailsWithoutRetry() {
    JobSeekerId s = h.seeker();
    h.templates.remove(
        new org.jobsite.notification.domain.model.TemplateKey("seeker-welcome"),
        Channel.EMAIL,
        Language.AR);
    h.addTemplate("seeker-welcome", Channel.EMAIL, Language.AR, List.of("bogus"));
    Delivery d = pendingWelcome(s);

    h.runWorker();

    Delivery after = h.refreshed(d);
    assertThat(after.status()).isEqualTo(DeliveryStatus.FAILED);
    assertThat(after.attempts()).isEqualTo(1);
    assertThat(after.lastErrorCode()).isEqualTo(Codes.TEMPLATE_PARAM_MISSING);
    assertThat(h.gateway.calls()).isZero();
    assertThat(failures())
        .containsExactly(
            new NotificationDeliveryFailed(d.id().value(), "EMAIL", Codes.TEMPLATE_PARAM_MISSING));
  }

  // ------------------------------------------------------------------ A12

  @Test
  @DisplayName(
      "T-BC15-A12 AC-BC15-15 AC-BC15-20 AccountLocked with an unverified mobile: the EMAIL delivery is DELIVERED, the SMS delivery is SKIPPED with NOTIFICATION_MOBILE_NOT_VERIFIED and only the email reaches the gateway")
  void accountLockedWithUnverifiedMobile() {
    UserAccountId u = h.newUser();
    h.contact(u, "locked@example.ps", true, NotificationHarness.MOBILE, false, Language.AR);

    h.receiveOk(new AccountLocked(u, h.clock.instant()));
    h.runWorker();

    Delivery email =
        h.refreshed(h.onlyDelivery(u, NotificationType.ACCOUNT_LOCKED_ALERT, Channel.EMAIL));
    Delivery sms =
        h.refreshed(h.onlyDelivery(u, NotificationType.ACCOUNT_LOCKED_ALERT, Channel.SMS));
    assertThat(email.status()).isEqualTo(DeliveryStatus.DELIVERED);
    assertThat(sms.status()).isEqualTo(DeliveryStatus.SKIPPED);
    assertThat(sms.lastErrorCode()).isEqualTo(Codes.MOBILE_NOT_VERIFIED);
    assertThat(h.gateway.calls()).isEqualTo(1);
    assertThat(h.gateway.last().channelHint()).isEqualTo(Channel.EMAIL);
    assertThat(h.gateway.last().address()).isEqualTo("locked@example.ps");
  }

  @Test
  @DisplayName(
      "T-BC15-A12 AC-BC15-15 INV-BC15-13 with a verified mobile the essential SMS is sent to the mobile number with the plain body (no opt-out text for an essential type, no subject) and logged with the masked number")
  void accountLockedSms() {
    UserAccountId u = h.newUser();
    h.contact(u, "locked@example.ps", true, NotificationHarness.MOBILE, true, Language.AR);

    h.receiveOk(new AccountLocked(u, h.clock.instant()));
    h.runWorker();

    assertThat(h.gateway.calls()).isEqualTo(2);
    OutboundMessage sms =
        h.gateway.messages().stream()
            .filter(m -> m.channelHint() == Channel.SMS)
            .findFirst()
            .orElseThrow();
    assertThat(sms.address()).isEqualTo(NotificationHarness.MOBILE);
    assertThat(sms.subject()).isNull();
    assertThat(sms.body()).isEqualTo("[AR] sms account-locked");
    Delivery delivery =
        h.refreshed(h.onlyDelivery(u, NotificationType.ACCOUNT_LOCKED_ALERT, Channel.SMS));
    assertThat(delivery.status()).isEqualTo(DeliveryStatus.DELIVERED);
    assertThat(delivery.maskedAddress()).isEqualTo(NotificationHarness.MASKED_MOBILE);
    assertThat(
            h.refreshed(h.onlyDelivery(u, NotificationType.ACCOUNT_LOCKED_ALERT, Channel.EMAIL))
                .status())
        .isEqualTo(DeliveryStatus.DELIVERED);
    assertThat(h.contacts.callsFor(u)).as("contact read at send time").isPositive();
  }
}
