package org.jobsite.jobposting.acceptance.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.describe;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.InMemoryBus;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.employer.contracts.events.EmployerDeactivated;
import org.jobsite.jobposting.application.JobPostingApplicationModule;
import org.jobsite.jobposting.application.JobPostingDependencies;
import org.jobsite.jobposting.application.JobPostingFacade;
import org.jobsite.jobposting.application.JobPostingSettings;
import org.jobsite.jobposting.application.command.ArchiveJobPostingCommand;
import org.jobsite.jobposting.application.command.CreateJobPostingCommand;
import org.jobsite.jobposting.application.command.PauseJobPostingCommand;
import org.jobsite.jobposting.application.command.PublishJobPostingCommand;
import org.jobsite.jobposting.application.process.EmployerPostingPauseWorker;
import org.jobsite.jobposting.application.process.JobExpiryRunner;
import org.jobsite.jobposting.application.process.RetiredCodeFlagWorker;
import org.jobsite.jobposting.application.query.GetJobPostingQuery;
import org.jobsite.jobposting.application.query.GetStatusHistoryQuery;
import org.jobsite.jobposting.application.query.JobPostingDetailsView;
import org.jobsite.jobposting.application.query.StatusHistoryEntryView;
import org.jobsite.jobposting.contracts.api.JobPostingAdminReader;
import org.jobsite.jobposting.contracts.api.JobPostingModerationApi;
import org.jobsite.jobposting.contracts.api.JobPostingReader;
import org.jobsite.jobposting.contracts.api.JobPostingSchemaCompliance;
import org.jobsite.jobposting.contracts.api.JobPostingStatusChangeView;
import org.jobsite.jobposting.contracts.api.JobPostingView;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.jobsite.jobposting.domain.model.ExternalJobRef;
import org.jobsite.partnerintegration.contracts.events.JobImportedFromPartner;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;

/**
 * BC-07 assembled for acceptance tests as Foundations §5.6 / §10.3 prescribe: {@code
 * JobPostingApplicationModule.handlers(new JobPostingDependencies(...))} on an {@link InMemoryBus},
 * the repositories and domain ports replaced by the fakes of this package, {@link MutableClock}
 * (UTC; "today" in {@code Asia/Hebron}), {@link SequentialIdGenerator}, a module-bound {@link
 * RecordingEventPublisher}. The four {@code contracts.api} interfaces are the one {@code
 * JobPostingFacade} over the same bus (K-47 provider rule, plan rule 5). The workers get a {@link
 * UnitTrackingBus}, so each top-level send they make is a tracked unit. Incoming events go through
 * {@link EnvelopeFactory} + {@code deliver} with the subscriber names of plan S8–S10.
 *
 * <p>Seed helpers use public commands, the facade, the workers and subscriber deliveries only; no
 * domain object is built by a test. Read-back through the fakes is allowed (§10.3).
 */
public final class JobPostingHarness {

  /** 2026-11-28 10:00 in Asia/Hebron (T-BC07-A03 clock). */
  public static final Instant T0 = Instant.parse("2026-11-28T08:00:00Z");

  public static final ZoneId ZONE = ZoneId.of("Asia/Hebron");
  public static final ModuleId MODULE = new ModuleId("job-posting");
  public static final String IMPORT_SUBSCRIBER = "job-posting.JobImportedFromPartnerSubscriber";
  public static final String EMPLOYER_DEACTIVATED_SUBSCRIBER =
      "job-posting.EmployerDeactivatedSubscriber";
  public static final String TAXONOMY_SUBSCRIBER = "job-posting.TaxonomyUpdatedSubscriber";
  public static final String SOURCE_NAME = "samplejobsite.ps";

  public static final AdminId ADMIN =
      new AdminId(UUID.fromString("00000000-0000-4000-a000-00000000ad01"));
  public static final PartnerId PARTNER =
      new PartnerId(UUID.fromString("00000000-0000-4000-a000-0000000a0001"));
  public static final PartnerId OTHER_PARTNER =
      new PartnerId(UUID.fromString("00000000-0000-4000-a000-0000000a0002"));

  /** An employer and its OWNER member. */
  public record Emp(EmployerId employerId, UserAccountId owner) {
    public Actor actor() {
      return TestActors.employerOwner(owner);
    }
  }

  public final MutableClock clock = new MutableClock(T0);
  public final SequentialIdGenerator ids = new SequentialIdGenerator();
  public final RecordingEventPublisher events = new RecordingEventPublisher(MODULE);

  public final InMemoryJobPostingRepository postings = new InMemoryJobPostingRepository();
  public final InMemoryEmployerPauseTaskRepository pauseTasks =
      new InMemoryEmployerPauseTaskRepository();
  public final InMemoryRetiredCodeFlagTaskRepository flagTasks =
      new InMemoryRetiredCodeFlagTaskRepository();
  public final FakeEmployerMembershipPort memberships = new FakeEmployerMembershipPort();
  public final FakeEmployerNamePort employerNames = new FakeEmployerNamePort();
  public final FakeTaxonomyCodeChecker taxonomy = new FakeTaxonomyCodeChecker();
  public final RecordingImportRejectionMetrics importMetrics =
      new RecordingImportRejectionMetrics();

