package org.jobsite.jobseekerprofile.acceptance.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.InMemoryBus;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsed;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsingFailed;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.contracts.events.UserAccountActivated;
import org.jobsite.jobseekerprofile.application.JobSeekerProfileApplicationModule;
import org.jobsite.jobseekerprofile.application.JobSeekerProfileDependencies;
import org.jobsite.jobseekerprofile.application.command.CompleteOnboardingLevelCommand;
import org.jobsite.jobseekerprofile.application.command.EditProfileSectionCommand;
import org.jobsite.jobseekerprofile.application.command.RegisterJobSeekerCommand;
import org.jobsite.jobseekerprofile.application.command.RequestAccountDeletionCommand;
import org.jobsite.jobseekerprofile.application.command.UploadResumeCommand;
import org.jobsite.jobseekerprofile.application.process.AccountDeletionReconciler;
import org.jobsite.jobseekerprofile.application.process.RetiredSkillFlagRunner;
import org.jobsite.jobseekerprofile.application.query.GetMyProfileQuery;
import org.jobsite.jobseekerprofile.application.query.MyProfileDto;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAdminCommands;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAdminReader;
import org.jobsite.jobseekerprofile.contracts.api.SeekerProfileReader;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionCompleted;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.jobsite.jobseekerprofile.domain.model.Gender;
import org.jobsite.jobseekerprofile.domain.model.OnboardingLevel;
import org.jobsite.jobseekerprofile.domain.model.ProfileSection;
import org.jobsite.jobseekerprofile.domain.model.ResumeId;
import org.jobsite.jobseekerprofile.domain.model.SectionData;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionTimeoutPolicy;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;

/**
 * BC-04 assembled for acceptance tests as Foundations §5.6 / §10.3 prescribe: {@code
 * JobSeekerProfileApplicationModule.handlers(new JobSeekerProfileDependencies(...))} on an {@link
 * InMemoryBus}, repositories and ports replaced by the fakes of this package. Incoming events (#45,
 * #10, #11, #36, #46, own #8, own #53) are built with the kernel {@link EnvelopeFactory} and
 * delivered by handler name like one inbox row (plan S1/S7). Own events are taken from the {@link
 * RecordingEventPublisher} and wrapped in an envelope whose ids the test knows, so the process
 * manager's origin ids (Q-BC04-PL-04) can be asserted. The scheduler-driven parts run through
 * {@link AccountDeletionReconciler#run()} and {@link RetiredSkillFlagRunner#run()} (no scheduler,
 * plan S2/S8).
 */
public final class JobSeekerProfileHarness {

  public static final Instant T0 = Instant.parse("2026-12-08T09:00:00Z");
  public static final ModuleId MODULE = new ModuleId("job-seeker-profile");
  public static final URI PUBLIC_BASE_URL = URI.create("https://jobsite.example");

  // Inbox handler names (package §5.2, §9.1; plan S1, S2, S4, S7).
  public static final String ACTIVATED_HANDLER = "job-seeker-profile.UserAccountActivatedHandler";
  public static final String RESUME_PARSED_HANDLER = "job-seeker-profile.ResumeParsedHandler";
  public static final String PARSING_FAILED_HANDLER =
      "job-seeker-profile.ResumeParsingFailedHandler";
  public static final String TAXONOMY_UPDATED_HANDLER = "job-seeker-profile.TaxonomyUpdatedHandler";
  public static final String DELETION_START_HANDLER =
      "job-seeker-profile.AccountDeletionStartHandler";
  public static final String DELETION_ACK_HANDLER = "job-seeker-profile.AccountDeletionAckHandler";
  public static final String MARK_DELETED_HANDLER =
      "job-seeker-profile.OnAccountDeletionCompletedMarkDeleted";

  public static final String FIRST = "Lina";
  public static final String LAST = "Haddad";
  public static final String EMAIL = "lina.haddad@example.ps";
  public static final String MOBILE = "+970599123456";
  public static final String PASSWORD = "Str0ng!Passw0rd";

  public final MutableClock clock = new MutableClock(T0);
  public final SequentialIdGenerator ids = new SequentialIdGenerator();
  public final RecordingEventPublisher events = new RecordingEventPublisher(MODULE);

  public final InMemoryJobSeekerRepository seekers = new InMemoryJobSeekerRepository();
  public final InMemoryAccountDeletionRepository deletions =
      new InMemoryAccountDeletionRepository();
  public final InMemoryRetiredSkillTaskRepository retiredSkillTasks =
      new InMemoryRetiredSkillTaskRepository();
  public final FakeIdentityProvisioning identity = new FakeIdentityProvisioning();
  public final FakeTaxonomyReader taxonomy = new FakeTaxonomyReader();
  public final FakeDocumentStore documents = new FakeDocumentStore(clock);
  public final FakeParsedResumeSource parsedResumes = new FakeParsedResumeSource();
  public final FixedPublicLinkTokenGenerator tokens = new FixedPublicLinkTokenGenerator();
  public final RecordingDeletionMetrics metrics = new RecordingDeletionMetrics();

