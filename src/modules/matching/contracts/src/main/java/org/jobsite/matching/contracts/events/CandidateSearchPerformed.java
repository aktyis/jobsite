package org.jobsite.matching.contracts.events;

import java.util.List;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * Event Map #52 CandidateSearchPerformed.
 *
 * <p>An employer searched the candidate database (G-EV-05, US-47 AC4, FR-117). No seeker data;
 * outside the purge scope. {@code CandidateSearch} is a label only, BC-11 has no such aggregate.
 * Partition key: {@code employerId}.
 *
 * @param employerId the searching employer
 * @param searchedBy the user account of the searching member (named by role, Foundations §3.8)
 * @param jobPostingId the posting the search was made for; {@code null} if none
 * @param skillCodes the search's skill filter ({@code SkillCode} values, sorted ascending), may be
 *     empty
 * @param resultCount total hit count, not the page size
 */
@IntegrationEventType(
    name = "CandidateSearchPerformed",
    version = 1,
    aggregateType = "CandidateSearch")
public record CandidateSearchPerformed(
    EmployerId employerId,
    UserAccountId searchedBy,
    JobPostingId jobPostingId,
    List<String> skillCodes,
    int resultCount)
    implements IntegrationEvent {

  @Override
  public String aggregateId() {
    return employerId.toString();
  }
}
