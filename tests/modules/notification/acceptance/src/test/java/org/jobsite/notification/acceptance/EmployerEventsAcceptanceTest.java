package org.jobsite.notification.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jobsite.applicationtracking.contracts.events.JobApplied;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.contracts.events.EmployerDeactivated;
import org.jobsite.employer.contracts.events.EmployerReactivated;
import org.jobsite.employer.contracts.events.EmployerRegistered;
import org.jobsite.employer.contracts.events.EmployerVerificationFailed;
import org.jobsite.employer.contracts.events.EmployerVerificationRejected;
import org.jobsite.employer.contracts.events.EmployerVerificationRevoked;
import org.jobsite.employer.contracts.events.EmployerVerified;
import org.jobsite.jobposting.contracts.events.JobDeadlineExtended;
import org.jobsite.jobposting.contracts.events.JobExpired;
import org.jobsite.jobposting.contracts.events.JobSuspended;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;
import org.jobsite.matching.contracts.events.ShortlistGenerated;
import org.jobsite.notification.acceptance.support.NotificationHarness;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.DeliveryStatus;
import org.jobsite.notification.domain.model.InAppNotification;
import org.jobsite.notification.domain.model.NotificationCategory;
import org.jobsite.notification.domain.model.NotificationType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S3: the events addressed to employers and to the owner of a job (#15, #19, #21a, #21b,
 * #21d, #24, #26, #28, #40, #49, #50, #51) and the seeker-addressed #48 of A29: recipient
 * resolution through the membership and job ports, the reason texts, and the failure mapping.
 */
class EmployerEventsAcceptanceTest {

  private static final AdminId MODERATOR =
      new AdminId(UUID.fromString("00000000-0000-4000-a000-00000000ad15"));

  private NotificationHarness h;

  @BeforeEach
  void setUp() {
    h = new NotificationHarness();
  }

  private void assertEmailAndInApp(UserAccountId user, NotificationType type) {
    assertThat(h.inApp(user, type)).as("in-app %s for %s", type, user).hasSize(1);
    assertThat(h.deliveriesOf(user, type, Channel.EMAIL))
        .as("email %s for %s", type, user)
        .hasSize(1);
    assertThat(h.deliveriesOf(user, type, Channel.SMS)).as("sms %s for %s", type, user).isEmpty();
    assertThat(h.digestOf(user)).as("digest of %s", user).isEmpty();
  }

  // ------------------------------------------------------------------ A04

  @Test
  @DisplayName(
      "T-BC15-A04 AC-BC15-01 JobApplied with employerId E and members [O, R]: APPLICATION_CONFIRMATION (email + in-app) for the seeker and NEW_APPLICATION (email + in-app) for O and R, nothing crossed over; employer members are not locked (plan rule 10)")
  void jobApplied() {
    NotificationHarness.Employer employer = h.employer(2);
    UserAccountId owner = employer.members().get(0);
    UserAccountId recruiter = employer.members().get(1);
    JobSeekerId s = h.seeker();
    JobPostingId job = h.employerJob(employer, "Electrician");
    UUID application = UUID.randomUUID();

    Result<Void> r = h.receive(new JobApplied(application, s, job, employer.id()));

    assertThat(r.isSuccess()).isTrue();
    UserAccountId seeker = h.account(s);
    assertEmailAndInApp(seeker, NotificationType.APPLICATION_CONFIRMATION);
    assertThat(h.inApp(seeker, NotificationType.NEW_APPLICATION)).isEmpty();
    assertThat(h.deliveriesOf(seeker)).hasSize(1);
    InAppNotification confirmation = h.inApp(seeker).get(0);
    assertThat(confirmation.category()).isEqualTo(NotificationCategory.APPLICATION);
    assertThat(confirmation.params())
        .containsEntry("applicationId", application.toString())
        .containsEntry("jobTitle", "Electrician");
    for (UserAccountId member : List.of(owner, recruiter)) {
      assertEmailAndInApp(member, NotificationType.NEW_APPLICATION);
      assertThat(h.inApp(member, NotificationType.APPLICATION_CONFIRMATION)).isEmpty();
      assertThat(h.inApp(member, NotificationType.NEW_APPLICATION).get(0).params())
          .containsEntry("applicationId", application.toString());
      assertThat(h.locks.lockCount(member)).isZero();
    }
  }

  @Test
  @DisplayName(
      "T-BC15-A04 Foundations §6.3 JobApplied is one inbox transaction: a membership outage returns a Failure of kind UNAVAILABLE and the seeker's confirmation is not kept either; the retry creates both")
  void jobAppliedIsAtomic() {
    NotificationHarness.Employer employer = h.employer(1);
    JobSeekerId s = h.seeker();
    JobPostingId job = h.employerJob(employer, "Electrician");
    var envelope = h.envelope(new JobApplied(UUID.randomUUID(), s, job, employer.id()));
    h.members.unavailable(true);
    int before = h.rowCount();

    Result<Void> r = h.deliver(envelope);

    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
    assertThat(h.rowCount()).isEqualTo(before);

    h.members.unavailable(false);
    assertThat(h.deliver(envelope).isSuccess()).isTrue();
    assertThat(h.inApp(h.account(s), NotificationType.APPLICATION_CONFIRMATION)).hasSize(1);
    assertThat(h.inApp(employer.members().get(0), NotificationType.NEW_APPLICATION)).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC15-A04 Q-BC15-P08 an employer without members: the seeker still gets the confirmation, nobody else is notified and the handler succeeds")
  void jobAppliedWithoutMembers() {
    NotificationHarness.Employer employer = h.employer(0);
    JobSeekerId s = h.seeker();
    JobPostingId job = h.employerJob(employer, "Electrician");

    Result<Void> r = h.receive(new JobApplied(UUID.randomUUID(), s, job, employer.id()));

    assertThat(r.isSuccess()).isTrue();
    assertEmailAndInApp(h.account(s), NotificationType.APPLICATION_CONFIRMATION);
    assertThat(h.inApps.size()).isEqualTo(1);
    assertThat(h.deliveries.size()).isEqualTo(1);
    assertThat(h.digests.size()).isZero();
  }

  // ------------------------------------------------------------------ A06

  @Test
  @DisplayName(
      "T-BC15-A06 AC-BC15-24 JobExpired(J) of an employer job with members [O]: JOB_EXPIRED_RENEWAL_OFFER (email + in-app) for O only")
  void jobExpired() {
    NotificationHarness.Employer employer = h.employer(1);
    UserAccountId owner = employer.members().get(0);
    JobPostingId job = h.employerJob(employer, "Plumber");
    JobSeekerId bystander = h.seeker();

    Result<Void> r = h.receive(new JobExpired(job, h.clock.instant()));

    assertThat(r.isSuccess()).isTrue();
    assertEmailAndInApp(owner, NotificationType.JOB_EXPIRED_RENEWAL_OFFER);
    assertThat(h.inApp(owner).get(0).category()).isEqualTo(NotificationCategory.JOB);
    assertThat(h.inApp(owner).get(0).params())
        .containsEntry("jobTitle", "Plumber")
        .containsEntry("jobPostingId", job.value().toString());
    assertThat(h.inApp(h.account(bystander))).isEmpty();
    assertThat(h.inApps.size()).isEqualTo(1);
  }

  @Test
  @DisplayName(
      "T-BC15-A06 JobExpired of a partner job (no employer), of an unknown job, and of a job whose employer has no members: nothing is created and the handler succeeds (Q-BC15-P08)")
  void jobExpiredWithoutRecipients() {
    JobPostingId partner = h.partnerJob("Partner job");
    JobPostingId unknown = h.newJob();
    JobPostingId memberless = h.employerJob(h.employer(0), "Empty employer");
    int before = h.rowCount();

    assertThat(h.receive(new JobExpired(partner, h.clock.instant())).isSuccess()).isTrue();
    assertThat(h.receive(new JobExpired(unknown, h.clock.instant())).isSuccess()).isTrue();
    assertThat(h.receive(new JobExpired(memberless, h.clock.instant())).isSuccess()).isTrue();

    assertThat(h.rowCount()).isEqualTo(before);
  }

  @Test
  @DisplayName(
      "T-BC15-A06 Foundations §6.3 JobExpired while the job reader or the membership reader is UNAVAILABLE: a Failure of kind UNAVAILABLE (inbox retry) and no row")
  void jobExpiredOutages() {
    NotificationHarness.Employer employer = h.employer(1);
    JobPostingId job = h.employerJob(employer, "Plumber");
    int before = h.rowCount();

    h.jobs.unavailable(true);
    Result<Void> jobsDown = h.receive(new JobExpired(job, h.clock.instant()));
    h.jobs.unavailable(false);
    h.members.unavailable(true);
    Result<Void> membersDown = h.receive(new JobExpired(job, h.clock.instant()));

    assertThat(jobsDown.isFailure()).isTrue();
    assertThat(jobsDown.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
    assertThat(membersDown.isFailure()).isTrue();
    assertThat(membersDown.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
    assertThat(h.rowCount()).isEqualTo(before);
  }

  // ------------------------------------------------------------------ A28, A29

  @Test
  @DisplayName(
      "T-BC15-A28 AC-BC15-23 EmployerVerificationRejected(E, \"documents unreadable\") with members [O]: EMPLOYER_VERIFICATION_REJECTED email and in-app for O with param reason, and the email the gateway receives contains the reason")
  void verificationRejected() {
    NotificationHarness.Employer employer = h.employer(1);
    UserAccountId owner = employer.members().get(0);

    h.receiveOk(
        new EmployerVerificationRejected(employer.id(), "documents unreadable", h.clock.instant()));

    assertEmailAndInApp(owner, NotificationType.EMPLOYER_VERIFICATION_REJECTED);
    assertThat(h.inApp(owner).get(0).category()).isEqualTo(NotificationCategory.VERIFICATION);
    assertThat(h.inApp(owner).get(0).params()).containsEntry("reason", "documents unreadable");
    h.runWorker();
    assertThat(h.gateway.calls()).isEqualTo(1);
    assertThat(h.gateway.last().body()).contains("documents unreadable");
    assertThat(h.gateway.last().address()).isEqualTo(h.emailOf(owner));
  }

  @Test
  @DisplayName(
      "T-BC15-U13 AC-BC15-23 an officer reason with markup is escaped in the email body: no raw tag reaches the gateway; the in-app item is created with the reason param cut to 500 characters")
  void reasonIsEscapedInEmail() {
    NotificationHarness.Employer employer = h.employer(1);
    UserAccountId owner = employer.members().get(0);

    h.receiveOk(
        new EmployerVerificationRejected(
            employer.id(), "<b>bad</b> scan " + "y".repeat(600), h.clock.instant()));
    h.runWorker();

    assertThat(h.gateway.last().body()).doesNotContain("<b>").doesNotContain("</b>");
    assertThat(h.inApp(owner).get(0).params().get("reason")).hasSize(500);
  }

  @Test
  @DisplayName(
      "T-BC15-A29 AC-BC15-23 EmployerVerificationRevoked(E, reason): EMPLOYER_VERIFICATION_REVOKED with the reason for every member, email + in-app each, no SMS")
  void verificationRevoked() {
    NotificationHarness.Employer employer = h.employer(2);

    h.receiveOk(new EmployerVerificationRevoked(employer.id(), "fake licence", h.clock.instant()));

    for (UserAccountId member : employer.members()) {
      assertEmailAndInApp(member, NotificationType.EMPLOYER_VERIFICATION_REVOKED);
      assertThat(h.inApp(member).get(0).params()).containsEntry("reason", "fake licence");
    }
  }

  @Test
  @DisplayName(
      "T-BC15-A29 AC-BC15-24 EmployerReactivated(E): EMPLOYER_REACTIVATED for every member of E, email + in-app each, no SMS")
  void employerReactivated() {
    NotificationHarness.Employer employer = h.employer(2);

    h.receiveOk(new EmployerReactivated(employer.id(), h.clock.instant()));

    for (UserAccountId member : employer.members()) {
      assertEmailAndInApp(member, NotificationType.EMPLOYER_REACTIVATED);
    }
  }

  @Test
  @DisplayName(
      "T-BC15-A29 AC-BC15-24 JobSeekerReactivated(S, byAdmin=true): SEEKER_REACTIVATED for S with byAdmin true, email + in-app, no SMS")
  void seekerReactivated() {
    JobSeekerId s = h.seeker();

    h.receiveOk(new JobSeekerReactivated(s, true, h.clock.instant()));

    assertEmailAndInApp(h.account(s), NotificationType.SEEKER_REACTIVATED);
    assertThat(h.inApp(h.account(s)).get(0).params()).containsEntry("byAdmin", "true");
  }

  @Test
  @DisplayName(
      "T-BC15-A29 AC-BC15-01 AC-BC15-23 employer events reach every member with email + in-app: EmployerRegistered (EMPLOYER_WELCOME), EmployerVerified (EMPLOYER_VERIFIED), EmployerVerificationFailed (EMPLOYER_VERIFICATION_PENDING, reason not stored), EmployerDeactivated (EMPLOYER_DEACTIVATED with reason)")
  void employerMemberEvents() {
    NotificationHarness.Employer employer = h.employer(2);

    h.receiveOk(new EmployerRegistered(employer.id(), h.clock.instant()));
    h.receiveOk(new EmployerVerified(employer.id(), "AUTO", h.clock.instant()));
    h.receiveOk(new EmployerVerificationFailed(employer.id(), "registry-secret-77"));
    h.receiveOk(new EmployerDeactivated(employer.id(), "unpaid invoice"));

    for (UserAccountId member : employer.members()) {
      assertEmailAndInApp(member, NotificationType.EMPLOYER_WELCOME);
      assertEmailAndInApp(member, NotificationType.EMPLOYER_VERIFIED);
      assertEmailAndInApp(member, NotificationType.EMPLOYER_VERIFICATION_PENDING);
      assertEmailAndInApp(member, NotificationType.EMPLOYER_DEACTIVATED);
      assertThat(h.inApp(member, NotificationType.EMPLOYER_DEACTIVATED).get(0).params())
          .containsEntry("reason", "unpaid invoice");
      assertThat(h.inApp(member, NotificationType.EMPLOYER_VERIFICATION_PENDING).get(0).params())
          .doesNotContainKey("reason");
      h.deliveriesOf(member, NotificationType.EMPLOYER_VERIFICATION_PENDING, Channel.EMAIL)
          .forEach(d ->
              assertThat(d.params().values()).noneMatch(v -> v.contains("registry-secret-77")));
      assertThat(
              h.inApp(member, NotificationType.EMPLOYER_VERIFICATION_PENDING)
                  .get(0)
                  .params()
                  .values())
          .noneMatch(v -> v.contains("registry-secret-77"));
    }
  }

  @Test
  @DisplayName(
      "T-BC15-A01 AC-BC15-01 ShortlistGenerated: SHORTLIST_READY with params candidateCount and jobTitle for the members of the employer named in the event")
  void shortlistReady() {
    NotificationHarness.Employer employer = h.employer(2);
    JobPostingId job = h.employerJob(employer, "Surveyor");

    h.receiveOk(new ShortlistGenerated(UUID.randomUUID(), job, employer.id(), 5));

    for (UserAccountId member : employer.members()) {
      assertEmailAndInApp(member, NotificationType.SHORTLIST_READY);
      assertThat(h.inApp(member).get(0).params())
          .containsEntry("candidateCount", "5")
          .containsEntry("jobTitle", "Surveyor")
          .containsEntry("jobPostingId", job.value().toString());
    }
  }

  // ------------------------------------------------------------------ #28

  @Test
  @DisplayName(
      "T-BC15-A29 Q-BC15-P06 JobSuspended: JOB_SUSPENDED for the job's members; the stored param reason is the code, and the email shows a text per code (six distinct texts, none of them the code)")
  void jobSuspendedShowsReasonText() {
    Set<String> bodies = new HashSet<>();
    for (JobSuspensionReason code : JobSuspensionReason.values()) {
      NotificationHarness.Employer employer = h.employer(1);
      UserAccountId owner = employer.members().get(0);
      JobPostingId job = h.employerJob(employer, "Cook");

      h.receiveOk(new JobSuspended(job, code, MODERATOR));
      h.runWorker();

      assertEmailAndInApp(owner, NotificationType.JOB_SUSPENDED);
      assertThat(h.inApp(owner).get(0).category()).isEqualTo(NotificationCategory.MODERATION);
      assertThat(h.inApp(owner).get(0).params()).containsEntry("reason", code.name());
      assertThat(h.inApp(owner).get(0).params().values())
          .noneMatch(v -> v.contains(MODERATOR.value().toString()));
      String body = h.gateway.last().body();
      assertThat(body).as("body for %s", code).doesNotContain(code.name());
      bodies.add(body);
    }
    assertThat(bodies).as("one text per reason code").hasSize(JobSuspensionReason.values().length);
  }

  // ------------------------------------------------------------------ A30, A31

  @Test
  @DisplayName(
      "T-BC15-A30 AC-BC15-01 JobDeadlineExtended(J): the handler succeeds (inbox row processed) and no notification row is created; no port is called")
  void deadlineExtendedIsAcknowledgedOnly() {
    NotificationHarness.Employer employer = h.employer(1);
    JobPostingId job = h.employerJob(employer, "Painter");
    int before = h.rowCount();

    Result<Void> r = h.receive(new JobDeadlineExtended(job, LocalDate.parse("2027-01-31")));

    assertThat(r.isSuccess()).isTrue();
    assertThat(h.rowCount()).isEqualTo(before);
    assertThat(h.jobs.calls()).isZero();
    assertThat(h.members.calls()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC15-A31 AC-BC15-01 EmployerVerified for an employer whose member list is empty: nothing is created and the handler succeeds")
  void employerWithoutMembers() {
    NotificationHarness.Employer employer = h.employer(0);
    int before = h.rowCount();

    Result<Void> r = h.receive(new EmployerVerified(employer.id(), "AUTO", h.clock.instant()));

    assertThat(r.isSuccess()).isTrue();
    assertThat(h.rowCount()).isEqualTo(before);
    assertThat(h.deliveries.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC15-A31 Foundations §6.3 EmployerVerified while the membership reader is UNAVAILABLE: a Failure of kind UNAVAILABLE and no row; a redelivery after recovery creates the items")
  void membershipOutageOnEmployerEvent() {
    NotificationHarness.Employer employer = h.employer(1);
    var envelope = h.envelope(new EmployerVerified(employer.id(), "AUTO", h.clock.instant()));
    h.members.unavailable(true);

    Result<Void> down = h.deliver(envelope);
    h.members.unavailable(false);
    Result<Void> up = h.deliver(envelope);

    assertThat(down.isFailure()).isTrue();
    assertThat(down.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
    assertThat(up.isSuccess()).isTrue();
    assertEmailAndInApp(employer.members().get(0), NotificationType.EMPLOYER_VERIFIED);
    assertThat(h.deliveriesOf(employer.members().get(0)).get(0).status())
        .isEqualTo(DeliveryStatus.PENDING);
  }
}
