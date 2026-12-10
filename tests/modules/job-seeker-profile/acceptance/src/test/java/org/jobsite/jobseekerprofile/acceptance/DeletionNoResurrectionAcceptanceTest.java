package org.jobsite.jobseekerprofile.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.JAVA;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.SQL;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertSuccess;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.describe;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.jobseekerprofile.acceptance.support.Codes;
import org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness;
import org.jobsite.jobseekerprofile.acceptance.support.Sections;
import org.jobsite.jobseekerprofile.application.command.AddSupplementaryDocumentCommand;
import org.jobsite.jobseekerprofile.application.command.ChangeBehaviorConsentCommand;
import org.jobsite.jobseekerprofile.application.command.ChangeProfileVisibilityCommand;
import org.jobsite.jobseekerprofile.application.command.DeactivateJobSeekerCommand;
import org.jobsite.jobseekerprofile.application.command.EnablePublicProfileLinkCommand;
import org.jobsite.jobseekerprofile.application.command.ReactivateJobSeekerCommand;
import org.jobsite.jobseekerprofile.domain.model.AccountStatus;
import org.jobsite.jobseekerprofile.domain.model.ExtractedField;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.ProfileSection;
import org.jobsite.jobseekerprofile.domain.model.ProfileVisibility;
import org.jobsite.jobseekerprofile.domain.model.PublicField;
import org.jobsite.jobseekerprofile.domain.model.ResumeId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Slices S6/S7 — no resurrection after the deletion request (Saga §2.5, NFR-37; package §5.1.a:
 * every transition not in the diagram is {@code _INVALID_TRANSITION}; Q-BC04-PL-08). For a seeker
 * in DELETION_REQUESTED and in DELETED, every write command is rejected and every late inbound
 * event (#45, #10, #11) is a no-op: the account status does not change, no event is published, and
 * a DELETED seeker's personal data stays empty.
 */
@Tag("BC-04")
class DeletionNoResurrectionAcceptanceTest {

  enum Stage {
    DELETION_REQUESTED,
    DELETED
  }

  private static final AdminId ADMIN = AdminId.forUserAccount(TestActors.ADMIN_ACCOUNT);
  private static final UUID LATE_PARSE = UUID.fromString("00000000-0000-4000-a000-0000000000c1");

  private final JobSeekerProfileHarness jsp = new JobSeekerProfileHarness();
  private ResumeId resume;

  /** Active seeker with a skill and a current resume, then brought to {@code stage}. */
  private JobSeekerId seekerIn(Stage stage) {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenSection(id, ProfileSection.SKILLS, Sections.skills(JAVA));
    resume = jsp.givenResume(id, "cv.pdf");
    if (stage == Stage.DELETION_REQUESTED) {
      assertSuccess(jsp.requestDeletion(id));
    } else {
      jsp.givenDeleted(id);
    }
    jsp.events.clear();
    return id;
  }

  private void assertUnchanged(JobSeekerId id, Stage stage) {
    JobSeeker s = jsp.seekers.get(id);
    assertThat(s.accountStatus()).isEqualTo(AccountStatus.valueOf(stage.name()));
    assertThat(jsp.events.events()).as("no event after the deletion request").isEmpty();
    assertThat(s.pendingSuggestions()).isEmpty();
    assertThat(s.publicProfileLink()).isNull();
    if (stage == Stage.DELETED) {
      assertThat(s.name()).isNull();
      assertThat(s.contact()).isNull();
      assertThat(s.gender()).isNull();
      assertThat(s.skillEntries()).isEmpty();
      assertThat(s.supplementaryDocuments()).isEmpty();
      assertThat(s.currentResume()).isNull();
    }
  }

  /** Rejected as a state error; the package names no state code for this command here. */
  private static void assertStateRejected(Result<?> result) {
    assertThat(result.isFailure())
        .as("expected a state rejection, was %s", describe(result))
        .isTrue();
    assertThat(result.error().kind()).isEqualTo(ErrorKind.INVALID_STATE);
    assertThat(result.error().code()).isIn(Codes.INVALID_TRANSITION, Codes.NOT_ACTIVATED);
  }

  @ParameterizedTest
  @EnumSource(Stage.class)
  @DisplayName(
      "Saga §2.5 package §5.1.a self ReactivateJobSeeker and JobSeekerAdminCommands.reactivate → _INVALID_TRANSITION (INVALID_STATE), no #48")
  void reactivateRejected(Stage stage) {
    JobSeekerId id = seekerIn(stage);

    assertFailure(
        jsp.bus.send(new ReactivateJobSeekerCommand(id, false)),
        Codes.INVALID_TRANSITION,
        ErrorKind.INVALID_STATE);
    assertFailure(
        jsp.adminCommands.reactivate(id, ADMIN), Codes.INVALID_TRANSITION, ErrorKind.INVALID_STATE);

    assertUnchanged(id, stage);
  }

  @ParameterizedTest
  @EnumSource(Stage.class)
  @DisplayName("package §5.1.a self and admin DeactivateJobSeeker → _INVALID_TRANSITION, no #9")
  void deactivateRejected(Stage stage) {
    JobSeekerId id = seekerIn(stage);

    assertFailure(
        jsp.bus.send(new DeactivateJobSeekerCommand(id, "x", false, true)),
        Codes.INVALID_TRANSITION,
        ErrorKind.INVALID_STATE);
    assertFailure(jsp.adminCommands.deactivate(id, "spam", ADMIN), Codes.INVALID_TRANSITION);

    assertUnchanged(id, stage);
  }

  @ParameterizedTest
  @EnumSource(Stage.class)
  @DisplayName(
      "Saga §2.5 EditProfileSection is rejected as a state error (INVALID_STATE: _INVALID_TRANSITION or _NOT_ACTIVATED), nothing stored, no #4")
  void editRejected(Stage stage) {
    JobSeekerId id = seekerIn(stage);

    assertStateRejected(jsp.edit(id, ProfileSection.SKILLS, Sections.skills(SQL)));
    assertStateRejected(jsp.edit(id, ProfileSection.PERSONAL, Sections.personal("Lina", "Haddad")));

    assertUnchanged(id, stage);
    if (stage == Stage.DELETION_REQUESTED) {
      assertThat(jsp.seekers.get(id).skillEntries())
          .extracting(e -> e.skillCode().value())
          .containsExactly(JAVA);
    }
  }

  @ParameterizedTest
  @EnumSource(Stage.class)
  @DisplayName(
      "Q-BC04-PL-08 AddSupplementaryDocument → _INVALID_TRANSITION (INVALID_STATE); the document store is not called")
  void addDocumentRejected(Stage stage) {
    JobSeekerId id = seekerIn(stage);
    int stored = jsp.documents.stored().size();

    assertFailure(
        jsp.bus.send(
            new AddSupplementaryDocumentCommand(
                id, "cert", "application/pdf", 10, new ByteArrayInputStream(new byte[10]))),
        Codes.INVALID_TRANSITION,
        ErrorKind.INVALID_STATE);

    assertThat(jsp.documents.stored()).hasSize(stored);
    assertUnchanged(id, stage);
  }

  @ParameterizedTest
  @EnumSource(Stage.class)
  @DisplayName(
      "package §10 ChangeProfileVisibility and ChangeBehaviorConsent → _INVALID_TRANSITION; EnablePublicProfileLink is a state rejection; no #7, no #47, no token")
  void privacyCommandsRejected(Stage stage) {
    JobSeekerId id = seekerIn(stage);

    assertFailure(
        jsp.bus.send(new ChangeProfileVisibilityCommand(id, ProfileVisibility.PRIVATE)),
        Codes.INVALID_TRANSITION,
        ErrorKind.INVALID_STATE);
    assertFailure(
        jsp.bus.send(new ChangeBehaviorConsentCommand(id, true)),
        Codes.INVALID_TRANSITION,
        ErrorKind.INVALID_STATE);
    assertStateRejected(
        jsp.bus.send(new EnablePublicProfileLinkCommand(id, Set.of(PublicField.NAME))));

    assertUnchanged(id, stage);
  }

  @ParameterizedTest
  @EnumSource(Stage.class)
  @DisplayName(
      "package §5.1.a a redelivered #45 UserAccountActivated(SEEKER) never turns the seeker back to ACTIVE: Success no-op or _INVALID_TRANSITION, never retried (not UNAVAILABLE)")
  void lateActivationIgnored(Stage stage) {
    JobSeekerId id = seekerIn(stage);

    Result<Void> result =
        jsp.bus.deliver(
            JobSeekerProfileHarness.ACTIVATED_HANDLER, jsp.activated(id, AccountType.SEEKER));

    if (result.isFailure()) {
      assertFailure(result, Codes.INVALID_TRANSITION, ErrorKind.INVALID_STATE);
    }
    assertUnchanged(id, stage);
  }

  @ParameterizedTest
  @EnumSource(Stage.class)
  @DisplayName(
      "Saga §2.5 a late #10 ResumeParsed for the (former) current resume is a Success no-op: the source is not read and no suggestion is stored")
  void lateResumeParsedIgnored(Stage stage) {
    JobSeekerId id = seekerIn(stage);
    jsp.parsedResumes.givenFields(
        LATE_PARSE, List.of(new ExtractedField(LATE_PARSE, "SKILL", "sql", SQL, 90, false)));
    int calls = jsp.parsedResumes.calls().size();

    assertSuccess(jsp.deliverResumeParsed(id, resume, LATE_PARSE, 1));

    assertThat(jsp.parsedResumes.calls()).hasSize(calls);
    assertUnchanged(id, stage);
  }

  @ParameterizedTest
  @EnumSource(Stage.class)
  @DisplayName(
      "Saga §2.5 a late #11 ResumeParsingFailed is a Success no-op: parseFailed stays false")
  void lateParsingFailedIgnored(Stage stage) {
    JobSeekerId id = seekerIn(stage);

    assertSuccess(jsp.deliverParsingFailed(id, resume));

    assertThat(jsp.seekers.get(id).parseFailed()).isFalse();
    assertUnchanged(id, stage);
  }
}