  public final JobPostingDependencies deps;
  public final InMemoryBus bus;
  public final UnitTrackingBus workerBus;
  public final JobPostingFacade facade;
  public final JobPostingReader reader;
  public final JobPostingModerationApi moderation;
  public final JobPostingAdminReader adminReader;
  public final JobPostingSchemaCompliance compliance;
  public final JobExpiryRunner expiryRunner;
  public final EmployerPostingPauseWorker pauseWorker;
  public final RetiredCodeFlagWorker flagWorker;

  /** Envelopes of incoming events, ids far from the module's own sequence. */
  public final EnvelopeFactory envelopes =
      new EnvelopeFactory(clock, new SequentialIdGenerator(0x10000));

  private final AtomicLong employerSeq = new AtomicLong(0xE0001L);
  private final AtomicLong userSeq = new AtomicLong(0xB0001L);

  public JobPostingHarness() {
    this(JobPostingSettings.defaults());
  }

  /** The module with other settings (e.g. a small expiry batch, T-BC07-A08). */
  public JobPostingHarness(JobPostingSettings settings) {
    deps =
        new JobPostingDependencies(
            postings,
            pauseTasks,
            flagTasks,
            memberships,
            employerNames,
            taxonomy,
            new TestJsonLdSerializer(),
            importMetrics,
            settings,
            clock,
            ids,
            events);
    bus = InMemoryBus.of(JobPostingApplicationModule.handlers(deps));
    workerBus = new UnitTrackingBus(bus, postings);
    facade = JobPostingApplicationModule.facade(bus, bus);
    reader = facade;
    moderation = facade;
    adminReader = facade;
    compliance = facade;
    expiryRunner = JobPostingApplicationModule.expiryRunner(deps, workerBus, bus);
    pauseWorker = JobPostingApplicationModule.pauseWorker(deps, workerBus, bus);
    flagWorker = JobPostingApplicationModule.retiredCodeFlagWorker(deps, workerBus, bus);
  }

  // ------------------------------------------------------------------ time

  /** "Today" in the platform zone Asia/Hebron (BC07-Q08). */
  public LocalDate today() {
    return LocalDate.ofInstant(clock.instant(), ZONE);
  }

  /** A valid employer form, deadline 33 days ahead. */
  public Details details() {
    return Details.valid(today().plusDays(33));
  }

  // ------------------------------------------------------------------ employers

  public UserAccountId newUser() {
    return new UserAccountId(
        new UUID(0x0000_0000_0000_4000L, 0x8000_0000_0000_0000L | userSeq.getAndIncrement()));
  }

  /** A new employer E with an OWNER member known to the membership port. */
  public Emp givenEmployer() {
    EmployerId e =
        new EmployerId(
            new UUID(
                0x0000_0000_0000_4000L, 0x8000_0000_0000_0000L | employerSeq.getAndIncrement()));
    UserAccountId owner = newUser();
    memberships.add(owner, e, "OWNER");
    employerNames.name(e, "Acme Trading " + e.value().toString().substring(30));
    return new Emp(e, owner);
  }

  /** A RECRUITER member of the employer (G-XQ-34: full posting rights). */
  public Actor givenRecruiter(Emp e) {
    UserAccountId u = newUser();
    memberships.add(u, e.employerId(), "RECRUITER");
    return TestActors.employerRecruiter(u);
  }

  // ------------------------------------------------------------------ employer postings

  public Result<JobPostingId> create(Actor actor, Details d) {
    return bus.send(new CreateJobPostingCommand(actor, d.build()));
  }

  public JobPostingId givenDraft(Emp e) {
    return givenDraft(e, details());
  }

  public JobPostingId givenDraft(Emp e, Details d) {
    Result<JobPostingId> r = create(e.actor(), d);
    assertThat(r.isSuccess()).as("seed: create -> %s", describe(r)).isTrue();
    return r.value();
  }

  public Result<Void> publish(Emp e, JobPostingId id) {
    return bus.send(new PublishJobPostingCommand(e.actor(), id));
  }

  public JobPostingId givenActive(Emp e) {
    return givenActive(e, details());
  }

  public JobPostingId givenActive(Emp e, Details d) {
    JobPostingId id = givenDraft(e, d);
    Result<Void> r = publish(e, id);
    assertThat(r.isSuccess()).as("seed: publish -> %s", describe(r)).isTrue();
    return id;
  }

  public JobPostingId givenPaused(Emp e) {
    JobPostingId id = givenActive(e);
    Result<Void> r = bus.send(new PauseJobPostingCommand(e.actor(), id));
    assertThat(r.isSuccess()).as("seed: pause -> %s", describe(r)).isTrue();
    return id;
  }

