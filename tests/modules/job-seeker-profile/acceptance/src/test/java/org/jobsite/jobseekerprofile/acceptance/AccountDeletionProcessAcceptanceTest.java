package org.jobsite.jobseekerprofile.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.DEVELOPER;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.FORKLIFT;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.IT;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.JAVA;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.EMAIL;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.MOBILE;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.T0;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertSuccess;
import static org.jobsite.jobseekerprofile.contracts.events.PurgeContext.ACT;
import static org.jobsite.jobseekerprofile.contracts.events.PurgeContext.APP;
import static org.jobsite.jobseekerprofile.contracts.events.PurgeContext.CVA;
import static org.jobsite.jobseekerprofile.contracts.events.PurgeContext.DLS;
import static org.jobsite.jobseekerprofile.contracts.events.PurgeContext.IAM;
import static org.jobsite.jobseekerprofile.contracts.events.PurgeContext.JD;
import static org.jobsite.jobseekerprofile.contracts.events.PurgeContext.MR;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.jobseekerprofile.acceptance.support.Codes;
import org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness;
import org.jobsite.jobseekerprofile.acceptance.support.Sections;
import org.jobsite.jobseekerprofile.application.command.AddSupplementaryDocumentCommand;
import org.jobsite.jobseekerprofile.application.command.ApplyParseSuggestionsCommand;
import org.jobsite.jobseekerprofile.application.command.DeactivateJobSeekerCommand;
import org.jobsite.jobseekerprofile.application.command.EnablePublicProfileLinkCommand;
import org.jobsite.jobseekerprofile.application.command.SetJobPreferencesCommand;
import org.jobsite.jobseekerprofile.application.query.AccountDeletionAdminDto;
import org.jobsite.jobseekerprofile.application.query.AccountDeletionStatusDto;
import org.jobsite.jobseekerprofile.application.query.GetAccountDeletionStatusQuery;
import org.jobsite.jobseekerprofile.application.query.ListAccountDeletionsQuery;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionCompleted;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.jobsite.jobseekerprofile.domain.model.AccountStatus;
import org.jobsite.jobseekerprofile.domain.model.ExtractedField;
import org.jobsite.jobseekerprofile.domain.model.JobPreference;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.ProfileSection;
import org.jobsite.jobseekerprofile.domain.model.PublicField;
import org.jobsite.jobseekerprofile.domain.model.ResumeId;
import org.jobsite.jobseekerprofile.domain.model.SalaryRange;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionState;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S7 — SAGA-AD-1 and SAGA-AD-2 on the BC-04 side: {@code AccountDeletionStartHandler} (own
 * #8), {@code AccountDeletionAckHandler} (#46), completion with #53 exactly once, and {@code
 * OnAccountDeletionCompletedMarkDeleted} (own #53) in its own unit (INV-BC04-13, -15; Saga F-1,
 * F-2, F-3; package §5.2). The InMemoryBus makes a send of BC-04's own command from these handlers
 * throw (K-47), so "no MarkJobSeekerDeleted from the ack handler" is enforced by the harness.
 */
@Tag("BC-04")
class AccountDeletionProcessAcceptanceTest {

  private static final PurgeContext[] SIX = {CVA, MR, JD, ACT, APP, DLS};

  private final JobSeekerProfileHarness jsp = new JobSeekerProfileHarness();

  private AccountDeletionStatusDto status(JobSeekerId id) {
    return assertSuccess(jsp.bus.ask(new GetAccountDeletionStatusQuery(id)));
  }

  private AccountDeletionAdminDto adminRow(JobSeekerId id) {
    return assertSuccess(
            jsp.bus.ask(new ListAccountDeletionsQuery(null, 0, 100, TestActors.admin(true))))
        .items()
        .stream()
        .filter(r -> r.jobSeekerId().equals(id))
        .findFirst()
        .orElseThrow(() -> new AssertionError("no admin row for " + id));
  }

  private List<AccountDeletionCompleted> completions() {
    return jsp.events.eventsOfType(AccountDeletionCompleted.class);
  }

