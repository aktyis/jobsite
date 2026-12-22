package org.jobsite.activitytracking.acceptance.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.jobsite.activitytracking.application.ActivityTrackingApplicationModule;
import org.jobsite.activitytracking.application.ActivityTrackingDependencies;
import org.jobsite.activitytracking.application.ActivityTrackingSettings;
import org.jobsite.activitytracking.application.process.RetentionPurgeProcess;
import org.jobsite.activitytracking.contracts.api.ActivityReportReader;
import org.jobsite.activitytracking.contracts.api.PurgeRunReader;
import org.jobsite.activitytracking.contracts.events.BehaviorSignalRecorded;
import org.jobsite.activitytracking.domain.model.ActivityRecord;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.applicationtracking.contracts.events.ApplicationStatusChanged;
import org.jobsite.applicationtracking.contracts.events.CandidateHired;
import org.jobsite.applicationtracking.contracts.events.JobApplied;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.buildingblocks.testing.InMemoryBus;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.employer.contracts.events.EmployerRegistered;
import org.jobsite.identityaccess.contracts.events.AccountLocked;
import org.jobsite.identityaccess.contracts.events.UserAccountActivated;
import org.jobsite.jobdiscovery.contracts.events.JobSaved;
import org.jobsite.jobdiscovery.contracts.events.JobSearched;
import org.jobsite.jobdiscovery.contracts.events.JobViewed;
import org.jobsite.jobdiscovery.contracts.events.SearchSaved;
import org.jobsite.jobposting.contracts.events.JobPublished;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.BehaviorConsentChanged;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerRegistered;
import org.jobsite.jobseekerprofile.contracts.events.OnboardingLevelCompleted;
import org.jobsite.matching.contracts.events.CandidateAddedToTalentPool;
import org.jobsite.matching.contracts.events.CandidateSearchPerformed;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.jobsite.matching.contracts.events.ShortlistGenerated;
import org.jobsite.partnerintegration.contracts.events.PartnerOnboarded;

/**
 * BC-10 assembled for acceptance tests as Foundations §5.6 / §10.3 prescribe: {@code
 * ActivityTrackingApplicationModule.handlers(new ActivityTrackingDependencies(...))} on an {@link
 * InMemoryBus}, the five repositories replaced by the in-memory fakes of this package, a {@link
 * MutableClock}, a {@link SequentialIdGenerator} and a module-bound {@link
 * RecordingEventPublisher}. BC-10 only consumes events, so every input is a real contract record in
 * an envelope from {@link EnvelopeFactory}, delivered by handler name (slice plan rule 4).
 *
 * <p>Tests never build a domain object: records are seeded by delivering events (with the shared
 * clock set to the wanted {@code occurredAt}) and read back through the fakes (§10.3).
 */
public final class ActivityTrackingHarness {

  /** 2027-12-01 00:00 UTC: the clock of T-BC10-A09. */
  public static final Instant T0 = Instant.parse("2027-12-01T00:00:00Z");

  public static final ModuleId MODULE = new ModuleId("activity-tracking");

  /** Handler names of slice plan rule 4 / Q-BC10-P02, by consumed event type. */
  public static final Map<Class<? extends IntegrationEvent>, String> HANDLERS =
      Map.ofEntries(
          Map.entry(JobSeekerRegistered.class, "activity-tracking.OnJobSeekerRegistered"),
          Map.entry(OnboardingLevelCompleted.class, "activity-tracking.OnOnboardingLevelCompleted"),
          Map.entry(JobSeekerReactivated.class, "activity-tracking.OnJobSeekerReactivated"),
          Map.entry(EmployerRegistered.class, "activity-tracking.OnEmployerRegistered"),
          Map.entry(JobPublished.class, "activity-tracking.OnJobPublished"),
          Map.entry(JobSearched.class, "activity-tracking.OnJobSearched"),
          Map.entry(JobViewed.class, "activity-tracking.OnJobViewed"),
          Map.entry(JobSaved.class, "activity-tracking.OnJobSaved"),
          Map.entry(SearchSaved.class, "activity-tracking.OnSearchSaved"),
          Map.entry(MatchGenerated.class, "activity-tracking.OnMatchGenerated"),
          Map.entry(ShortlistGenerated.class, "activity-tracking.OnShortlistGenerated"),
          Map.entry(
              CandidateAddedToTalentPool.class, "activity-tracking.OnCandidateAddedToTalentPool"),
          Map.entry(CandidateSearchPerformed.class, "activity-tracking.OnCandidateSearchPerformed"),
          Map.entry(PartnerOnboarded.class, "activity-tracking.OnPartnerOnboarded"),
          Map.entry(JobApplied.class, "activity-tracking.OnJobApplied"),
          Map.entry(ApplicationStatusChanged.class, "activity-tracking.OnApplicationStatusChanged"),
          Map.entry(CandidateHired.class, "activity-tracking.OnCandidateHired"),
          Map.entry(AccountLocked.class, "activity-tracking.OnAccountLocked"),
          Map.entry(UserAccountActivated.class, "activity-tracking.OnUserAccountActivated"),
          Map.entry(
              BehaviorConsentChanged.class, "activity-tracking.BehaviorConsentChangedSubscriber"),
          Map.entry(
              AccountDeletionRequested.class,
              "activity-tracking.AccountDeletionRequestedSubscriber"));

