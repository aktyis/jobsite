package org.jobsite.jobdiscovery.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobdiscovery.domain.Fx.*;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.junit.jupiter.api.Test;

class JobListingDocumentTest {

  private static JobPostingSnapshot snapshot(String status, String visibility) {
    return new JobPostingSnapshot(
        job(1),
        status,
        visibility,
        "EMPLOYER",
        new EmployerId(new UUID(3L, 1)),
        "Partner",
        URI.create("https://p.test/j"),
        "Accountant",
        "EN",
        "Books",
        "OCC1",
        List.of("S1"),
        "FULL_TIME",
        "BACHELOR",
        1,
        5,
        "ONSITE",
        "RAMALLAH",
        "BIREH",
        BigDecimal.ONE,
        BigDecimal.TEN,
        "ILS",
        LocalDate.parse("2027-01-31"),
        T0);
  }

  private static final EmployerListingInfo EMP =
      new EmployerListingInfo(
          new EmployerId(new UUID(3L, 1)), "ACME", new DocumentId(UUID.randomUUID()), "FIN", true);

  @Test
  void u12SearchableOnlyWhenActiveAndPublic() {
    assertThat(
            JobListingDocument.of(snapshot("ACTIVE", "PUBLIC"), EMP, null, 3, "{}", T0)
                .searchable())
        .isTrue();
    assertThat(
            JobListingDocument.of(snapshot("ACTIVE", "PRIVATE"), EMP, null, 3, "{}", T0)
                .searchable())
        .isFalse();
    assertThat(
            JobListingDocument.of(snapshot("PAUSED", "PUBLIC"), EMP, null, 3, "{}", T0)
                .searchable())
        .isFalse();
    assertThat(JobListingDocument.isSearchable("ACTIVE", "PUBLIC")).isTrue();
    assertThat(JobListingDocument.isSearchable(null, "PUBLIC")).isFalse();
  }

  @Test
  void ofMapsEmployerAndPartnerFields() {
    URI logo = URI.create("https://cdn.test/l.png");
    JobListingDocument d =
        JobListingDocument.of(snapshot("ACTIVE", "PUBLIC"), EMP, logo, 3, "{}", T1);
    assertThat(d.companyName()).isEqualTo("ACME");
    assertThat(d.logoUrl()).isEqualTo(logo);
    assertThat(d.hasVerifiedBadge()).isTrue();
    assertThat(d.sectorCode()).isEqualTo("FIN");
    assertThat(d.educationRank()).isEqualTo(3);
    assertThat(d.lastEventAt()).isEqualTo(T1);
    assertThat(d.badgeEventAt()).isNull();
    assertThat(d.postingSourceType()).isEqualTo("EMPLOYER");
    JobListingDocument p =
        JobListingDocument.of(snapshot("ACTIVE", "PUBLIC"), null, logo, 3, "{}", T1);
    assertThat(p.companyName()).isEqualTo("Partner");
    assertThat(p.logoUrl()).isNull();
    assertThat(p.hasVerifiedBadge()).isFalse();
    assertThat(p.sectorCode()).isNull();
  }

  @Test
  void u11OlderEventIgnoredEqualAndNewerApply() {
    JobListingDocument cur = listing(1, T2);
    JobListingDocument older = listing(1, T1);
    JobListingDocument equal = listing(1, T2);
    JobListingDocument newer = listing(1, T3);
    assertThat(cur.applyIfNewer(older)).isSameAs(cur);
    assertThat(cur.applyIfNewer(equal)).isSameAs(equal);
    assertThat(cur.applyIfNewer(newer)).isSameAs(newer);
  }

  @Test
  void markStatusHidesAtOnceAndLeavesTheContentGuard() {
    JobListingDocument d = listing(1, T2);
    JobListingDocument paused = d.markStatus("PAUSED", T1);
    assertThat(paused.status()).isEqualTo("PAUSED");
    assertThat(paused.searchable()).isFalse();
    assertThat(paused.lastEventAt()).isEqualTo(T2);
    assertThat(d.markStatus("ACTIVE", T3).lastEventAt()).isEqualTo(T2);
    assertThat(d.markStatus("ACTIVE", T3).searchable()).isTrue();
  }

  @Test
  void withDeadlineAlwaysAppliesAndLeavesTheContentGuard() {
    JobListingDocument d = listing(1, T2);
    LocalDate nd = LocalDate.parse("2027-03-01");
    assertThat(d.withDeadline(nd, T1).deadline()).isEqualTo(nd);
    assertThat(d.withDeadline(nd, T1).lastEventAt()).isEqualTo(T2);
    assertThat(d.withDeadline(nd, T3).lastEventAt()).isEqualTo(T2);
  }

