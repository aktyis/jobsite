package org.jobsite.matching.acceptance.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.matching.acceptance.support.ResultAssertions.describe;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.jobsite.activitytracking.contracts.events.BehaviorSignalRecorded;
import org.jobsite.applicationtracking.contracts.events.CandidateHired;
import org.jobsite.applicationtracking.contracts.events.JobApplied;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.InMemoryBus;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.cvjobanalysis.contracts.events.JobRequirementProfileUpdated;
import org.jobsite.cvjobanalysis.contracts.events.SeekerMatchingProfileUpdated;
import org.jobsite.employer.contracts.events.EmployerDeactivated;
import org.jobsite.employer.contracts.events.EmployerReactivated;
import org.jobsite.jobposting.contracts.events.JobArchived;
import org.jobsite.jobposting.contracts.events.JobExpired;
import org.jobsite.jobposting.contracts.events.JobPaused;
import org.jobsite.jobposting.contracts.events.JobPublished;
import org.jobsite.jobposting.contracts.events.JobSuspended;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.BehaviorConsentChanged;
import org.jobsite.jobseekerprofile.contracts.events.JobPreferencesChanged;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerDeactivated;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;
import org.jobsite.jobseekerprofile.contracts.events.LocationPayload;
import org.jobsite.jobseekerprofile.contracts.events.PreferencesPayload;
import org.jobsite.jobseekerprofile.contracts.events.ProfileVisibilityChanged;
import org.jobsite.jobseekerprofile.contracts.events.SalaryRangePayload;
import org.jobsite.matching.application.MatchingApplicationModule;
import org.jobsite.matching.application.MatchingDependencies;
import org.jobsite.matching.application.MatchingSettings;
import org.jobsite.matching.application.process.RecalculationWorker;
import org.jobsite.matching.application.process.WeeklyRecommendationRunner;
import org.jobsite.matching.application.query.CandidateCardView;
import org.jobsite.matching.application.query.GetJobRecommendations;
import org.jobsite.matching.application.query.GetMatchPercentages;
import org.jobsite.matching.application.query.GetRankedCandidates;
import org.jobsite.matching.application.query.RecommendedJobItem;
import org.jobsite.matching.domain.model.JobRequirementProfile;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchId;
import org.jobsite.matching.domain.model.SeekerMatchingProfile;
import org.jobsite.matching.domain.port.MembershipRole;
import org.jobsite.matching.domain.service.MatchingPolicyFactory;
import org.jobsite.matching.domain.service.RuleBasedMatchScoringService;

/**
 * BC-11 assembled for acceptance tests as Foundations §5.6 / §10.3 prescribe: {@code
 * MatchingApplicationModule.handlers(new MatchingDependencies(...))} on an {@link InMemoryBus},
 * repositories and ports replaced by the fakes of this package, {@link MutableClock}, {@link
 * SequentialIdGenerator}, a module-bound {@link RecordingEventPublisher} behind a {@link
 * FaultyEventPublisher}, the real {@link RuleBasedMatchScoringService}. The {@link
 * RecalculationWorker} and the {@link WeeklyRecommendationRunner} are driven synchronously (no
 * scheduler). Incoming events go through {@link EnvelopeFactory} and {@link #deliver}, which
 * emulates the inbox transaction: every in-memory store is snapshotted first and restored when the
 * handler fails or throws (the bus does not roll fakes back).
 *
 * <p>Seed helpers use subscriber deliveries only; reads go through the module's queries and the
 * in-memory repositories (read-back is allowed, §10.3).
 */
public final class MatchingHarness {

  /** A Wednesday; the ISO week starts on {@link #WEEK}. */
  public static final Instant T0 = Instant.parse("2026-12-23T09:00:00Z");

  public static final LocalDate WEEK = LocalDate.of(2026, 12, 21);
  public static final ModuleId MODULE = new ModuleId("matching");

