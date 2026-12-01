package org.jobsite.cvjobanalysis.contracts.events;

import java.util.UUID;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #11 ResumeParsingFailed.
 *
 * <p>A CV could not be parsed. Partition key: {@code jobSeekerId}.
 *
 * @param jobSeekerId the seeker who owns the CV
 * @param resumeId BC-04 resume id
 * @param parsedResumeId BC-09 parse result id
 * @param reason {@code ParseFailureReason} name: UNSUPPORTED_FILE, NO_TEXT, LANGUAGE_UNSUPPORTED,
 *     NO_FIELDS_EXTRACTED, PARSER_ERROR
 */
@IntegrationEventType(name = "ResumeParsingFailed", version = 1, aggregateType = "ParsedResume")
public record ResumeParsingFailed(
    JobSeekerId jobSeekerId, UUID resumeId, UUID parsedResumeId, String reason)
    implements IntegrationEvent {

  @Override
  public String aggregateId() {
    return jobSeekerId.toString();
  }
}
