package org.jobsite.activitytracking.domain.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.activitytracking.domain.model.ActivityActorType;
import org.jobsite.activitytracking.domain.model.ActivityRecord;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Insert-only store of activity records (INV-BC10-01); the only update is the seeker purge. */
public interface ActivityRecordRepository {

  /** Appends the record; {@code false} if {@code (sourceEventId, occurredAt)} exists already. */
  boolean append(ActivityRecord record);

  /** Actor type of the latest stored {@code USER_ACCOUNT_ACTIVATED} record of the account. */
  Optional<ActivityActorType> findActorTypeOfActivation(UUID userAccountId);

  /** Deletes non-business records with {@code actorId = S OR subjectSeekerId = S}. */
  int deleteNonBusinessForSeeker(JobSeekerId seeker);

  /** Anonymises business records with {@code actorId = S OR subjectSeekerId = S}. */
  int anonymizeBusinessForSeeker(JobSeekerId seeker);

  /**
   * Deletes up to {@code limit} records of the type with {@code occurredAt < cutoff}, oldest first.
   */
  int deleteExpiredBatch(ActivityType type, Instant cutoff, int limit);

  /**
   * Removes the seeker's behavior signals that are still in this module's outbox (the aggregate id
   * of #37 is the seeker id, so they would outlive the purge, P3-OUTBOX-PII). Returns how many.
   * In-memory stores have no outbox.
   */
  default int deleteQueuedSignalsOfSeeker(JobSeekerId seeker) {
    return 0;
  }
}
