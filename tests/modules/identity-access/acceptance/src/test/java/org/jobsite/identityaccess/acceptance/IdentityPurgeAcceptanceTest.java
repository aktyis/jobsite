package org.jobsite.identityaccess.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.PASSWORD;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.T0;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.List;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher.Published;
import org.jobsite.identityaccess.acceptance.support.IdentityHarness;
import org.jobsite.identityaccess.acceptance.support.RecordingMessageSender.Kind;
import org.jobsite.identityaccess.application.command.RequestPasswordResetCommand;
import org.jobsite.identityaccess.application.command.ResetPasswordCommand;
import org.jobsite.identityaccess.application.query.GetCurrentSession;
import org.jobsite.identityaccess.contracts.api.ContactDetails;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S8 — identity purge on {@code AccountDeletionRequested} (#8): AccountDeletion saga steps
 * 3g-i / 3g-ii (INV-BC01-17, 21; AC-30, 31, 39). #8 envelopes are built with the kernel {@code
 * EnvelopeFactory} and delivered to the IAM subscriber by name (slice plan §1, level A); the
 * scheduled part is driven through {@code IdentityPurgeRunner.run()} (Q-BC01-P05).
 */
@Tag("BC-01")
class IdentityPurgeAcceptanceTest {

  private static final String EMAIL = "lina@example.ps";
  private static final String MOBILE = "+970599000111";

  private final IdentityHarness iam = new IdentityHarness();

  private List<SeekerDataPurged> acks() {
    return iam.events.eventsOfType(SeekerDataPurged.class);
  }

  private List<Published> publishedAcks() {
    return iam.events.published().stream()
        .filter(p -> p.event() instanceof SeekerDataPurged)
        .toList();
  }

  private void runSchedulerAt(Duration sinceT0) {
    iam.clock.set(T0.plus(sinceT0));
    iam.purgeRunner.run();
  }