  /** Package defaults: ack timeout 72 h, re-publish 24 h, escalation 7 d, legal deadline 30 d. */
  public final AccountDeletionTimeoutPolicy deletionTimeouts =
      new AccountDeletionTimeoutPolicy(
          Duration.ofHours(72), Duration.ofHours(24), Duration.ofDays(7), Duration.ofDays(30));

  public final JobSeekerProfileDependencies deps =
      new JobSeekerProfileDependencies(
          seekers,
          deletions,
          retiredSkillTasks,
          identity,
          taxonomy,
          documents,
          parsedResumes,
          tokens,
          metrics,
          deletionTimeouts,
          PUBLIC_BASE_URL,
          clock,
          ids,
          events);

  public final InMemoryBus bus = InMemoryBus.of(JobSeekerProfileApplicationModule.handlers(deps));
  public final SeekerProfileReader profileReader =
      JobSeekerProfileApplicationModule.seekerProfileReader(bus);
  public final JobSeekerAdminReader adminReader =
      JobSeekerProfileApplicationModule.jobSeekerAdminReader(bus);
  public final JobSeekerAdminCommands adminCommands =
      JobSeekerProfileApplicationModule.jobSeekerAdminCommands(bus);
  public final AccountDeletionReconciler reconciler =
      JobSeekerProfileApplicationModule.accountDeletionReconciler(deps, bus);
  public final RetiredSkillFlagRunner retiredSkillFlagRunner =
      JobSeekerProfileApplicationModule.retiredSkillFlagRunner(deps, bus);

  public final EnvelopeFactory envelopes =
      new EnvelopeFactory(clock, new SequentialIdGenerator(0x10000));

  /** Ids the test side invents (parsed-resume ids of #11), reproducible across runs (N-4). */
  private final SequentialIdGenerator testIds = new SequentialIdGenerator(0x20000);

  // ------------------------------------------------------------------ registration

  public RegisterJobSeekerCommand registration(String email, String mobile) {
    return new RegisterJobSeekerCommand(
        FIRST, LAST, email, mobile, PASSWORD.toCharArray(), Gender.FEMALE, Language.AR);
  }

  public Result<JobSeekerId> register(String email, String mobile) {
    return bus.send(registration(email, mobile));
  }

  /** Registers (PENDING_ACTIVATION) and asserts success. */
  public JobSeekerId givenRegistered(String email, String mobile) {
    Result<JobSeekerId> r = register(email, mobile);
    assertThat(r.isSuccess()).as("seed: register -> %s", ResultAssertions.describe(r)).isTrue();
    return r.value();
  }

  public EventEnvelope<UserAccountActivated> activated(JobSeekerId id, AccountType type) {
    return envelopes.envelope(
        new UserAccountActivated(new UserAccountId(id.value()), type, clock.instant()));
  }

  public Result<Void> deliverActivated(JobSeekerId id) {
    return bus.deliver(ACTIVATED_HANDLER, activated(id, AccountType.SEEKER));
  }

  /** Registered and activated through #45. */
  public JobSeekerId givenActiveSeeker(String email, String mobile) {
    JobSeekerId id = givenRegistered(email, mobile);
    ResultAssertions.assertSuccess(deliverActivated(id));
    return id;
  }

  public JobSeekerId givenActiveSeeker() {
    return givenActiveSeeker(EMAIL, MOBILE);
  }

  public static Actor seekerActor(JobSeekerId id) {
    return TestActors.jobSeeker(new UserAccountId(id.value()));
  }

  // ------------------------------------------------------------------ profile

  public Result<Void> edit(JobSeekerId id, ProfileSection section, SectionData data) {
    return bus.send(new EditProfileSectionCommand(id, section, data));
  }

  public void givenSection(JobSeekerId id, ProfileSection section, SectionData data) {
    ResultAssertions.assertSuccess(edit(id, section, data));
  }

  /** Education, one ACTIVE skill and a current address: the Level 2 minimum (INV-BC04-02). */
  public void givenLevel2Minimum(JobSeekerId id) {
    givenSection(id, ProfileSection.EDUCATION, Sections.education("Birzeit University"));
    givenSection(id, ProfileSection.SKILLS, Sections.skills(FakeTaxonomyReader.JAVA));
    givenSection(id, ProfileSection.ADDRESSES, Sections.addresses("RAMALLAH"));
  }

  public Result<Void> complete(JobSeekerId id, OnboardingLevel level) {
    return bus.send(new CompleteOnboardingLevelCommand(id, level));
  }

  /** Active seeker with Level 2 completed (eligible for matching). */
  public JobSeekerId givenLevel2Seeker(String email, String mobile) {
    JobSeekerId id = givenActiveSeeker(email, mobile);
    givenLevel2Minimum(id);
    ResultAssertions.assertSuccess(complete(id, OnboardingLevel.LEVEL_2));
    return id;
  }

  public MyProfileDto profile(JobSeekerId id) {
    return ResultAssertions.assertSuccess(bus.ask(new GetMyProfileQuery(id)));
  }

  // ------------------------------------------------------------------ resume