  public static final String ON_SEEKER_PROFILE = "matching.OnSeekerMatchingProfileUpdated";
  public static final String ON_JOB_PROFILE = "matching.OnJobRequirementProfileUpdated";
  public static final String ON_PREFERENCES = "matching.OnJobPreferencesChanged";
  public static final String ON_VISIBILITY = "matching.OnProfileVisibilityChanged";
  public static final String ON_DELETION = "matching.OnAccountDeletionRequested";
  public static final String ON_DEACTIVATED = "matching.OnJobSeekerDeactivated";
  public static final String ON_REACTIVATED = "matching.OnJobSeekerReactivated";
  public static final String ON_CONSENT = "matching.OnBehaviorConsentChanged";
  public static final String ON_JOB_PUBLISHED = "matching.OnJobPublished";
  public static final String ON_JOB_PAUSED = "matching.OnJobPaused";
  public static final String ON_JOB_EXPIRED = "matching.OnJobExpired";
  public static final String ON_JOB_ARCHIVED = "matching.OnJobArchived";
  public static final String ON_JOB_SUSPENDED = "matching.OnJobSuspended";
  public static final String ON_EMPLOYER_DEACTIVATED = "matching.OnEmployerDeactivated";
  public static final String ON_EMPLOYER_REACTIVATED = "matching.OnEmployerReactivated";
  public static final String ON_SIGNAL = "matching.OnBehaviorSignalRecorded";
  public static final String ON_APPLIED = "matching.OnJobApplied";
  public static final String ON_HIRED = "matching.OnCandidateHired";
  public static final String ON_WEIGHTS_CHANGED = "matching.OnMatchingWeightsChanged";

  public static final AdminId ADMIN =
      new AdminId(UUID.fromString("00000000-0000-4000-a000-00000000ad11"));

  public final MutableClock clock = new MutableClock(T0);
  public final SequentialIdGenerator ids = new SequentialIdGenerator();
  public final RecordingEventPublisher events = new RecordingEventPublisher(MODULE);
  public final FaultyEventPublisher publisher = new FaultyEventPublisher(events);

  public final InMemoryMatchingPolicyRepository policies =
      new InMemoryMatchingPolicyRepository(new MatchingPolicyFactory().seedDefault(T0));
  public final InMemoryMatchRepository matches = new InMemoryMatchRepository();
  public final InMemoryShortlistRepository shortlists = new InMemoryShortlistRepository();
  public final InMemoryTalentPoolRepository talentPools = new InMemoryTalentPoolRepository();
  public final InMemoryJobQualificationRequirementRepository qualifications =
      new InMemoryJobQualificationRequirementRepository();
  public final InMemoryRecommendationRepository recommendations =
      new InMemoryRecommendationRepository();
  public final InMemorySeekerMatchingViewRepository seekerViews =
      new InMemorySeekerMatchingViewRepository();
  public final InMemoryJobMatchingViewRepository jobViews = new InMemoryJobMatchingViewRepository();
  public final InMemoryBehaviorProfileRepository behavior = new InMemoryBehaviorProfileRepository();
  public final InMemoryMatchOutcomeRepository outcomes = new InMemoryMatchOutcomeRepository();
  public final InMemoryRecalculationTaskRepository tasks =
      new InMemoryRecalculationTaskRepository();
  public final InMemoryPurgedSeekerRepository purged = new InMemoryPurgedSeekerRepository();
  public final InMemoryWeeklyBatchRunRepository weeklyRuns = new InMemoryWeeklyBatchRunRepository();
  public final FakeMatchingProfileSource profiles = new FakeMatchingProfileSource();
  public final FakeEmployerMembershipPort memberships = new FakeEmployerMembershipPort();
  public final FakeTaxonomyCodeChecker taxonomy = new FakeTaxonomyCodeChecker();
  public final FakeSeekerLock seekerLock = new FakeSeekerLock();
  public final FakeBehaviorSignalInboxPurger inboxPurger = new FakeBehaviorSignalInboxPurger();

  public final MatchingDependencies deps;
  public final InMemoryBus bus;
  public final RecalculationWorker worker;
  public final WeeklyRecommendationRunner weekly;

  /** Envelopes of incoming events, ids far from the module's own sequence. */
  public final EnvelopeFactory envelopes =
      new EnvelopeFactory(clock, new SequentialIdGenerator(0x10000));

  private final AtomicLong seq = new AtomicLong(0xB0001L);
  private final java.util.Map<Object, Integer> versions = new java.util.HashMap<>();

  public MatchingHarness() {
    this(MatchingSettings.defaults());
  }

