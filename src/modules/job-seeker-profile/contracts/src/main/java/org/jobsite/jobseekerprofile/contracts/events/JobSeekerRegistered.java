package org.jobsite.jobseekerprofile.contracts.events;

import java.time.Instant;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * Event Map #1 JobSeekerRegistered.
 *
 * <p>Published by {@code RegisterJobSeeker}.
 *
 * @param jobSeekerId the new seeker
 * @param preferredLanguage the language chosen at registration
 * @param registeredAt registration time
 */
@IntegrationEventType(name = "JobSeekerRegistered", version = 1, aggregateType = "JobSeeker")
public record JobSeekerRegistered(
    JobSeekerId jobSeekerId, Language preferredLanguage, Instant registeredAt)
    implements IntegrationEvent {

  /** Partition key: the job seeker. */
  @Override
  public String aggregateId() {
    return jobSeekerId.value().toString();
  }
}
