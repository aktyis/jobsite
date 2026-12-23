package org.jobsite.jobdiscovery.application.testkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobdiscovery.application.testkit.ResultAssertions.describe;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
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
import org.jobsite.employer.contracts.events.EmployerProfileUpdated;
import org.jobsite.employer.contracts.events.EmployerVerificationRevoked;
import org.jobsite.employer.contracts.events.EmployerVerified;
import org.jobsite.jobdiscovery.application.JobDiscoveryApplicationModule;
import org.jobsite.jobdiscovery.application.JobDiscoveryDependencies;
import org.jobsite.jobdiscovery.application.JobDiscoverySettings;
import org.jobsite.jobdiscovery.application.command.RecordJobSearched;
import org.jobsite.jobdiscovery.application.command.SaveSearch;
import org.jobsite.jobdiscovery.application.command.ToggleSavedJob;
import org.jobsite.jobdiscovery.application.query.SearchJobs;
import org.jobsite.jobdiscovery.application.testkit.Fixtures.Posting;
import org.jobsite.jobdiscovery.domain.model.AlertDelivery;
import org.jobsite.jobdiscovery.domain.model.EmployerListingInfo;
import org.jobsite.jobdiscovery.domain.model.GuestViewer;
import org.jobsite.jobdiscovery.domain.model.JobListingCard;
import org.jobsite.jobdiscovery.domain.model.JobPostingSnapshot;
import org.jobsite.jobdiscovery.domain.model.JobSearchResult;
import org.jobsite.jobdiscovery.domain.model.PageRequest;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobdiscovery.domain.model.SeekerViewer;
import org.jobsite.jobdiscovery.domain.model.SortOrder;
import org.jobsite.jobdiscovery.domain.model.Viewer;
import org.jobsite.jobposting.contracts.events.JobArchived;
import org.jobsite.jobposting.contracts.events.JobDeadlineExtended;
import org.jobsite.jobposting.contracts.events.JobExpired;
import org.jobsite.jobposting.contracts.events.JobPaused;
import org.jobsite.jobposting.contracts.events.JobPublished;
import org.jobsite.jobposting.contracts.events.JobSuspended;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.jobsite.jobposting.contracts.events.JobUpdated;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerDeactivated;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;
import org.jobsite.jobseekerprofile.contracts.events.ProfileVisibilityChanged;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;

/**
 * BC-12 assembled for acceptance tests as Foundations §5.6 / §10.3 prescribe: {@code
 * JobDiscoveryApplicationModule.handlers(new JobDiscoveryDependencies(...))} on an {@link
 * InMemoryBus}, repositories and ports replaced by the fakes of this package, {@link MutableClock},
 * {@link SequentialIdGenerator}, a module-bound {@link RecordingEventPublisher} behind a {@link
 * FaultyEventPublisher}. Incoming events go through {@link EnvelopeFactory} and {@link #deliver},
 * which emulates the inbox transaction: every in-memory store is snapshotted first and restored
 * when the handler fails or throws. Seeding goes through subscriber deliveries only.
 *
 * <p>K-42: a query cannot publish, so a search is {@code ask(SearchJobs)} followed by {@code
 * send(RecordJobSearched)} exactly as the API layer composes them ({@link #searchAndRecord}).
 */
public final class JobDiscoveryHarness {

  /** A Wednesday. */
  public static final Instant T0 = Instant.parse("2026-12-23T09:00:00Z");

  public static final ModuleId MODULE = new ModuleId("job-discovery");