  @Test
  @DisplayName(
      "T-SAGA-AccountDeletion-19 T-BC01-A23 T-BC01-A24 T-BC01-A35 AC-BC01-30 AC-BC01-39 #8 at t0, repeated #8 (new eventId) at t0+30m, scheduler at t0+59m → still PURGE_PENDING, no ack; at t0+60m → PURGED, contact erased, exactly one #46(IAM); grace not restarted")
  void accountDeletionSaga19() {
    UserAccountId seeker = iam.givenActiveSeeker(EMAIL, MOBILE);
    iam.events.clear();
    EventEnvelope<AccountDeletionRequested> e1 = iam.deletionRequested(seeker);

    assertSuccess(iam.deliver(e1));
    iam.clock.set(T0.plus(Duration.ofMinutes(30)));
    assertSuccess(iam.deliver(iam.deletionRequested(seeker)));
    runSchedulerAt(Duration.ofMinutes(59));

    assertThat(acks()).isEmpty();
    assertThat(iam.contactLookup.findContact(seeker)).isPresent();
    assertFailure(iam.logIn(EMAIL, PASSWORD), "IDENTITY_ACCESS_ACCOUNT_DISABLED");

    runSchedulerAt(Duration.ofMinutes(60));

    assertThat(acks())
        .containsExactly(
            new SeekerDataPurged(
                JobSeekerId.forUserAccount(seeker),
                PurgeContext.IAM,
                T0.plus(Duration.ofMinutes(60))));
    assertThat(iam.contactLookup.findContact(seeker)).isEmpty();
    assertThat(iam.idp.deleted()).containsExactly(seeker);

    runSchedulerAt(Duration.ofMinutes(61));
    assertThat(acks()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC01-A23 AC-BC01-30 StartIdentityPurge (#8) at T: login refused, sessions ended, IdP disableUser + revokeSessions, open OTPs invalidated, findContact still returns data, no outbox event")
  void startPurge() {
    UserAccountId seeker = iam.givenActiveSeeker(EMAIL, MOBILE);
    SessionId sid = iam.givenSession(EMAIL, PASSWORD);
    assertSuccess(iam.bus.send(new RequestPasswordResetCommand(EMAIL)));
    String resetCode = iam.sender.last(Kind.PASSWORD_RESET_SMS, MOBILE).code();
    iam.events.clear();

    assertSuccess(iam.deliver(iam.deletionRequested(seeker)));

    assertFailure(iam.logIn(EMAIL, PASSWORD), "IDENTITY_ACCESS_ACCOUNT_DISABLED");
    assertFailure(iam.bus.ask(new GetCurrentSession(sid)), "IDENTITY_ACCESS_SESSION_EXPIRED");
    assertThat(iam.idp.isDisabled(seeker)).isTrue();
    assertThat(iam.idp.sessionRevocations()).contains(seeker);
    assertThat(iam.otpChallenges.openOf(seeker)).isEmpty();
    assertFailure(
        iam.bus.send(new ResetPasswordCommand(EMAIL, resetCode, "N3wSecret".toCharArray())),
        "IDENTITY_ACCESS_RESET_CODE_INVALID");
    assertThat(iam.contactLookup.findContact(seeker)).isPresent();
    assertThat(iam.events.events()).isEmpty();
    assertThat(iam.accessEventTypesOf(seeker)).contains("ACCOUNT_PURGE_STARTED");
  }

  @Test
  @DisplayName(
      "T-BC01-A23 AC-BC01-30 a PENDING_ACTIVATION seeker is purged too: the activation code stops working at once")
  void startPurgePending() {
    UserAccountId seeker = iam.givenPendingSeeker(EMAIL, MOBILE);

    assertSuccess(iam.deliver(iam.deletionRequested(seeker)));

    assertFailure(iam.activate(MOBILE, IdentityHarness.CODE), "IDENTITY_ACCESS_OTP_INVALID");
    runSchedulerAt(Duration.ofMinutes(60));
    assertThat(acks())
        .extracting(SeekerDataPurged::jobSeekerId)
        .containsExactly(JobSeekerId.forUserAccount(seeker));
  }

  @Test
  @DisplayName(
      "T-BC01-A24 AC-BC01-30 CompleteIdentityPurge at T+60m: IdP deleteUser, contact erased, one SeekerDataPurged(JobSeekerId(seeker), IAM, now) whose causationId is the first #8 eventId and correlationId the #8 correlationId (Q-BC01-P02); findContact empty")
  void completePurge() {
    UserAccountId seeker = iam.givenActiveSeeker(EMAIL, MOBILE);
    EventEnvelope<AccountDeletionRequested> e1 = iam.deletionRequested(seeker);
    assertSuccess(iam.deliver(e1));
    iam.events.clear();

    runSchedulerAt(Duration.ofMinutes(60));

    assertThat(iam.idp.deleted()).containsExactly(seeker);
    assertThat(iam.contactLookup.findContact(seeker)).isEmpty();
    assertThat(publishedAcks())
        .singleElement()
        .satisfies(p -> {
          assertThat(p.event())
              .isEqualTo(
                  new SeekerDataPurged(
                      JobSeekerId.forUserAccount(seeker),
                      PurgeContext.IAM,
                      T0.plus(Duration.ofMinutes(60))));
          assertThat(((SeekerDataPurged) p.event()).aggregateId())
              .isEqualTo(seeker.value().toString());
          assertThat(p.context()).isNotNull();
          assertThat(p.context().causationId()).isEqualTo(e1.eventId());
          assertThat(p.context().correlationId()).isEqualTo(e1.correlationId());
        });
    assertThat(iam.accessEventTypesOf(seeker)).contains("ACCOUNT_PURGED");
    // email erased: the login name is unknown now (INV-08), not DISABLED
    assertFailure(iam.logIn(EMAIL, PASSWORD), "IDENTITY_ACCESS_INVALID_CREDENTIALS");
  }

  @Test
  @DisplayName(
      "T-BC01-A25 AC-BC01-30 CompleteIdentityPurge with the IdP unavailable: still PURGE_PENDING, no ack; the next scheduler run retries and acks")
  void completePurgeProviderUnavailable() {
    UserAccountId seeker = iam.givenActiveSeeker(EMAIL, MOBILE);
    assertSuccess(iam.deliver(iam.deletionRequested(seeker)));
    iam.idp.setUnavailable(true);

    runSchedulerAt(Duration.ofMinutes(60));

    assertThat(acks()).isEmpty();
    assertThat(iam.contactLookup.findContact(seeker)).isPresent();

    iam.idp.setUnavailable(false);
    runSchedulerAt(Duration.ofMinutes(61));

    assertThat(acks()).hasSize(1);
    assertThat(iam.contactLookup.findContact(seeker)).isEmpty();
  }

  @Test
  @DisplayName(
      "KF-2 R-SAGA-2 #8 with the IdP unavailable returns only an UNAVAILABLE failure (retried by the inbox), never a business failure")
  void startPurgeProviderUnavailable() {
    UserAccountId seeker = iam.givenActiveSeeker(EMAIL, MOBILE);
    iam.idp.setUnavailable(true);

    var result = iam.deliver(iam.deletionRequested(seeker));

    if (result.isFailure()) {
      assertThat(result.error().kind())
          .isEqualTo(org.jobsite.buildingblocks.domain.ErrorKind.UNAVAILABLE);
    }
    iam.idp.setUnavailable(false);
    assertSuccess(iam.deliver(iam.deletionRequested(seeker)));
    assertFailure(iam.logIn(EMAIL, PASSWORD), "IDENTITY_ACCESS_ACCOUNT_DISABLED");
  }

  @Test
  @DisplayName(
      "T-BC01-A35 AC-BC01-39 #8 when already PURGE_PENDING is a no-op; when PURGED it re-publishes exactly one ack; for an unknown seeker it publishes one ack")
  void repeatedDeletionRequests() {
    UserAccountId seeker = iam.givenActiveSeeker(EMAIL, MOBILE);
    assertSuccess(iam.deliver(iam.deletionRequested(seeker)));
    iam.events.clear();

    iam.clock.set(T0.plus(Duration.ofMinutes(10)));
    assertSuccess(iam.deliver(iam.deletionRequested(seeker)));
    assertThat(acks()).isEmpty();
    runSchedulerAt(Duration.ofMinutes(60));
    assertThat(acks()).hasSize(1);

    iam.clock.set(T0.plus(Duration.ofMinutes(90)));
    assertSuccess(iam.deliver(iam.deletionRequested(seeker)));
    assertThat(acks()).hasSize(2);
    assertThat(acks().get(1).jobSeekerId()).isEqualTo(JobSeekerId.forUserAccount(seeker));
    assertThat(acks().get(1).context()).isEqualTo(PurgeContext.IAM);

    UserAccountId unknown = IdentityHarness.unknownAccount();
    assertSuccess(iam.deliver(iam.deletionRequested(unknown)));
    assertThat(acks()).hasSize(3);
    assertThat(acks().get(2).jobSeekerId()).isEqualTo(JobSeekerId.forUserAccount(unknown));
    assertThat(acks().get(2).context()).isEqualTo(PurgeContext.IAM);
  }

  @Test
  @DisplayName(
      "T-BC01-A29 AC-BC01-31 findContact returns details for ACTIVE and PURGE_PENDING and empty for PURGED")
  void findContactByStatus() {
    UserAccountId seeker = iam.givenActiveSeeker(EMAIL, MOBILE);
    ContactDetails expected = new ContactDetails(seeker, EMAIL, false, MOBILE, true, Language.AR);

    assertThat(iam.contactLookup.findContact(seeker)).contains(expected);
    assertSuccess(iam.deliver(iam.deletionRequested(seeker)));
    assertThat(iam.contactLookup.findContact(seeker)).contains(expected);
    runSchedulerAt(Duration.ofMinutes(60));
    assertThat(iam.contactLookup.findContact(seeker)).isEmpty();
    assertThat(iam.contactLookup.findContact(IdentityHarness.unknownAccount())).isEmpty();
  }

  @Test
  @DisplayName(
      "INV-BC01-01 after the purge the email and mobile can be registered again (uniqueness over non-purged accounts)")
  void purgedContactReusable() {
    UserAccountId seeker = iam.givenActiveSeeker(EMAIL, MOBILE);
    assertSuccess(iam.deliver(iam.deletionRequested(seeker)));
    runSchedulerAt(Duration.ofMinutes(60));

    assertSuccess(iam.createSeeker(EMAIL, MOBILE));
  }
}