  public MatchingHarness(MatchingSettings settings) {
    deps =
        new MatchingDependencies(
            policies,
            matches,
            shortlists,
            talentPools,
            qualifications,
            recommendations,
            seekerViews,
            jobViews,
            behavior,
            outcomes,
            tasks,
            purged,
            weeklyRuns,
            profiles,
            memberships,
            taxonomy,
            seekerLock,
            inboxPurger,
            new RuleBasedMatchScoringService(),
            settings,
            clock,
            ids,
            publisher);
    bus = InMemoryBus.of(MatchingApplicationModule.handlers(deps));
    worker = MatchingApplicationModule.recalculationWorker(deps, bus);
    weekly = MatchingApplicationModule.weeklyRecommendationRunner(deps, bus);
  }

  // ------------------------------------------------------------------ transaction emulation

  private List<Snapshottable> stores() {
    return List.of(
        policies,
        matches,
        shortlists,
        talentPools,
        qualifications,
        recommendations,
        seekerViews,
        jobViews,
        behavior,
        outcomes,
        tasks,
        purged,
        weeklyRuns,
        inboxPurger);
  }

  /**
   * Runs the named subscriber like one inbox row: a {@code Failure} or an exception rolls the
   * in-memory stores back (the exception is rethrown). Shallow images: aggregates mutated in place
   * are restored only by the real rollback of the integration tests.
   */
  public Result<Void> deliver(String handler, EventEnvelope<?> envelope) {
    List<Object> images = stores().stream().map(Snapshottable::snapshot).toList();
    boolean ok = false;
    try {
      Result<Void> result = bus.deliver(handler, envelope);
      ok = result.isSuccess();
      return result;
    } finally {
      if (!ok) {
        for (int i = 0; i < images.size(); i++) {
          stores().get(i).restore(images.get(i));
        }
      }
    }
  }

  /** Delivers and expects Success. */
  public void deliverOk(String handler, EventEnvelope<?> envelope) {
    Result<Void> r = deliver(handler, envelope);
    assertThat(r.isSuccess()).as("seed: %s -> %s", handler, describe(r)).isTrue();
  }

  /** Runs every due background task (recalculation, shortlist, cleanup ...) until none is left. */
  public int settle() {
    return worker.runUntilIdle();
  }

  // ------------------------------------------------------------------ identities

  private UUID nextUuid() {
    return new UUID(0x0000_0000_0000_4000L, 0x8000_0000_0000_0000L | seq.getAndIncrement());
  }

  /** Ids made in this order sort in this order (text, UUID and byte order agree). */
  public JobSeekerId newSeeker() {
    return new JobSeekerId(nextUuid());
  }

  public JobPostingId newJob() {
    return new JobPostingId(nextUuid());
  }

  public EmployerId newEmployer() {
    return new EmployerId(nextUuid());
  }

  public UserAccountId newUser() {
    return new UserAccountId(nextUuid());
  }

  // ------------------------------------------------------------------ actors

  /** The acting seeker: user account id = seeker id (G-XQ-12). */
  public Actor seekerActor(JobSeekerId seeker) {
    return TestActors.jobSeeker(new UserAccountId(seeker.value()));
  }

  /** A new RECRUITER of the employer, registered with the membership port. */
  public Actor recruiter(EmployerId employer) {
    UserAccountId user = newUser();
    memberships.member(user, employer, MembershipRole.RECRUITER);
    return TestActors.employerRecruiter(user);
  }

  /** A new OWNER of the employer, registered with the membership port. */
  public Actor owner(EmployerId employer) {
    UserAccountId user = newUser();
    memberships.member(user, employer, MembershipRole.OWNER);
    return TestActors.employerOwner(user);
  }

  /** An employer user who is not registered with any employer. */
  public Actor strangerEmployer() {
    return TestActors.employerRecruiter(newUser());
  }

  // ------------------------------------------------------------------ seeding (subscribers only)

  private int nextVersion(Object key) {
    return versions.merge(key, 1, Integer::sum);
  }

  /** BC-09 now answers {@code profile} for the seeker at the next version; #12 is delivered. */
  public int seeker(JobSeekerId seeker, SeekerMatchingProfile profile) {
    int version = nextVersion(seeker);
    profiles.putSeeker(seeker, profile, version);
    deliverOk(
        ON_SEEKER_PROFILE, envelopes.envelope(new SeekerMatchingProfileUpdated(seeker, version)));
    return version;
  }