  public static byte[] bytes(String marker) {
    return marker.getBytes(StandardCharsets.UTF_8);
  }

  public Result<ResumeId> upload(JobSeekerId id, String fileName, String contentType, long size) {
    byte[] content = bytes("cv " + fileName);
    return bus.send(
        new UploadResumeCommand(
            id, fileName, contentType, size, new ByteArrayInputStream(content)));
  }

  public ResumeId givenResume(JobSeekerId id, String fileName) {
    return ResultAssertions.assertSuccess(upload(id, fileName, FakeDocumentStore.PDF, 1024 * 1024));
  }

  public EventEnvelope<ResumeParsed> resumeParsed(
      JobSeekerId id, ResumeId resumeId, UUID parsedResumeId, int fieldCount) {
    return envelopes.envelope(
        new ResumeParsed(
            id,
            resumeId.value(),
            parsedResumeId,
            Language.EN,
            new TaxonomyVersion(3),
            fieldCount,
            0));
  }

  public Result<Void> deliverResumeParsed(
      JobSeekerId id, ResumeId resumeId, UUID parsedResumeId, int fieldCount) {
    return bus.deliver(
        RESUME_PARSED_HANDLER, resumeParsed(id, resumeId, parsedResumeId, fieldCount));
  }

  public Result<Void> deliverParsingFailed(JobSeekerId id, ResumeId resumeId) {
    return bus.deliver(
        PARSING_FAILED_HANDLER,
        envelopes.envelope(
            new ResumeParsingFailed(id, resumeId.value(), testIds.newUuid(), "UNREADABLE")));
  }

  // ------------------------------------------------------------------ taxonomy

  public Result<Void> deliverTaxonomyUpdated(long version, List<TaxonomyChange> changes) {
    return bus.deliver(
        TAXONOMY_UPDATED_HANDLER,
        envelopes.envelope(new TaxonomyUpdated(new TaxonomyVersion(version), changes)));
  }

  // ------------------------------------------------------------------ deletion

  public Result<Void> requestDeletion(JobSeekerId id) {
    return bus.send(new RequestAccountDeletionCommand(id, true));
  }

  /** The last own #8 recorded for the seeker, as the relay would deliver it to BC-04 itself. */
  public EventEnvelope<AccountDeletionRequested> ownDeletionRequested(JobSeekerId id) {
    List<AccountDeletionRequested> recorded =
        events.eventsOfType(AccountDeletionRequested.class).stream()
            .filter(e -> e.jobSeekerId().equals(id))
            .toList();
    assertThat(recorded).as("own #8 recorded for %s", id).isNotEmpty();
    return envelopes.envelope(recorded.get(recorded.size() - 1));
  }

  /** The last own #53 recorded for the seeker, as an envelope. */
  public EventEnvelope<AccountDeletionCompleted> ownDeletionCompleted(JobSeekerId id) {
    List<AccountDeletionCompleted> recorded =
        events.eventsOfType(AccountDeletionCompleted.class).stream()
            .filter(e -> e.jobSeekerId().equals(id))
            .toList();
    assertThat(recorded).as("own #53 recorded for %s", id).isNotEmpty();
    return envelopes.envelope(recorded.get(recorded.size() - 1));
  }

  public Result<Void> deliverStart(EventEnvelope<AccountDeletionRequested> envelope) {
    return bus.deliver(DELETION_START_HANDLER, envelope);
  }

  public EventEnvelope<SeekerDataPurged> purged(JobSeekerId id, PurgeContext context) {
    return envelopes.envelope(new SeekerDataPurged(id, context, clock.instant()));
  }

  public Result<Void> deliverAck(EventEnvelope<SeekerDataPurged> envelope) {
    return bus.deliver(DELETION_ACK_HANDLER, envelope);
  }

  public Result<Void> ack(JobSeekerId id, PurgeContext context) {
    return deliverAck(purged(id, context));
  }

  public Result<Void> deliverMarkDeleted(EventEnvelope<AccountDeletionCompleted> envelope) {
    return bus.deliver(MARK_DELETED_HANDLER, envelope);
  }

  /** Requests deletion and runs the start handler on the own #8; returns that envelope. */
  public EventEnvelope<AccountDeletionRequested> givenDeletionStarted(JobSeekerId id) {
    ResultAssertions.assertSuccess(requestDeletion(id));
    EventEnvelope<AccountDeletionRequested> origin = ownDeletionRequested(id);
    ResultAssertions.assertSuccess(deliverStart(origin));
    return origin;
  }

  public void givenAcks(JobSeekerId id, PurgeContext... contexts) {
    for (PurgeContext c : contexts) {
      ResultAssertions.assertSuccess(ack(id, c));
    }
  }

  /** The full saga on the BC-04 side: request, start, 7 acks, own #53 → DELETED. */
  public void givenDeleted(JobSeekerId id) {
    givenDeletionStarted(id);
    givenAcks(id, PurgeContext.values());
    ResultAssertions.assertSuccess(deliverMarkDeleted(ownDeletionCompleted(id)));
  }
}
