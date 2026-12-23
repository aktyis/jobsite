package org.jobsite.jobdiscovery.domain;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;

/** Shared fixtures of the domain unit tests. */
public final class Fx {

  public static final Instant T0 = Instant.parse("2026-12-23T09:00:00Z");
  public static final Instant T1 = T0.plusSeconds(60);
  public static final Instant T2 = T0.plusSeconds(120);
  public static final Instant T3 = T0.plusSeconds(180);

  private Fx() {}

  public static JobPostingId job(int n) {
    return new JobPostingId(new UUID(1L, n));
  }

  public static JobSeekerId seeker(int n) {
    return new JobSeekerId(new UUID(2L, n));
  }

  public static SearchCriteria empty() {
    return new SearchCriteria(null, null, null, null, null, null, null, null, null, null, null);
  }

  public static SearchCriteria keywords(String k) {
    return empty().withKeywords(k);
  }

  public static JobListingDocument listing(int n, Instant lastEventAt) {
    return new JobListingDocument(
        job(n),
        "ACTIVE",
        "PUBLIC",
        true,
        "Accountant",
        "EN",
        "Books",
        new EmployerId(new UUID(3L, 1)),
        "ACME",
        URI.create("https://cdn.test/logo.png"),
        false,
        null,
        "FIN",
        "RAMALLAH",
        null,
        "ONSITE",
        "FULL_TIME",
        BigDecimal.valueOf(1000),
        BigDecimal.valueOf(2000),
        "ILS",
        "OCC1",
        List.of("S1"),
        "BACHELOR",
        3,
        1,
        5,
        LocalDate.parse("2027-01-31"),
        T0,
        "EMPLOYER",
        null,
        null,
        "{}",
        lastEventAt);
  }

  public static Set<String> set(String... v) {
    return Set.of(v);
  }
}