  public static final String ON_JOB_PUBLISHED = "job-discovery.OnJobPublished";
  public static final String ON_JOB_UPDATED = "job-discovery.OnJobUpdated";
  public static final String ON_DEADLINE = "job-discovery.OnJobDeadlineExtended";
  public static final String ON_PAUSED = "job-discovery.OnJobPaused";
  public static final String ON_EXPIRED = "job-discovery.OnJobExpired";
  public static final String ON_ARCHIVED = "job-discovery.OnJobArchived";
  public static final String ON_SUSPENDED = "job-discovery.OnJobSuspended";
  public static final String ON_VERIFIED = "job-discovery.OnEmployerVerified";
  public static final String ON_REVOKED = "job-discovery.OnEmployerVerificationRevoked";
  public static final String ON_EMPLOYER_UPDATED = "job-discovery.OnEmployerProfileUpdated";
  public static final String ON_DELETION = "job-discovery.OnAccountDeletionRequested";
  public static final String ON_DEACTIVATED = "job-discovery.OnJobSeekerDeactivated";
  public static final String ON_REACTIVATED = "job-discovery.OnJobSeekerReactivated";
  public static final String ON_VISIBILITY = "job-discovery.OnProfileVisibilityChanged";
  public static final String ON_TAXONOMY = "job-discovery.OnTaxonomyUpdated";

  public static final AdminId ADMIN =
      new AdminId(UUID.fromString("00000000-0000-4000-a000-00000000ad11"));

  public final MutableClock clock = new MutableClock(T0);
  public final SequentialIdGenerator ids = new SequentialIdGenerator();
  public final RecordingEventPublisher events = new RecordingEventPublisher(MODULE);
  public final FaultyEventPublisher publisher;

  public final InMemoryInterestedListRepository interestedLists =
      new InMemoryInterestedListRepository();
  public final InMemorySavedSearchRepository savedSearches = new InMemorySavedSearchRepository();
  public final InMemorySeekerAlertStateRepository alertStates =
      new InMemorySeekerAlertStateRepository();
  public final InMemorySavedSearchMatchRepository matches =
      new InMemorySavedSearchMatchRepository();
  public final InMemoryPurgedSeekerRepository purged = new InMemoryPurgedSeekerRepository();
  public final InMemoryJobListingIndex index = new InMemoryJobListingIndex();
  public final InMemorySavedSearchQueryIndex percolator = new InMemorySavedSearchQueryIndex();
  public final FakeMatchingQueryPort matching = new FakeMatchingQueryPort();
  public final FakeQueryUnderstandingPort understanding = new FakeQueryUnderstandingPort();
  public final FakeJobPostingReaderPort postings = new FakeJobPostingReaderPort();
  public final FakeEmployerPublicProfilePort employers = new FakeEmployerPublicProfilePort();
  public final FakeTaxonomyPort taxonomy = new FakeTaxonomyPort();
  public final FakeFeaturedJobsPort featured = new FakeFeaturedJobsPort();
  public final FakeLogoUrlPort logos = new FakeLogoUrlPort();
  public final FakeSeekerLock seekerLock = new FakeSeekerLock();

  public final JobDiscoveryDependencies deps;
  public final InMemoryBus bus;

  /** Envelopes of incoming events, ids far from the module's own sequence. */
  public final EnvelopeFactory envelopes =
      new EnvelopeFactory(clock, new SequentialIdGenerator(0x10000));

  private final AtomicLong seq = new AtomicLong(0xC0001L);

  public JobDiscoveryHarness() {
    this(JobDiscoverySettings.defaults());
  }

  public JobDiscoveryHarness(JobDiscoverySettings settings) {
    EventPublisher timeline =
        new EventPublisher() {
          @Override
          public void publish(IntegrationEvent event) {
            percolator.note("publish:" + event.getClass().getSimpleName());
            events.publish(event);
          }

          @Override
          public void publishAll(java.util.Collection<? extends IntegrationEvent> all) {
            all.forEach(this::publish);
          }
        };
    publisher = new FaultyEventPublisher(timeline);
    deps =
        new JobDiscoveryDependencies(
            interestedLists,
            savedSearches,
            alertStates,
            matches,
            purged,
            index,
            percolator,
            matching,
            understanding,
            postings,
            employers,
            taxonomy,
            featured,
            logos,
            seekerLock,
            settings,
            clock,
            ids,
            publisher);
    bus = InMemoryBus.of(JobDiscoveryApplicationModule.handlers(deps));
  }

  // ------------------------------------------------------------------ transaction emulation

  private List<Snapshottable> stores() {
    return List.of(interestedLists, savedSearches, alertStates, matches, purged, index, percolator);
  }

