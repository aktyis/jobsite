package org.jobsite.applicationtracking.acceptance.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.applicationtracking.acceptance.support.ResultAssertions.assertSuccess;
import static org.jobsite.applicationtracking.acceptance.support.ResultAssertions.describe;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.jobsite.applicationtracking.application.ApplicationTrackingApplicationModule;
import org.jobsite.applicationtracking.application.ApplicationTrackingDependencies;
import org.jobsite.applicationtracking.application.command.ApplyToJob;
import org.jobsite.applicationtracking.application.command.ChangeApplicationStatus;
import org.jobsite.applicationtracking.application.command.OpenApplication;
import org.jobsite.applicationtracking.application.command.WithdrawApplication;
import org.jobsite.applicationtracking.application.process.ApplicationClosureWorker;
import org.jobsite.applicationtracking.application.query.EmployerApplicationDetail;
import org.jobsite.applicationtracking.application.query.EmployerApplicationView;
import org.jobsite.applicationtracking.application.query.ListEmployerApplications;
import org.jobsite.applicationtracking.application.query.ListMyApplications;
import org.jobsite.applicationtracking.application.query.SeekerApplicationView;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.applicationtracking.domain.model.ApplyOutcome;
import org.jobsite.applicationtracking.domain.model.JobSnapshot;
import org.jobsite.applicationtracking.domain.model.PostingSource;
import org.jobsite.applicationtracking.domain.model.SeekerProfileSnapshot;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.InMemoryBus;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.jobposting.contracts.events.JobExpired;
import org.jobsite.jobposting.contracts.events.JobSuspended;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerDeactivated;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;

/**
 * BC-13 assembled for acceptance tests as Foundations §5.6 / §10.3 prescribe: {@code
 * ApplicationTrackingApplicationModule.handlers(new ApplicationTrackingDependencies(...))} on an
 * {@link InMemoryBus}, repositories and ports replaced by the fakes of this package, {@link
 * MutableClock}, {@link SequentialIdGenerator} and a module-bound {@link RecordingEventPublisher}
 * behind a {@link FaultyEventPublisher}. The {@link ApplicationClosureWorker} is driven
 * synchronously (no scheduler). Incoming events go through {@link EnvelopeFactory} and {@link
 * #deliver}, which emulates the inbox transaction: every in-memory store is snapshotted first and
 * restored when the handler fails or throws (the bus does not roll fakes back).
 *
 * <p>The clock is {@link MutableClock}; every time a test asserts is read from it, and an event
 * that must carry another time gets an envelope built with {@link #envelopeAt}.
 */
public final class ApplicationTrackingHarness {

  /** A Wednesday morning, UTC. */
  public static final Instant T0 = Instant.parse("2026-12-23T09:00:00Z");

  public static final ModuleId MODULE = new ModuleId("application-tracking");

  public static final String ON_JOB_EXPIRED = "application-tracking.OnJobExpired";
  public static final String ON_JOB_SUSPENDED = "application-tracking.OnJobSuspended";
  public static final String ON_DELETION = "application-tracking.OnAccountDeletionRequested";
  public static final String ON_DEACTIVATED = "application-tracking.OnJobSeekerDeactivated";
  public static final String ON_REACTIVATED = "application-tracking.OnJobSeekerReactivated";

  public static final AdminId ADMIN =
      new AdminId(UUID.fromString("00000000-0000-4000-a000-00000000ad13"));

  public final MutableClock clock = new MutableClock(T0);
  public final SequentialIdGenerator ids = new SequentialIdGenerator();
  public final RecordingEventPublisher events = new RecordingEventPublisher(MODULE);
  public final FaultyEventPublisher publisher = new FaultyEventPublisher(events);

