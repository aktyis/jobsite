package org.jobsite.notification.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.jobsite.applicationtracking.contracts.events.ApplicationStatusChanged;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsed;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsingFailed;
import org.jobsite.identityaccess.contracts.events.AccountLocked;
import org.jobsite.jobdiscovery.contracts.events.SavedSearchMatched;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerDeactivated;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerRegistered;
import org.jobsite.jobseekerprofile.contracts.events.OnboardingLevelCompleted;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.jobsite.matching.contracts.events.WeeklyRecommendationsIssued;
import org.jobsite.notification.acceptance.support.NotificationHarness;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.ContactSource;
import org.jobsite.notification.domain.model.Delivery;
import org.jobsite.notification.domain.model.DeliveryStatus;
import org.jobsite.notification.domain.model.EmailFrequency;
import org.jobsite.notification.domain.model.InAppNotification;
import org.jobsite.notification.domain.model.NotificationCategory;
import org.jobsite.notification.domain.model.NotificationType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S2: the dispatcher and the events addressed to one seeker or user (#1, #2, #9, #10, #11,
 * #14, #16, #33, #41, #43, #48): which rows each event creates under the production policy (package
 * §5.4 with the six mandatory types), idempotency (INV-BC15-01), preferences, the daily limit and
 * the mandatory types.
 */
class SeekerEventsAcceptanceTest {

  private NotificationHarness h;

  @BeforeEach
  void setUp() {
    h = new NotificationHarness();
  }

  private static String longText(int length) {
    return "x".repeat(length);
  }

  // ------------------------------------------------------------------ A01, A02

  @Test
  @DisplayName(
      "T-BC15-A01 AC-BC15-01 MatchGenerated for seeker S: one in-app item and one EMAIL digest item (NEW_MATCH defaults to DIGEST), no immediate email, and the employer side gets nothing (Q-DOM-06)")
  void matchGenerated() {
    JobSeekerId s = h.seeker();
    NotificationHarness.Employer employer = h.employer(1);
    JobPostingId job = h.employerJob(employer, "Site Engineer");

    h.receiveOk(new MatchGenerated("match-1", s, job, 87));

    UserAccountId user = h.account(s);
    List<InAppNotification> items = h.inApp(user);
    assertThat(items).hasSize(1);
    InAppNotification item = items.get(0);
    assertThat(item.type()).isEqualTo(NotificationType.NEW_MATCH);
    assertThat(item.category()).isEqualTo(NotificationCategory.MATCH);
    assertThat(item.params()).containsEntry("matchScore", "87");
    assertThat(item.params()).containsEntry("jobTitle", "Site Engineer");
    assertThat(item.params()).containsEntry("jobPostingId", job.value().toString());
    assertThat(h.digestOf(user)).hasSize(1);
    assertThat(h.digestOf(user).get(0).type()).isEqualTo(NotificationType.NEW_MATCH);
    assertThat(h.deliveriesOf(user)).isEmpty();
    UserAccountId owner = employer.members().get(0);
    assertThat(h.inApp(owner)).isEmpty();
    assertThat(h.deliveriesOf(owner)).isEmpty();
    assertThat(h.digestOf(owner)).isEmpty();
    assertThat(h.members.calls()).as("no employer resolution for #14").isZero();
  }

  @Test
  @DisplayName(
      "T-BC15-A02 AC-BC15-01 INV-BC15-01 the same MatchGenerated envelope delivered again creates no new row; an envelope with another event id is a new notification")
  void redeliveryCreatesNothing() {
    JobSeekerId s = h.seeker();
    JobPostingId job = h.employerJob(h.employer(1), "Welder");
    EventEnvelope<MatchGenerated> envelope = h.envelope(new MatchGenerated("m", s, job, 70));

    assertThat(h.deliver(envelope).isSuccess()).isTrue();
    int afterFirst = h.rowCount();
    assertThat(h.deliver(envelope).isSuccess()).isTrue();

    assertThat(h.rowCount()).as("rows after the redelivery").isEqualTo(afterFirst);
    assertThat(h.inApp(h.account(s))).hasSize(1);
    assertThat(h.digestOf(h.account(s))).hasSize(1);

    assertThat(h.receive(new MatchGenerated("m", s, job, 70)).isSuccess()).isTrue();
    assertThat(h.inApp(h.account(s))).as("a new event id is a new notification").hasSize(2);
    assertThat(h.digestOf(h.account(s))).hasSize(2);
  }