  /**
   * An EXPIRED posting: deadline tomorrow, published, then the clock moves 2 days on and the expiry
   * runner runs. Note: moves the shared clock.
   */
  public JobPostingId givenExpired(Emp e) {
    JobPostingId id = givenActive(e, details().deadline(today().plusDays(1), true));
    clock.advance(Duration.ofDays(2));
    expiryRunner.runOnce();
    assertThat(view(id).status()).as("seed: expired").isEqualTo("EXPIRED");
    return id;
  }

  public JobPostingId givenArchived(Emp e) {
    JobPostingId id = givenActive(e);
    Result<Void> r = bus.send(new ArchiveJobPostingCommand(e.actor(), id));
    assertThat(r.isSuccess()).as("seed: archive -> %s", describe(r)).isTrue();
    return id;
  }

  public void givenSuspended(JobPostingId id) {
    Result<Void> r =
        moderation.suspend(id, ADMIN, JobSuspensionReason.POLICY_VIOLATION, "seed note");
    assertThat(r.isSuccess()).as("seed: suspend -> %s", describe(r)).isTrue();
  }

  // ------------------------------------------------------------------ partner postings (#35)

  public CanonicalJobPosting canonical(String ref) {
    return Canonical.compliant(ref, today()).build();
  }

  public EventEnvelope<JobImportedFromPartner> imported(
      PartnerId partner, String ref, CanonicalJobPosting job) {
    return envelopes.envelope(
        new JobImportedFromPartner(partner, ref, job, job.url(), SOURCE_NAME));
  }

  public Result<Void> deliverImport(EventEnvelope<JobImportedFromPartner> envelope) {
    return bus.deliver(IMPORT_SUBSCRIBER, envelope);
  }

  public Result<Void> importJob(String ref, CanonicalJobPosting job) {
    return deliverImport(imported(PARTNER, ref, job));
  }

  /** The posting of a partner ref, read back through the fake (§10.3). */
  public JobPostingId partnerPosting(PartnerId partner, String ref) {
    return postings
        .findByPartnerRef(partner, new ExternalJobRef(ref))
        .orElseThrow(() -> new AssertionError("no posting for partner ref " + ref))
        .id();
  }

  /** An ACTIVE partner posting imported from {@link #PARTNER} with a compliant job. */
  public JobPostingId givenPartnerPosting(String ref) {
    Result<Void> r = importJob(ref, canonical(ref));
    assertThat(r.isSuccess()).as("seed: import %s -> %s", ref, describe(r)).isTrue();
    return partnerPosting(PARTNER, ref);
  }

  // ------------------------------------------------------------------ other incoming events

  public EventEnvelope<EmployerDeactivated> employerDeactivated(EmployerId e, String reason) {
    return envelopes.envelope(new EmployerDeactivated(e, reason));
  }

  public Result<Void> deliverEmployerDeactivated(EventEnvelope<EmployerDeactivated> envelope) {
    return deliverTracked(EMPLOYER_DEACTIVATED_SUBSCRIBER, envelope);
  }

  public EventEnvelope<TaxonomyUpdated> taxonomyUpdated(
      long version, List<TaxonomyChange> changes) {
    return envelopes.envelope(new TaxonomyUpdated(new TaxonomyVersion(version), changes));
  }

  public Result<Void> deliverTaxonomyUpdated(EventEnvelope<TaxonomyUpdated> envelope) {
    return deliverTracked(TAXONOMY_SUBSCRIBER, envelope);
  }

  /** A delivery whose posting writes are recorded as one tracked unit named after the handler. */
  public Result<Void> deliverTracked(String handler, EventEnvelope<?> envelope) {
    postings.beginUnit(handler);
    try {
      return bus.deliver(handler, envelope);
    } finally {
      postings.endUnit();
    }
  }

  // ------------------------------------------------------------------ read-back

  public JobPostingView view(JobPostingId id) {
    return reader.findById(id).orElseThrow(() -> new AssertionError("no view for " + id));
  }

  /** The status history through the BC-14 reader (frozen contract). */
  public List<JobPostingStatusChangeView> history(JobPostingId id) {
    return adminReader.statusHistory(id);
  }

  /** The status history as the given caller sees it (query {@code GetStatusHistory}). */
  public Result<List<StatusHistoryEntryView>> historyAs(Actor actor, JobPostingId id) {
    return bus.ask(new GetStatusHistoryQuery(actor, id));
  }

  public Result<JobPostingDetailsView> getAs(Actor actor, JobPostingId id) {
    return bus.ask(new GetJobPostingQuery(actor, id));
  }

  /** Recorded events of one type for one posting, in order. */
  public <E extends IntegrationEvent> List<E> events(Class<E> type, JobPostingId id) {
    return events.eventsOfType(type).stream()
        .filter(e -> e.aggregateId().equals(id.value().toString()))
        .toList();
  }

  /** All recorded events for one posting, in order. */
  public List<IntegrationEvent> eventsFor(JobPostingId id) {
    return events.events().stream()
        .filter(e -> e.aggregateId().equals(id.value().toString()))
        .toList();
  }

  public static Actor admin() {
    return TestActors.admin(true);
  }
}
