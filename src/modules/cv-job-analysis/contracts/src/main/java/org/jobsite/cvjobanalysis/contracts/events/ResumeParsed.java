package org.jobsite.cvjobanalysis.contracts.events;

import java.util.UUID;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/**
 * Event Map #10 ResumeParsed.
 *
 * <p>A CV was parsed. IDs and counts only: no CV text and no field value (G-XQ-05, XR-05,
 * INV-BC09-19); BC-04 reads the values through {@code ParsedResumeReader}. Partition key: {@code
 * jobSeekerId} (ordering per seeker with #11 and #46).
 *
 * @param jobSeekerId the seeker who owns the CV
 * @param resumeId BC-04 resume id
 * @param parsedResumeId BC-09 parse result id, key of {@code ParsedResumeReader}
 * @param detectedLanguage dominant language of the CV
 * @param taxonomyVersion taxonomy version used for normalization
 * @param fieldCount number of extracted fields, at least 1
 * @param needsReviewCount number of low-confidence fields, {@code 0 <= n <= fieldCount}
 */
@IntegrationEventType(name = "ResumeParsed", version = 1, aggregateType = "ParsedResume")
public record ResumeParsed(
    JobSeekerId jobSeekerId,
    UUID resumeId,
    UUID parsedResumeId,
    Language detectedLanguage,
    TaxonomyVersion taxonomyVersion,
    int fieldCount,
    int needsReviewCount)
    implements IntegrationEvent {

  @Override
  public String aggregateId() {
    return jobSeekerId.toString();
  }
}