  @Test
  @DisplayName(
      "T-BC15-A02 INV-BC15-01 redelivery of an event that creates an immediate email delivery creates no second delivery")
  void redeliveryOfImmediateEmail() {
    JobSeekerId s = h.seeker();
    EventEnvelope<JobSeekerRegistered> envelope =
        h.envelope(new JobSeekerRegistered(s, Language.AR, h.clock.instant()));

    h.deliver(envelope);
    h.deliver(envelope);

    assertThat(h.deliveriesOf(h.account(s))).hasSize(1);
    assertThat(h.inApp(h.account(s))).hasSize(1);
  }

  // ------------------------------------------------------------------ A03

  @Test
  @DisplayName(
      "T-BC15-A03 AC-BC15-01 JobSeekerRegistered: SEEKER_WELCOME in-app item and one PENDING EMAIL delivery (source LOOKUP), no SMS, no digest item; the contact is not read at dispatch time")
  void seekerWelcome() {
    JobSeekerId s = h.seeker();
    UserAccountId user = h.account(s);

    h.receiveOk(new JobSeekerRegistered(s, Language.AR, h.clock.instant()));

    assertThat(h.inApp(user)).hasSize(1);
    assertThat(h.inApp(user).get(0).type()).isEqualTo(NotificationType.SEEKER_WELCOME);
    assertThat(h.inApp(user).get(0).category()).isEqualTo(NotificationCategory.ACCOUNT);
    assertThat(h.deliveriesOf(user)).hasSize(1);
    Delivery email = h.onlyDelivery(user, NotificationType.SEEKER_WELCOME, Channel.EMAIL);
    assertThat(email.status()).isEqualTo(DeliveryStatus.PENDING);
    assertThat(email.contactSource()).isEqualTo(ContactSource.LOOKUP);
    assertThat(email.templateKey().value()).isEqualTo("seeker-welcome");
    assertThat(h.digestOf(user)).isEmpty();
    assertThat(h.contacts.callsFor(user)).as("contact data is read at send time only").isZero();
    assertThat(h.locks.lockCount(user)).as("RecipientLock first (plan rule 10)").isPositive();
  }

  @Test
  @DisplayName(
      "T-BC15-A03 OnboardingLevelCompleted: ONBOARDING_NUDGE with param level; JobSeekerReactivated: SEEKER_REACTIVATED with param byAdmin; ResumeParsed: CV_REVIEW_REQUESTED with param needsReviewCount; ResumeParsingFailed: CV_PARSING_FAILED without the reason; each as in-app item plus PENDING EMAIL delivery, no SMS")
  void profileEvents() {
    JobSeekerId s = h.seeker();
    UserAccountId user = h.account(s);

    h.receiveOk(new OnboardingLevelCompleted(s, 3));
    h.receiveOk(new JobSeekerReactivated(s, true, h.clock.instant()));
    h.receiveOk(
        new ResumeParsed(
            s, UUID.randomUUID(), UUID.randomUUID(), Language.EN, new TaxonomyVersion(1), 12, 4));
    h.receiveOk(
        new ResumeParsingFailed(s, UUID.randomUUID(), UUID.randomUUID(), "parser-secret-xyz"));

    InAppNotification nudge = h.inApp(user, NotificationType.ONBOARDING_NUDGE).get(0);
    assertThat(nudge.params()).containsEntry("level", "3");
    assertThat(nudge.category()).isEqualTo(NotificationCategory.PROFILE);
    assertThat(h.inApp(user, NotificationType.SEEKER_REACTIVATED).get(0).params())
        .containsEntry("byAdmin", "true");
    assertThat(h.inApp(user, NotificationType.CV_REVIEW_REQUESTED).get(0).params())
        .containsEntry("needsReviewCount", "4");
    InAppNotification failed = h.inApp(user, NotificationType.CV_PARSING_FAILED).get(0);
    assertThat(failed.params()).doesNotContainKey("reason");
    assertThat(failed.params().values()).noneMatch(v -> v.contains("parser-secret-xyz"));
    for (NotificationType type :
        List.of(
            NotificationType.ONBOARDING_NUDGE,
            NotificationType.SEEKER_REACTIVATED,
            NotificationType.CV_REVIEW_REQUESTED,
            NotificationType.CV_PARSING_FAILED)) {
      assertThat(h.inApp(user, type)).as("in-app " + type).hasSize(1);
      assertThat(h.deliveriesOf(user, type, Channel.EMAIL)).as("email " + type).hasSize(1);
      assertThat(h.deliveriesOf(user, type, Channel.SMS)).as("sms " + type).isEmpty();
    }
    h.deliveriesOf(user)
        .forEach(
            d -> assertThat(d.params().values()).noneMatch(v -> v.contains("parser-secret-xyz")));
  }

