package org.jobsite.jobseekerprofile.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeDocumentStore.PDF;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.EMAIL;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.MOBILE;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.T0;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertSuccess;

import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.jobseekerprofile.acceptance.support.Codes;
import org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness;
import org.jobsite.jobseekerprofile.application.command.AddSupplementaryDocumentCommand;
import org.jobsite.jobseekerprofile.application.command.DeactivateJobSeekerCommand;
import org.jobsite.jobseekerprofile.application.command.EnablePublicProfileLinkCommand;
import org.jobsite.jobseekerprofile.application.command.IssueSupplementaryDocumentUrlCommand;
import org.jobsite.jobseekerprofile.application.command.ReactivateJobSeekerCommand;
import org.jobsite.jobseekerprofile.application.command.RequestAccountDeletionCommand;
import org.jobsite.jobseekerprofile.application.query.ExportMyDataQuery;
import org.jobsite.jobseekerprofile.application.query.GetCandidateProfileQuery;
import org.jobsite.jobseekerprofile.application.query.GetPublicProfileQuery;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerDeactivated;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;
import org.jobsite.jobseekerprofile.domain.model.AccountStatus;
import org.jobsite.jobseekerprofile.domain.model.PublicField;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S6 — deactivation, reactivation (self and admin via {@code JobSeekerAdminCommands}), data
 * export and the deletion request (US-16 AC1/AC2/AC4, US-52; INV-BC04-07, -14, -18; AccountDeletion
 * step 1, Owned).
 */
@Tag("BC-04")
class AccountLifecycleAcceptanceTest {

  private static final AdminId ADMIN = AdminId.forUserAccount(TestActors.ADMIN_ACCOUNT);

  private final JobSeekerProfileHarness jsp = new JobSeekerProfileHarness();

