package org.jobsite.jobdiscovery.application.subscriber;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobdiscovery.application.testkit.Fixtures.keywords;
import static org.jobsite.jobdiscovery.application.testkit.Fixtures.posting;
import static org.jobsite.jobdiscovery.application.testkit.ResultAssertions.assertFailure;
import static org.jobsite.jobdiscovery.application.testkit.ResultAssertions.assertSuccess;

import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.application.testkit.FakeLogoUrlPort;
import org.jobsite.jobdiscovery.application.testkit.JobDiscoveryHarness;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SubscribersTest {

  private JobDiscoveryHarness h;

  @BeforeEach
  void setUp() {
    h = new JobDiscoveryHarness();
  }

  private JobListingDocument doc(JobPostingId id) {
    return h.index.findById(id).orElseThrow();
  }

  // ---------------------------------------------------------------- projection

  @Test
  void publishedProjectsEmployerLogoRankAndJsonLd() {
    EmployerId emp = h.newEmployer();
    DocumentId logo = new DocumentId(UUID.randomUUID());
    h.employer(emp, "ACME", logo, "FINANCE", true);
    var p = posting(h.newJob()).employer(emp).education("BACHELOR").title("Accountant");
    h.postings.putJsonLd(p.id(), "{\"@type\":\"JobPosting\"}");
    h.publish(p);
    JobListingDocument d = doc(p.id());
    assertThat(d.companyName()).isEqualTo("ACME");
    assertThat(d.logoUrl()).isEqualTo(FakeLogoUrlPort.urlOf(logo));
    assertThat(d.hasVerifiedBadge()).isTrue();
    assertThat(d.sectorCode()).isEqualTo("FINANCE");
    assertThat(d.educationRank()).isEqualTo(3);
    assertThat(d.schemaOrgJsonLd()).isEqualTo("{\"@type\":\"JobPosting\"}");
    assertThat(d.searchable()).isTrue();
    assertThat(d.lastEventAt()).isEqualTo(JobDiscoveryHarness.T0);
  }

  @Test
  void publishedPartnerPostingUsesSourceNameAndNoLogo() {
    var p = posting(h.newJob()).partner("Partner Co", "https://p.test/j");
    h.publish(p);
    JobListingDocument d = doc(p.id());
    assertThat(d.companyName()).isEqualTo("Partner Co");
    assertThat(d.logoUrl()).isNull();
    assertThat(d.backlinkUrl()).isEqualTo(URI.create("https://p.test/j"));
  }

  @Test
  void logoFailureAndMissingDocumentGiveNoLogo() {
    EmployerId emp = h.newEmployer();
    h.employer(emp, "ACME", new DocumentId(UUID.randomUUID()), "FINANCE", false);
    h.logos.failing(true);
    var a = posting(h.newJob()).employer(emp);
    h.publish(a);
    assertThat(doc(a.id()).logoUrl()).isNull();
    h.logos.failing(false);
    h.logos.throwing(true);
    var b = posting(h.newJob()).employer(emp);
    h.publish(b);
    assertThat(doc(b.id()).logoUrl()).isNull();
    EmployerId e2 = h.newEmployer();
    h.employer(e2, "No logo", null, "IT", false);
    var c = posting(h.newJob()).employer(e2);
    h.publish(c);
    assertThat(doc(c.id()).logoUrl()).isNull();
  }

  @Test
  void publishedWhenPostingGoneIsIgnoredAndOutageRetries() {
    var p = posting(h.newJob());
    assertSuccess(h.published(p.build()));
    assertThat(h.index.size()).isZero();
    h.reader(p);
    var snapshot = p.build();
    h.postings.down(true);
    assertFailure(h.published(snapshot), "JOB_DISCOVERY_INDEX_UNAVAILABLE");
    h.postings.down(false);
    h.index.down(true);
    assertFailure(h.published(snapshot), "JOB_DISCOVERY_INDEX_UNAVAILABLE");
  }

  @Test
  void privatePostingIsStoredButNotMatched() {
    h.saveSearchOk(h.newSeeker(), "s", keywords("accountant"), true);
    h.publish(posting(h.newJob()).title("Accountant").visibility("PRIVATE"));
    assertThat(h.index.size()).isEqualTo(1);
    assertThat(h.published(org.jobsite.jobdiscovery.contracts.events.SavedSearchMatched.class))
        .isEmpty();
  }

  @Test
  void updatedReprojectsAndKeepsBadgeGuard() {
    EmployerId emp = h.newEmployer();
    h.employer(emp, "ACME", null, "FINANCE", false);
    var p = posting(h.newJob()).employer(emp).title("Old");
    h.publish(p);
    h.clock.advance(Duration.ofMinutes(1));
    h.employerVerified(emp);
    assertThat(doc(p.id()).hasVerifiedBadge()).isTrue();
    var badgeAt = doc(p.id()).badgeEventAt();
    assertThat(badgeAt).isNotNull();
    h.clock.advance(Duration.ofMinutes(1));
    h.employer(emp, "ACME", null, "FINANCE", false);
    h.reader(p.title("New"));
    assertSuccess(h.updated(p.id()));
    assertThat(doc(p.id()).title()).isEqualTo("New");
    assertThat(doc(p.id()).badgeEventAt()).isEqualTo(badgeAt);
  }

  // ---------------------------------------------------------------- status

  @Test
  void statusEventsHideThePostingAndUpdateDeadline() {
    var p = posting(h.newJob());
    h.publish(p);
    assertSuccess(h.paused(p.id()));
    assertThat(doc(p.id()).status()).isEqualTo("PAUSED");
    assertThat(doc(p.id()).searchable()).isFalse();
    assertSuccess(h.expired(p.id()));
    assertThat(doc(p.id()).status()).isEqualTo("EXPIRED");
    assertSuccess(h.archived(p.id()));
    assertThat(doc(p.id()).status()).isEqualTo("ARCHIVED");
    assertSuccess(h.suspended(p.id()));
    assertThat(doc(p.id()).status()).isEqualTo("SUSPENDED");
    LocalDate d = LocalDate.parse("2028-02-02");
    assertSuccess(h.deadlineExtended(p.id(), d));
    assertThat(doc(p.id()).deadline()).isEqualTo(d);
  }

  @Test
  void statusEventForUnknownPostingIsHarmlessAndOutageFails() {
    assertSuccess(h.paused(h.newJob()));
    assertSuccess(h.deadlineExtended(h.newJob(), LocalDate.parse("2028-01-01")));
    var p = posting(h.newJob());
    h.publish(p);
    h.index.down(true);
    assertFailure(h.paused(p.id()), "JOB_DISCOVERY_INDEX_UNAVAILABLE");
    assertFailure(
        h.deadlineExtended(p.id(), LocalDate.parse("2028-01-01")),
        "JOB_DISCOVERY_INDEX_UNAVAILABLE");
  }

  // ---------------------------------------------------------------- employer

  @Test
  void badgeEventsToggleAllListingsOfTheEmployer() {
    EmployerId emp = h.newEmployer();
    h.employer(emp, "ACME", null, "FINANCE", false);
    var a = posting(h.newJob()).employer(emp);
    var b = posting(h.newJob()).employer(emp);
    var other = posting(h.newJob()).employer(h.newEmployer());
    h.publish(a);
    h.publish(b);
    h.publish(other);
    h.clock.advance(Duration.ofMinutes(1));
    assertSuccess(h.employerVerified(emp));
    assertThat(doc(a.id()).hasVerifiedBadge()).isTrue();
    assertThat(doc(b.id()).hasVerifiedBadge()).isTrue();
    assertThat(doc(other.id()).hasVerifiedBadge()).isFalse();
    h.clock.advance(Duration.ofMinutes(1));
    assertSuccess(h.employerRevoked(emp));
    assertThat(doc(a.id()).hasVerifiedBadge()).isFalse();
  }

  @Test
  void profileUpdateRefreshesCompanyAndLogo() {
    EmployerId emp = h.newEmployer();
    h.employer(emp, "ACME", null, "FINANCE", false);
    var a = posting(h.newJob()).employer(emp);
    h.publish(a);
    DocumentId logo = new DocumentId(UUID.randomUUID());
    h.employer(emp, "ACME 2", logo, "IT", false);
    h.clock.advance(Duration.ofMinutes(1));
    assertSuccess(h.employerProfileUpdated(emp));
    assertThat(doc(a.id()).companyName()).isEqualTo("ACME 2");
    assertThat(doc(a.id()).logoUrl()).isEqualTo(FakeLogoUrlPort.urlOf(logo));
    assertThat(doc(a.id()).sectorCode()).isEqualTo("IT");
    assertSuccess(h.employerProfileUpdated(h.newEmployer()));
    h.index.down(true);
    assertFailure(h.employerProfileUpdated(emp), "JOB_DISCOVERY_INDEX_UNAVAILABLE");
    assertFailure(h.employerVerified(emp), "JOB_DISCOVERY_INDEX_UNAVAILABLE");
  }

  // ---------------------------------------------------------------- seeker events

  @Test
  void deactivateAndReactivateSuspendAndResumeAlerts() {
    JobSeekerId s = h.newSeeker();
    var id = h.saveSearchOk(s, "x", keywords("a"), true);
    assertSuccess(h.deactivate(s));
    assertThat(h.savedSearches.findById(id).orElseThrow().alertsSuspended()).isTrue();
    h.clock.advance(Duration.ofMinutes(1));
    assertSuccess(h.reactivate(s));
    assertThat(h.savedSearches.findById(id).orElseThrow().alertsSuspended()).isFalse();
  }

  @Test
  void visibilityChangeIsAcknowledgedAndChangesNothing() {
    JobSeekerId s = h.newSeeker();
    assertSuccess(h.visibility(s, "PRIVATE"));
    assertThat(h.alertStates.findById(s)).isEmpty();
  }

  @Test
  void deletionPurgesAndPublishesSeekerDataPurged() {
    JobSeekerId s = h.newSeeker();
    var job = h.publish(posting(h.newJob()));
    assertSuccess(h.toggle(s, job));
    assertSuccess(h.purge(s));
    assertThat(h.interestedLists.findById(s)).isEmpty();
    assertThat(h.purged.isPurged(s)).isTrue();
    var done = h.published(SeekerDataPurged.class);
    assertThat(done).hasSize(1);
    assertThat(done.get(0).jobSeekerId()).isEqualTo(s);
    assertThat(done.get(0).context()).isEqualTo(PurgeContext.JD);
    assertThat(done.get(0).purgedAt()).isEqualTo(JobDiscoveryHarness.T0);
  }

  @Test
  void deletionFailureDoesNotPublishCompletion() {
    JobSeekerId s = h.newSeeker();
    h.saveSearchOk(s, "x", keywords("a"), true);
    h.percolator.failDeleteByOwner(true);
    assertFailure(h.purge(s), "JOB_DISCOVERY_INDEX_UNAVAILABLE");
    assertThat(h.published(SeekerDataPurged.class)).isEmpty();
  }

  @Test
  void deletionOfAnEmptySeekerAcksEvenWhenTheIndexIsDown() {
    JobSeekerId s = h.newSeeker();
    h.percolator.failDeleteByOwner(true);
    assertSuccess(h.purge(s));
    assertSuccess(h.purge(s));
    assertThat(h.published(SeekerDataPurged.class)).hasSize(2);
  }

  @Test
  void everySubscriberHasItsOwnNameAndEventType() {
    var set = org.jobsite.jobdiscovery.application.JobDiscoveryApplicationModule.handlers(h.deps);
    assertThat(set.eventHandlers()).hasSize(15);
    assertThat(set.eventHandlers())
        .extracting(e -> e.name())
        .allMatch(n -> n.startsWith("job-discovery.On"));
    assertThat(set.eventHandlers()).extracting(e -> e.name()).doesNotHaveDuplicates();
    assertThat(set.eventHandlers()).extracting(e -> e.eventType()).doesNotHaveDuplicates();
    assertThat(set.commandHandlers()).hasSize(10);
    assertThat(set.queryHandlers()).hasSize(6);
    assertThat(set.module().folder()).isEqualTo("job-discovery");
  }
}
