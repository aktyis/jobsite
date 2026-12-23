package org.jobsite.jobdiscovery.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.none;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.posting;
import static org.jobsite.jobdiscovery.acceptance.support.ResultAssertions.assertSuccess;
import static org.jobsite.jobdiscovery.acceptance.support.ResultAssertions.assertUnavailable;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.acceptance.support.FakeLogoUrlPort;
import org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-12")
@DisplayName("BC-12 listing projection from #21a/#21c/#22-#28/#50 (slice S2)")
class ListingProjectionAcceptanceTest {

  private JobDiscoveryHarness h;
  private EmployerId acme;
  private final DocumentId logo =
      new DocumentId(UUID.fromString("00000000-0000-4000-a000-0000000000d1"));

  @BeforeEach
  void setUp() {
    h = new JobDiscoveryHarness();
    acme = h.newEmployer();
    h.employer(acme, "ACME", logo, "FINANCE", false);
  }

  private JobListingDocument doc(JobPostingId job) {
    return h.index.findById(job).orElseThrow();
  }

  @Test
  @DisplayName(
      "T-BC12-A16 / AC-BC12-33: #25-#28 hide the listing at once; the document is kept"
          + " (INV-BC12-01, INV-BC12-02)")
  void statusEventsHideImmediately() {
    JobPostingId paused = h.publish(posting(h.newJob()).employer(acme));
    JobPostingId expired = h.publish(posting(h.newJob()).employer(acme));
    JobPostingId archived = h.publish(posting(h.newJob()).employer(acme));
    JobPostingId suspended = h.publish(posting(h.newJob()).employer(acme));
    assertThat(h.searchIds(JobDiscoveryHarness.guest(), none())).hasSize(4);

    assertSuccess(h.paused(paused));
    assertSuccess(h.expired(expired));
    assertSuccess(h.archived(archived));
    assertSuccess(h.suspended(suspended));

    assertThat(doc(paused).status()).isEqualTo("PAUSED");
    assertThat(doc(expired).status()).isEqualTo("EXPIRED");
    assertThat(doc(archived).status()).isEqualTo("ARCHIVED");
    assertThat(doc(suspended).status()).isEqualTo("SUSPENDED");
    assertThat(h.index.all()).allMatch(d -> !d.searchable());
    assertThat(h.searchIds(JobDiscoveryHarness.guest(), none())).isEmpty();
  }

  @Test
  @DisplayName("T-BC12-A18 / AC-BC12-33: #24 updates the deadline of the listing")
  void deadlineExtensionUpdatesTheListing() {
    JobPostingId job = h.publish(posting(h.newJob()).deadline(LocalDate.of(2027, 1, 31)));

    assertSuccess(h.deadlineExtended(job, LocalDate.of(2027, 3, 15)));

    assertThat(doc(job).deadline()).isEqualTo(LocalDate.of(2027, 3, 15));
    assertThat(doc(job).searchable()).isTrue();
  }

  @Test
  @DisplayName(
      "AC-BC12-30 / AC-BC12-04 / INV-BC12-01: #22 indexes every listing field: employer name,"
          + " logo, sector, badge from BC-05, searchable derived locally, education rank, JSON-LD")
  void publishedJobIsIndexedWithEmployerData() {
    h.employer(acme, "ACME", logo, "FINANCE", true);
    JobPostingId job = h.newJob();
    h.postings.putJsonLd(job, "{\"@type\":\"JobPosting\"}");

    h.publish(
        posting(job)
            .employer(acme)
            .title("Accountant")
            .summary("Keeps the books")
            .occupation("OCC-ACCOUNTANT")
            .skills("S1", "S2")
            .education("BACHELOR")
            .experience(2, 5)
            .contractType("PART_TIME")
            .governorate("PS-NBS")
            .locality("RBH-CITY")
            .salary(1000, 2000));

    JobListingDocument d = doc(job);
    assertThat(d.jobPostingId()).isEqualTo(job);
    assertThat(d.searchable()).isTrue();
    assertThat(d.status()).isEqualTo("ACTIVE");
    assertThat(d.visibility()).isEqualTo("PUBLIC");
    assertThat(d.title()).isEqualTo("Accountant");
    assertThat(d.summary()).isEqualTo("Keeps the books");
    assertThat(d.employerId()).isEqualTo(acme);
    assertThat(d.companyName()).isEqualTo("ACME");
    assertThat(d.logoUrl()).isEqualTo(FakeLogoUrlPort.urlOf(logo));
    assertThat(d.sectorCode()).isEqualTo("FINANCE");
    assertThat(d.hasVerifiedBadge()).isTrue();
    assertThat(d.postingSourceType()).isEqualTo("EMPLOYER");
    assertThat(d.skillCodes()).containsExactlyInAnyOrder("S1", "S2");
    assertThat(d.occupationCode()).isEqualTo("OCC-ACCOUNTANT");
    assertThat(d.educationLevel()).isEqualTo("BACHELOR");
    assertThat(d.educationRank()).isEqualTo(3);
    assertThat(d.experienceMin()).isEqualTo(2);
    assertThat(d.experienceMax()).isEqualTo(5);
    assertThat(d.contractType()).isEqualTo("PART_TIME");
    assertThat(d.governorate()).isEqualTo("PS-NBS");
    assertThat(d.locality()).isEqualTo("RBH-CITY");
    assertThat(d.salaryMin()).isEqualByComparingTo("1000");
    assertThat(d.salaryMax()).isEqualByComparingTo("2000");
    assertThat(d.salaryCurrency()).isEqualTo("ILS");
    assertThat(d.publishedAt()).isEqualTo(JobDiscoveryHarness.T0);
    assertThat(d.lastEventAt()).isEqualTo(JobDiscoveryHarness.T0);
    assertThat(d.schemaOrgJsonLd()).isEqualTo("{\"@type\":\"JobPosting\"}");
  }

