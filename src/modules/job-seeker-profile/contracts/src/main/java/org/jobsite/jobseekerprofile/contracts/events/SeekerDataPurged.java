package org.jobsite.jobseekerprofile.contracts.events;

import java.time.Instant;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #46 SeekerDataPurged.
 *
 * <p>Defined once here (G-XQ-01, R16, R25) and <b>published by the 7 purging modules</b> (CVA, MR,
 * JD, ACT, APP, IAM, DLS), each with its own {@link PurgeContext} and from its own outbox. BC-04
 * never publishes it; its {@code AccountDeletion} process consumes it as the purge acknowledgment.
 *
 * @param jobSeekerId the purged seeker
 * @param context the module that purged its data
 * @param purgedAt time the module finished deleting or anonymising
 */
@IntegrationEventType(name = "SeekerDataPurged", version = 1, aggregateType = "JobSeeker")
public record SeekerDataPurged(JobSeekerId jobSeekerId, PurgeContext context, Instant purgedAt)
    implements IntegrationEvent {

  /** Partition key: the job seeker. */
  @Override
  public String aggregateId() {
    return jobSeekerId.value().toString();
  }
}
