package org.jobsite.jobseekerprofile.contracts.events;

import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #5 ParsedInformationCorrected.
 *
 * <p>Published by {@code ApplyParseSuggestions} when at least one field was corrected. Field IDs
 * only: BC-09 reads the values through {@code SeekerProfileReader.findParseDecisions} (G-XQ-05,
 * XR-15).
 *
 * @param jobSeekerId the seeker
 * @param resumeId the resume the parse decisions belong to
 * @param correctedFields IDs of the corrected extracted fields
 */
@IntegrationEventType(name = "ParsedInformationCorrected", version = 1, aggregateType = "JobSeeker")
public record ParsedInformationCorrected(
    JobSeekerId jobSeekerId, UUID resumeId, List<UUID> correctedFields)
    implements IntegrationEvent {

  /** Partition key: the job seeker. */
  @Override
  public String aggregateId() {
    return jobSeekerId.value().toString();
  }
}
