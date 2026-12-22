package org.jobsite.jobseekerprofile.domain.model.deletion;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * What the reconciler needs to address one process: its id and the origin #8 context. Loaded
 * without the acks (code review S1).
 *
 * @param jobSeekerId the process key
 * @param originEventId eventId of the original #8 (causation of every re-send)
 * @param originCorrelationId correlationId of the original #8
 */
public record AccountDeletionRef(
    JobSeekerId jobSeekerId, UUID originEventId, UUID originCorrelationId) {

  public AccountDeletionRef {
    Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    Objects.requireNonNull(originEventId, "originEventId");
    Objects.requireNonNull(originCorrelationId, "originCorrelationId");
  }

  /** The reference of a loaded process. */
  public static AccountDeletionRef from(AccountDeletion d) {
    return new AccountDeletionRef(d.jobSeekerId(), d.originEventId(), d.originCorrelationId());
  }
}
