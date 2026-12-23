package org.jobsite.notification.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jobsite.applicationtracking.contracts.events.ApplicationStatusChanged;
import org.jobsite.applicationtracking.contracts.events.JobApplied;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsed;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsingFailed;
import org.jobsite.employer.contracts.events.EmployerDeactivated;
import org.jobsite.employer.contracts.events.EmployerReactivated;
import org.jobsite.employer.contracts.events.EmployerRegistered;
import org.jobsite.employer.contracts.events.EmployerVerificationFailed;
import org.jobsite.employer.contracts.events.EmployerVerificationRejected;
import org.jobsite.employer.contracts.events.EmployerVerificationRevoked;
import org.jobsite.employer.contracts.events.EmployerVerified;
import org.jobsite.identityaccess.contracts.events.AccountLocked;
import org.jobsite.jobdiscovery.contracts.events.SavedSearchMatched;
import org.jobsite.jobposting.contracts.events.JobDeadlineExtended;
import org.jobsite.jobposting.contracts.events.JobExpired;
import org.jobsite.jobposting.contracts.events.JobSuspended;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionCompleted;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerDeactivated;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerRegistered;
import org.jobsite.jobseekerprofile.contracts.events.OnboardingLevelCompleted;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.jobsite.matching.contracts.events.ShortlistGenerated;
import org.jobsite.matching.contracts.events.WeeklyRecommendationsIssued;
import org.jobsite.notification.acceptance.support.Codes;
import org.jobsite.notification.acceptance.support.LogCapture;
import org.jobsite.notification.acceptance.support.NotificationHarness;
import org.jobsite.notification.application.NotificationApplicationModule;
import org.jobsite.notification.contracts.events.NotificationDeliveryFailed;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.ContactSource;
import org.jobsite.notification.domain.model.DeletionConfirmation;
import org.jobsite.notification.domain.model.Delivery;
import org.jobsite.notification.domain.model.DeliveryStatus;
import org.jobsite.notification.domain.model.EmailFrequency;
import org.jobsite.notification.domain.model.NotificationType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S8 (SAGA): the deletion confirmations on #8 and #53, the snapshot sweeper, the late-event
 * guard and the subscriber registry. AccountDeletion row 3h is A22 / A23, row 6 is A24 .. A27; NTF
 * sends no {@code SeekerDataPurged} and no acknowledgement.
 */
class DeletionAcceptanceTest {

  private NotificationHarness h;
  private Instant requestedAt;

  @BeforeEach
  void setUp() {
    h = new NotificationHarness();
    requestedAt = h.clock.instant().minus(Duration.ofMinutes(5));
  }

  private Result<Void> requestDeletion(JobSeekerId s) {
    return h.receive(new AccountDeletionRequested(s, requestedAt));
  }

  private Result<Void> complete(JobSeekerId s) {
    return h.receive(new AccountDeletionCompleted(s, requestedAt, h.clock.instant()));
  }

  private List<Delivery> deliveriesOfType(UserAccountId user, NotificationType type) {
    return h.deliveriesOf(user).stream().filter(d -> d.type() == type).toList();
  }

  // ------------------------------------------------------------------ A22