  @Test
  @DisplayName(
      "T-BC15-A03 BC15-Q09 JobSeekerDeactivated: SEEKER_DEACTIVATED with param byAdmin; the reason is a param only when byAdmin, and is cut to 500 characters (plan Q-BC15-P05: 500 stays, 501 is cut)")
  void deactivated() {
    JobSeekerId byAdmin = h.seeker();
    JobSeekerId byUser = h.seeker();
    JobSeekerId exact = h.seeker();
    JobSeekerId over = h.seeker();

    h.receiveOk(new JobSeekerDeactivated(byAdmin, "policy breach", true));
    h.receiveOk(new JobSeekerDeactivated(byUser, "i want a break", false));
    h.receiveOk(new JobSeekerDeactivated(exact, longText(500), true));
    h.receiveOk(new JobSeekerDeactivated(over, longText(501), true));

    InAppNotification admin =
        h.inApp(h.account(byAdmin), NotificationType.SEEKER_DEACTIVATED).get(0);
    assertThat(admin.params())
        .containsEntry("byAdmin", "true")
        .containsEntry("reason", "policy breach");
    InAppNotification user = h.inApp(h.account(byUser), NotificationType.SEEKER_DEACTIVATED).get(0);
    assertThat(user.params()).containsEntry("byAdmin", "false").doesNotContainKey("reason");
    assertThat(
            h.inApp(h.account(exact), NotificationType.SEEKER_DEACTIVATED)
                .get(0)
                .params()
                .get("reason"))
        .hasSize(500);
    assertThat(
            h.inApp(h.account(over), NotificationType.SEEKER_DEACTIVATED)
                .get(0)
                .params()
                .get("reason"))
        .hasSize(500);
    assertThat(
            h.deliveriesOf(h.account(byUser), NotificationType.SEEKER_DEACTIVATED, Channel.EMAIL))
        .hasSize(1);
  }

  // ------------------------------------------------------------------ A05