  private JobSeekerId activeSeeker() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.events.clear();
    return id;
  }

  private Result<Void> selfDeactivate(JobSeekerId id, boolean confirmed) {
    return jsp.bus.send(new DeactivateJobSeekerCommand(id, "taking a break", false, confirmed));
  }

  @Test
  @DisplayName(
      "T-BC04-A11 AC-BC04-35 an ACTIVE seeker requests deletion (confirmed=true): DELETION_REQUESTED and one #8 with requestedAt = now")
  void requestDeletion() {
    JobSeekerId id = activeSeeker();

    assertSuccess(jsp.bus.send(new RequestAccountDeletionCommand(id, true)));

    assertThat(jsp.profile(id).accountStatus()).isEqualTo(AccountStatus.DELETION_REQUESTED);
    assertThat(jsp.events.events()).containsExactly(new AccountDeletionRequested(id, T0));
  }

  @Test
  @DisplayName(
      "AC-BC04-33 INV-BC04-14 deletion and deactivation need confirmed=true: otherwise _NOT_CONFIRMED (VALIDATION), status unchanged, no event")
  void confirmationRequired() {
    JobSeekerId id = activeSeeker();

    assertFailure(
        jsp.bus.send(new RequestAccountDeletionCommand(id, false)),
        Codes.NOT_CONFIRMED,
        ErrorKind.VALIDATION);
    assertFailure(selfDeactivate(id, false), Codes.NOT_CONFIRMED, ErrorKind.VALIDATION);

    assertThat(jsp.profile(id).accountStatus()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "package §5.1.a a DEACTIVATED seeker may request deletion; a second request → _INVALID_TRANSITION; a PENDING_ACTIVATION seeker → _INVALID_TRANSITION")
  void deletionTransitions() {
    JobSeekerId id = activeSeeker();
    assertSuccess(selfDeactivate(id, true));

    assertSuccess(jsp.requestDeletion(id));
    assertFailure(jsp.requestDeletion(id), Codes.INVALID_TRANSITION, ErrorKind.INVALID_STATE);

    JobSeekerId pending = jsp.givenRegistered("p@example.ps", "+970599000555");
    assertFailure(jsp.requestDeletion(pending), Codes.INVALID_TRANSITION);
  }

  @Test
  @DisplayName(
      "AC-BC04-34 INV-BC04-07 self-deactivation publishes #9(byAdmin=false); the public link, the employer read and documents become invisible to others")
  void deactivation() {
    JobSeekerId id = activeSeeker();
    String token =
        assertSuccess(
                jsp.bus.send(new EnablePublicProfileLinkCommand(id, Set.of(PublicField.NAME))))
            .token();
    DocumentId doc =
        assertSuccess(
            jsp.bus.send(
                new AddSupplementaryDocumentCommand(
                    id, "cert", PDF, 10, new ByteArrayInputStream(new byte[10]))));
    var recruiter =
        TestActors.employerRecruiter(
            new UserAccountId(UUID.fromString("00000000-0000-4000-a000-0000000e0e01")));

    assertSuccess(selfDeactivate(id, true));

    assertThat(jsp.events.eventsOfType(JobSeekerDeactivated.class))
        .containsExactly(new JobSeekerDeactivated(id, "taking a break", false));
    assertThat(jsp.profile(id).accountStatus()).isEqualTo(AccountStatus.DEACTIVATED);
    assertFailure(jsp.bus.ask(new GetPublicProfileQuery(token)), Codes.PUBLIC_LINK_NOT_FOUND);
    assertFailure(
        jsp.bus.ask(new GetCandidateProfileQuery(id, recruiter)), Codes.PROFILE_NOT_VISIBLE);
    assertFailure(
        jsp.bus.send(new IssueSupplementaryDocumentUrlCommand(id, doc, recruiter)),
        Codes.NOT_VISIBLE);
  }

  @Test
  @DisplayName(
      "AC-BC04-34 AC-BC04-44 INV-BC04-18 a self-deactivated seeker reactivates: ACTIVE and #48(byAdmin=false, reactivatedAt=now)")
  void selfReactivation() {
    JobSeekerId id = activeSeeker();
    assertSuccess(selfDeactivate(id, true));
    jsp.clock.advance(Duration.ofDays(2));
    jsp.events.clear();

    assertSuccess(jsp.bus.send(new ReactivateJobSeekerCommand(id, false)));

    assertThat(jsp.profile(id).accountStatus()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(jsp.events.events())
        .containsExactly(new JobSeekerReactivated(id, false, T0.plus(Duration.ofDays(2))));
  }

  @Test
  @DisplayName(
      "package §5.1.a reactivating an ACTIVE seeker → _INVALID_TRANSITION (INVALID_STATE), no event")
  void reactivateActive() {
    JobSeekerId id = activeSeeker();

    assertFailure(
        jsp.bus.send(new ReactivateJobSeekerCommand(id, false)),
        Codes.INVALID_TRANSITION,
        ErrorKind.INVALID_STATE);
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC04-A18 JobSeekerAdminCommands.deactivate(id, reason=\"spam\", adminId) publishes #9(byAdmin=true, reason=\"spam\")")
  void adminDeactivation() {
    JobSeekerId id = activeSeeker();

    assertSuccess(jsp.adminCommands.deactivate(id, "spam", ADMIN));

    assertThat(jsp.events.events()).containsExactly(new JobSeekerDeactivated(id, "spam", true));
    assertThat(jsp.profile(id).accountStatus()).isEqualTo(AccountStatus.DEACTIVATED);
  }

  @Test
  @DisplayName("package §10 an admin deactivation without a reason → _REASON_REQUIRED (VALIDATION)")
  void adminReasonRequired() {
    JobSeekerId id = activeSeeker();

    assertFailure(
        jsp.adminCommands.deactivate(id, " ", ADMIN), Codes.REASON_REQUIRED, ErrorKind.VALIDATION);
    assertThat(jsp.profile(id).accountStatus()).isEqualTo(AccountStatus.ACTIVE);
  }

  @Test
  @DisplayName(
      "T-BC04-A24 AC-BC04-44 an admin-deactivated seeker: self-reactivation → _ADMIN_DEACTIVATED (INVALID_STATE); JobSeekerAdminCommands.reactivate → ACTIVE and #48(byAdmin=true)")
  void adminReactivation() {
    JobSeekerId id = activeSeeker();
    assertSuccess(jsp.adminCommands.deactivate(id, "spam", ADMIN));
    jsp.events.clear();

    assertFailure(
        jsp.bus.send(new ReactivateJobSeekerCommand(id, false)),
        Codes.ADMIN_DEACTIVATED,
        ErrorKind.INVALID_STATE);
    assertThat(jsp.events.events()).isEmpty();

    assertSuccess(jsp.adminCommands.reactivate(id, ADMIN));

    assertThat(jsp.profile(id).accountStatus()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(jsp.events.events()).containsExactly(new JobSeekerReactivated(id, true, T0));
  }

  @Test
  @DisplayName(
      "AC-BC04-36 G-HQ-02 ExportMyData returns the seeker's own data (incl. contact and gender) while ACTIVE, DEACTIVATED and DELETION_REQUESTED")
  void exportUntilDeleted() {
    JobSeekerId id = activeSeeker();

    var active = assertSuccess(jsp.bus.ask(new ExportMyDataQuery(id)));
    assertThat(active.jobSeekerId()).isEqualTo(id);
    assertThat(String.valueOf(active.email())).isEqualTo(EMAIL);
    assertThat(String.valueOf(active.mobile())).isEqualTo(MOBILE);
    assertThat(String.valueOf(active.gender())).isEqualTo("FEMALE");

    assertSuccess(selfDeactivate(id, true));
    assertSuccess(jsp.bus.ask(new ExportMyDataQuery(id)));
    assertSuccess(jsp.requestDeletion(id));
    assertSuccess(jsp.bus.ask(new ExportMyDataQuery(id)));
  }

  @Test
  @DisplayName(
      "AC-BC04-36 ExportMyData after DELETED (reached through the deletion saga) and for a PENDING_ACTIVATION seeker → _INVALID_TRANSITION (409)")
  void exportRejected() {
    JobSeekerId id = activeSeeker();
    jsp.givenDeleted(id);
    JobSeekerId pending = jsp.givenRegistered("p@example.ps", "+970599000555");

    assertFailure(
        jsp.bus.ask(new ExportMyDataQuery(id)), Codes.INVALID_TRANSITION, ErrorKind.INVALID_STATE);
    assertFailure(jsp.bus.ask(new ExportMyDataQuery(pending)), Codes.INVALID_TRANSITION);
  }
}