  @Test
  @DisplayName(
      "T-BC15-A22 AccountDeletion 3h AC-BC15-21 INV-BC15-14 AccountDeletionRequested(S) with a verified email: the snapshot holds email, AR language and the times; one ACCOUNT_DELETION_CONFIRMATION EMAIL delivery from the snapshot (no in-app item); S's preferences, in-app items and digest items are gone, other users' are not; no event is published (no acknowledgement); no log line carries the email")
  void requestCapturesSnapshotAndPurges() {
    JobSeekerId s = h.seeker();
    JobSeekerId other = h.seeker();
    UserAccountId user = h.account(s);
    String email = h.emailOf(user);
    JobPostingId job = h.employerJob(h.employer(1), "Clerk");
    h.receiveOk(new OnboardingLevelCompleted(s, 1));
    h.receiveOk(new MatchGenerated("m", s, job, 77));
    h.receiveOk(new OnboardingLevelCompleted(other, 1));
    h.preference(user, NotificationType.NEW_MATCH, true, true, EmailFrequency.IMMEDIATE);
    h.preference(
        user,
        NotificationType.ACCOUNT_DELETION_CONFIRMATION,
        false,
        false,
        EmailFrequency.IMMEDIATE);
    h.preference(
        h.account(other), NotificationType.NEW_MATCH, true, true, EmailFrequency.IMMEDIATE);
    int otherRows = h.inApp(h.account(other)).size() + h.digestOf(h.account(other)).size();
    assertThat(h.inApp(user)).isNotEmpty();
    assertThat(h.digestOf(user)).isNotEmpty();
    h.events.clear();

    try (LogCapture logs = new LogCapture()) {
      assertThat(requestDeletion(s).isSuccess()).isTrue();
      assertThat(logs.texts()).noneMatch(t -> t.contains(email));
    }

    DeletionConfirmation snapshot = h.deletions.get(s);
    assertThat(snapshot.email()).isEqualTo(email);
    assertThat(snapshot.preferredLanguage()).isEqualTo(Language.AR);
    assertThat(snapshot.requestedAt()).isEqualTo(requestedAt);
    assertThat(snapshot.capturedAt()).isEqualTo(h.clock.instant());
    assertThat(snapshot.completedAt()).isNull();
    assertThat(snapshot.erasedAt()).isNull();
    List<Delivery> confirmations =
        deliveriesOfType(user, NotificationType.ACCOUNT_DELETION_CONFIRMATION);
    assertThat(confirmations).hasSize(1);
    Delivery confirmation = confirmations.get(0);
    assertThat(confirmation.channel()).isEqualTo(Channel.EMAIL);
    assertThat(confirmation.contactSource()).isEqualTo(ContactSource.DELETION_SNAPSHOT);
    assertThat(confirmation.status()).isEqualTo(DeliveryStatus.PENDING);
    assertThat(confirmation.params().values()).noneMatch(v -> v.contains(email));
    assertThat(snapshot.requestDeliveryId()).isEqualTo(confirmation.id());
    assertThat(h.inApp(user)).as("no in-app item, and the earlier ones are purged").isEmpty();
    assertThat(h.digestOf(user)).isEmpty();
    assertThat(h.preferences.contains(user)).isFalse();
    assertThat(h.inApp(h.account(other)).size() + h.digestOf(h.account(other)).size())
        .isEqualTo(otherRows);
    assertThat(h.preferences.contains(h.account(other))).isTrue();
    assertThat(h.events.events()).as("NTF acknowledges nothing (G-EV-06)").isEmpty();
    assertThat(h.contacts.callsFor(user)).isEqualTo(1);
    assertThat(h.locks.lockCount(user)).isPositive();
  }

  @Test
  @DisplayName(
      "T-BC15-A22 plan S8 (Q-BC15-P07) PENDING deliveries of other types are SKIPPED by the purge; the request-received delivery is kept PENDING")
  void purgeSkipsOtherPendingDeliveries() {
    JobSeekerId s = h.seeker();
    h.receiveOk(new JobSeekerRegistered(s, Language.AR, h.clock.instant()));
    Delivery welcome = h.onlyDelivery(h.account(s), NotificationType.SEEKER_WELCOME, Channel.EMAIL);

    requestDeletion(s);
    h.runWorker();

    assertThat(h.refreshed(welcome).status()).isEqualTo(DeliveryStatus.SKIPPED);
    Delivery confirmation =
        deliveriesOfType(h.account(s), NotificationType.ACCOUNT_DELETION_CONFIRMATION).get(0);
    assertThat(h.refreshed(confirmation).status()).isEqualTo(DeliveryStatus.DELIVERED);
    assertThat(h.gateway.calls()).as("only the confirmation reaches the gateway").isEqualTo(1);
  }