  public final InMemoryApplicationRepository applications = new InMemoryApplicationRepository();
  public final InMemoryProfileSnapshotRepository snapshots =
      new InMemoryProfileSnapshotRepository();
  public final InMemoryPendingJobClosureRepository closures =
      new InMemoryPendingJobClosureRepository();
  public final InMemoryApplicantVisibilityRepository visibility =
      new InMemoryApplicantVisibilityRepository();
  public final InMemoryPurgedSeekerRepository purged = new InMemoryPurgedSeekerRepository();
  public final InMemoryApplicationReadRepository reads =
      new InMemoryApplicationReadRepository(applications, visibility);
  public final FakeJobPostingPort jobs = new FakeJobPostingPort();
  public final FakeSeekerProfileSnapshotPort profiles = new FakeSeekerProfileSnapshotPort();
  public final FakeEmployerMembershipPort memberships = new FakeEmployerMembershipPort();
  public final FakeEmployerNamePort employerNames = new FakeEmployerNamePort();
  public final FakeResumeLinkPort resumeLinks = new FakeResumeLinkPort();
  public final FakeSeekerLock seekerLock = new FakeSeekerLock();

  public final ApplicationTrackingDependencies deps;
  public final InMemoryBus bus;
  public final ApplicationClosureWorker worker;

  /** Envelopes of incoming events, event ids far from the module's own id sequence. */
  public final EnvelopeFactory envelopes =
      new EnvelopeFactory(clock, new SequentialIdGenerator(0x10000));

  private final AtomicLong seq = new AtomicLong(0xB0001L);
  private final AtomicLong envelopeBase = new AtomicLong(0x20000);
  private final Map<JobSeekerId, DocumentId> resumeOf = new HashMap<>();
  private final Set<JobSeekerId> profiled = new HashSet<>();

  public ApplicationTrackingHarness() {
    deps =
        new ApplicationTrackingDependencies(
            applications,
            snapshots,
            closures,
            jobs,
            profiles,
            memberships,
            employerNames,
            resumeLinks,
            clock,
            ids,
            publisher,
            visibility,
            purged,
            reads,
            seekerLock);
    bus = InMemoryBus.of(ApplicationTrackingApplicationModule.handlers(deps));
    worker = ApplicationTrackingApplicationModule.closureWorker(deps, bus);
  }

  // ------------------------------------------------------------------ transaction emulation