  @Test
  @DisplayName(
      "T-BC04-A12 T-SAGA-AccountDeletion-01 AC-BC04-35 own #8 consumed: account_deletion STARTED with deadlineAt = requestedAt + 72h; a second #8 delivery (new eventId, later requestedAt) changes neither requestedAt nor deadlineAt")
  void start() {
    JobSeekerId id = jsp.givenActiveSeeker();

    jsp.givenDeletionStarted(id);

    assertThat(jsp.profile(id).accountStatus()).isEqualTo(AccountStatus.DELETION_REQUESTED);
    assertThat(jsp.events.eventsOfType(AccountDeletionRequested.class)).hasSize(1);
    AccountDeletionStatusDto started = status(id);
    assertThat(started.state()).isEqualTo(AccountDeletionState.STARTED);
    assertThat(started.requestedAt()).isEqualTo(T0);
    assertThat(started.acknowledgedContexts()).isEmpty();
    assertThat(started.completedAt()).isNull();
    assertThat(adminRow(id).deadlineAt()).isEqualTo(T0.plus(Duration.ofHours(72)));

    jsp.clock.advance(Duration.ofHours(1));
    assertSuccess(
        jsp.deliverStart(
            jsp.envelopes.envelope(new AccountDeletionRequested(id, jsp.clock.instant()))));

    assertThat(status(id).requestedAt()).isEqualTo(T0);
    assertThat(status(id).state()).isEqualTo(AccountDeletionState.STARTED);
    assertThat(adminRow(id).deadlineAt()).isEqualTo(T0.plus(Duration.ofHours(72)));
  }

  @Test
  @DisplayName(
      "T-BC04-A28 T-SAGA-AccountDeletion-02 AC-BC04-47 process STARTED + acks CVA, MR, JD, ACT, APP, DLS: IN_PROGRESS, no #53, GetAccountDeletionStatus lists the 6 contexts")
  void sixAcks() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenDeletionStarted(id);

    jsp.givenAcks(id, SIX);

    AccountDeletionStatusDto s = status(id);
    assertThat(s.state()).isEqualTo(AccountDeletionState.IN_PROGRESS);
    assertThat(s.acknowledgedContexts()).containsExactlyInAnyOrder(SIX);
    assertThat(adminRow(id).missingContexts()).containsExactly(IAM);
    assertThat(completions()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC04-A29 T-SAGA-AccountDeletion-05 AC-BC04-47 AC-BC04-52 IN_PROGRESS with CVA acked + #46(CVA) again with a different eventId: Success, CVA counted once, state unchanged, no #53")
  void duplicateAck() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenDeletionStarted(id);
    jsp.givenAcks(id, CVA);
    jsp.clock.advance(Duration.ofMinutes(3));

    assertSuccess(jsp.ack(id, CVA));

    AccountDeletionStatusDto s = status(id);
    assertThat(s.state()).isEqualTo(AccountDeletionState.IN_PROGRESS);
    assertThat(s.acknowledgedContexts()).containsExactly(CVA);
    assertThat(adminRow(id).missingContexts()).hasSize(6);
    assertThat(completions()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC04-A30 T-SAGA-AccountDeletion-06 AC-BC04-52 #46(MR) before any process row: Failure JOB_SEEKER_PROFILE_DELETION_NOT_FOUND kind UNAVAILABLE (inbox FAILED, not REJECTED); after the start handler ran, the retried ack is recorded")
  void lateAck() {
    JobSeekerId id = jsp.givenActiveSeeker();
    assertSuccess(jsp.requestDeletion(id));
    EventEnvelope<SeekerDataPurged> early = jsp.purged(id, MR);

    assertFailure(jsp.deliverAck(early), Codes.DELETION_NOT_FOUND, ErrorKind.UNAVAILABLE);

    assertSuccess(jsp.deliverStart(jsp.ownDeletionRequested(id)));
    assertSuccess(jsp.deliverAck(early));

    assertThat(status(id).acknowledgedContexts()).containsExactly(MR);
    assertThat(status(id).state()).isEqualTo(AccountDeletionState.IN_PROGRESS);
  }

  @Test
  @DisplayName(
      "T-SAGA-AccountDeletion-01 package §8.2 Q-BC04-PL-04 IN_PROGRESS with CVA and MR acked + #8 re-delivered (new eventId, later requestedAt): Success, still IN_PROGRESS with both acks, requestedAt and deadlineAt unchanged")
  void redeliveredStartKeepsAcks() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenDeletionStarted(id);
    jsp.givenAcks(id, CVA, MR);
    jsp.clock.advance(Duration.ofHours(30));

    assertSuccess(
        jsp.deliverStart(
            jsp.envelopes.envelope(new AccountDeletionRequested(id, jsp.clock.instant()))));

    AccountDeletionStatusDto s = status(id);
    assertThat(s.state()).isEqualTo(AccountDeletionState.IN_PROGRESS);
    assertThat(s.acknowledgedContexts()).containsExactlyInAnyOrder(CVA, MR);
    assertThat(s.requestedAt()).isEqualTo(T0);
    assertThat(adminRow(id).deadlineAt()).isEqualTo(T0.plus(Duration.ofHours(72)));
    assertThat(adminRow(id).retryCount()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC04-A13 T-SAGA-AccountDeletion-10 AC-BC04-45 INV-BC04-13 process with 6 acks + #46(IAM): COMPLETED with completedAt, exactly one #53(requestedAt, completedAt) in that unit, and the seeker is still DELETION_REQUESTED (no MarkJobSeekerDeleted from the ack handler)")
  void seventhAck() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenDeletionStarted(id);
    jsp.givenAcks(id, SIX);
    jsp.clock.advance(Duration.ofMinutes(61));
    Instant completedAt = jsp.clock.instant();

    assertSuccess(jsp.ack(id, IAM));

    assertThat(completions()).containsExactly(new AccountDeletionCompleted(id, T0, completedAt));
    AccountDeletionStatusDto s = status(id);
    assertThat(s.state()).isEqualTo(AccountDeletionState.COMPLETED);
    assertThat(s.completedAt()).isEqualTo(completedAt);
    assertThat(s.acknowledgedContexts()).containsExactlyInAnyOrder(PurgeContext.values());
    assertThat(jsp.profile(id).accountStatus()).isEqualTo(AccountStatus.DELETION_REQUESTED);
  }

  @Test
  @DisplayName(
      "T-SAGA-AccountDeletion-10 STALLED with 6 acks + the 7th ack: COMPLETED and exactly one #53")
  void seventhAckWhileStalled() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenDeletionStarted(id);
    jsp.givenAcks(id, SIX);
    jsp.clock.set(T0.plus(Duration.ofHours(72)).plus(Duration.ofMinutes(1)));
    jsp.reconciler.run();
    assertThat(status(id).state()).isEqualTo(AccountDeletionState.STALLED);

    assertSuccess(jsp.ack(id, IAM));

    assertThat(status(id).state()).isEqualTo(AccountDeletionState.COMPLETED);
    assertThat(completions()).hasSize(1);
  }

  @Test
  @DisplayName(
      "AC-BC04-52 INV-BC04-13 acks after COMPLETED (repeated context, any eventId) succeed without change: no second #53")
  void ackAfterCompletion() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenDeletionStarted(id);
    jsp.givenAcks(id, PurgeContext.values());
    Instant completedAt = status(id).completedAt();
    jsp.clock.advance(Duration.ofHours(2));

    assertSuccess(jsp.ack(id, IAM));
    assertSuccess(jsp.ack(id, CVA));

    assertThat(completions()).hasSize(1);
    assertThat(status(id).completedAt()).isEqualTo(completedAt);
    assertThat(status(id).state()).isEqualTo(AccountDeletionState.COMPLETED);
  }

