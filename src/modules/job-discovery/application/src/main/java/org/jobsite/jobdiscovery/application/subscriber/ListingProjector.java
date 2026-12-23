package org.jobsite.jobdiscovery.application.subscriber;

import java.net.URI;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.domain.model.EmployerListingInfo;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.jobsite.jobdiscovery.domain.model.JobPostingSnapshot;
import org.jobsite.jobdiscovery.domain.port.EmployerPublicProfilePort;
import org.jobsite.jobdiscovery.domain.port.JobListingIndex;
import org.jobsite.jobdiscovery.domain.port.JobPostingReaderPort;
import org.jobsite.jobdiscovery.domain.port.LogoUrlPort;
import org.jobsite.jobdiscovery.domain.port.TaxonomyPort;

/**
 * Builds the listing from BC-07, BC-05, BC-03 and BC-02 and upserts it (package 7, #22 / #23). The
 * searchable flag is derived here (INV-BC12-01); the index applies the ordering guard (INV-02).
 */
public final class ListingProjector {

  private static final System.Logger LOG = System.getLogger(ListingProjector.class.getName());

  private final JobPostingReaderPort postings;
  private final EmployerPublicProfilePort employers;
  private final LogoUrlPort logos;
  private final TaxonomyPort taxonomy;
  private final JobListingIndex listings;

  public ListingProjector(
      JobPostingReaderPort postings,
      EmployerPublicProfilePort employers,
      LogoUrlPort logos,
      TaxonomyPort taxonomy,
      JobListingIndex listings) {
    this.postings = Objects.requireNonNull(postings, "postings");
    this.employers = Objects.requireNonNull(employers, "employers");
    this.logos = Objects.requireNonNull(logos, "logos");
    this.taxonomy = Objects.requireNonNull(taxonomy, "taxonomy");
    this.listings = Objects.requireNonNull(listings, "listings");
  }

  /** Outcome: the indexed listing, or empty when BC-07 does not know the posting (a race). */
  public Result<Optional<JobListingDocument>> project(JobPostingId id, Instant eventAt) {
    try {
      Optional<JobPostingSnapshot> snapshot = postings.findById(id);
      if (snapshot.isEmpty()) {
        return Result.success(Optional.empty());
      }
      JobPostingSnapshot s = snapshot.get();
      EmployerListingInfo employer =
          s.employerId() == null ? null : employers.findById(s.employerId()).orElse(null);
      URI logo = employer == null ? null : logoOf(employer);
      Integer rank =
          s.educationLevel() == null
              ? null
              : taxonomy.educationRank(s.educationLevel()).orElse(null);
      String jsonLd = postings.findSchemaOrgJsonLd(id).orElse(null);
      JobListingDocument doc = JobListingDocument.of(s, employer, logo, rank, jsonLd, eventAt);
      Optional<JobListingDocument> existing = listings.findById(id);
      if (existing.isPresent() && existing.get().badgeEventAt() != null) {
        doc = doc.withBadgeEventAt(existing.get().badgeEventAt());
      }
      listings.upsert(doc);
      return Result.success(Optional.of(doc));
    } catch (RuntimeException e) {
      LOG.log(System.Logger.Level.WARNING, "projection failed: " + e.getClass().getSimpleName());
      return Result.failure(JobDiscoveryErrors.indexUnavailable());
    }
  }

  /** The public logo URL, or null: a missing logo never blocks the listing (T-BC12-A27). */
  URI logoOf(EmployerListingInfo employer) {
    if (employer.logoDocumentId() == null) {
      return null;
    }
    try {
      return logos.publicUrl(employer.logoDocumentId()).orElse(null);
    } catch (RuntimeException e) {
      LOG.log(System.Logger.Level.WARNING, "logo lookup failed: " + e.getClass().getSimpleName());
      return null;
    }
  }
}
