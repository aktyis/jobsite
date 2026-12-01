package org.jobsite.activitytracking.contracts.events;

import java.time.Instant;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #37 BehaviorSignalRecorded.
 *
 * <p>A seeker behaviour signal qualified and consent allows it (Q-DOM-09). Partition key: {@code
 * jobSeekerId} (XR-40).
 *
 * @param jobSeekerId the seeker
 * @param signalType {@code SignalType} name: VIEWED, SAVED, SEARCHED, APPLIED, DISMISSED,
 *     SHORTLISTED, ADDED_TO_POOL, HIRED
 * @param jobPostingId the posting; {@code null} for signals without a posting (e.g. SEARCHED)
 * @param weight signal weight, finite
 * @param occurredAt {@code occurredAt} of the source event (version 1 field, G-XQ-08)
 */
@IntegrationEventType(
    name = "BehaviorSignalRecorded",
    version = 1,
    aggregateType = "BehaviorSignal")
public record BehaviorSignalRecorded(
    JobSeekerId jobSeekerId,
    String signalType,
    JobPostingId jobPostingId,
    double weight,
    Instant occurredAt)
    implements IntegrationEvent {

  @Override
  public String aggregateId() {
    return jobSeekerId.toString();
  }
}