  /**
   * Runs the named subscriber like one inbox row: a {@code Failure} or an exception rolls the
   * in-memory stores back (the exception is rethrown).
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

  public void deliverOk(String handler, EventEnvelope<?> envelope) {
    Result<Void> r = deliver(handler, envelope);
    assertThat(r.isSuccess()).as("seed: %s -> %s", handler, describe(r)).isTrue();
  }

  // ------------------------------------------------------------------ identities and actors

  private UUID nextUuid() {
    return new UUID(0x0000_0000_0000_4000L, 0x8000_0000_0000_0000L | seq.getAndIncrement());
  }

  /** Ids made in this order sort in this order. */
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

  public static Viewer seekerViewer(JobSeekerId seeker) {
    return new SeekerViewer(seeker);
  }

  public static Viewer guest() {
    return new GuestViewer(null);
  }

  public static Viewer guest(UUID sessionId) {
    return new GuestViewer(sessionId);
  }

  public static Actor seekerActor(JobSeekerId seeker) {
    return TestActors.jobSeeker(new UserAccountId(seeker.value()));
  }

  // ------------------------------------------------------------------ seeding (subscribers only)

  /** A posting the reader answers for, without delivering any event. */
  public JobPostingId reader(Posting posting) {
    postings.put(posting.build());
    return posting.id();
  }

  /** The employer profile the BC-05 reader answers; the logo document is {@code logoDocument}. */
  public void employer(
      EmployerId employer, String name, DocumentId logoDocument, String sector, boolean badge) {
    employers.put(new EmployerListingInfo(employer, name, logoDocument, sector, badge));
  }

  /** A new posting with the id: reader updated, then #22 delivered. */
  public JobPostingId publish(Posting posting) {
    reader(posting);
    deliverOk(ON_JOB_PUBLISHED, publishedEvent(posting.id()));
    return posting.id();
  }

  public EventEnvelope<JobPublished> publishedEvent(JobPostingId job) {
    return publishedEvent(postings.findById(job).orElseThrow());
  }

  /** The #22 envelope for a snapshot the reader may not (or no longer) answer for. */
  public EventEnvelope<JobPublished> publishedEvent(JobPostingSnapshot snapshot) {
    JobPostingId job = snapshot.jobPostingId();
    return envelopes.envelope(
        new JobPublished(
            job,
            snapshot.employerId(),
            "PARTNER".equals(snapshot.sourceType())
                ? PostingSourceType.PARTNER
                : PostingSourceType.EMPLOYER,
            snapshot.publishedAt(),
            snapshot.deadline()));
  }

  public Result<Void> published(JobPostingSnapshot snapshot) {
    return deliver(ON_JOB_PUBLISHED, publishedEvent(snapshot));
  }

  public Result<Void> published(JobPostingId job) {
    return deliver(ON_JOB_PUBLISHED, publishedEvent(job));
  }

  public Result<Void> updated(JobPostingId job) {
    return deliver(ON_JOB_UPDATED, envelopes.envelope(new JobUpdated(job, List.of("title"))));
  }

  public Result<Void> deadlineExtended(JobPostingId job, java.time.LocalDate deadline) {
    return deliver(ON_DEADLINE, envelopes.envelope(new JobDeadlineExtended(job, deadline)));
  }

  public Result<Void> paused(JobPostingId job) {
    return deliver(ON_PAUSED, envelopes.envelope(new JobPaused(job)));
  }

  public Result<Void> expired(JobPostingId job) {
    return deliver(ON_EXPIRED, envelopes.envelope(new JobExpired(job, clock.instant())));
  }

  public Result<Void> archived(JobPostingId job) {
    return deliver(ON_ARCHIVED, envelopes.envelope(new JobArchived(job)));
  }

  public Result<Void> suspended(JobPostingId job) {
    return deliver(
        ON_SUSPENDED,
        envelopes.envelope(new JobSuspended(job, JobSuspensionReason.POLICY_VIOLATION, ADMIN)));
  }