  @Test
  @DisplayName(
      "T-BC15-A05 AC-BC15-25 ApplicationStatusChanged with jobSeekerId S: APPLICATION_STATUS_CHANGED in-app item and EMAIL delivery with params oldStatus and newStatus")
  void statusChanged() {
    JobSeekerId s = h.seeker();
    JobPostingId job = h.employerJob(h.employer(1), "Accountant");
    UUID application = UUID.randomUUID();

    h.receiveOk(
        new ApplicationStatusChanged(
            application, "SUBMITTED", "VIEWED", s, job, h.newEmployerId()));

    UserAccountId user = h.account(s);
    InAppNotification item = h.inApp(user).get(0);
    assertThat(item.type()).isEqualTo(NotificationType.APPLICATION_STATUS_CHANGED);
    assertThat(item.category()).isEqualTo(NotificationCategory.APPLICATION);
    assertThat(item.params())
        .containsEntry("oldStatus", "SUBMITTED")
        .containsEntry("newStatus", "VIEWED")
        .containsEntry("applicationId", application.toString());
    assertThat(h.deliveriesOf(user, NotificationType.APPLICATION_STATUS_CHANGED, Channel.EMAIL))
        .hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC15-A05 AC-BC15-25 ApplicationStatusChanged with jobSeekerId null (purged application): nothing is created, the handler succeeds and no port is called")
  void statusChangedWithoutSeeker() {
    JobPostingId job = h.employerJob(h.employer(1), "Accountant");
    int before = h.rowCount();

    Result<Void> r =
        h.receive(
            new ApplicationStatusChanged(
                UUID.randomUUID(), "SUBMITTED", "CLOSED", null, job, h.newEmployerId()));

    assertThat(r.isSuccess()).isTrue();
    assertThat(h.rowCount()).isEqualTo(before);
    assertThat(h.jobs.calls()).isZero();
    assertThat(h.members.calls()).isZero();
    assertThat(h.contacts.totalCalls()).isZero();
  }

  // ------------------------------------------------------------------ A07

  private void savedSearch(JobSeekerId s, JobPostingId job, String delivery) {
    h.receiveOk(new SavedSearchMatched(s, UUID.randomUUID(), job, delivery));
  }

  @Test
  @DisplayName(
      "T-BC15-A07 AC-BC15-03 SavedSearchMatched(IMMEDIATE): one PENDING EMAIL delivery and no digest item; (DIGEST): one digest item and no EMAIL delivery")
  void savedSearchDelivery() {
    JobPostingId job = h.employerJob(h.employer(1), "Nurse");
    JobSeekerId immediate = h.seeker();
    JobSeekerId digest = h.seeker();

    savedSearch(immediate, job, "IMMEDIATE");
    savedSearch(digest, job, "DIGEST");

    UserAccountId i = h.account(immediate);
    UserAccountId d = h.account(digest);
    assertThat(h.deliveriesOf(i, NotificationType.SAVED_SEARCH_ALERT, Channel.EMAIL)).hasSize(1);
    assertThat(h.digestOf(i)).isEmpty();
    assertThat(h.deliveriesOf(d, NotificationType.SAVED_SEARCH_ALERT, Channel.EMAIL)).isEmpty();
    assertThat(h.digestOf(d)).hasSize(1);
    assertThat(h.digestOf(d).get(0).type()).isEqualTo(NotificationType.SAVED_SEARCH_ALERT);
    assertThat(h.inApp(i, NotificationType.SAVED_SEARCH_ALERT).get(0).params())
        .containsEntry("jobTitle", "Nurse")
        .containsEntry("jobPostingId", job.value().toString());
  }

  @Test
  @DisplayName(
      "T-BC15-U06 AC-BC15-03 the payload delivery decides: DIGEST wins over a stored IMMEDIATE preference, IMMEDIATE wins over a stored DIGEST preference")
  void payloadDeliveryWinsOverPreference() {
    JobPostingId job = h.employerJob(h.employer(1), "Nurse");
    JobSeekerId wantsImmediate = h.seeker();
    JobSeekerId wantsDigest = h.seeker();
    h.preference(
        h.account(wantsImmediate),
        NotificationType.SAVED_SEARCH_ALERT,
        true,
        true,
        EmailFrequency.IMMEDIATE);
    h.preference(
        h.account(wantsDigest),
        NotificationType.SAVED_SEARCH_ALERT,
        true,
        true,
        EmailFrequency.DIGEST);

    savedSearch(wantsImmediate, job, "DIGEST");
    savedSearch(wantsDigest, job, "IMMEDIATE");

    assertThat(h.digestOf(h.account(wantsImmediate))).hasSize(1);
    assertThat(
            h.deliveriesOf(
                h.account(wantsImmediate), NotificationType.SAVED_SEARCH_ALERT, Channel.EMAIL))
        .isEmpty();
    assertThat(h.digestOf(h.account(wantsDigest))).isEmpty();
    assertThat(
            h.deliveriesOf(
                h.account(wantsDigest), NotificationType.SAVED_SEARCH_ALERT, Channel.EMAIL))
        .hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC15-A07 Q-BC15-P16 a delivery value other than IMMEDIATE or DIGEST is treated as IMMEDIATE and the handler succeeds")
  void unknownDeliveryValueIsImmediate() {
    JobSeekerId s = h.seeker();
    JobPostingId job = h.employerJob(h.employer(1), "Nurse");

    Result<Void> r = h.receive(new SavedSearchMatched(s, UUID.randomUUID(), job, "HOURLY"));

    assertThat(r.isSuccess()).isTrue();
    assertThat(h.deliveriesOf(h.account(s), NotificationType.SAVED_SEARCH_ALERT, Channel.EMAIL))
        .hasSize(1);
    assertThat(h.digestOf(h.account(s))).isEmpty();
  }

  // ------------------------------------------------------------------ A08, AC-07, AC-08

  @Test
  @DisplayName(
      "T-BC15-A08 AC-BC15-04 WeeklyRecommendationsIssued: in-app item and EMAIL delivery with param count = number of recommendation ids; with email and in-app turned off nothing is created")
  void weeklyRecommendations() {
    JobSeekerId on = h.seeker();
    JobSeekerId off = h.seeker();
    h.preference(
        h.account(off),
        NotificationType.WEEKLY_RECOMMENDATIONS,
        false,
        false,
        EmailFrequency.IMMEDIATE);
    List<UUID> ids = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

    h.receiveOk(new WeeklyRecommendationsIssued(on, ids));
    int afterFirst = h.rowCount();
    h.receiveOk(new WeeklyRecommendationsIssued(off, ids));

    UserAccountId user = h.account(on);
    assertThat(h.inApp(user, NotificationType.WEEKLY_RECOMMENDATIONS).get(0).params())
        .containsEntry("count", "3");
    assertThat(h.deliveriesOf(user, NotificationType.WEEKLY_RECOMMENDATIONS, Channel.EMAIL))
        .hasSize(1);
    assertThat(h.rowCount())
        .as("nothing created for the user who turned it off")
        .isEqualTo(afterFirst);
    assertThat(h.inApp(h.account(off))).isEmpty();
    assertThat(h.deliveriesOf(h.account(off))).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC15-U02 AC-BC15-07 INV-BC15-04 a preference email=false keeps the in-app item and drops the email; in-app=false keeps the email and drops the in-app item")
  void channelPreferences() {
    JobSeekerId noEmail = h.seeker();
    JobSeekerId noInApp = h.seeker();
    h.preference(
        h.account(noEmail), NotificationType.SEEKER_WELCOME, false, true, EmailFrequency.IMMEDIATE);
    h.preference(
        h.account(noInApp), NotificationType.SEEKER_WELCOME, true, false, EmailFrequency.IMMEDIATE);

    h.receiveOk(new JobSeekerRegistered(noEmail, Language.AR, h.clock.instant()));
    h.receiveOk(new JobSeekerRegistered(noInApp, Language.AR, h.clock.instant()));

    assertThat(h.inApp(h.account(noEmail))).hasSize(1);
    assertThat(h.deliveriesOf(h.account(noEmail))).isEmpty();
    assertThat(h.inApp(h.account(noInApp))).isEmpty();
    assertThat(h.deliveriesOf(h.account(noInApp))).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC15-A08 AC-BC15-08 a stored frequency decides immediate versus digest: NEW_MATCH with preference IMMEDIATE creates an EMAIL delivery and no digest item")
  void frequencyPreference() {
    JobSeekerId s = h.seeker();
    h.preference(h.account(s), NotificationType.NEW_MATCH, true, true, EmailFrequency.IMMEDIATE);
    JobPostingId job = h.employerJob(h.employer(1), "Driver");

    h.receiveOk(new MatchGenerated("m", s, job, 55));

    assertThat(h.deliveriesOf(h.account(s), NotificationType.NEW_MATCH, Channel.EMAIL)).hasSize(1);
    assertThat(h.digestOf(h.account(s))).isEmpty();
  }

  // ------------------------------------------------------------------ A21 and the mandatory set

  @Test
  @DisplayName(
      "T-BC15-A21 AC-BC15-09 AC-BC15-25 AccountLocked(userAccountId U) with a stale preference email=false and in-app=false: EMAIL and SMS deliveries are created regardless, and no in-app item")
  void accountLocked() {
    UserAccountId u = h.newUser();
    h.contact(u, "locked@example.ps", true, NotificationHarness.MOBILE, true, Language.AR);
    h.preference(u, NotificationType.ACCOUNT_LOCKED_ALERT, false, false, EmailFrequency.IMMEDIATE);

    h.receiveOk(new AccountLocked(u, h.clock.instant()));

    assertThat(h.deliveriesOf(u, NotificationType.ACCOUNT_LOCKED_ALERT, Channel.EMAIL)).hasSize(1);
    assertThat(h.deliveriesOf(u, NotificationType.ACCOUNT_LOCKED_ALERT, Channel.SMS)).hasSize(1);
    assertThat(h.deliveriesOf(u)).hasSize(2);
    assertThat(h.inApp(u)).isEmpty();
    assertThat(h.digestOf(u)).isEmpty();
    assertThat(h.deliveriesOf(u).get(0).status()).isEqualTo(DeliveryStatus.PENDING);
    assertThat(h.locks.lockCount(u)).isPositive();
  }

  @Test
  @DisplayName(
      "T-BC15-A21 AC-BC15-25 the alert goes to the account in the field userAccountId as it is, employer users included (Q-BC15-P18), and a redelivery creates nothing")
  void accountLockedForAnyAccount() {
    UserAccountId employerUser = h.employer(1).members().get(0);
    EventEnvelope<AccountLocked> envelope =
        h.envelope(new AccountLocked(employerUser, h.clock.instant()));

    h.deliver(envelope);
    h.deliver(envelope);

    assertThat(h.deliveriesOf(employerUser)).hasSize(2);
  }

  @Test
  @DisplayName(
      "T-BC15-U17 AC-BC15-09 INV-BC15-03 a mandatory type ignores a stale preference email=false and in-app=false: JOB_SUSPENDED, EMPLOYER_VERIFICATION_REJECTED and EMPLOYER_VERIFICATION_REVOKED still create the in-app item and the EMAIL delivery for the employer member")
  void mandatoryEmployerTypesIgnorePreferences() {
    for (NotificationType type :
        List.of(
            NotificationType.JOB_SUSPENDED,
            NotificationType.EMPLOYER_VERIFICATION_REJECTED,
            NotificationType.EMPLOYER_VERIFICATION_REVOKED)) {
      NotificationHarness.Employer employer = h.employer(1);
      UserAccountId member = employer.members().get(0);
      h.preference(member, type, false, false, EmailFrequency.IMMEDIATE);
      switch (type) {
        case JOB_SUSPENDED ->
            h.receiveOk(
                new org.jobsite.jobposting.contracts.events.JobSuspended(
                    h.employerJob(employer, "Cook"),
                    org.jobsite.jobposting.contracts.events.JobSuspensionReason.POLICY_VIOLATION,
                    new org.jobsite.buildingblocks.sharedkernel.AdminId(UUID.randomUUID())));
        case EMPLOYER_VERIFICATION_REJECTED ->
            h.receiveOk(
                new org.jobsite.employer.contracts.events.EmployerVerificationRejected(
                    employer.id(), "blurry scan", h.clock.instant()));
        default ->
            h.receiveOk(
                new org.jobsite.employer.contracts.events.EmployerVerificationRevoked(
                    employer.id(), "forged", h.clock.instant()));
      }

      assertThat(h.inApp(member, type)).as("in-app " + type).hasSize(1);
      assertThat(h.deliveriesOf(member, type, Channel.EMAIL)).as("email " + type).hasSize(1);
    }
  }

  @Test
  @DisplayName(
      "T-BC15-U02 AC-BC15-09 a type outside the six mandatory ones obeys the preference: EMPLOYER_VERIFIED with email=false creates the in-app item only")
  void nonMandatoryEmployerTypeObeysPreference() {
    NotificationHarness.Employer employer = h.employer(1);
    UserAccountId member = employer.members().get(0);
    h.preference(member, NotificationType.EMPLOYER_VERIFIED, false, true, EmailFrequency.IMMEDIATE);

    h.receiveOk(
        new org.jobsite.employer.contracts.events.EmployerVerified(
            employer.id(), "AUTO", h.clock.instant()));

    assertThat(h.inApp(member, NotificationType.EMPLOYER_VERIFIED)).hasSize(1);
    assertThat(h.deliveriesOf(member)).isEmpty();
  }

  // ------------------------------------------------------------------ A32

  @Test
  @DisplayName(
      "T-BC15-A32 AC-BC15-08 with the daily limit 20: of 21 non-mandatory EMAIL dispatches to one user on one day the first 20 are IMMEDIATE deliveries and the 21st becomes a digest item; ACCOUNT_LOCKED_ALERT is never diverted")
  void dailyLimit() {
    JobSeekerId s = h.seeker();
    UserAccountId u = h.account(s);
    long deliveriesBefore = h.deliveriesOf(u).size();
    long digestBefore = h.digestOf(u).size();

    for (int level = 1; level <= 20; level++) {
      h.receiveOk(new OnboardingLevelCompleted(s, level));
    }
    assertThat(h.deliveriesOf(u, NotificationType.ONBOARDING_NUDGE, Channel.EMAIL))
        .as("the 20th is still immediate")
        .hasSize(20);
    assertThat(h.digestOf(u)).hasSize((int) digestBefore);

    h.receiveOk(new OnboardingLevelCompleted(s, 21));

    List<Delivery> emails = h.deliveriesOf(u, NotificationType.ONBOARDING_NUDGE, Channel.EMAIL);
    assertThat(emails).hasSize(20);
    assertThat(h.deliveriesOf(u).size() - deliveriesBefore).isEqualTo(20);
    assertThat(h.digestOf(u)).hasSize((int) digestBefore + 1);
    assertThat(h.digestOf(u).get(0).params()).containsEntry("level", "21");

    h.receiveOk(new AccountLocked(u, h.clock.instant()));

    assertThat(h.deliveriesOf(u, NotificationType.ACCOUNT_LOCKED_ALERT, Channel.EMAIL)).hasSize(1);
    assertThat(h.deliveriesOf(u, NotificationType.ACCOUNT_LOCKED_ALERT, Channel.SMS)).hasSize(1);
    assertThat(h.digestOf(u)).as("the alert is not diverted").hasSize((int) digestBefore + 1);
  }

  @Test
  @DisplayName(
      "T-BC15-A32 BC15-Q10 the limit counts the user's deliveries of the current day only: the next morning 20 more immediate deliveries are possible")
  void dailyLimitResetsWithTheDay() {
    JobSeekerId s = h.seeker();
    UserAccountId u = h.account(s);
    for (int level = 1; level <= 21; level++) {
      h.receiveOk(new OnboardingLevelCompleted(s, level));
    }
    long digestAfterDayOne = h.digestOf(u).size();
    h.clock.advance(Duration.ofDays(1));

    h.receiveOk(new OnboardingLevelCompleted(s, 22));

    assertThat(h.deliveriesOf(u, NotificationType.ONBOARDING_NUDGE, Channel.EMAIL)).hasSize(21);
    assertThat(h.digestOf(u)).hasSize((int) digestAfterDayOne);
  }

  // ------------------------------------------------------------------ job port behaviour

  @Test
  @DisplayName(
      "T-BC15-A01 Q-BC15-P08 an unknown job on MatchGenerated is not a failure: the in-app item is created with a localized fallback title")
  void unknownJobUsesFallbackTitle() {
    JobSeekerId s = h.seeker();

    Result<Void> r = h.receive(new MatchGenerated("m", s, h.newJob(), 61));

    assertThat(r.isSuccess()).isTrue();
    InAppNotification item = h.inApp(h.account(s)).get(0);
    assertThat(item.params().get("jobTitle")).isNotBlank();
    assertThat(h.digestOf(h.account(s))).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC15-A01 Foundations §6.3 a job reader outage on MatchGenerated returns a Failure of kind UNAVAILABLE (inbox retry) and leaves no row")
  void jobReaderOutageIsRetried() {
    JobSeekerId s = h.seeker();
    JobPostingId job = h.employerJob(h.employer(1), "Baker");
    h.jobs.unavailable(true);
    int before = h.rowCount();

    Result<Void> r = h.receive(new MatchGenerated("m", s, job, 90));

    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
    assertThat(h.rowCount()).isEqualTo(before);

    h.jobs.unavailable(false);
    assertThat(h.receive(new MatchGenerated("m", s, job, 90)).isSuccess()).isTrue();
    assertThat(h.inApp(h.account(s))).hasSize(1);
  }
}