  private List<Snapshottable> stores() {
    return List.of(applications, snapshots, closures, visibility, purged);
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

  /**
   * One tick of the closure worker, repeated while a work item is left (at most three ticks): a job
   * with up to 100 open applications needs one pass, the loop only makes the helper independent of
   * whether the item is deleted in the same tick or in the next one.
   */
  public void runClosure() {
    for (int tick = 0; tick < 3; tick++) {
      worker.runOnce();
      if (closures.size() == 0) {
        return;
      }
    }
  }

  // ------------------------------------------------------------------ identities

  private UUID nextUuid() {
    return new UUID(0x0000_0000_0000_4000L, 0x8000_0000_0000_0000L | seq.getAndIncrement());
  }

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

  public DocumentId newDocument() {
    return new DocumentId(nextUuid());
  }

  // ------------------------------------------------------------------ actors

  /** The acting seeker: user account id = seeker id (G-XQ-12). */
  public Actor seekerActor(JobSeekerId seeker) {
    return TestActors.jobSeeker(new UserAccountId(seeker.value()));
  }

  /** A new RECRUITER of the employer, registered with the membership port. */
  public Actor recruiter(EmployerId employer) {
    UserAccountId user = newUser();
    memberships.member(user, employer);
    return TestActors.employerRecruiter(user);
  }

  /** A new OWNER of the employer, registered with the membership port. */
  public Actor owner(EmployerId employer) {
    UserAccountId user = newUser();
    memberships.member(user, employer);
    return TestActors.employerOwner(user);
  }

  /** An employer user who is not registered with any employer. */
  public Actor strangerEmployer() {
    return TestActors.employerRecruiter(newUser());
  }

  // ------------------------------------------------------------------ seeding

  /** An ACTIVE employer-sourced job; the employer gets the name {@link Fixtures#EMPLOYER_NAME}. */
  public JobPostingId employerJob(EmployerId employer) {
    return employerJob(newJob(), employer, Fixtures.JOB_TITLE);
  }

  public JobPostingId employerJob(JobPostingId job, EmployerId employer, String title) {
    jobs.put(
        new JobSnapshot(job, "ACTIVE", PostingSource.EMPLOYER, employer, null, title, Language.EN));
    employerNames.put(employer, Fixtures.EMPLOYER_NAME);
    return job;
  }

  /** The seeker's confirmed profile: ACTIVE, revision 7, the given CV (null = none). */
  public SeekerProfileSnapshot profile(JobSeekerId seeker, DocumentId resume) {
    SeekerProfileSnapshot profile =
        new SeekerProfileSnapshot(
            "ACTIVE", Fixtures.profileJson(Fixtures.PROFILE_MARKER + "-" + seeker), 7L, resume);
    profiles.put(seeker, profile);
    profiled.add(seeker);
    if (resume != null) {
      resumeOf.put(seeker, resume);
      resumeLinks.put(resume, Fixtures.cvUrl(resume.value().toString()));
    }
    return profile;
  }

  /** The CV registered by {@link #profile} or by {@link #apply}'s default profile. */
  public DocumentId resumeOf(JobSeekerId seeker) {
    return resumeOf.get(seeker);
  }

  /** Applies; the seeker gets a default profile with a CV when the test gave none. */
  public ApplicationId apply(JobSeekerId seeker, JobPostingId job) {
    if (!profiled.contains(seeker)) {
      profile(seeker, newDocument());
    }
    Result<ApplyOutcome> r = bus.send(new ApplyToJob(job, seekerActor(seeker)));
    ApplyOutcome outcome = assertSuccess(r);
    assertThat(outcome)
        .as("seed: apply -> %s", describe(r))
        .isInstanceOf(ApplyOutcome.Submitted.class);
    return ((ApplyOutcome.Submitted) outcome).applicationId();
  }

  /** Registers a profile of the seeker without a CV. */
  public SeekerProfileSnapshot profileWithoutResume(JobSeekerId seeker) {
    return profile(seeker, null);
  }

  public Application app(ApplicationId id) {
    return applications.get(id);
  }

  public void open(ApplicationId id, Actor employerUser) {
    assertSuccess(bus.send(new OpenApplication(id, employerUser)));
  }

  public void change(ApplicationId id, ApplicationStatus target, Actor employerUser) {
    assertSuccess(bus.send(new ChangeApplicationStatus(id, target, employerUser)));
  }

  public void withdraw(ApplicationId id, JobSeekerId seeker) {
    assertSuccess(bus.send(new WithdrawApplication(id, seekerActor(seeker))));
  }

  /** What {@link #application} returns. */
  public record Seeded(
      ApplicationId id,
      JobSeekerId seeker,
      JobPostingId job,
      EmployerId employer,
      Actor recruiter) {}

  /**
   * A fresh application (own seeker, job, employer, recruiter) driven to {@code status} through the
   * module's own commands (CLOSED through #26 and the worker). Recorded events are cleared and the
   * clock moved on by a minute, so a test sees only what it does next.
   */
  public Seeded application(ApplicationStatus status) {
    EmployerId employer = newEmployer();
    JobPostingId job = employerJob(employer);
    JobSeekerId seeker = newSeeker();
    Actor recruiter = recruiter(employer);
    ApplicationId id = apply(seeker, job);
    clock.advance(Duration.ofMinutes(1));
    switch (status) {
      case SUBMITTED -> {}
      case VIEWED -> open(id, recruiter);
      case SHORTLISTED -> {
        open(id, recruiter);
        change(id, ApplicationStatus.SHORTLISTED, recruiter);
      }
      case HIRED -> {
        open(id, recruiter);
        change(id, ApplicationStatus.SHORTLISTED, recruiter);
        change(id, ApplicationStatus.HIRED, recruiter);
      }
      case REJECTED -> change(id, ApplicationStatus.REJECTED, recruiter);
      case WITHDRAWN -> withdraw(id, seeker);
      case CLOSED -> {
        expired(job);
        runClosure();
      }
    }
    assertThat(app(id).status()).as("seed: status of the fixture").isEqualTo(status);
    events.clear();
    resumeLinks.clearCalls();
    clock.advance(Duration.ofMinutes(1));
    return new Seeded(id, seeker, job, employer, recruiter);
  }

  /** The aggregate as a purge leaves it, written straight to the repository (a fixture). */
  public void purgeByFixture(ApplicationId id) {
    Application a = applications.get(id);
    a.purgeApplicantData(clock.instant());
    applications.save(a);
  }

  // ------------------------------------------------------------------ events of other modules

  /** An envelope whose occurredAt is {@code at} (a fresh event id). */
  public <E extends IntegrationEvent> EventEnvelope<E> envelopeAt(Instant at, E event) {
    return new EnvelopeFactory(
            new MutableClock(at), new SequentialIdGenerator(envelopeBase.getAndAdd(16)))
        .envelope(event);
  }

  public EventEnvelope<JobExpired> jobExpiredEnvelope(JobPostingId job) {
    return envelopes.envelope(new JobExpired(job, clock.instant()));
  }

  public Result<Void> expired(JobPostingId job) {
    return deliver(ON_JOB_EXPIRED, jobExpiredEnvelope(job));
  }

  public EventEnvelope<JobSuspended> jobSuspendedEnvelope(JobPostingId job) {
    return envelopes.envelope(new JobSuspended(job, JobSuspensionReason.POLICY_VIOLATION, ADMIN));
  }

  public Result<Void> suspended(JobPostingId job) {
    return deliver(ON_JOB_SUSPENDED, jobSuspendedEnvelope(job));
  }

  public EventEnvelope<JobSeekerDeactivated> deactivatedEnvelope(JobSeekerId seeker) {
    return envelopes.envelope(new JobSeekerDeactivated(seeker, "USER_REQUEST", false));
  }

  public Result<Void> deactivate(JobSeekerId seeker) {
    return deliver(ON_DEACTIVATED, deactivatedEnvelope(seeker));
  }

  public EventEnvelope<JobSeekerReactivated> reactivatedEnvelope(JobSeekerId seeker) {
    return envelopes.envelope(new JobSeekerReactivated(seeker, false, clock.instant()));
  }

  public Result<Void> reactivate(JobSeekerId seeker) {
    return deliver(ON_REACTIVATED, reactivatedEnvelope(seeker));
  }

  public EventEnvelope<AccountDeletionRequested> deletionRequested(JobSeekerId seeker) {
    return envelopes.envelope(new AccountDeletionRequested(seeker, clock.instant()));
  }

  /** #8 as a new delivery: every call has a new event id (BC-04 re-publishes when STALLED). */
  public Result<Void> purge(JobSeekerId seeker) {
    return deliver(ON_DELETION, deletionRequested(seeker));
  }

  // ------------------------------------------------------------------ reads

  public List<SeekerApplicationView> myApplications(JobSeekerId seeker) {
    Result<Page<SeekerApplicationView>> r =
        bus.ask(new ListMyApplications(seekerActor(seeker), 0, 50));
    assertThat(r.isSuccess()).as("read: my applications -> %s", describe(r)).isTrue();
    return r.value().items();
  }

  public List<EmployerApplicationView> employerList(Actor employerUser, JobPostingId job) {
    Result<Page<EmployerApplicationView>> r =
        bus.ask(new ListEmployerApplications(employerUser, job, null, 0, 50));
    assertThat(r.isSuccess()).as("read: employer applications -> %s", describe(r)).isTrue();
    return r.value().items();
  }

  public List<UUID> employerListIds(Actor employerUser, JobPostingId job) {
    return employerList(employerUser, job).stream()
        .map(EmployerApplicationView::applicationId)
        .toList();
  }

  public EmployerApplicationDetail openDetail(ApplicationId id, Actor employerUser) {
    return assertSuccess(bus.send(new OpenApplication(id, employerUser)));
  }

  public <E extends IntegrationEvent> List<E> published(Class<E> type) {
    return events.eventsOfType(type);
  }

  public URI resumeUrlOf(JobSeekerId seeker) {
    return Fixtures.cvUrl(resumeOf.get(seeker).value().toString());
  }
}
