package org.jobsite.jobposting.contracts.api;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.contracts.StaffOnly;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** Admin reads for BC-14 only (XR-17, G-XQ-10; package §9.3). BC-14 enforces roles. */
@StaffOnly
public interface JobPostingAdminReader {

  /**
   * Postings filtered by status.
   *
   * @param statuses status names; empty means all
   * @param page zero-based page, at least 0
   * @param size page size, 1 to 100 (Foundations §3.6)
   * @throws IllegalArgumentException if {@code page < 0} or {@code size} is outside 1 to 100 (a
   *     caller bug: BC-14 validates paging at its own REST boundary)
   */
  Page<JobPostingAdminSummary> list(Set<String> statuses, int page, int size);

  /** The status history in sequence order; empty for an unknown ID. */
  List<JobPostingStatusChangeView> statusHistory(JobPostingId id);

  /**
   * Postings with publishedAt in [from, to), grouped by {@code GOVERNORATE}, {@code REGION}, {@code
   * OCCUPATION}, {@code CONTRACT_TYPE} or {@code POSTING_SOURCE} ({@code SECTOR} is not supported).
   * Failures: {@code JOB_POSTING_UNSUPPORTED_GROUPING}, {@code JOB_POSTING_VALIDATION_FAILED} (from
   * &gt;= to).
   */
  Result<List<GroupCountView>> countPublished(String grouping, Instant from, Instant to);
}
