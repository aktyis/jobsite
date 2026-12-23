package org.jobsite.jobposting.contracts.events;

import java.time.Instant;
import java.time.LocalDate;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/**
 * Event Map #22 JobPublished.
 *
 * <p>Published by {@code PublishJobPosting}, {@code ResumeJobPosting}, {@code RenewJobPosting},
 * {@code ReinstateJobPosting} and {@code ImportFromPartner}. Reused for all of them (Q-GAP-04):
 * consumers upsert idempotently.
 *
 * @param jobPostingId the posting
 * @param employerId the owning employer; {@code null} for partner postings
 * @param postingSource where the posting comes from
 * @param publishedAt publication time
 * @param deadline application deadline
 */
@IntegrationEventType(name = "JobPublished", version = 1, aggregateType = "JobPosting")
public record JobPublished(
    JobPostingId jobPostingId,
    EmployerId employerId,
    PostingSourceType postingSource,
    Instant publishedAt,
    LocalDate deadline)
    implements IntegrationEvent {

  /** Partition key: the job posting. */
  @Override
  public String aggregateId() {
    return jobPostingId.value().toString();
  }
}