  /** A published job of the employer: #22 then #13 (BC-09 answers {@code profile}). */
  public int job(JobPostingId job, EmployerId employer, JobRequirementProfile profile) {
    int version = nextVersion(job);
    profiles.putJob(job, employer, profile, version);
    deliverOk(
        ON_JOB_PUBLISHED,
        envelopes.envelope(
            new JobPublished(
                job,
                employer,
                PostingSourceType.EMPLOYER,
                clock.instant(),
                LocalDate.of(2027, 1, 31))));
    deliverOk(ON_JOB_PROFILE, envelopes.envelope(new JobRequirementProfileUpdated(job, version)));
    return version;
  }

  /** A job of the employer whose profile changed (#13 only). */
  public int jobProfileChanged(
      JobPostingId job, EmployerId employer, JobRequirementProfile profile) {
    int version = nextVersion(job);
    profiles.putJob(job, employer, profile, version);
    deliverOk(ON_JOB_PROFILE, envelopes.envelope(new JobRequirementProfileUpdated(job, version)));
    return version;
  }

  /** A partner job: no employer. */
  public int partnerJob(JobPostingId job, JobRequirementProfile profile) {
    int version = nextVersion(job);
    profiles.putJob(job, null, profile, version);
    deliverOk(
        ON_JOB_PUBLISHED,
        envelopes.envelope(
            new JobPublished(
                job, null, PostingSourceType.PARTNER, clock.instant(), LocalDate.of(2027, 1, 31))));
    deliverOk(ON_JOB_PROFILE, envelopes.envelope(new JobRequirementProfileUpdated(job, version)));
    return version;
  }

  // ------------------------------------------------------------------ events of other modules

  public Result<Void> visibility(JobSeekerId seeker, String visibility) {
    return deliver(
        ON_VISIBILITY, envelopes.envelope(new ProfileVisibilityChanged(seeker, visibility)));
  }

  public Result<Void> deactivate(JobSeekerId seeker) {
    return deliver(
        ON_DEACTIVATED,
        envelopes.envelope(new JobSeekerDeactivated(seeker, "USER_REQUEST", false)));
  }

  public Result<Void> reactivate(JobSeekerId seeker) {
    return deliver(
        ON_REACTIVATED,
        envelopes.envelope(new JobSeekerReactivated(seeker, false, clock.instant())));
  }

  public Result<Void> consent(JobSeekerId seeker, boolean given) {
    return consent(seeker, given, clock.instant());
  }

  public Result<Void> consent(JobSeekerId seeker, boolean given, Instant changedAt) {
    return deliver(
        ON_CONSENT, envelopes.envelope(new BehaviorConsentChanged(seeker, given, changedAt)));
  }

  public Result<Void> preferences(JobSeekerId seeker, PreferencesPayload payload) {
    return deliver(ON_PREFERENCES, envelopes.envelope(new JobPreferencesChanged(seeker, payload)));
  }

  /** Preferences that only name locations (governorate codes). */
  public static PreferencesPayload preferredLocations(String... governorates) {
    return new PreferencesPayload(
        List.of(),
        List.of(),
        java.util.Arrays.stream(governorates).map(g -> new LocationPayload(g, null)).toList(),
        null,
        List.of());
  }

  public static PreferencesPayload preferredSalary(long min, long max) {
    return new PreferencesPayload(
        List.of(),
        List.of(),
        List.of(),
        new SalaryRangePayload(
            java.math.BigDecimal.valueOf(min), java.math.BigDecimal.valueOf(max), "ILS"),
        List.of());
  }

  public Result<Void> signal(JobSeekerId seeker, JobPostingId job, String type, double weight) {
    return deliver(
        ON_SIGNAL,
        envelopes.envelope(new BehaviorSignalRecorded(seeker, type, job, weight, clock.instant())));
  }

  public Result<Void> applied(JobSeekerId seeker, JobPostingId job, EmployerId employer) {
    return deliver(
        ON_APPLIED, envelopes.envelope(new JobApplied(UUID.randomUUID(), seeker, job, employer)));
  }

