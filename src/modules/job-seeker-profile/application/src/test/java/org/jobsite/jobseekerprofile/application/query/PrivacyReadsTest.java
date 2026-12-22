package org.jobsite.jobseekerprofile.application.query;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.jobseekerprofile.application.command.ChangeProfileVisibilityCommand;
import org.jobsite.jobseekerprofile.application.command.ChangeProfileVisibilityHandler;
import org.jobsite.jobseekerprofile.application.command.Fakes;
import org.jobsite.jobseekerprofile.application.command.InMemorySeekers;
import org.jobsite.jobseekerprofile.application.command.IssueSupplementaryDocumentUrlCommand;
import org.jobsite.jobseekerprofile.application.command.IssueSupplementaryDocumentUrlHandler;
import org.jobsite.jobseekerprofile.application.command.Seekers;
import org.jobsite.jobseekerprofile.application.command.TestSeekers;
import org.jobsite.jobseekerprofile.contracts.api.ParseDecisionDto;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.model.ParseDecision;
import org.jobsite.jobseekerprofile.domain.model.ParseDecisionType;
import org.jobsite.jobseekerprofile.domain.model.Resume;
import org.jobsite.jobseekerprofile.domain.model.ResumeFileType;
import org.jobsite.jobseekerprofile.domain.model.ResumeId;
import org.junit.jupiter.api.Test;

/** T4: authorization and privacy deny paths. */
class PrivacyReadsTest {

  private final InMemorySeekers repository = new InMemorySeekers();

  private static Actor user(Role role) {
    return Actor.user(new UserAccountId(UUID.randomUUID()), Set.of(role), false);
  }

  @Test
  void candidateProfileIsForEmployersAndAdminsOnly() {
    JobSeeker s = TestSeekers.active();
    repository.add(s);
    GetCandidateProfileHandler handler = new GetCandidateProfileHandler(repository);
    for (Actor a : new Actor[] {user(Role.JOB_SEEKER), Actor.guest(), null}) {
      Result<EmployerFacingProfileDto> r = handler.handle(new GetCandidateProfileQuery(s.id(), a));
      assertThat(r).isNotNull();
      assertThat(r.error().code()).isEqualTo("COMMON_FORBIDDEN");
    }
    assertThat(
            handler
                .handle(new GetCandidateProfileQuery(s.id(), user(Role.EMPLOYER_RECRUITER)))
                .isSuccess())
        .isTrue();
    assertThat(handler.handle(new GetCandidateProfileQuery(s.id(), user(Role.ADMIN))).isSuccess())
        .isTrue();
  }

  @Test
  void signedUrlForAnUnknownOwnerIsNotFound() {
    IssueSupplementaryDocumentUrlHandler handler =
        new IssueSupplementaryDocumentUrlHandler(repository, new Fakes.Documents());
    var r =
        handler.handle(
            new IssueSupplementaryDocumentUrlCommand(
                new JobSeekerId(UUID.randomUUID()),
                new DocumentId(UUID.randomUUID()),
                user(Role.ADMIN)));
    assertThat(r).isNotNull();
    assertThat(r.error().code()).isEqualTo(JobSeekerProfileErrors.DOCUMENT_NOT_FOUND);
  }

  @Test
  void blankPublicTokenIsNotFound() {
    GetPublicProfileHandler handler = new GetPublicProfileHandler(repository);
    for (String token : new String[] {null, "", "  "}) {
      Result<PublicProfileDto> r = handler.handle(new GetPublicProfileQuery(token));
      assertThat(r).isNotNull();
      assertThat(r.error().code()).isEqualTo(JobSeekerProfileErrors.PUBLIC_LINK_NOT_FOUND);
    }
  }

  @Test
  void exportOfAnUnknownSeekerIsNotFound() {
    Result<SeekerDataExport> r =
        new ExportMyDataHandler(repository)
            .handle(new ExportMyDataQuery(new JobSeekerId(UUID.randomUUID())));
    assertThat(r).isNotNull();
    assertThat(r.error().code()).isEqualTo(JobSeekerProfileErrors.NOT_FOUND);
  }

  @Test
  void nullVisibilityIsRejected() {
    Result<Void> r =
        new ChangeProfileVisibilityHandler(new Seekers(repository), new Fakes.Publisher())
            .handle(new ChangeProfileVisibilityCommand(new JobSeekerId(UUID.randomUUID()), null));
    assertThat(r).isNotNull();
    assertThat(r.error().code()).isEqualTo(JobSeekerProfileErrors.FIELD_INVALID);
  }

  @Test
  void parseDecisionsAreThoseOfTheCurrentResumeOnly() {
    JobSeeker s = TestSeekers.active();
    ResumeId old = new ResumeId(UUID.randomUUID());
    ResumeId current = new ResumeId(UUID.randomUUID());
    JobSeeker.Snapshot x = s.snapshot();
    UUID oldField = UUID.randomUUID();
    UUID currentField = UUID.randomUUID();
    List<Resume> resumes =
        List.of(
            new Resume(
                old, new DocumentId(UUID.randomUUID()), ResumeFileType.PDF, TestSeekers.T0, false),
            new Resume(
                current,
                new DocumentId(UUID.randomUUID()),
                ResumeFileType.PDF,
                TestSeekers.T0,
                true));
    List<ParseDecision> decisions =
        List.of(
            new ParseDecision(oldField, old, ParseDecisionType.ACCEPTED, null, TestSeekers.T0),
            new ParseDecision(
                currentField, current, ParseDecisionType.CORRECTED, "Java", TestSeekers.T0));
    JobSeeker loaded =
        JobSeeker.restore(
            new JobSeeker.Snapshot(
                x.id(),
                x.accountStatus(),
                x.name(),
                x.contact(),
                x.gender(),
                x.preferredLanguage(),
                x.onboardingLevel(),
                x.registeredAt(),
                x.educationEntries(),
                x.experienceEntries(),
                x.skillEntries(),
                x.trainingEntries(),
                x.recentSalary(),
                x.currentAddress(),
                x.permanentAddress(),
                x.socialLinks(),
                x.bio(),
                x.personalStatement(),
                x.preferences(),
                x.visibility(),
                x.behaviorConsent(),
                x.publicProfileLink(),
                x.publicFields(),
                resumes,
                x.pendingSuggestions(),
                decisions,
                x.parseFailed(),
                x.supplementaryDocuments(),
                x.deactivation(),
                x.nudgesDismissedAt(),
                x.deletedAt()),
            1);
    repository.add(loaded);

    List<ParseDecisionDto> found =
        new FindParseDecisionsHandler(repository)
            .handle(new FindParseDecisionsQuery(loaded.id(), current.value()))
            .value();

    assertThat(found).containsExactly(new ParseDecisionDto(currentField, "CORRECTED", "Java"));
  }
}