  public final MutableClock clock = new MutableClock(T0);
  public final SequentialIdGenerator ids = new SequentialIdGenerator();
  public final RecordingEventPublisher events = new RecordingEventPublisher(MODULE);

  public final InMemoryActivityRecordRepository records = new InMemoryActivityRecordRepository();
  public final InMemorySeekerConsentRepository consents = new InMemorySeekerConsentRepository();
  public final InMemoryPurgedSeekerRepository purged = new InMemoryPurgedSeekerRepository();
  public final InMemoryPurgeRunRepository purgeRuns = new InMemoryPurgeRunRepository();
  public final InMemoryActivityReportRepository reports =
      new InMemoryActivityReportRepository(records);

  public final ActivityTrackingDependencies deps;
  public final InMemoryBus bus;
  public final ActivityReportReader reportReader;
  public final PurgeRunReader purgeRunReader;
  public final RetentionPurgeProcess retention;

  /** Envelopes of incoming events, ids far from the module's own sequence. */
  public final EnvelopeFactory envelopes =
      new EnvelopeFactory(clock, new SequentialIdGenerator(0x10000));

  private final AtomicLong seq = new AtomicLong(0xA0001L);

  public ActivityTrackingHarness() {
    this(ActivityTrackingSettings.defaults());
  }

  /** The module with other settings (weights, retention, purge batch size). */
  public ActivityTrackingHarness(ActivityTrackingSettings settings) {
    deps =
        new ActivityTrackingDependencies(
            records, consents, purged, purgeRuns, reports, settings, clock, ids, events);
    bus = InMemoryBus.of(ActivityTrackingApplicationModule.handlers(deps));
    reportReader = ActivityTrackingApplicationModule.reportReader(bus);
    purgeRunReader = ActivityTrackingApplicationModule.purgeRunReader(bus);
    retention = ActivityTrackingApplicationModule.retentionPurgeProcess(deps, bus);
  }

  // ------------------------------------------------------------------ ids

  private UUID nextUuid() {
    return new UUID(0x0000_0000_0000_4000L, 0x8000_0000_0000_0000L | seq.getAndIncrement());
  }

  public JobSeekerId newSeeker() {
    return new JobSeekerId(nextUuid());
  }

  public EmployerId newEmployer() {
    return new EmployerId(nextUuid());
  }

  public JobPostingId newJob() {
    return new JobPostingId(nextUuid());
  }

  public UserAccountId newAccount() {
    return new UserAccountId(nextUuid());
  }

  public UUID newId() {
    return nextUuid();
  }

  // ------------------------------------------------------------------ delivery

  public <E extends IntegrationEvent> EventEnvelope<E> envelope(E event) {
    return envelopes.envelope(event);
  }

  /** Delivers an envelope to the one handler subscribed to its payload type (rule 4). */
  public Result<Void> deliver(EventEnvelope<?> envelope) {
    String handler = HANDLERS.get(envelope.payload().getClass());
    assertThat(handler)
        .as("no handler name known for %s", envelope.payload().getClass().getSimpleName())
        .isNotNull();
    return bus.deliver(handler, envelope);
  }

  /** Wraps the event in a new envelope (at the clock's now) and delivers it. */
  public Result<Void> deliver(IntegrationEvent event) {
    return deliver(envelope(event));
  }

  /** Delivers the event as if it had occurred at {@code at}; the clock is left at {@code at}. */
  public Result<Void> deliverAt(Instant at, IntegrationEvent event) {
    clock.set(at);
    return deliver(envelope(event));
  }

  /** #47 for the seeker, {@code changedAt} = now. */
  public void consent(JobSeekerId seeker, boolean given) {
    ResultAssertions.assertSuccess(
        deliver(new BehaviorConsentChanged(seeker, given, clock.instant())));
  }

  // ------------------------------------------------------------------ read-back

  public List<BehaviorSignalRecorded> signals() {
    return events.eventsOfType(BehaviorSignalRecorded.class);
  }

  public List<ActivityRecord> all() {
    return records.all();
  }

  /** The one record of the type (fails if there are none or several). */
  public ActivityRecord only(ActivityType type) {
    List<ActivityRecord> found = records.ofType(type);
    assertThat(found).as("records of type %s", type).hasSize(1);
    return found.get(0);
  }
}