  public Result<Void> hired(JobSeekerId seeker, JobPostingId job) {
    return deliver(
        ON_HIRED,
        envelopes.envelope(new CandidateHired(UUID.randomUUID(), seeker, job, clock.instant())));
  }

  public Result<Void> paused(JobPostingId job) {
    return deliver(ON_JOB_PAUSED, envelopes.envelope(new JobPaused(job)));
  }

  public Result<Void> expired(JobPostingId job) {
    return deliver(ON_JOB_EXPIRED, envelopes.envelope(new JobExpired(job, clock.instant())));
  }

  public Result<Void> archived(JobPostingId job) {
    return deliver(ON_JOB_ARCHIVED, envelopes.envelope(new JobArchived(job)));
  }

  public Result<Void> suspended(JobPostingId job) {
    return deliver(
        ON_JOB_SUSPENDED,
        envelopes.envelope(new JobSuspended(job, JobSuspensionReason.POLICY_VIOLATION, ADMIN)));
  }

  /** #22 again for a known job (resume): the job profile is unchanged. */
  public Result<Void> republished(JobPostingId job, EmployerId employer) {
    return deliver(
        ON_JOB_PUBLISHED,
        envelopes.envelope(
            new JobPublished(
                job,
                employer,
                PostingSourceType.EMPLOYER,
                clock.instant(),
                LocalDate.of(2027, 1, 31))));
  }

  public Result<Void> employerDeactivated(EmployerId employer) {
    return deliver(
        ON_EMPLOYER_DEACTIVATED,
        envelopes.envelope(new EmployerDeactivated(employer, "SUSPENDED")));
  }

  public Result<Void> employerReactivated(EmployerId employer) {
    return deliver(
        ON_EMPLOYER_REACTIVATED,
        envelopes.envelope(new EmployerReactivated(employer, clock.instant())));
  }

  public EventEnvelope<AccountDeletionRequested> deletionRequested(JobSeekerId seeker) {
    return envelopes.envelope(new AccountDeletionRequested(seeker, clock.instant()));
  }

  public Result<Void> purge(JobSeekerId seeker) {
    return deliver(ON_DELETION, deletionRequested(seeker));
  }

  // ------------------------------------------------------------------ reads

  /** The seeker's recommended jobs, first 50, in order. */
  public List<RecommendedJobItem> recommended(JobSeekerId seeker) {
    Result<Page<RecommendedJobItem>> r =
        bus.ask(new GetJobRecommendations(seekerActor(seeker), 0, 50));
    assertThat(r.isSuccess()).as("read: recommendations -> %s", describe(r)).isTrue();
    return r.value().items();
  }

  public List<JobPostingId> recommendedIds(JobSeekerId seeker) {
    return recommended(seeker).stream().map(RecommendedJobItem::id).toList();
  }

  public java.util.Map<JobPostingId, Integer> percentages(
      JobSeekerId seeker, JobPostingId... jobs) {
    Result<java.util.Map<JobPostingId, Integer>> r =
        bus.ask(new GetMatchPercentages(seeker, Set.of(jobs)));
    assertThat(r.isSuccess()).as("read: percentages -> %s", describe(r)).isTrue();
    return r.value();
  }

  /** The ranked candidates of a job as its employer sees them, first 200. */
  public List<CandidateCardView> candidates(Actor employerUser, JobPostingId job) {
    Result<Page<CandidateCardView>> r = bus.ask(new GetRankedCandidates(employerUser, job, 0, 200));
    assertThat(r.isSuccess()).as("read: candidates -> %s", describe(r)).isTrue();
    return r.value().items();
  }

  public List<JobSeekerId> candidateIds(Actor employerUser, JobPostingId job) {
    return candidates(employerUser, job).stream().map(CandidateCardView::jobSeekerId).toList();
  }

  public Match match(JobSeekerId seeker, JobPostingId job) {
    return matches
        .findById(new MatchId(seeker, job))
        .orElseThrow(() -> new AssertionError("no match for " + seeker + " / " + job));
  }

  // ------------------------------------------------------------------ events

  public <E extends IntegrationEvent> List<E> published(Class<E> type) {
    return events.eventsOfType(type);
  }
}