  @Test
  @DisplayName(
      "T-BC12-U12 level A / INV-BC12-01: an ACTIVE but PRIVATE posting is indexed, not searchable")
  void privatePostingIsIndexedButNotSearchable() {
    JobPostingId job = h.publish(posting(h.newJob()).employer(acme).visibility("PRIVATE"));

    assertThat(doc(job).searchable()).isFalse();
    assertThat(doc(job).visibility()).isEqualTo("PRIVATE");
    assertThat(h.searchIds(JobDiscoveryHarness.guest(), none())).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC12-04: a partner posting is indexed with its source name, backlink and no employer")
  void partnerPostingKeepsItsSource() {
    JobPostingId job =
        h.publish(posting(h.newJob()).partner("samplejobsite.ps", "https://samplejobsite.ps/j/1"));

    JobListingDocument d = doc(job);

    assertThat(d.postingSourceType()).isEqualTo("PARTNER");
    assertThat(d.employerId()).isNull();
    assertThat(d.companyName()).isEqualTo("samplejobsite.ps");
    assertThat(d.sourceName()).isEqualTo("samplejobsite.ps");
    assertThat(d.backlinkUrl()).hasToString("https://samplejobsite.ps/j/1");
    assertThat(d.logoUrl()).isNull();
  }

  @Test
  @DisplayName(
      "T-BC12-A27: a failing logo lookup leaves logoUrl null; the listing is still indexed")
  void failingLogoLookupStillIndexes() {
    h.logos.failing(true);

    JobPostingId job = h.publish(posting(h.newJob()).employer(acme));

    assertThat(doc(job).logoUrl()).isNull();
    assertThat(doc(job).companyName()).isEqualTo("ACME");
    assertThat(doc(job).searchable()).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC12-A17 / AC-BC12-30: #21a sets the badge on all listings of the employer; #21c takes the"
          + " reader's current name, logo and badge")
  void verificationAndProfileUpdateReachAllListings() {
    JobPostingId a = h.publish(posting(h.newJob()).employer(acme));
    JobPostingId b = h.publish(posting(h.newJob()).employer(acme));
    EmployerId other = h.newEmployer();
    h.employer(other, "OTHER", null, "IT", false);
    JobPostingId c = h.publish(posting(h.newJob()).employer(other));
    assertThat(doc(a).hasVerifiedBadge()).isFalse();

    h.clock.advance(Duration.ofMinutes(5));
    assertSuccess(h.employerVerified(acme));

    assertThat(doc(a).hasVerifiedBadge()).isTrue();
    assertThat(doc(b).hasVerifiedBadge()).isTrue();
    assertThat(doc(a).badgeEventAt()).isEqualTo(h.clock.instant());
    assertThat(doc(c).hasVerifiedBadge()).isFalse();

    h.employer(acme, "ACME Holdings", null, "IT", false);
    h.clock.advance(Duration.ofMinutes(5));
    assertSuccess(h.employerProfileUpdated(acme));

    assertThat(doc(a).companyName()).isEqualTo("ACME Holdings");
    assertThat(doc(b).companyName()).isEqualTo("ACME Holdings");
    assertThat(doc(a).logoUrl()).isNull();
    assertThat(doc(a).sectorCode()).isEqualTo("IT");
    assertThat(doc(a).hasVerifiedBadge()).isFalse();
    assertThat(doc(c).companyName()).isEqualTo("OTHER");
  }

  @Test
  @DisplayName(
      "T-BC12-A22 / AC-BC12-31 / INV-BC12-02: #50 removes the badge from all listings; an older"
          + " #21a delivered afterwards does not restore it")
  void revocationBeatsAnOlderVerification() {
    JobPostingId a = h.publish(posting(h.newJob()).employer(acme));
    JobPostingId b = h.publish(posting(h.newJob()).employer(acme));
    JobPostingId c = h.publish(posting(h.newJob()).employer(acme));
    h.clock.set(JobDiscoveryHarness.T0.plus(Duration.ofHours(1)));
    assertSuccess(h.employerVerified(acme));
    assertThat(doc(a).hasVerifiedBadge()).isTrue();
    h.clock.set(JobDiscoveryHarness.T0.plus(Duration.ofHours(3)));

    assertSuccess(h.employerRevoked(acme));
    for (JobPostingId j : List.of(a, b, c)) {
      assertThat(doc(j).hasVerifiedBadge()).isFalse();
      assertThat(doc(j).badgeEventAt()).isEqualTo(JobDiscoveryHarness.T0.plus(Duration.ofHours(3)));
    }
    h.clock.set(JobDiscoveryHarness.T0.plus(Duration.ofHours(2)));
    assertSuccess(h.employerVerified(acme));

    for (JobPostingId j : List.of(a, b, c)) {
      assertThat(doc(j).hasVerifiedBadge()).isFalse();
    }
  }

  @Test
  @DisplayName("INV-BC12-02: a JP event older than lastEventAt does not move the listing backwards")
  void olderJobEventIsIgnored() {
    JobPostingId job = h.newJob();
    h.publish(posting(job).title("Version one"));
    h.postings.put(posting(job).title("Version two").build());

    h.clock.set(JobDiscoveryHarness.T0.minus(Duration.ofHours(1)));
    assertSuccess(h.updated(job));
    assertThat(doc(job).title()).isEqualTo("Version one");
    assertThat(doc(job).lastEventAt()).isEqualTo(JobDiscoveryHarness.T0);

    h.clock.set(JobDiscoveryHarness.T0.plus(Duration.ofHours(1)));
    assertSuccess(h.updated(job));
    assertThat(doc(job).title()).isEqualTo("Version two");
    assertThat(doc(job).lastEventAt()).isEqualTo(JobDiscoveryHarness.T0.plus(Duration.ofHours(1)));
  }

  @Test
  @DisplayName("T-BC12-A16: a posting the reader cannot find (race) is a Success no-op")
  void unknownPostingIsANoOp() {
    JobPostingId ghost = h.newJob();

    assertSuccess(h.published(posting(ghost).employer(acme).build()));
    assertThat(h.index.size()).isZero();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC12-A16: a BC-07 reader outage fails UNAVAILABLE (inbox retry) and indexes nothing")
  void readerOutageIsUnavailable() {
    var snapshot = posting(h.newJob()).employer(acme).build();
    h.postings.down(true);

    assertUnavailable(h.published(snapshot));

    assertThat(h.index.size()).isZero();
  }

  @Test
  @DisplayName("T-BC12-A16: an index outage fails UNAVAILABLE for a publish and for a status event")
  void indexOutageIsUnavailable() {
    JobPostingId job = h.publish(posting(h.newJob()).employer(acme));
    h.index.down(true);

    assertUnavailable(h.published(job));
    assertUnavailable(h.paused(job));

    h.index.down(false);
    assertThat(doc(job).status()).isEqualTo("ACTIVE");
  }

  @Test
  @DisplayName("T-BC12-A16: redelivering the same #22 leaves one document in the same state")
  void redeliveryIsHarmless() {
    JobPostingId job = h.publish(posting(h.newJob()).employer(acme));
    JobListingDocument before = doc(job);

    assertSuccess(h.published(job));

    assertThat(h.index.size()).isEqualTo(1);
    assertThat(doc(job).title()).isEqualTo(before.title());
    assertThat(doc(job).companyName()).isEqualTo(before.companyName());
  }
}
