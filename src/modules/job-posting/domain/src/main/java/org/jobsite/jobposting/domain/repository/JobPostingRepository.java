package org.jobsite.jobposting.domain.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.jobposting.domain.model.CodeType;
import org.jobsite.jobposting.domain.model.ExternalJobRef;
import org.jobsite.jobposting.domain.model.JobPosting;
import org.jobsite.jobposting.domain.model.JobPostingPage;
import org.jobsite.jobposting.domain.model.JobPostingSearch;

public interface JobPostingRepository {

  Result<Void> add(JobPosting posting);

  /**
   * Optimistic save; a lost race returns {@code JOB_POSTING_CONCURRENT_MODIFICATION} (Q-BC07-P07).
   */
  Result<Void> save(JobPosting posting);

  Optional<JobPosting> findById(JobPostingId id);

  Optional<JobPosting> findByPartnerRef(PartnerId partnerId, ExternalJobRef ref);

  List<JobPostingId> findActiveIdsByEmployer(EmployerId employerId);

  /** ACTIVE, autoClose, deadline before {@code today}, oldest deadline first. */
  List<JobPostingId> findExpiryDue(LocalDate today, int limit);

  /** Postings not ARCHIVED that use one of the codes. */
  List<JobPostingId> findUsingCodes(CodeType type, Set<String> codes);

  JobPostingPage search(JobPostingSearch search, int page, int size);

  /** Postings first published in {@code [from, to)}. */
  List<JobPosting> findPublishedBetween(Instant from, Instant to);
}
