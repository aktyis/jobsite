package org.jobsite.jobdiscovery.domain.port;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.domain.model.EmployerListingInfo;
import org.jobsite.jobdiscovery.domain.model.IndexSearchResult;
import org.jobsite.jobdiscovery.domain.model.IndexSearchSpec;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;

/**
 * The search index of job listings (OpenSearch alias {@code job_listings}). Not a repository: no
 * transaction. Mutators throw {@code RuntimeException} on an outage; {@link #search} never throws.
 * Every mutation applies the ordering guards of {@link JobListingDocument} (INV-BC12-02).
 */
public interface JobListingIndex {

  Optional<JobListingDocument> findById(JobPostingId id);

  /** The listings that exist; the order is unspecified. */
  List<JobListingDocument> findByIds(Collection<JobPostingId> ids);

  /** Idempotent upsert; an older document never replaces a newer one. */
  void upsert(JobListingDocument doc);

  /** Applies the status at once; false when the listing is unknown. */
  boolean markStatus(JobPostingId id, String status, Instant eventAt);

  /** Sets the deadline; false when the listing is unknown. */
  boolean updateDeadline(JobPostingId id, LocalDate deadline, Instant eventAt);

  /** Refreshes employer data on every listing of the employer; returns how many were updated. */
  int updateByEmployer(EmployerId employer, EmployerListingInfo info, URI logoUrl, Instant eventAt);

  /** Sets the badge on every listing of the employer (guarded by the badge event time). */
  int setBadgeByEmployer(EmployerId employer, boolean badge, Instant eventAt);

  Result<IndexSearchResult> search(IndexSearchSpec spec);

  /** The most used skill codes of the searchable listings. */
  List<String> topSkillCodes(int limit);
}