  @Test
  @DisplayName(
      "T-BC04-A31 T-SAGA-AccountDeletion-04 AC-BC04-53 INV-BC04-15 own #53 → seeker DELETED, personal data (name, contact, gender, addresses, salary, bio, statement, social links, preferences, deactivation reason), every entry list, documents, resume, suggestions, decisions and public link cleared; the same #53 delivered again → Success, no change, no event")
  void markDeleted() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenSection(id, ProfileSection.SKILLS, Sections.skills(JAVA));
    jsp.givenSection(id, ProfileSection.EDUCATION, Sections.education("Birzeit University"));
    jsp.givenSection(id, ProfileSection.EXPERIENCE, Sections.experience("Acme", DEVELOPER));
    jsp.givenSection(id, ProfileSection.TRAINING, Sections.training(FORKLIFT, "Forklift"));
    jsp.givenSection(id, ProfileSection.RECENT_SALARY, Sections.salary("4500"));
    jsp.givenSection(id, ProfileSection.ADDRESSES, Sections.addresses("RAMALLAH"));
    jsp.givenSection(
        id,
        ProfileSection.SOCIAL_AND_BIO,
        Sections.socialAndBio("https://www.linkedin.com/in/lina"));
    assertSuccess(
        jsp.bus.send(
            new SetJobPreferencesCommand(
                id,
                new JobPreference(
                    Set.of(ContractType.FULL_TIME),
                    Set.of(IT),
                    Set.of(new Location("RAMALLAH", null)),
                    new SalaryRange(
                        new BigDecimal("3000"),
                        new BigDecimal("6000"),
                        Currency.getInstance("ILS")),
                    Set.of(WorkArrangement.HYBRID)))));
    assertSuccess(jsp.bus.send(new EnablePublicProfileLinkCommand(id, Set.of(PublicField.NAME))));
    assertSuccess(
        jsp.bus.send(
            new AddSupplementaryDocumentCommand(
                id, "cert", "application/pdf", 10, new ByteArrayInputStream(new byte[10]))));
    ResumeId r = jsp.givenResume(id, "cv.pdf");
    UUID parsed = UUID.fromString("00000000-0000-4000-a000-0000000000b1");
    UUID f1 = UUID.fromString("00000000-0000-4000-a000-0000000000f1");
    UUID f2 = UUID.fromString("00000000-0000-4000-a000-0000000000f2");
    jsp.parsedResumes.givenFields(
        parsed,
        List.of(
            new ExtractedField(f1, "SKILL", "sql", "SK-SQL", 90, false),
            new ExtractedField(f2, "SKILL", "weld", "SK-WELDING", 40, true)));
    assertSuccess(jsp.deliverResumeParsed(id, r, parsed, 2));
    assertSuccess(
        jsp.bus.send(new ApplyParseSuggestionsCommand(id, List.of(f1), List.of(), List.of())));
    assertSuccess(jsp.bus.send(new DeactivateJobSeekerCommand(id, "moving abroad", false, true)));
    jsp.givenDeletionStarted(id);
    jsp.givenAcks(id, PurgeContext.values());
    EventEnvelope<AccountDeletionCompleted> completed = jsp.ownDeletionCompleted(id);
    jsp.events.clear();