  public Result<Void> employerVerified(EmployerId employer) {
    return deliver(
        ON_VERIFIED,
        envelopes.envelope(new EmployerVerified(employer, "REGISTRY", clock.instant())));
  }

  public Result<Void> employerRevoked(EmployerId employer) {
    return deliver(
        ON_REVOKED,
        envelopes.envelope(new EmployerVerificationRevoked(employer, "FRAUD", clock.instant())));
  }

  public Result<Void> employerProfileUpdated(EmployerId employer) {
    return deliver(
        ON_EMPLOYER_UPDATED,
        envelopes.envelope(new EmployerProfileUpdated(employer, List.of("name"))));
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

  public Result<Void> visibility(JobSeekerId seeker, String visibility) {
    return deliver(
        ON_VISIBILITY, envelopes.envelope(new ProfileVisibilityChanged(seeker, visibility)));
  }

  public EventEnvelope<AccountDeletionRequested> deletionRequested(JobSeekerId seeker) {
    return envelopes.envelope(new AccountDeletionRequested(seeker, clock.instant()));
  }

  public Result<Void> purge(JobSeekerId seeker) {
    return deliver(ON_DELETION, deletionRequested(seeker));
  }

  public Result<Void> taxonomyUpdated() {
    return deliver(
        ON_TAXONOMY,
        envelopes.envelope(
            new TaxonomyUpdated(
                new TaxonomyVersion(2),
                List.of(new TaxonomyChange(TaxonomyItemType.SKILL, "S1", ChangeType.RENAMED)))));
  }

  // ------------------------------------------------------------------ commands and queries

  public Result<JobSearchResult> search(Viewer viewer, SearchCriteria criteria) {
    return search(viewer, criteria, SortOrder.RELEVANCE_OR_MATCH, new PageRequest(0, 20));
  }

  public Result<JobSearchResult> search(
      Viewer viewer, SearchCriteria criteria, SortOrder sort, PageRequest page) {
    return bus.ask(new SearchJobs(criteria, sort, page, viewer, Language.EN));
  }

  /** What the controller does: ask, then record {@code JobSearched} with the total as count. */
  public Result<JobSearchResult> searchAndRecord(
      Viewer viewer, SearchCriteria criteria, SortOrder sort, PageRequest page) {
    Result<JobSearchResult> r = search(viewer, criteria, sort, page);
    if (r.isSuccess()) {
      Result<Void> recorded =
          bus.send(new RecordJobSearched(viewer, criteria, (int) r.value().total()));
      assertThat(recorded.isSuccess()).as("record: %s", describe(recorded)).isTrue();
    }
    return r;
  }

  /** The job ids of the items of a first-page search, in order. */
  public List<JobPostingId> searchIds(Viewer viewer, SearchCriteria criteria) {
    return ids(search(viewer, criteria));
  }

  public static List<JobPostingId> ids(Result<JobSearchResult> r) {
    assertThat(r.isSuccess()).as("search -> %s", describe(r)).isTrue();
    return r.value().items().stream().map(JobDiscoveryHarness::idOf).toList();
  }

  public static JobPostingId idOf(JobListingCard card) {
    return new JobPostingId(card.jobPostingId());
  }

  public Result<org.jobsite.jobdiscovery.domain.model.ToggleResult> toggle(
      JobSeekerId seeker, JobPostingId job) {
    return bus.send(new ToggleSavedJob(seeker, job));
  }

  public Result<SavedSearchId> saveSearch(
      JobSeekerId owner, String name, SearchCriteria criteria, boolean alert) {
    return bus.send(new SaveSearch(owner, name, criteria, alert, AlertDelivery.IMMEDIATE));
  }

  public SavedSearchId saveSearchOk(
      JobSeekerId owner, String name, SearchCriteria criteria, boolean alert) {
    Result<SavedSearchId> r = saveSearch(owner, name, criteria, alert);
    assertThat(r.isSuccess()).as("seed: save search -> %s", describe(r)).isTrue();
    return r.value();
  }

  public <E extends IntegrationEvent> List<E> published(Class<E> type) {
    return events.eventsOfType(type);
  }
}
