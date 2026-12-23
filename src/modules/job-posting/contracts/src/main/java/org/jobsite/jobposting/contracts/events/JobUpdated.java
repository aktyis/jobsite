package org.jobsite.jobposting.contracts.events;

import java.util.List;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/**
 * Event Map #23 JobUpdated.
 *
 * <p>Published by {@code EditJobPosting} and {@code ChangeVisibility} (if ACTIVE) and by {@code
 * ImportFromPartner} (known ref, ACTIVE, fields changed).
 *
 * @param jobPostingId the posting
 * @param changedFields changed form fields ({@code title}, {@code summary}, {@code occupation},
 *     {@code requiredSkills}, {@code contractType}, {@code educationLevel}, {@code
 *     experienceRange}, {@code workFormat}, {@code location}, {@code genderRequirement}, {@code
 *     headcount}, {@code languageRequirements}, {@code salaryRange}, {@code deadline}, {@code
 *     visibility}, {@code externalLink}, {@code sourceAttribution})
 */
@IntegrationEventType(name = "JobUpdated", version = 1, aggregateType = "JobPosting")
public record JobUpdated(JobPostingId jobPostingId, List<String> changedFields)
    implements IntegrationEvent {

  /** Partition key: the job posting. */
  @Override
  public String aggregateId() {
    return jobPostingId.value().toString();
  }
}