  @Test
  void badgeGuardEqualAndNewerApplyOlderIgnored() {
    JobListingDocument d = listing(1, T0).withBadge(true, T2);
    assertThat(d.hasVerifiedBadge()).isTrue();
    assertThat(d.badgeEventAt()).isEqualTo(T2);
    assertThat(d.withBadge(false, T1)).isSameAs(d);
    assertThat(d.withBadge(false, T2).hasVerifiedBadge()).isFalse();
    assertThat(d.withBadge(false, T3).badgeEventAt()).isEqualTo(T3);
    assertThat(listing(1, T0).withBadge(true, T0).hasVerifiedBadge()).isTrue();
  }

  @Test
  void withEmployerBadgeFollowsOnlyWhenNotOlder() {
    JobListingDocument d = listing(1, T0).withBadge(true, T2);
    URI logo = URI.create("https://cdn.test/n.png");
    EmployerListingInfo noBadge =
        new EmployerListingInfo(EMP.employerId(), "New", EMP.logoDocumentId(), "IT", false);
    JobListingDocument older = d.withEmployer(noBadge, logo, T1);
    assertThat(older.companyName()).isEqualTo("New");
    assertThat(older.logoUrl()).isEqualTo(logo);
    assertThat(older.sectorCode()).isEqualTo("IT");
    assertThat(older.hasVerifiedBadge()).isTrue();
    assertThat(older.badgeEventAt()).isEqualTo(T2);
    JobListingDocument equal = d.withEmployer(noBadge, logo, T2);
    assertThat(equal.hasVerifiedBadge()).isFalse();
    assertThat(d.withEmployer(noBadge, logo, T3).badgeEventAt()).isEqualTo(T3);
    assertThat(listing(1, T0).withEmployer(noBadge, logo, T1).badgeEventAt()).isEqualTo(T1);
    assertThat(older.lastEventAt()).isEqualTo(T0);
  }

  @Test
  void withBadgeEventAtOnlySetsTheGuard() {
    JobListingDocument d = listing(1, T0).withBadgeEventAt(T2);
    assertThat(d.badgeEventAt()).isEqualTo(T2);
    assertThat(d.lastEventAt()).isEqualTo(T0);
    assertThat(d.hasVerifiedBadge()).isFalse();
  }

  @Test
  void toCardCarriesFields() {
    JobListingCard c = listing(1, T0).toCard();
    assertThat(c.jobPostingId()).isEqualTo(job(1).value());
    assertThat(c.title()).isEqualTo("Accountant");
    assertThat(c.companyName()).isEqualTo("ACME");
    assertThat(c.matchPercentage()).isNull();
    assertThat(c.governorate()).isEqualTo("RAMALLAH");
    assertThat(c.salaryMin()).isEqualTo(BigDecimal.valueOf(1000));
    assertThat(c.deadline()).isEqualTo(LocalDate.parse("2027-01-31"));
    assertThat(c.withMatchPercentage(80).matchPercentage()).isEqualTo(80);
    assertThat(c.withSaved(true).saved()).isTrue();
  }

  @Test
  void nullsAreNormalised() {
    JobListingDocument d = listing(1, T0);
    JobListingDocument n =
        new JobListingDocument(
            d.jobPostingId(),
            "ACTIVE",
            "PUBLIC",
            true,
            "t",
            "EN",
            null,
            null,
            null,
            null,
            false,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            T0);
    assertThat(n.companyName()).isEmpty();
    assertThat(n.skillCodes()).isEmpty();
  }

  @Test
  void aLaterStatusEventDoesNotMakeAFresherContentSnapshotLookOld() {
    JobListingDocument stored = listing(1, T1).markStatus("PAUSED", T3);
    JobListingDocument snapshot = listing(1, T2).markStatus("PAUSED", T2);
    assertThat(stored.applyIfNewer(snapshot)).isSameAs(snapshot);
    assertThat(stored.lastEventAt()).isEqualTo(T1);
  }

  @Test
  void instantsAreTruncatedToMilliseconds() {
    java.time.Instant fine = T0.plusNanos(123_456_789);
    JobListingDocument d = listing(1, fine);
    assertThat(d.lastEventAt()).isEqualTo(T0.plusMillis(123));
    assertThat(d.withBadge(true, fine).badgeEventAt()).isEqualTo(T0.plusMillis(123));
    assertThat(d.withBadgeEventAt(fine).badgeEventAt()).isEqualTo(T0.plusMillis(123));
  }
}