  @Test
  @DisplayName(
      "T-BC15-A22 G-EV-06 only a verified email is captured: with an unverified or unknown contact the snapshot has no email and no language, the delivery is created and later SKIPPED without a gateway call")
  void unverifiedOrMissingContact() {
    JobSeekerId unverified = h.seeker();
    JobSeekerId unknown = h.seeker();
    h.contact(
        h.account(unverified),
        "u@example.ps",
        false,
        NotificationHarness.MOBILE,
        true,
        Language.EN);
    h.contacts.erase(h.account(unknown));

    assertThat(requestDeletion(unverified).isSuccess()).isTrue();
    assertThat(requestDeletion(unknown).isSuccess()).isTrue();

    assertThat(h.deletions.get(unverified).email()).isNull();
    assertThat(h.deletions.get(unknown).email()).isNull();
    assertThat(h.deletions.get(unknown).preferredLanguage()).isNull();
    h.runWorker();
    for (JobSeekerId s : List.of(unverified, unknown)) {
      Delivery d =
          deliveriesOfType(h.account(s), NotificationType.ACCOUNT_DELETION_CONFIRMATION).get(0);
      assertThat(h.refreshed(d).status()).isEqualTo(DeliveryStatus.SKIPPED);
    }
    assertThat(h.gateway.calls()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC15-A22 Foundations §6.3 a contact lookup outage on #8 is a Failure of kind UNAVAILABLE (inbox retry); the retry of the same envelope captures the snapshot and creates the one delivery")
  void lookupOutageIsRetried() {
    JobSeekerId s = h.seeker();
    EventEnvelope<AccountDeletionRequested> envelope =
        h.envelope(new AccountDeletionRequested(s, requestedAt));
    h.contacts.unavailable(true);

    Result<Void> down = h.deliver(envelope);
    h.contacts.unavailable(false);
    Result<Void> up = h.deliver(envelope);

    assertThat(down.isFailure()).isTrue();
    assertThat(down.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
    assertThat(up.isSuccess()).isTrue();
    assertThat(h.deletions.contains(s)).isTrue();
    assertThat(deliveriesOfType(h.account(s), NotificationType.ACCOUNT_DELETION_CONFIRMATION))
        .hasSize(1);
  }

  // ------------------------------------------------------------------ A23

  @Test
  @DisplayName(
      "T-BC15-A23 AccountDeletion 3h AC-BC15-21 XR-36 #8 for S published again with a new eventId (STALLED re-publish): the handler succeeds and sends nothing, the snapshot is unchanged and the contact is not looked up again")
  void republishedRequestIsNoOp() {
    JobSeekerId s = h.seeker();
    UserAccountId user = h.account(s);
    requestDeletion(s);
    Instant captured = h.deletions.get(s).capturedAt();
    String email = h.deletions.get(s).email();
    long lookups = h.contacts.callsFor(user);
    int rows = h.rowCount();
    h.clock.advance(Duration.ofHours(1));
    h.contacts.put(user, "changed@example.ps", true, NotificationHarness.MOBILE, true, Language.EN);

    Result<Void> again = requestDeletion(s);
    Result<Void> thirdTime = requestDeletion(s);

    assertThat(again.isSuccess()).isTrue();
    assertThat(thirdTime.isSuccess()).isTrue();
    assertThat(deliveriesOfType(user, NotificationType.ACCOUNT_DELETION_CONFIRMATION)).hasSize(1);
    assertThat(h.rowCount()).isEqualTo(rows);
    assertThat(h.deletions.size()).isEqualTo(1);
    assertThat(h.deletions.get(s).capturedAt()).isEqualTo(captured);
    assertThat(h.deletions.get(s).email()).isEqualTo(email);
    assertThat(h.contacts.callsFor(user)).isEqualTo(lookups);
  }

  // ------------------------------------------------------------------ A24

  @Test
  @DisplayName(
      "T-BC15-A24 AccountDeletion 6 AC-BC15-22 after IAM erased the contact both emails are sent to the snapshot address without a lookup; the snapshot is erased only after the #53 delivery is final; a second #53 sends nothing; no log line carries the email")
  void finalConfirmationGoesToTheSnapshot() {
    JobSeekerId s = h.seeker();
    UserAccountId user = h.account(s);
    String email = h.emailOf(user);
    requestDeletion(s);
    h.contacts.erase(user);
    long lookups = h.contacts.callsFor(user);

    try (LogCapture logs = new LogCapture()) {
      h.runWorker();

      assertThat(h.gateway.calls()).isEqualTo(1);
      assertThat(h.gateway.last().address()).isEqualTo(email);
      assertThat(h.gateway.last().language()).isEqualTo(Language.AR);
      assertThat(h.gateway.last().templateKey().value()).isEqualTo("account-deletion-requested");
      assertThat(h.deletions.get(s).email())
          .as("not erased by the first delivery")
          .isEqualTo(email);

      h.clock.advance(Duration.ofDays(1));
      assertThat(complete(s).isSuccess()).isTrue();

      DeletionConfirmation snapshot = h.deletions.get(s);
      assertThat(snapshot.completedAt()).isEqualTo(h.clock.instant());
      Delivery last = deliveriesOfType(user, NotificationType.ACCOUNT_DELETION_COMPLETED).get(0);
      assertThat(deliveriesOfType(user, NotificationType.ACCOUNT_DELETION_COMPLETED)).hasSize(1);
      assertThat(last.channel()).isEqualTo(Channel.EMAIL);
      assertThat(last.contactSource()).isEqualTo(ContactSource.DELETION_SNAPSHOT);
      assertThat(snapshot.finalDeliveryId()).isEqualTo(last.id());
      assertThat(snapshot.email()).as("kept until the #53 delivery is final").isEqualTo(email);

      h.runWorker();

      assertThat(h.gateway.calls()).isEqualTo(2);
      assertThat(h.gateway.last().address()).isEqualTo(email);
      assertThat(h.gateway.last().body()).startsWith("[AR] body account-deletion-completed");
      assertThat(h.refreshed(last).status()).isEqualTo(DeliveryStatus.DELIVERED);
      DeletionConfirmation erased = h.deletions.get(s);
      assertThat(erased.email()).isNull();
      assertThat(erased.preferredLanguage()).isNull();
      assertThat(erased.erasedAt()).isEqualTo(h.clock.instant());
      assertThat(logs.texts()).noneMatch(t -> t.contains(email));
    }

    assertThat(h.contacts.callsFor(user)).as("no lookup for the deletion mails").isEqualTo(lookups);
    int rows = h.rowCount();
    assertThat(complete(s).isSuccess()).isTrue();
    h.runWorker();
    assertThat(deliveriesOfType(user, NotificationType.ACCOUNT_DELETION_COMPLETED)).hasSize(1);
    assertThat(h.rowCount()).isEqualTo(rows);
    assertThat(h.gateway.calls()).isEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC15-A24 Q-BC15-P07 when the snapshot is erased the seeker's delivery rows keep type, channel and status but lose the masked address and the params")
  void deliveryLogIsAnonymisedWithTheSnapshot() {
    JobSeekerId s = h.seeker();
    UserAccountId user = h.account(s);
    requestDeletion(s);
    h.runWorker();
    complete(s);
    h.runWorker();
    assertThat(h.deletions.get(s).erasedAt()).isNotNull();

    List<Delivery> rows = h.deliveriesOf(user);

    assertThat(rows).hasSize(2);
    assertThat(rows)
        .allSatisfy(d -> {
          assertThat(d.status()).isEqualTo(DeliveryStatus.DELIVERED);
          assertThat(d.channel()).isEqualTo(Channel.EMAIL);
          assertThat(d.maskedAddress()).isNull();
          assertThat(d.params()).isEmpty();
        });
    assertThat(rows.stream().map(Delivery::type).collect(Collectors.toSet()))
        .isEqualTo(
            Set.of(
                NotificationType.ACCOUNT_DELETION_CONFIRMATION,
                NotificationType.ACCOUNT_DELETION_COMPLETED));
  }

  // ------------------------------------------------------------------ A25

  @Test
  @DisplayName(
      "T-BC15-A25 AC-BC15-22 #53 for a seeker without a snapshot: the handler succeeds, no delivery is created, and an INFO line mentions the seeker id")
  void completedWithoutSnapshot() {
    JobSeekerId s = h.seeker();
    String email = h.emailOf(h.account(s));
    int rows = h.rowCount();

    try (LogCapture logs = new LogCapture()) {
      assertThat(complete(s).isSuccess()).isTrue();

      assertThat(logs.lines())
          .anyMatch(l -> l.level().equals("INFO") && l.message().contains(s.value().toString()));
      assertThat(logs.texts()).noneMatch(t -> t.contains(email));
    }

    assertThat(h.rowCount()).isEqualTo(rows);
    assertThat(h.deliveries.size()).isZero();
  }

  // ------------------------------------------------------------------ A26

  @Test
  @DisplayName(
      "T-BC15-A26 AccountDeletion 6 the #53 delivery fails after the last attempt: FAILED, NotificationDeliveryFailed(deliveryId, \"EMAIL\", code) is published and only then is the snapshot erased (not after the first failed attempt)")
  void finalFailureErasesTheSnapshot() {
    JobSeekerId s = h.seeker();
    UserAccountId user = h.account(s);
    requestDeletion(s);
    h.runWorker();
    complete(s);
    Delivery last = deliveriesOfType(user, NotificationType.ACCOUNT_DELETION_COMPLETED).get(0);
    h.gateway.unavailableForever();
    h.events.clear();

    for (int attempt = 1; attempt <= 4; attempt++) {
      h.runWorker();
      assertThat(h.refreshed(last).status()).isEqualTo(DeliveryStatus.PENDING);
      assertThat(h.deletions.get(s).erasedAt()).as("after attempt %d", attempt).isNull();
      assertThat(h.deletions.get(s).email()).isNotNull();
      h.clock.set(h.refreshed(last).nextAttemptAt().plusSeconds(1));
    }
    h.runWorker();

    Delivery failed = h.refreshed(last);
    assertThat(failed.status()).isEqualTo(DeliveryStatus.FAILED);
    assertThat(h.events.eventsOfType(NotificationDeliveryFailed.class))
        .containsExactly(
            new NotificationDeliveryFailed(last.id().value(), "EMAIL", Codes.GATEWAY_UNAVAILABLE));
    assertThat(h.deletions.get(s).email()).isNull();
    assertThat(h.deletions.get(s).erasedAt()).isEqualTo(h.clock.instant());
  }

  @Test
  @DisplayName(
      "T-BC15-A26 package §7 a #53 delivery that ends SKIPPED (no email in the snapshot) also erases the snapshot")
  void skippedFinalDeliveryErasesTheSnapshot() {
    JobSeekerId s = h.seeker();
    h.contact(h.account(s), "u@example.ps", false, NotificationHarness.MOBILE, true, Language.AR);
    requestDeletion(s);
    complete(s);

    h.runWorker();

    Delivery last =
        deliveriesOfType(h.account(s), NotificationType.ACCOUNT_DELETION_COMPLETED).get(0);
    assertThat(h.refreshed(last).status()).isEqualTo(DeliveryStatus.SKIPPED);
    assertThat(h.deletions.get(s).erasedAt()).isEqualTo(h.clock.instant());
    assertThat(h.gateway.calls()).isZero();
  }

  // ------------------------------------------------------------------ A27

  @Test
  @DisplayName(
      "T-BC15-A27 AC-BC15-22 INV-BC15-07 DeletionSnapshotSweeper.runOnce erases a snapshot captured 31 days ago and leaves one captured 29 days ago; the younger one is erased once it is 31 days old; a second run changes nothing; no log line carries an email")
  void sweeper() {
    JobSeekerId old = h.seeker();
    JobSeekerId young = h.seeker();
    String oldEmail = h.emailOf(h.account(old));
    String youngEmail = h.emailOf(h.account(young));
    requestDeletion(old);
    h.clock.advance(Duration.ofDays(2));
    requestDeletion(young);
    h.clock.advance(Duration.ofDays(29));

    try (LogCapture logs = new LogCapture()) {
      h.sweeper.runOnce();

      assertThat(h.deletions.get(old).email()).isNull();
      assertThat(h.deletions.get(old).erasedAt()).isEqualTo(h.clock.instant());
      assertThat(h.deletions.get(young).email()).isEqualTo(youngEmail);
      assertThat(h.deletions.get(young).erasedAt()).isNull();
      Instant erasedAt = h.deletions.get(old).erasedAt();

      h.clock.advance(Duration.ofDays(1));
      h.sweeper.runOnce();
      assertThat(h.deletions.get(old).erasedAt()).as("erased once").isEqualTo(erasedAt);

      h.clock.advance(Duration.ofDays(1));
      h.sweeper.runOnce();
      assertThat(h.deletions.get(young).email()).as("31 days old now").isNull();
      assertThat(h.deletions.get(young).erasedAt()).isEqualTo(h.clock.instant());

      assertThat(logs.texts()).noneMatch(t -> t.contains(oldEmail) || t.contains(youngEmail));
    }
  }

  @Test
  @DisplayName(
      "T-BC15-A27 the sweeper erases a snapshot of any state older than the limit, and 29 days is below it: nothing is erased at day 29")
  void sweeperLeavesYoungSnapshots() {
    JobSeekerId s = h.seeker();
    requestDeletion(s);
    h.clock.advance(Duration.ofDays(29));

    h.sweeper.runOnce();

    assertThat(h.deletions.get(s).erasedAt()).isNull();
    assertThat(h.deletions.get(s).email()).isNotNull();
    h.clock.advance(Duration.ofDays(2));
    h.sweeper.runOnce();
    assertThat(h.deletions.get(s).erasedAt()).isNotNull();
    assertThat(h.deletions.get(s).email()).isNull();
  }

  // ------------------------------------------------------------------ late-event guard

  @Test
  @DisplayName(
      "T-BC15-A22 Q-BC15-P07 plan rule 10 once #8 has been handled for S, later events for S create no in-app item, delivery or digest item (#2, #14, #16, #33, #41, #43); this also holds after the snapshot was erased; another seeker is not affected")
  void lateEventsForTombstonedSeekerCreateNothing() {
    JobSeekerId s = h.seeker();
    JobSeekerId other = h.seeker();
    UserAccountId user = h.account(s);
    JobPostingId job = h.employerJob(h.employer(1), "Clerk");
    requestDeletion(s);
    int rows = h.rowCount();

    List<Result<Void>> results =
        List.of(
            h.receive(new OnboardingLevelCompleted(s, 2)),
            h.receive(new MatchGenerated("late", s, job, 90)),
            h.receive(new WeeklyRecommendationsIssued(s, List.of(UUID.randomUUID()))),
            h.receive(new SavedSearchMatched(s, UUID.randomUUID(), job, "IMMEDIATE")),
            h.receive(
                new ApplicationStatusChanged(
                    UUID.randomUUID(), "SUBMITTED", "VIEWED", s, job, h.newEmployerId())),
            h.receive(new AccountLocked(user, h.clock.instant())));

    assertThat(results).allMatch(Result::isSuccess);
    assertThat(h.rowCount()).isEqualTo(rows);
    assertThat(h.inApp(user)).isEmpty();
    assertThat(h.digestOf(user)).isEmpty();
    assertThat(h.deliveriesOf(user))
        .extracting(Delivery::type)
        .containsOnly(NotificationType.ACCOUNT_DELETION_CONFIRMATION);

    h.runWorker();
    complete(s);
    h.runWorker();
    assertThat(h.deletions.get(s).erasedAt()).isNotNull();
    int afterErase = h.rowCount();
    h.receiveOk(new MatchGenerated("later", s, job, 91));
    assertThat(h.rowCount()).as("the tombstone outlives the erased snapshot").isEqualTo(afterErase);

    h.receiveOk(new MatchGenerated("other", other, job, 50));
    assertThat(h.inApp(h.account(other))).hasSize(1);
  }

  // ------------------------------------------------------------------ registry

  private static final Set<String> HANDLER_NAMES =
      Set.of(
          "notification.OnJobSeekerRegistered",
          "notification.OnOnboardingLevelCompleted",
          "notification.OnAccountDeletionRequested",
          "notification.OnJobSeekerDeactivated",
          "notification.OnJobSeekerReactivated",
          "notification.OnAccountDeletionCompleted",
          "notification.OnResumeParsed",
          "notification.OnResumeParsingFailed",
          "notification.OnMatchGenerated",
          "notification.OnShortlistGenerated",
          "notification.OnWeeklyRecommendationsIssued",
          "notification.OnEmployerRegistered",
          "notification.OnEmployerVerified",
          "notification.OnEmployerVerificationFailed",
          "notification.OnEmployerDeactivated",
          "notification.OnEmployerVerificationRejected",
          "notification.OnEmployerVerificationRevoked",
          "notification.OnEmployerReactivated",
          "notification.OnJobDeadlineExtended",
          "notification.OnJobExpired",
          "notification.OnJobSuspended",
          "notification.OnSavedSearchMatched",
          "notification.OnJobApplied",
          "notification.OnApplicationStatusChanged",
          "notification.OnAccountLocked");

  private static final Set<Class<?>> EVENT_TYPES =
      Set.of(
          JobSeekerRegistered.class,
          OnboardingLevelCompleted.class,
          AccountDeletionRequested.class,
          JobSeekerDeactivated.class,
          JobSeekerReactivated.class,
          AccountDeletionCompleted.class,
          ResumeParsed.class,
          ResumeParsingFailed.class,
          MatchGenerated.class,
          ShortlistGenerated.class,
          WeeklyRecommendationsIssued.class,
          EmployerRegistered.class,
          EmployerVerified.class,
          EmployerVerificationFailed.class,
          EmployerDeactivated.class,
          EmployerVerificationRejected.class,
          EmployerVerificationRevoked.class,
          EmployerReactivated.class,
          JobDeadlineExtended.class,
          JobExpired.class,
          JobSuspended.class,
          SavedSearchMatched.class,
          JobApplied.class,
          ApplicationStatusChanged.class,
          AccountLocked.class);

  @Test
  @DisplayName(
      "plan S8 package §9.1 the module registers exactly the 25 handlers notification.On<Event>, one per event type, and none for any other event (#27, #29, #39, #42, #46 and the rest are not consumed)")
  void subscriberRegistry() {
    HandlerSet set = NotificationApplicationModule.handlers(h.deps);

    List<IntegrationEventHandler<?>> handlers = set.eventHandlers();
    assertThat(set.module()).isEqualTo(NotificationHarness.MODULE);
    assertThat(handlers).hasSize(25);
    assertThat(handlers.stream().map(IntegrationEventHandler::name).collect(Collectors.toSet()))
        .isEqualTo(HANDLER_NAMES);
    assertThat(
            handlers.stream().map(IntegrationEventHandler::eventType).collect(Collectors.toSet()))
        .isEqualTo(EVENT_TYPES);
    assertThat(handlers.stream().map(IntegrationEventHandler::eventType).distinct().count())
        .as("one handler per event type")
        .isEqualTo(25);
  }
}