    assertSuccess(jsp.deliverMarkDeleted(completed));

    JobSeeker s = jsp.seekers.get(id);
    assertThat(s.accountStatus()).isEqualTo(AccountStatus.DELETED);
    assertThat(s.name()).isNull();
    assertThat(s.contact()).isNull();
    assertThat(s.gender()).isNull();
    assertThat(s.educationEntries()).isEmpty();
    assertThat(s.experienceEntries()).isEmpty();
    assertThat(s.trainingEntries()).isEmpty();
    assertThat(s.skillEntries()).isEmpty();
    assertThat(s.recentSalary()).isNull();
    assertThat(s.currentAddress()).isNull();
    assertThat(s.permanentAddress()).isNull();
    assertThat(s.socialLinks()).isEmpty();
    assertThat(s.bio()).isNull();
    assertThat(s.personalStatement()).isNull();
    assertThat(s.deactivation()).isNull();
    assertThat(String.valueOf(s.preferences()))
        .as("preferences reset to empty")
        .doesNotContain("RAMALLAH")
        .doesNotContain("HYBRID")
        .doesNotContain("FULL_TIME")
        .doesNotContain("3000");
    assertThat(s.supplementaryDocuments()).isEmpty();
    assertThat(s.currentResume()).isNull();
    assertThat(s.pendingSuggestions()).isEmpty();
    assertThat(s.parseDecisions()).isEmpty();
    assertThat(s.publicProfileLink()).isNull();

    assertSuccess(jsp.deliverMarkDeleted(completed));
    assertSuccess(
        jsp.deliverMarkDeleted(
            jsp.envelopes.envelope(
                new AccountDeletionCompleted(id, T0, status(id).completedAt()))));
    assertThat(jsp.seekers.get(id).accountStatus()).isEqualTo(AccountStatus.DELETED);
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "INV-BC04-15 INV-BC04-08 a DELETED seeker frees email and mobile: a new registration with the same contact succeeds")
  void contactReleased() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenDeleted(id);

    JobSeekerId again = assertSuccess(jsp.register(EMAIL, MOBILE));

    assertThat(again).isNotEqualTo(id);
  }

  @Test
  @DisplayName(
      "package §10 MarkJobSeekerDeleted on a seeker that is neither DELETION_REQUESTED nor DELETED (ACTIVE) → _INVALID_TRANSITION; the seeker keeps its data")
  void markDeletedNeedsRequest() {
    JobSeekerId id = jsp.givenActiveSeeker();

    Result<Void> result =
        jsp.deliverMarkDeleted(
            jsp.envelopes.envelope(new AccountDeletionCompleted(id, T0, jsp.clock.instant())));

    assertFailure(result, Codes.INVALID_TRANSITION, ErrorKind.INVALID_STATE);
    assertThat(jsp.seekers.get(id).accountStatus()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(jsp.seekers.get(id).contact()).isNotNull();
  }

  @Test
  @DisplayName(
      "Q-BC04-PL-01 GetAccountDeletionStatus without a process → _DELETION_NOT_FOUND with kind NOT_FOUND (404), unlike the ack path")
  void statusNotFound() {
    JobSeekerId id = jsp.givenActiveSeeker();

    assertFailure(
        jsp.bus.ask(new GetAccountDeletionStatusQuery(id)),
        Codes.DELETION_NOT_FOUND,
        ErrorKind.NOT_FOUND);
  }

  @Test
  @DisplayName("AC-BC04-47 CX-07 the process waits for exactly the 7 PurgeContext values")
  void sevenContexts() {
    assertThat(PurgeContext.values())
        .extracting(Enum::name)
        .containsExactly("CVA", "MR", "JD", "ACT", "APP", "IAM", "DLS");
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenDeletionStarted(id);

    assertThat(adminRow(id).missingContexts()).containsExactlyInAnyOrder(PurgeContext.values());
  }
}
