package org.jobsite.jobseekerprofile.contracts.events;

import java.util.UUID;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #3 ResumeUploaded.
 *
 * <p>Published by {@code UploadResume}.
 *
 * @param jobSeekerId the seeker
 * @param resumeId the new current resume (local ID)
 * @param documentId the stored file in BC-03
 * @param fileType file type of the upload (e.g. {@code PDF})
 */
@IntegrationEventType(name = "ResumeUploaded", version = 1, aggregateType = "JobSeeker")
public record ResumeUploaded(
    JobSeekerId jobSeekerId, UUID resumeId, DocumentId documentId, String fileType)
    implements IntegrationEvent {

  /** Partition key: the job seeker. */
  @Override
  public String aggregateId() {
    return jobSeekerId.value().toString();
  }
}
